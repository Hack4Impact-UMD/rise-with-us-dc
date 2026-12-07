package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class GooglePositionsTest {
    private val store = PlaceStore(MapSettings(), RiseJson)
    private val day = 1.days.inWholeMilliseconds
    private val now = 100 * day
    private val moved = LatLng(38.8870, -76.9960)

    private class Positions(val answer: PlacePosition) : PlaceSearch {
        val asked = mutableListOf<String>()

        override suspend fun suggest(text: String, session: String): List<PlaceSuggestion>? = null

        override suspend fun place(suggestion: PlaceSuggestion, session: String, newId: String): Place? = null

        override suspend fun photo(googlePlaceId: String): PlacePhoto? = null

        override suspend fun position(googlePlaceId: String): PlacePosition = answer.also { asked += googlePlaceId }
    }

    private fun google(fetchedDaysAgo: Int) = Place(
        "g",
        "Eastern Market",
        38.8865,
        -76.9965,
        googlePlaceId = "gid",
        positionFetchedAtMillis = now - fetchedDaysAgo * day,
    )

    @Test
    fun googleCoordinatesAreUsableFor30DaysAndOthersAlways() {
        assertTrue(GooglePositions.usable(google(29), now))
        assertTrue(GooglePositions.usable(google(30), now))
        assertFalse(GooglePositions.usable(google(31), now))
        assertFalse(GooglePositions.usable(GooglePositions.cleared(google(0)), now))
        assertTrue(GooglePositions.usable(Place("own", "Own", 38.9, -77.0), now))
    }

    @Test
    fun planningUsesFreshCoordinatesAndSavesThemOverTheStoredCopy() = runTest {
        store.save(google(10))
        // A staff photo added since this copy was read must survive the save.
        store.update("g") { it.copy(photo = PhotoRef("place-photos/new.jpg")) }
        val fresh = assertIs<GooglePositions.Fresh.Ready>(
            GooglePositions.fresh(google(10), Positions(PlacePosition.Found(moved)), store, now),
        )
        assertEquals(moved, LatLng(fresh.place.lat, fresh.place.lng))
        assertEquals(now, store.get("g")?.positionFetchedAtMillis)
        assertEquals(PhotoRef("place-photos/new.jpg"), store.get("g")?.photo)
    }

    @Test
    fun offlineFallsBackOnlyUnder30DaysAndAGonePlaceIsGone() = runTest {
        val offline = Positions(PlacePosition.Unreachable)
        assertEquals(GooglePositions.Fresh.Ready(google(10)), GooglePositions.fresh(google(10), offline, store, now))
        assertEquals(GooglePositions.Fresh.Unreachable, GooglePositions.fresh(google(31), offline, store, now))
        assertEquals(GooglePositions.Fresh.Unreachable, GooglePositions.fresh(google(31), null, store, now))
        assertEquals(
            GooglePositions.Fresh.Gone,
            GooglePositions.fresh(google(1), Positions(PlacePosition.Gone), store, now),
        )
        // A place that isn't Google's never asks.
        val own = Place("own", "Own", 38.9, -77.0)
        val search = Positions(PlacePosition.Found(moved))
        assertEquals(GooglePositions.Fresh.Ready(own), GooglePositions.fresh(own, search, store, now))
        assertEquals(emptyList(), search.asked)
    }

    @Test
    fun startupRefreshesGooglePlacesOver25DaysOldAndClearsOnesTooOldToKeep() = runTest {
        store.save(google(26))
        store.save(google(5).copy(id = "recent", googlePlaceId = "recent-gid"))
        store.save(google(40).copy(id = "stale", googlePlaceId = "stale-gid"))
        store.save(Place("own", "Own", 38.9, -77.0))
        GooglePositions.refreshSaved(store, Positions(PlacePosition.Unreachable), now)
        // Can't refresh: the 26-day-old one is kept (still under 30), the 40-day-old one is cleared.
        assertEquals(google(26), store.get("g"))
        assertEquals(0.0, store.get("stale")?.lat)
        assertEquals(null, store.get("stale")?.positionFetchedAtMillis)
        assertEquals(38.9, store.get("own")?.lat)

        val search = Positions(PlacePosition.Found(moved))
        GooglePositions.refreshSaved(store, search, now)
        assertEquals(setOf("gid", "stale-gid"), search.asked.toSet())
        assertEquals(moved.lat, store.get("stale")?.lat)
    }
}
