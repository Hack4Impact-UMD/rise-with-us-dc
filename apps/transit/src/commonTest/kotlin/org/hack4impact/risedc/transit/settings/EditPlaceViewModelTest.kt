package org.hack4impact.risedc.transit.settings

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.PlaceSearch
import org.hack4impact.risedc.core.data.transit.PlaceStore
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.transit.home.AddressSearch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A public place only (task 19): never anyone's home.
private val castle = PlaceSuggestion("castle", "Smithsonian Castle", "1000 Jefferson Dr SW", 38.8888, -77.026)

@OptIn(ExperimentalCoroutinesApi::class)
class EditPlaceViewModelTest {
    private val store = PlaceStore(MapSettings(), RiseJson)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun edit(placeId: String? = null) = EditPlaceViewModel(
        placeId = placeId,
        store = store,
        newId = { "new-id" },
        search = PlaceSearch { listOf(castle) },
    )

    @Test
    fun aNewLocationNeedsATitleAndAPickedAddress() = runTest {
        val vm = edit()
        assertFalse(vm.state.value.canSave)
        vm.setName("Lunch spot")
        vm.setAddress("1000 Jefferson")
        // Typed but not picked: no position yet, so it can't be saved.
        assertFalse(vm.state.value.canSave)
        val found = vm.state.first { it.addresses is AddressSearch.Found }.addresses
        vm.pickAddress((found as AddressSearch.Found).matches.single())
        assertEquals(LatLng(castle.lat, castle.lng), vm.state.value.at)
        assertEquals("1000 Jefferson Dr SW", vm.state.value.address)
        // The typed title stays.
        assertEquals("Lunch spot", vm.state.value.name)
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun pickingAnAddressFillsAnEmptyTitle() = runTest {
        val vm = edit()
        vm.pickAddress(castle)
        assertEquals("Smithsonian Castle", vm.state.value.name)
    }

    @Test
    fun savingWritesThePlaceWithItsMealTypeAndAddress() = runTest {
        val vm = edit()
        vm.setName("  Lunch spot ")
        vm.setMealType(MealType.LUNCH)
        vm.pickAddress(castle)
        vm.save()
        assertTrue(vm.state.first { it.saved }.saved)
        val saved = store.get("new-id")
        assertEquals(
            Place("new-id", "Lunch spot", castle.lat, castle.lng, address = castle.address, mealType = MealType.LUNCH),
            saved,
        )
    }

    @Test
    fun editingLoadsThePlaceAndKeepsItsId() = runTest {
        store.save(Place("saved", "Old name", castle.lat, castle.lng, address = castle.address))
        val vm = edit(placeId = "saved")
        val loaded = vm.state.first { !it.loading }
        assertEquals("Old name", loaded.name)
        assertEquals(castle.address, loaded.address)
        assertTrue(loaded.canSave)

        vm.setName("New name")
        vm.save()
        vm.state.first { it.saved }
        assertEquals("New name", store.get("saved")?.name)
        assertNull(store.get("new-id"))
    }

    @Test
    fun typingANewAddressNeedsAnotherPick() = runTest {
        store.save(Place("saved", "Old name", castle.lat, castle.lng))
        val vm = edit(placeId = "saved")
        vm.state.first { !it.loading }
        vm.setAddress("somewhere else")
        assertNull(vm.state.value.at)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun aPlaceRemovedMeanwhileShowsAsMissing() = runTest {
        val vm = edit(placeId = "gone")
        val state = vm.state.first { !it.loading }
        assertTrue(state.missing)
        assertFalse(state.canSave)
    }

    @Test
    fun withoutAddressSearchItSaysSo() = runTest {
        val vm = EditPlaceViewModel(placeId = null, store = store, newId = { "id" })
        vm.setAddress("1000 Jefferson")
        assertIs<AddressSearch.Unavailable>(vm.state.value.addresses)
    }
}
