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
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.common.location.LocationProvider
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.data.transit.NearestStation
import org.hack4impact.risedc.core.data.transit.StationRepository
import org.hack4impact.risedc.core.data.transit.StationsUnavailableException
import org.hack4impact.risedc.core.data.transit.hasRoutesKey
import org.hack4impact.risedc.transit.speech.ReadAloudDemo
import org.koin.compose.koinInject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

@Composable
fun DevScreen(onBack: () -> Unit, onOpenTrip: (tripId: String) -> Unit) {
    val locationProvider = koinInject<LocationProvider>()
    val stationRepository = koinInject<StationRepository>()
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    @Suppress("TooGenericExceptionCaught")
    fun run(block: suspend () -> String) {
        scope.launch {
            result = "Running…"
            result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
        }
    }

    Column(modifier = Modifier.safeContentPadding().verticalScroll(rememberScrollState())) {
        Button(onClick = onBack) {
            Text("Back")
        }

        Button(onClick = {
            run { "Pong" }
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
            run { message }
        }) {
            Text("Submit")
        }

        Button(onClick = {
            run { locationProvider.currentLocation().describe() }
        }) {
            Text("Get Location")
        }

        Button(onClick = {
            run { nearestStation(locationProvider, stationRepository) }
        }) {
            Text("Nearest Station")
        }

        Text(result)

        RouteModePicker()

        ReadAloudDemo()

        PracticeTripSection(onOpenTrip)
    }
}

// Location problems reuse LocationResult.describe(); the station list failing to load is reported separately
// from other errors, which fall through to run()'s generic "Error: ..." handling.
private suspend fun nearestStation(locationProvider: LocationProvider, stations: StationRepository): String =
    when (val location = locationProvider.currentLocation()) {
        is LocationResult.Success -> try {
            stations.nearest(location.lat, location.lng).describe()
        } catch (e: StationsUnavailableException) {
            "Stations unavailable: ${e.message}"
        }
        else -> location.describe()
    }

private fun NearestStation.describe(): String {
    val codes = listOfNotNull(station.code, station.transferCode).joinToString(" / ")
    val lines = station.lines.joinToString(", ") { it.name }
    return "${station.name}\nCodes: $codes\nLines: $lines\n" +
        "Distance: ${distanceMeters.roundToInt()} m (straight line)"
}

private fun LocationResult.describe(): String = when (this) {
    is LocationResult.Success -> "Lat $lat, Lng $lng (±${accuracyMeters}m)"
    LocationResult.PermissionDenied -> "Permission denied (on Android this also means never asked)"
    LocationResult.ApproximateOnly -> "Approximate location only"
    is LocationResult.Unavailable -> "Unavailable: $reason${detail?.let { " ($it)" } ?: ""}"
}

/** Forces each row of task 19's trip-summary table on Transit Home, and each planning message. Debug builds only. */
@Composable
private fun RouteModePicker(planner: DevRoutePlanner = koinInject()) {
    val mode by planner.mode.collectAsState()
    val sample = if (hasRoutesKey) "" else " (sample times and the practice trip: no Routes key)"
    Text("Trip summary and planning: ${mode.label}$sample")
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
