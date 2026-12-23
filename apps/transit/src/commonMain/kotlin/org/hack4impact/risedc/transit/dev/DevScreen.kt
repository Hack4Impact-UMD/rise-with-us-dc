package org.hack4impact.risedc.transit.dev

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.model.BusStop
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.model.clockTime
import org.hack4impact.risedc.core.data.transit.ArrivalsResult
import org.hack4impact.risedc.core.data.transit.NearestStation
import org.hack4impact.risedc.core.data.transit.NearestStationResult
import org.hack4impact.risedc.core.data.transit.StationRepository
import org.hack4impact.risedc.core.data.transit.TransitArrivals
import org.hack4impact.risedc.transit.location.rememberLocationPermission
import org.hack4impact.risedc.transit.speech.ReadAloudDemo
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
fun DevScreen(onBack: () -> Unit, onOpenTrip: (tripId: String) -> Unit, onOpenComponents: () -> Unit) {
    val locationProvider = koinInject<LocationProvider>()
    val stationRepository = koinInject<StationRepository>()
    val arrivals = koinInject<TransitArrivals>()
    val permission = rememberLocationPermission()
    val scope = rememberCoroutineScope()
    val jobs = remember(scope) { DevJobs(scope) }
    val result by jobs.result.collectAsState()
    var message by remember { mutableStateOf("") }

    // Android never asks by itself. Refused, the job still runs and says so.
    fun runLocated(block: suspend () -> String) = permission.request { jobs.run(block) }

    Column(modifier = Modifier.safeContentPadding().verticalScroll(rememberScrollState())) {
        Button(onClick = onBack) {
            Text("Back")
        }

        Button(onClick = onOpenComponents) {
            Text("Components")
        }

        Button(onClick = {
            jobs.run { "Pong" }
        }) {
            Text("Send Ping")
        }

        OutlinedTextField(
            value = message,
            onValueChange = {
                message = it
            },
            label = {
                Text("Enter a message")
            },
        )
        Button(onClick = {
            jobs.run { message }
        }) {
            Text("Submit")
        }

        Button(onClick = {
            runLocated { locationProvider.currentLocation().describe() }
        }) {
            Text("Get Location")
        }

        Button(onClick = {
            runLocated { nearestStation(locationProvider, stationRepository) }
        }) {
            Text("Nearest Station")
        }

        Button(onClick = {
            jobs.run { sampleArrivals(arrivals) }
        }) {
            Text("Arrivals")
        }

        result?.let {
            Text("${clockTime(it.atMillis)}\n${it.text}")
            Button(onClick = jobs::clear) {
                Text("Clear")
            }
        }

        RouteModePicker()

        ReadAloudDemo()

        PracticeTripSection(onOpenTrip)
    }
}

private suspend fun nearestStation(locationProvider: LocationProvider, stations: StationRepository): String =
    when (val location = locationProvider.currentLocation()) {
        is LocationResult.Success -> when (val result = stations.nearest(location.lat, location.lng)) {
            is NearestStationResult.Found -> result.nearest.describe()
            NearestStationResult.InvalidCoordinates -> "Bad coordinates from this device"
            is NearestStationResult.Unavailable -> "Stations unavailable: ${result.reason}"
        }
        else -> location.describe()
    }

/** One train line, and every bus on one route at one stop, in WMATA's own words for where it goes. */
private suspend fun sampleArrivals(arrivals: TransitArrivals): String {
    val trains = arrivals.railArrivals(
        Station("A01", "Metro Center"),
        RailLine.RD,
        exit = Station("B11", "Glenmont"),
    )
    val buses = arrivals.busArrivals(BusStop("1001181", "I St NW+18 St NW"), "D80")
    return "Metro Center, Red Line to Glenmont:\n${trains.describe()}\n" +
        "I St NW+18 St NW, D80 (planned as \"Friendship Hts\"):\n${buses.describe()}"
}

private fun ArrivalsResult.describe(): String = when (this) {
    is ArrivalsResult.Unavailable -> "Unavailable: $reason"
    is ArrivalsResult.Arrivals -> list.joinToString("\n") { "${it.destination}: ${it.minutes} min (${it.status})" }
        .ifEmpty { "None" } + if (stale) "\n(stale)" else ""
}

private fun NearestStation.describe(): String {
    val codes = listOfNotNull(station.code, station.transferCode).joinToString(" / ")
    val lines = station.lines.joinToString(", ") { it.name }
    return "${station.name}\nCodes: $codes\nLines: $lines\n" +
        "Distance: ${distanceMeters.roundToInt()} m (straight line)"
}

private fun LocationResult.describe(): String = when (this) {
    is LocationResult.Success -> "Lat $lat, Lng $lng (±${accuracyMeters}m)"
    LocationResult.PermissionDenied -> "Permission denied"
    LocationResult.ApproximateOnly -> "Approximate location only"
    is LocationResult.Unavailable -> "Unavailable: $reason${detail?.let { " ($it)" } ?: ""}"
}

/** Forces each row of task 19's trip-summary table on Transit Home, and each planning message. Debug builds only. */
@Composable
private fun RouteModePicker(planner: DevRoutePlanner = koinInject()) {
    val mode by planner.mode.collectAsState()
    Text("Trip summary and planning: ${mode.label}")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DevRouteMode.entries.forEach { option ->
            FilterChip(
                selected = option == mode,
                onClick = { planner.mode.value = option },
                label = { Text(option.label) },
            )
        }
    }
}
