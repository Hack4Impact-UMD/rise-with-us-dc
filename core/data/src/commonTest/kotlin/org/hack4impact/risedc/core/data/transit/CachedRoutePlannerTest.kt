package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.RouteSummaryResult.Unavailable.Reason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CachedRoutePlannerTest {
    private val here = LatLng(38.8983, -77.0281)
    private val library = BundledPlaces.all[1]
    private val market = BundledPlaces.all[2]

    private class TestClock : Clock {
        var now = Instant.fromEpochMilliseconds(0)

        override fun now() = now
    }

    private class Counting(var answer: RouteSummaryResult = RouteSummaryResult.Ready(20, 3000)) : RoutePlanner {
        var calls = 0

        override suspend fun summary(origin: LatLng, destination: Place): RouteSummaryResult {
            calls++
            return answer
        }
    }

    @Test
    fun theSamePlaceWithinFiveMinutesIsNotAskedAgain() = runTest {
        val clock = TestClock()
        val inner = Counting()
        val planner = CachedRoutePlanner(inner, clock)
        planner.summary(here, library)
        clock.now += 4.minutes
        planner.summary(LatLng(38.9, -77.03), library)
        assertEquals(1, inner.calls)

        clock.now += 1.minutes + 1.seconds
        planner.summary(here, library)
        assertEquals(2, inner.calls)
    }

    @Test
    fun eachPlaceHasItsOwnAnswer() = runTest {
        val inner = Counting()
        val planner = CachedRoutePlanner(inner, TestClock())
        planner.summary(here, library)
        planner.summary(here, market)
        assertEquals(2, inner.calls)
    }

    @Test
    fun unavailableAnswersAreNotKept() = runTest {
        val inner = Counting(RouteSummaryResult.Unavailable(Reason.Offline))
        val planner = CachedRoutePlanner(inner, TestClock())
        planner.summary(here, library)
        inner.answer = RouteSummaryResult.Ready(12, 2000)
        assertEquals(RouteSummaryResult.Ready(12, 2000), planner.summary(here, library))
        assertEquals(2, inner.calls)
    }

    @Test
    fun noRouteIsKeptButOutsideTheAreaIsNot() = runTest {
        val inner = Counting(RouteSummaryResult.NoRoute)
        val planner = CachedRoutePlanner(inner, TestClock())
        planner.summary(here, library)
        planner.summary(here, library)
        assertEquals(1, inner.calls)

        // Outside the area depends on where the participant stands, so moving back inside asks again.
        inner.answer = RouteSummaryResult.OutsideServiceArea
        planner.summary(here, market)
        inner.answer = RouteSummaryResult.Ready(9, 1500)
        assertEquals(RouteSummaryResult.Ready(9, 1500), planner.summary(here, market))
        assertEquals(3, inner.calls)
    }
}
