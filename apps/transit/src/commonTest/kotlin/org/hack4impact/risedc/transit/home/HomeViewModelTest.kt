package org.hack4impact.risedc.transit.home

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlaceStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    // Public places only (task 19): never anyone's home.
    private val unionStation = Place("union", "Union Station", 38.8977, -77.0065)
    private val library = Place("library", "MLK Library", 38.8986, -77.0251)

    private val store = PlaceStore(MapSettings(), RiseJson)

    @BeforeTest
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private suspend fun home(): HomeViewModel {
        var n = 0
        val vm = HomeViewModel(store, newId = { "typed-${++n}" })
        vm.state.first { !it.loading }
        return vm
    }

    @Test
    fun withNoPlacesTheListIsEmptyAndKnowsThereAreNone() = runTest {
        val state = home().state.value
        assertTrue(state.places.isEmpty())
        assertFalse(state.hasSavedPlaces)
    }

    @Test
    fun searchFiltersByNameIgnoringCaseAndSpaces() = runTest {
        store.save(unionStation)
        store.save(library)
        val vm = home()
        vm.setQuery("  union ")
        assertEquals(listOf(unionStation), vm.state.first { it.query == "  union " }.places)
    }

    @Test
    fun aSearchWithNoMatchesStillKnowsPlacesExist() = runTest {
        store.save(library)
        val vm = home()
        vm.setQuery("zoo")
        val state = vm.state.first { it.query == "zoo" }
        assertTrue(state.places.isEmpty())
        assertTrue(state.hasSavedPlaces)
    }

    @Test
    fun selectingASavedPlaceAndGoingBack() = runTest {
        store.save(library)
        val vm = home()
        vm.select(library)
        assertTrue(vm.state.first { it.selected == library }.selectedIsSaved)
        vm.select(null)
        assertNull(vm.state.first { it.selected == null }.selected)
    }

    @Test
    fun aBlankAddressOpensNothing() = runTest {
        val vm = home()
        vm.setQuery("   ")
        vm.searchAddress()
        // A later change forces a fresh state, so this can't pass on a stale value.
        vm.setQuery("x")
        assertNull(vm.state.first { it.query == "x" }.selected)
    }

    @Test
    fun aTypedAddressIsUnsavedUntilSavedAndCanBeRemoved() = runTest {
        val vm = home()
        vm.setQuery("Smithsonian Castle")
        vm.searchAddress()
        val typed = vm.state.first { it.selected != null }.selected!!
        assertEquals("Smithsonian Castle", typed.name)
        assertFalse(vm.state.value.selectedIsSaved)

        vm.save(typed)
        assertTrue(vm.state.first { it.selectedIsSaved }.selectedIsSaved)
        assertEquals(typed, store.get(typed.id))

        vm.remove(typed)
        assertFalse(vm.state.first { !it.selectedIsSaved }.selectedIsSaved)
        assertNull(store.get(typed.id))
    }
}
