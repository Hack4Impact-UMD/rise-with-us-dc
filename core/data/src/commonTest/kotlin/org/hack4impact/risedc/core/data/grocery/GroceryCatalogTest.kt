package org.hack4impact.risedc.core.data.grocery

import org.hack4impact.risedc.core.data.model.keyOf
import org.hack4impact.risedc.core.data.sticker.StickerCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GroceryCatalogTest {
    @Test
    fun everyStickerIdIsAnIngredientSticker() {
        val missing = GroceryCatalog.entries.map { it.stickerId }.filterNot { it in StickerCatalog.ingredients }
        assertTrue(missing.isEmpty(), "Not in StickerCatalog.ingredients: $missing")
    }

    @Test
    fun noTwoEntriesShareAKey() {
        val keys = GroceryCatalog.entries.map { keyOf(it.name) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun toGroceryItemTakesTheSectionFromTheStickerAndHasNoAmount() {
        for (entry in GroceryCatalog.entries) {
            val item = entry.toGroceryItem()
            assertEquals(StickerCatalog.ingredients.getValue(entry.stickerId).storeSection, item.storeSection)
            assertEquals("", item.amount)
            assertEquals(1, item.quantity)
            assertEquals(entry.stickerId, item.imageId)
        }
    }
}
