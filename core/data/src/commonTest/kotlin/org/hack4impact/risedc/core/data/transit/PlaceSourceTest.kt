package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceSourceTest {
    private val bundled = Place("bundled-a", "Bundled A", 38.9, -77.0)
    private val store = PlaceStore(MapSettings(), RiseJson)
    private val source = PlaceSource(store, listOf(bundled))

    @Test
    fun bundledPlacesComeFirstThenSavedOnes() = runTest {
        val saved = Place("saved-b", "Saved B", 38.91, -77.01)
        store.save(saved)
        assertEquals(listOf(bundled, saved), source.observeAll().first())
        assertTrue(source.isBundled(bundled.id))
        assertFalse(source.isBundled(saved.id))
    }

    @Test
    fun aSavedPlaceCannotReplaceABundledOne() = runTest {
        store.save(bundled.copy(name = "Renamed"))
        assertEquals(listOf(bundled), source.observeAll().first())
        assertEquals(bundled, source.get(bundled.id))
    }

    @Test
    fun theStarterPlacesAreInTheServiceArea() {
        for (place in BundledPlaces.all) {
            assertTrue(WmataServiceArea.contains(place.lat, place.lng), place.name)
        }
    }
}
