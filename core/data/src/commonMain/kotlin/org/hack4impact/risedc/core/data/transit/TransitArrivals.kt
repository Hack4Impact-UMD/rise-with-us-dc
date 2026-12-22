package org.hack4impact.risedc.core.data.transit

import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.fromHttpToGmtDate
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.network.KeyApi
import org.hack4impact.risedc.core.data.network.NoAppCheckTokenException
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

sealed interface ArrivalsResult {
    data class Arrivals(val list: List<Arrival>, val fetchedAt: Instant, val stale: Boolean) : ArrivalsResult
    data class Unavailable(val reason: String) : ArrivalsResult
}

data class Arrival(val lineOrRoute: String, val destination: String, val minutes: Int, val status: ArrivalStatus)

enum class ArrivalStatus { ARRIVING, BOARDING, MINUTES }

/** One WMATA question for the key API, and what its answer is cached under. */
private data class WmataQuery(val path: String, val parameters: Map<String, String> = emptyMap())

/** Live WMATA arrivals, through the key API (functions/), which passes WMATA's own JSON along. */
class TransitArrivals(private val api: KeyApi, private val clock: Clock = Clock.System) {

    private val lock = Mutex()
    private val cache = mutableMapOf<WmataQuery, CacheEntry>()
    private val lineOrder = mutableMapOf<String, List<String>>()
    private val inFlight = mutableMapOf<WmataQuery, Mutex>()

    suspend fun railArrivals(station: Station, line: RailLine, toward: Station): ArrivalsResult {
        val lineCode = line.name
        val order = stationOrder(lineCode)
        val here = order?.indexOfFirst { it in codesFor(station.code) } ?: -1
        val there = order?.indexOfFirst { it in codesFor(toward.code) } ?: -1
        val problem = when {
            order == null -> "Couldn't load line"
            here == -1 || there == -1 -> "Station not on this line"
            here == there -> "Pick a different destination"
            else -> null
        }
        if (problem != null || order == null) return ArrivalsResult.Unavailable(problem.orEmpty())

        // The API takes comma-separated codes: ask for both codes of a transfer station in one call.
        val query = WmataQuery("/transit/arrivals/rail", mapOf("station" to codesFor(order[here]).joinToString(",")))
        return when (val result = fetch(query, RailResponse.serializer())) {
            is Fetched.Failed -> ArrivalsResult.Unavailable(result.reason)
            is Fetched.Ok -> {
                val towardEnd = there > here
                val trains = trainsToward(result.value.trains.filter { it.line == lineCode }) { train ->
                    val dest = order.indexOfFirst { it in codesFor(train.destinationCode) }
                    dest != -1 && (if (towardEnd) dest > here else dest < here)
                }
                result.toArrivals(trains.mapNotNull { it.toArrival() })
            }
        }
    }

    /**
     * Direction: a train whose destination lies past this station toward `toward` is going our way. Its
     * `Group` (the platform track) then also takes in trains whose destination isn't on the line's path,
     * such as ones ending early at a pocket track, because they leave from the same platform.
     */
    private fun trainsToward(onLine: List<Train>, headsOurWay: (Train) -> Boolean): List<Train> {
        val groups = onLine.filter(headsOurWay).map { it.group }.filter { it.isNotBlank() }.toSet()
        return onLine.filter { headsOurWay(it) || it.group in groups }
    }

    /**
     * Upcoming buses for [route] at [stop] heading for [headsign], the timetable's name for where the bus goes
     * ([sameDestination]). With null, both directions of the route are returned: never announce one of those.
     */
    suspend fun busArrivals(stop: BusStop, route: String, headsign: String? = null): ArrivalsResult {
        val query = WmataQuery("/transit/arrivals/bus", mapOf("stop" to stop.id))
        return when (val result = fetch(query, BusResponse.serializer())) {
            is Fetched.Failed -> ArrivalsResult.Unavailable(result.reason)
            is Fetched.Ok -> {
                val buses = result.value.predictions
                    .filter { it.routeId.equals(route, ignoreCase = true) }
                    .let { if (headsign == null) it else busesToward(headsign, it) }
                    .mapNotNull { prediction ->
                        prediction.minutes?.let { min ->
                            val status = if (min <= 0) ArrivalStatus.ARRIVING else ArrivalStatus.MINUTES
                            Arrival(prediction.routeId, prediction.directionText, maxOf(min, 0), status)
                        }
                    }
                result.toArrivals(buses)
            }
        }
    }

    /**
     * Builds the result, aging cached predictions by the minutes elapsed since they were fetched and
     * dropping any that have already passed.
     */
    private fun Fetched.Ok<*>.toArrivals(list: List<Arrival>): ArrivalsResult {
        val elapsed = (clock.now() - fetchedAt).inWholeMinutes.toInt()
        val aged = if (elapsed <= 0) {
            list
        } else {
            list.mapNotNull { arrival ->
                val left = arrival.minutes - elapsed
                when {
                    left < 0 -> null
                    left == 0 -> arrival.copy(minutes = 0, status = ArrivalStatus.ARRIVING)
                    else -> arrival.copy(minutes = left)
                }
            }
        }
        return ArrivalsResult.Arrivals(aged.sortedBy { it.minutes }, fetchedAt, stale)
    }

    /**
     * Fetches and decodes [query]. Only bodies that decode are cached. A fresh cache hit is served for
     * [FRESH_FOR]; on failure a cached copy up to [STALE_LIMIT] old is served marked stale.
     */
    private suspend fun <T> fetch(query: WmataQuery, deserializer: DeserializationStrategy<T>): Fetched<T> {
        // Calls for the same query take turns, so callers arriving together share the first one's answer.
        val queryLock = lock.withLock { inFlight.getOrPut(query) { Mutex() } }
        return queryLock.withLock { fetchLocked(query, deserializer) }
    }

    private suspend fun <T> fetchLocked(query: WmataQuery, deserializer: DeserializationStrategy<T>): Fetched<T> {
        val now = clock.now()
        val cached = lock.withLock { cache[query] }?.let { entry ->
            Fetched.Ok(RiseJson.decodeFromString(deserializer, entry.body), entry.fetchedAt, stale = false)
        }
        val age = cached?.let { now - it.fetchedAt }
        return when {
            cached != null && age != null && age < FRESH_FOR -> cached
            else -> {
                val result = request(query, deserializer, now)
                val usable = cached?.takeIf { age != null && age < STALE_LIMIT }
                if (result is Fetched.Failed && usable != null) usable.copy(stale = true) else result
            }
        }
    }

    private suspend fun <T> request(
        query: WmataQuery,
        deserializer: DeserializationStrategy<T>,
        now: Instant,
    ): Fetched<T> = try {
        val answer = withTimeoutOrNull(TIMEOUT) {
            val response = api.get(query.path) {
                expectSuccess = false
                query.parameters.forEach { (name, value) -> parameter(name, value) }
            }
            if (response.status.isSuccess()) {
                CacheEntry(response.bodyAsText(), fetchedAt(response.headers, now))
            } else {
                null
            }
        }
        if (answer != null) {
            val value = RiseJson.decodeFromString(deserializer, answer.body)
            lock.withLock {
                cache.entries.removeAll { now - it.value.fetchedAt > STALE_LIMIT }
                cache[query] = answer
            }
            Fetched.Ok(value, answer.fetchedAt, stale = now - answer.fetchedAt >= SERVER_STALE)
        } else {
            Fetched.Failed(UNREACHABLE)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoAppCheckTokenException) {
        Fetched.Failed(NO_TOKEN)
    } catch (_: IllegalArgumentException) { // includes SerializationException
        Fetched.Failed(BAD_RESPONSE)
    } catch (_: Throwable) { // Ktor's web engine fails a fetch with a plain Error, not an IOException
        Fetched.Failed(UNREACHABLE)
    }

    /**
     * When the API got this copy from WMATA, by this device's clock: its cache is shared by every device, so the copy
     * may already be a little old. The age comes from the server's own two times, so a wrong clock here doesn't matter.
     * Lines and paths may be days old, which doesn't matter either: those count as fetched now.
     */
    private fun fetchedAt(headers: Headers, now: Instant): Instant {
        val fetched = headers[FETCHED_AT_HEADER]?.let(Instant::parseOrNull)
        val answered = headers[HttpHeaders.Date]?.let(::httpDate)
        if (fetched == null || answered == null) return now
        // Date has whole seconds, so a new copy can look up to a second younger than nothing.
        return (answered - fetched).takeIf { it in Duration.ZERO..STALE_LIMIT }?.let { now - it } ?: now
    }

    private fun httpDate(value: String): Instant? = try {
        Instant.fromEpochMilliseconds(value.fromHttpToGmtDate().timestamp)
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    // lineOrder is read and written under `lock`, but the loading in between is not: fetch() takes the
    // same non-reentrant lock. Two concurrent first loads of one line may both fetch; the result is the same.
    private suspend fun stationOrder(lineCode: String): List<String>? {
        lock.withLock { lineOrder[lineCode] }?.let { return it }

        val lines = fetch(WmataQuery("/transit/lines"), LinesResponse.serializer())
        val line = (lines as? Fetched.Ok)?.value?.lines?.firstOrNull { it.lineCode == lineCode }
        val order = line?.let { loadPath(it) }
        if (order != null) lock.withLock { lineOrder[lineCode] = order }
        return order
    }

    private suspend fun loadPath(line: LineInfo): List<String>? {
        val query = WmataQuery("/transit/path", mapOf("from" to line.startStationCode, "to" to line.endStationCode))
        val path = (fetch(query, PathResponse.serializer()) as? Fetched.Ok)?.value?.path
        return path?.sortedBy { it.seqNum }?.map { it.stationCode }?.takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val UNREACHABLE = "Couldn't reach WMATA"
        const val BAD_RESPONSE = "Bad response from WMATA"
        const val NO_TOKEN = "This build can't use the arrivals service"
        const val FETCHED_AT_HEADER = "X-Fetched-At"
        val FRESH_FOR = 20.seconds
        val STALE_LIMIT = 2.minutes

        /** The API serves an older copy than this only when WMATA itself is failing. */
        val SERVER_STALE = 40.seconds

        /** Longer than the API waits for WMATA (5 s), with room for an App Check token and a cold start. */
        val TIMEOUT = 10.seconds

        val TRANSFER_CODES = mapOf(
            "A01" to "C01",
            "C01" to "A01",
            "B01" to "F01",
            "F01" to "B01",
            "B06" to "E06",
            "E06" to "B06",
            "D03" to "F03",
            "F03" to "D03",
        )

        fun codesFor(code: String?): List<String> = listOfNotNull(code, TRANSFER_CODES[code])
    }
}

private class CacheEntry(val body: String, val fetchedAt: Instant)

private sealed interface Fetched<out T> {
    data class Ok<T>(val value: T, val fetchedAt: Instant, val stale: Boolean) : Fetched<T>
    data class Failed(val reason: String) : Fetched<Nothing>
}

/**
 * The buses that say they go to [headsign]. WMATA's `DirectionNum` can't be compared with the timetable's
 * direction id (WMATA documents no mapping), but two values on one route do mean opposite directions. So if buses
 * both ways name the same place, the name doesn't tell them apart, and none is returned.
 */
private fun busesToward(headsign: String, buses: List<BusPrediction>): List<BusPrediction> {
    val ours = buses.filter { sameDestination(headsign, it.directionText) }
    return if (ours.distinctBy { it.directionNum }.size > 1) emptyList() else ours
}

// `Min` is a number, ARR or BRD; "---" and empty don't parse and are dropped. Trains with `Line` blank or
// "No" (not carrying passengers) never match a line code, so railArrivals drops them first.
private fun Train.toArrival(): Arrival? = when (min) {
    "ARR" -> Arrival(line, destinationName, 0, ArrivalStatus.ARRIVING)
    "BRD" -> Arrival(line, destinationName, 0, ArrivalStatus.BOARDING)
    else -> min.toIntOrNull()?.let { Arrival(line, destinationName, it, ArrivalStatus.MINUTES) }
}

@Serializable
private data class RailResponse(@SerialName("Trains") val trains: List<Train> = emptyList())

@Serializable
private data class Train(
    @SerialName("Line") val line: String = "",
    @SerialName("DestinationCode") val destinationCode: String? = null,
    @SerialName("DestinationName") val destinationName: String = "",
    @SerialName("Min") val min: String = "",
    @SerialName("Group") val group: String = "",
)

@Serializable
private data class BusResponse(@SerialName("Predictions") val predictions: List<BusPrediction> = emptyList())

@Serializable
private data class BusPrediction(
    @SerialName("RouteID") val routeId: String = "",
    @SerialName("DirectionText") val directionText: String = "",
    @SerialName("DirectionNum") val directionNum: String = "",
    @SerialName("Minutes") val minutes: Int? = null,
)

@Serializable
private data class LinesResponse(@SerialName("Lines") val lines: List<LineInfo> = emptyList())

@Serializable
private data class LineInfo(
    @SerialName("LineCode") val lineCode: String = "",
    @SerialName("StartStationCode") val startStationCode: String = "",
    @SerialName("EndStationCode") val endStationCode: String = "",
)

@Serializable
private data class PathResponse(@SerialName("Path") val path: List<PathStation> = emptyList())

@Serializable
private data class PathStation(
    @SerialName("StationCode") val stationCode: String = "",
    @SerialName("SeqNum") val seqNum: Int = 0,
)
