package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.RailLine.RD
import org.hack4impact.risedc.core.data.model.Station
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class StationRepositoryTest {
    private val fetched = Station("A01", "Metro Center", 38.898303, -77.028099, listOf(RD))
    private val bundled = Station("B03", "Union Station", 38.897723, -77.006745, listOf(RD))
    private val settings = MapSettings()
    private val time = TestTimeSource()

    /** Answers with [results] in order (the last one repeats) and counts the calls. */
    private class FakeSource(vararg results: () -> List<Station>) : StationSource {
        private val results = results.toList()
        var calls = 0
            private set

        override suspend fun fetchStations(): List<Station> = results[minOf(calls++, results.lastIndex)]()
    }

    private val ok: () -> List<Station> = { listOf(fetched) }
    private val unavailable: () -> List<Station> = { throw StationsUnavailableException("offline") }

    private fun repository(source: StationSource, bundled: List<Station> = listOf(this.bundled)) =
        StationRepository(source, settings, RiseJson, bundled, time)

    private suspend fun StationRepository.nearestCode() =
        assertIs<NearestStationResult.Found>(nearest(38.9, -77.0)).nearest.station.code

    @Test
    fun aFetchedListIsSavedAndKeptForTheAppRun() = runTest {
        val source = FakeSource(ok, unavailable)
        val stations = repository(source)
        assertEquals("A01", stations.nearestCode())
        time += StationRepository.RETRY_COOLDOWN * 2
        assertEquals("A01", stations.nearestCode())
        assertEquals(1, source.calls)

        // A later app run that is offline uses the saved copy instead of the bundled list.
        assertEquals("A01", repository(FakeSource(unavailable)).nearestCode())
    }

    @Test
    fun withoutASavedCopyTheBundledListIsUsed() = runTest {
        assertEquals("B03", repository(FakeSource(unavailable)).nearestCode())
    }

    @Test
    fun anUnreadableSavedCopyFallsBackToTheBundledList() = runTest {
        settings.putString("stations.v1", "not json")
        assertEquals("B03", repository(FakeSource(unavailable)).nearestCode())
    }

    @Test
    fun anEmptyFetchedListCountsAsUnavailable() = runTest {
        assertEquals("B03", repository(FakeSource({ emptyList() })).nearestCode())
    }

    @Test
    fun withNothingAvailableTheLookupFailsAndTheNextOneRetries() = runTest {
        val source = FakeSource(unavailable)
        val stations = repository(source, bundled = emptyList())
        repeat(2) { assertEquals(NearestStationResult.Unavailable("offline"), stations.nearest(38.9, -77.0)) }
        assertEquals(2, source.calls)
    }

    @Test
    fun otherFailuresAreNotHidden() = runTest {
        val stations = repository(FakeSource({ error("bug") }))
        assertFailsWith<IllegalStateException> { stations.nearestCode() }
    }

    @Test
    fun afterAFailureTheNetworkIsNotRetriedUntilTheCooldownPasses() = runTest {
        val source = FakeSource(unavailable, ok)
        val stations = repository(source)
        assertEquals("B03", stations.nearestCode())

        time += StationRepository.RETRY_COOLDOWN - 1.seconds
        assertEquals("B03", stations.nearestCode())
        assertEquals(1, source.calls)

        time += 1.seconds
        assertEquals("A01", stations.nearestCode())
        assertEquals(2, source.calls)
    }

    @Test
    fun invalidCoordinatesAreAResultNotACrash() = runTest {
        val source = FakeSource(ok)
        val stations = repository(source)
        listOf(91.0 to 0.0, 0.0 to 180.1, 0.0 to Double.NaN).forEach { (lat, lng) ->
            assertEquals(NearestStationResult.InvalidCoordinates, stations.nearest(lat, lng))
        }
        assertEquals(0, source.calls)
    }
}
