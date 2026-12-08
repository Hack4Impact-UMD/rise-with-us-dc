package org.hack4impact.risedc.recipes.groceries

import org.hack4impact.risedc.core.data.grocery.GroceryCatalog
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.ui.components.BundledStickers
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every picture the Groceries screens can show from bundled data is a bundled sticker. A missing one
 * would only show a placeholder at runtime, so it is caught here. If this fails, add the id to
 * scripts/sticker-ids.txt (or the catalog) and run scripts/copy-stickers.sh.
 */
class BundledStickersTest {
    @Test
    fun everyGroceryCatalogStickerIsBundled() {
        assertEquals(emptyList(), GroceryCatalog.entries.map { it.stickerId }.filterNot { it in BundledStickers.ids })
    }

    @Test
    fun everyBundledRecipeDishIngredientUtensilAndStepPictureIsBundled() {
        val shown = BundledRecipes.all.flatMap { recipe ->
            listOf(recipe.imageId) +
                recipe.ingredients.map { it.imageId } +
                recipe.utensils.map { it.imageId } +
                recipe.steps.map { it.imageId }
        }
        assertEquals(emptyList(), shown.filterNotNull().filterNot { it in BundledStickers.ids })
    }
}
