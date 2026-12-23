package org.hack4impact.risedc.core.data.grocery

import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.data.sticker.StickerCatalog

/** Something that can be added to a list by hand: a sticker for the picture and section, and a plain name. */
data class GroceryCatalogEntry(val stickerId: String, val name: String)

/**
 * The items offered in the Add Ingredient sheet. A short list of food staples over [StickerCatalog]:
 * many sticker names describe a cooked dish ("Chicken breast (grilled)"), so the display names are ours.
 * Household items aren't in the sticker set, so they can't be offered yet.
 * Bundled recipes' ingredients should be added here under the recipe's own name, so the sheet
 * recognises them as already on the list.
 */
object GroceryCatalog {
    val entries: List<GroceryCatalogEntry> =
        listOf(
            // Produce
            GroceryCatalogEntry("141", "Bananas"),
            GroceryCatalogEntry("105", "Apples"),
            GroceryCatalogEntry("99", "Oranges"),
            GroceryCatalogEntry("115", "Grapes"),
            GroceryCatalogEntry("110", "Strawberries"),
            GroceryCatalogEntry("111", "Berries"),
            GroceryCatalogEntry("96", "Lemons"),
            GroceryCatalogEntry("134", "Avocado"),
            GroceryCatalogEntry("25", "Tomatoes"),
            GroceryCatalogEntry("1", "Onion"),
            GroceryCatalogEntry("9", "Garlic"),
            GroceryCatalogEntry("10", "Potatoes"),
            GroceryCatalogEntry("15", "Carrots"),
            GroceryCatalogEntry("16", "Celery"),
            GroceryCatalogEntry("29", "Bell pepper"),
            GroceryCatalogEntry("50", "Broccoli"),
            GroceryCatalogEntry("46", "Lettuce"),
            GroceryCatalogEntry("39", "Spinach"),
            GroceryCatalogEntry("70", "Cucumber"),
            GroceryCatalogEntry("82", "Mushrooms"),
            // Bakery
            GroceryCatalogEntry("R01", "Bread"),
            GroceryCatalogEntry("388", "Tortillas"),
            GroceryCatalogEntry("R02", "Bagels"),
            GroceryCatalogEntry("R03", "Hot dog buns"),
            // Deli, meat and seafood
            GroceryCatalogEntry("R06", "Sliced turkey"),
            GroceryCatalogEntry("252", "Sliced ham"),
            GroceryCatalogEntry("253", "Pepperoni"),
            GroceryCatalogEntry("216", "Chicken"),
            GroceryCatalogEntry("226", "Ground beef"),
            GroceryCatalogEntry("263", "Canned tuna"),
            GroceryCatalogEntry("R08", "Hot dogs"),
            // Dairy and eggs. The set only has cooked eggs, so the eggs picture is a hard-boiled one.
            GroceryCatalogEntry("306", "Eggs"),
            GroceryCatalogEntry("308", "Milk"),
            GroceryCatalogEntry("317", "Butter"),
            GroceryCatalogEntry("327", "Cheese"),
            GroceryCatalogEntry("R07", "Cheese slices"),
            GroceryCatalogEntry("345a", "Shredded cheese"),
            GroceryCatalogEntry("322", "Yogurt"),
            GroceryCatalogEntry("R39", "Orange juice"),
            // Frozen
            GroceryCatalogEntry("R11", "Frozen vegetables"),
            GroceryCatalogEntry("R14", "Frozen pizza"),
            GroceryCatalogEntry("R09", "Frozen strawberries"),
            GroceryCatalogEntry("R10", "Frozen berries"),
            // Pantry
            GroceryCatalogEntry("479", "Peanut butter"),
            GroceryCatalogEntry("J02", "Jelly"),
            GroceryCatalogEntry("362", "Oats"),
            GroceryCatalogEntry("R19", "Instant oatmeal"),
            GroceryCatalogEntry("R18", "Cereal"),
            GroceryCatalogEntry("R20", "Granola"),
            GroceryCatalogEntry("351", "Rice"),
            GroceryCatalogEntry("370", "Spaghetti"),
            GroceryCatalogEntry("R32", "Spaghetti sauce"),
            GroceryCatalogEntry("R29", "Pizza sauce"),
            GroceryCatalogEntry("R34", "Mac and cheese"),
            GroceryCatalogEntry("287", "Black beans"),
            GroceryCatalogEntry("R05", "Taco shells"),
            GroceryCatalogEntry("R30", "Taco sauce"),
            GroceryCatalogEntry("480", "Canned tomatoes"),
            GroceryCatalogEntry("483", "Chicken broth"),
            GroceryCatalogEntry("396", "Flour"),
            GroceryCatalogEntry("415", "Sugar"),
            GroceryCatalogEntry("S01", "Salt"),
            GroceryCatalogEntry("S06", "Pepper"),
            GroceryCatalogEntry("454", "Vegetable oil"),
            GroceryCatalogEntry("420", "Honey"),
            GroceryCatalogEntry("476", "Ketchup"),
            GroceryCatalogEntry("475", "Mayonnaise"),
            GroceryCatalogEntry("473", "Mustard"),
            // Snacks and drinks
            GroceryCatalogEntry("R25", "Crackers"),
            GroceryCatalogEntry("R24", "Chips"),
            GroceryCatalogEntry("R27", "Applesauce"),
            GroceryCatalogEntry("R38", "Apple juice"),
            GroceryCatalogEntry("R40", "Water"),
        )
}

/** Store section comes from [StickerCatalog]; amount is "" because nothing was measured. */
fun GroceryCatalogEntry.toGroceryItem(): GroceryItem = GroceryItem(
    name = name,
    amount = "",
    storeSection = StickerCatalog.ingredients.getValue(stickerId).storeSection,
    imageId = stickerId,
)
