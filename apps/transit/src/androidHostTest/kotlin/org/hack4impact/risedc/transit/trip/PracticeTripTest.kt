package org.hack4impact.risedc.transit.trip

import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.data.transit.progress.TripProgress
import org.hack4impact.risedc.core.data.transit.progress.TripProgressState
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SECOND = 1_000L
private const val STOPS_SKIPPED = 3
private const val PAUSE_START = 60
private const val PAUSE_LENGTH = 40

class PracticeTripTest {
    private val trip = parseTrip(File("src/commonMain/composeResources/files/trips/practice.json").readText())

    /** Plays the practice track one pretend second at a time; returns every state seen. */
    private fun play(pauseAtSecond: Int? = null, pauseSeconds: Int = 0): List<TripProgressState> {
        var state = TripProgress.start(trip)
        val playback = PracticePlayback(practiceTrack(trip)) { state = TripProgress.next(trip, state, it) }
        val seen = mutableListOf(state)
        var second = 0
        while (!playback.finished) {
            playback.paused = pauseAtSecond != null && second in pauseAtSecond until pauseAtSecond + pauseSeconds
            playback.advance(SECOND)
            seen += state
            second++
        }
        return seen
    }

    @Test
    fun practiceTripCanBeFollowed() {
        assertEquals(emptyList(), TripProgress.missingPositions(trip))
    }

    @Test
    fun theWholeTripPlaysWithNoTaps() {
        val seen = play()
        assertEquals(Phase.ARRIVED, seen.last().phase)
        assertEquals(trip.steps.indices.toSet(), seen.map { it.stepIndex }.toSet())
        assertTrue(seen.any { it.phase == Phase.BOARD })
        // The signal drops on the bus: the count hides, then catches up past three stops.
        val bus = trip.steps.indexOfFirst { it is TripStep.RideBus }
        val onBus = seen.filter { it.stepIndex == bus && it.phase == Phase.RIDE }
        assertTrue(onBus.any { !it.positionKnown })
        val counts = onBus.mapNotNull { it.stopsToGo(trip) }.distinct()
        assertTrue(counts.zipWithNext().any { (a, b) -> a - b >= STOPS_SKIPPED }, "counts were $counts")
        assertEquals(0, counts.last())
    }

    @Test
    fun pausingHidesThePositionAndThenCarriesOn() {
        val seen = play(pauseAtSecond = PAUSE_START, pauseSeconds = PAUSE_LENGTH)
        assertTrue(!seen[PAUSE_START + PAUSE_LENGTH - 1].positionKnown)
        assertEquals(Phase.ARRIVED, seen.last().phase)
    }
}
