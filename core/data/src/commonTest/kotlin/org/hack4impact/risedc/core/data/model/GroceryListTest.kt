package org.hack4impact.risedc.core.data.model

import org.hack4impact.risedc.core.data.TestData.item
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GroceryListTest {
    @Test
    fun groceryListRoundTripsUnchanged() {
        val list =
            GroceryList(
                id = "list-1",
                items = listOf(item("Milk", gotIt = true, fromRecipeIds = setOf("r1")), item("Apples", amount = "")),
            )
        val encoded = RiseJson.encodeToString(GroceryList.serializer(), list)
        assertEquals(list, RiseJson.decodeFromString(GroceryList.serializer(), encoded))
    }

    @Test
    fun emptyListGroupsToNothing() {
        assertTrue(GroceryList(id = "empty").groupedBySection().isEmpty())
    }

    @Test
    fun manySectionsComeOutInStoreOrder() {
        val list =
            GroceryList(
                id = "list-1",
                items =
                listOf(
                    item("Ice cream", section = StoreSection.FROZEN),
                    item("Milk", section = StoreSection.DAIRY_AND_EGGS),
                    item("Apples", section = StoreSection.PRODUCE),
                    item("Bananas", section = StoreSection.PRODUCE),
                ),
            )
        val grouped = list.groupedBySection()

        assertEquals(
            listOf(StoreSection.PRODUCE, StoreSection.DAIRY_AND_EGGS, StoreSection.FROZEN),
            grouped.keys.toList(),
        )
        assertEquals(listOf("Apples", "Bananas"), grouped.getValue(StoreSection.PRODUCE).map { it.name })
    }
}

class GroceryListAdditionsTest {
    @Test
    fun oldShapeJsonLoadsWithDefaults() {
        val old = """{"id":"a","items":[{"name":"Milk","amount":"1","storeSection":"DAIRY_AND_EGGS"}]}"""
        val list = RiseJson.decodeFromString(GroceryList.serializer(), old)
        assertEquals(0L, list.createdAtMillis)
        val milk = list.items.single()
        assertEquals(1, milk.quantity)
        assertEquals(null, milk.imageId)
    }

    @Test
    fun keyTrimsAndLowerCases() {
        assertEquals("peanut butter", item("  Peanut Butter ").key)
    }

    @Test
    fun toggledFlipsOnlyThatItemAndKeepsOrder() {
        val list = GroceryList(id = "l", items = listOf(item("Milk"), item("Bread"), item("Eggs", gotIt = true)))
        val toggled = list.toggled("bread").toggled("eggs")
        assertEquals(listOf("Milk", "Bread", "Eggs"), toggled.items.map { it.name })
        assertEquals(listOf(false, true, false), toggled.items.map { it.gotIt })
    }

    @Test
    fun newestPicksTheLargestTime() {
        val lists =
            listOf(
                GroceryList("a", createdAtMillis = 5),
                GroceryList("b", createdAtMillis = 9),
                GroceryList("c", createdAtMillis = 7),
            )
        assertEquals("b", lists.newest()?.id)
    }

    @Test
    fun newestOnATiePicksTheLastSaved() {
        val lists = listOf(GroceryList("old1"), GroceryList("old2"), GroceryList("old3"))
        assertEquals("old3", lists.newest()?.id)
    }

    @Test
    fun newestOfNothingIsNull() {
        assertEquals(null, emptyList<GroceryList>().newest())
    }
}
