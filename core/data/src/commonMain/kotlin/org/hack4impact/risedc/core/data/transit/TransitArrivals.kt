package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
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
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

sealed interface ArrivalsResult {
    data class Arrivals(val list: List<Arrival>, val fetchedAt: Instant, val stale: Boolean) : ArrivalsResult
    data class Unavailable(val reason: String) : ArrivalsResult
}

data class Arrival(val lineOrRoute: String, val destination: String, val minutes: Int, val status: ArrivalStatus)

enum class ArrivalStatus { ARRIVING, BOARDING, MINUTES }

class TransitArrivals(
    private val client: HttpClient,
    private val apiKey: String,
    private val clock: Clock = Clock.System,
) {

    private val lock = Mutex()
    private val cache = mutableMapOf<String, CacheEntry>()
    private val lineOrder = mutableMapOf<String, List<String>>()
    private val inFlight = mutableMapOf<String, Mutex>()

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

        // GetPrediction takes comma-separated codes: ask for both codes of a transfer station in one call.
        val url = "$BASE_URL/StationPrediction.svc/json/GetPrediction/${codesFor(order[here]).joinToString(",")}"
        return when (val result = fetch(url, RailResponse.serializer())) {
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
     * Upcoming buses for [route] at [stop]. Pass [directionNum] (WMATA's `DirectionNum`, "0" or "1") to keep
     * only one direction; with null, both directions of the route are returned.
     */
    suspend fun busArrivals(stop: BusStop, route: String, directionNum: String? = null): ArrivalsResult {
        val url = URLBuilder("$BASE_URL/NextBusService.svc/json/jPredictions")
            .apply { parameters.append("StopID", stop.id) }
            .buildString()
        return when (val result = fetch(url, BusResponse.serializer())) {
            is Fetched.Failed -> ArrivalsResult.Unavailable(result.reason)
            is Fetched.Ok -> {
                val buses = result.value.predictions
                    .filter { it.routeId.equals(route, ignoreCase = true) }
                    .filter { directionNum == null || it.directionNum == directionNum }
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
     * Fetches and decodes [url]. Only bodies that decode are cached. A fresh cache hit is served for
     * [FRESH_FOR]; on failure a cached copy up to [STALE_LIMIT] old is served marked stale.
     */
    private suspend fun <T> fetch(url: String, deserializer: DeserializationStrategy<T>): Fetched<T> {
        if (apiKey.isBlank()) return Fetched.Failed(NO_KEY)
        // Calls for the same URL take turns, so callers arriving together share the first one's answer.
        val urlLock = lock.withLock { inFlight.getOrPut(url) { Mutex() } }
        return urlLock.withLock { fetchLocked(url, deserializer) }
    }

    private suspend fun <T> fetchLocked(url: String, deserializer: DeserializationStrategy<T>): Fetched<T> {
        val now = clock.now()
        val cached = lock.withLock { cache[url] }?.let { entry ->
            Fetched.Ok(RiseJson.decodeFromString(deserializer, entry.body), entry.fetchedAt, stale = false)
        }
        val age = cached?.let { now - it.fetchedAt }
        return when {
            cached != null && age != null && age < FRESH_FOR -> cached
            else -> {
                val result = request(url, deserializer, now)
                val usable = cached?.takeIf { age != null && age < STALE_LIMIT }
                if (result is Fetched.Failed && usable != null) usable.copy(stale = true) else result
            }
        }
    }

    private suspend fun <T> request(url: String, deserializer: DeserializationStrategy<T>, now: Instant): Fetched<T> =
        try {
            val body = withTimeoutOrNull(TIMEOUT) {
                val response = client.get(url) { header("api_key", apiKey) }
                if (response.status.isSuccess()) response.bodyAsText() else null
            }
            if (body != null) {
                val value = RiseJson.decodeFromString(deserializer, body)
                lock.withLock {
                    cache.entries.removeAll { now - it.value.fetchedAt > STALE_LIMIT }
                    cache[url] = CacheEntry(body, now)
                }
                Fetched.Ok(value, now, stale = false)
            } else {
                Fetched.Failed(UNREACHABLE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IllegalArgumentException) { // includes SerializationException
            Fetched.Failed(BAD_RESPONSE)
        } catch (_: Throwable) { // Ktor's web engine fails a fetch with a plain Error, not an IOException
            Fetched.Failed(UNREACHABLE)
        }

    /**
     * Station codes along [line], terminal to terminal, from the same cached copy the arrivals use; null if
     * WMATA couldn't be reached (or doesn't list the line).
     */
    suspend fun lineStations(line: RailLine): List<String>? = stationOrder(line.name)

    // lineOrder is read and written under `lock`, but the loading in between is not: fetch() takes the
    // same non-reentrant lock. Two concurrent first loads of one line may both fetch; the result is the same.
    private suspend fun stationOrder(lineCode: String): List<String>? {
        lock.withLock { lineOrder[lineCode] }?.let { return it }

        val lines = fetch("$BASE_URL/Rail.svc/json/jLines", LinesResponse.serializer())
        val line = (lines as? Fetched.Ok)?.value?.lines?.firstOrNull { it.lineCode == lineCode }
        val order = line?.let { loadPath(it) }
        if (order != null) lock.withLock { lineOrder[lineCode] = order }
        return order
    }

    private suspend fun loadPath(line: LineInfo): List<String>? {
        val pathUrl = URLBuilder("$BASE_URL/Rail.svc/json/jPath")
            .apply {
                parameters.append("FromStationCode", line.startStationCode)
                parameters.append("ToStationCode", line.endStationCode)
            }
            .buildString()
        val path = (fetch(pathUrl, PathResponse.serializer()) as? Fetched.Ok)?.value?.path
        return path?.sortedBy { it.seqNum }?.map { it.stationCode }?.takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val BASE_URL = "https://api.wmata.com"
        const val UNREACHABLE = "Couldn't reach WMATA"
        const val BAD_RESPONSE = "Bad response from WMATA"
        const val NO_KEY = "No WMATA key in this build"
        val FRESH_FOR = 20.seconds
        val STALE_LIMIT = 2.minutes
        val TIMEOUT = 5.seconds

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
