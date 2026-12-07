package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class GooglePositionsTest {
    private val store = PlaceStore(MapSettings(), RiseJson)
    private val day = 1.days.inWholeMilliseconds
    private val now = 100 * day
    private val moved = LatLng(38.8870, -76.9960)

    private class Positions(val answer: LatLng?) : PlaceSearch {
        val asked = mutableListOf<String>()

        override suspend fun suggest(text: String, session: String): List<PlaceSuggestion>? = null

        override suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place? = null

        override suspend fun photo(googlePlaceId: String): PlacePhoto? = null

        override suspend fun position(googlePlaceId: String): LatLng? = answer.also { asked += googlePlaceId }
    }

    private fun google(fetchedDaysAgo: Int) = Place(
        "g",
        "Eastern Market",
        38.8865,
        -76.9965,
        googlePlaceId = "gid",
        positionFetchedAtMillis =
        now - fetchedDaysAgo * day,
    )

    @Test
    fun googleCoordinatesAreUsableFor30DaysAndOthersAlways() {
        assertTrue(GooglePositions.usable(google(29), now))
        assertTrue(GooglePositions.usable(google(30), now))
        assertFalse(GooglePositions.usable(google(31), now))
        assertFalse(GooglePositions.usable(google(0).copy(positionFetchedAtMillis = null), now))
        assertTrue(GooglePositions.usable(Place("own", "Own", 38.9, -77.0), now))
    }

    @Test
    fun planningUsesFreshCoordinatesAndSavesThem() = runTest {
        store.save(google(10))
        val fresh = GooglePositions.fresh(google(10), Positions(moved), store, now)
        assertEquals(moved, fresh?.let { LatLng(it.lat, it.lng) })
        assertEquals(now, store.get("g")?.positionFetchedAtMillis)
        assertEquals(moved.lat, store.get("g")?.lat)
    }

    @Test
    fun offlineFallsBackToSavedCoordinatesOnlyUnder30Days() = runTest {
        assertEquals(google(10), GooglePositions.fresh(google(10), Positions(null), store, now))
        assertNull(GooglePositions.fresh(google(31), Positions(null), store, now))
        // A place that isn't Google's never asks.
        val own = Place("own", "Own", 38.9, -77.0)
        val search = Positions(moved)
        assertEquals(own, GooglePositions.fresh(own, search, store, now))
        assertEquals(emptyList(), search.asked)
    }

    @Test
    fun openingHomeRefreshesOnlyGooglePlacesOver25DaysOld() = runTest {
        store.save(google(26))
        store.save(google(5).copy(id = "recent", googlePlaceId = "recent-gid"))
        store.save(Place("own", "Own", 38.9, -77.0))
        val search = Positions(moved)
        GooglePositions.refreshSaved(store, search, now)
        assertEquals(listOf("gid"), search.asked)
        assertEquals(now, store.get("g")?.positionFetchedAtMillis)
    }
}
