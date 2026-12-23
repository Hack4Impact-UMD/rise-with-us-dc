package org.hack4impact.risedc.transit.dev

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.transit.trip.PRACTICE_SPEEDS
import org.hack4impact.risedc.transit.trip.TripSession
import org.hack4impact.risedc.transit.trip.loadPracticeTrip
import org.koin.compose.koinInject
import kotlin.coroutines.cancellation.CancellationException

/** Opens the practice trip's step screens, driven by its pretend track instead of the device's position. */
@Composable
fun PracticeTripSection(onOpen: (tripId: String) -> Unit) {
    val session = koinInject<TripSession>()
    val trip by produceState<Result<Trip>?>(null) {
        value = try {
            Result.success(loadPracticeTrip())
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            Result.failure(e)
        }
    }
    var speed by remember { mutableIntStateOf(PRACTICE_SPEEDS[1]) }

    Column {
        val loaded = trip
        when {
            loaded == null -> Text("Loading practice trip…")
            loaded.isFailure -> Text("Practice trip didn't load: ${loaded.exceptionOrNull()?.reason()}")
            else -> {
                val practice = loaded.getOrThrow()
                Text("Practice trip: Freedom Plaza to ${practice.name}")
                Row {
                    PRACTICE_SPEEDS.forEach { option ->
                        OutlinedButton(onClick = { speed = option }, enabled = speed != option) { Text("$option×") }
                    }
                }
                Button(onClick = {
                    session.startPractice(practice, speed)
                    onOpen(practice.id)
                }) {
                    Text("Play Practice Trip")
                }
            }
        }
    }
}
