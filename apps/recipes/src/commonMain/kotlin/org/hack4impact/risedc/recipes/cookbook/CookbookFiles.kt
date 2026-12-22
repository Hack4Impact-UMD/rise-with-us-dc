package org.hack4impact.risedc.recipes.cookbook

import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.recipes.resources.Res

/**
 * The bundled recipes' files (composeResources/files/recipes/<name>.json), in the order the cookbook's table of
 * contents has them. A recipe file not listed here isn't shown (a test catches it): resources can't be listed at runtime.
 */
internal val COOKBOOK_FILES = listOf(
    "toast-jelly",
    "smoothie-strawberry-banana",
    "smoothie-berry",
    "yogurt-parfait",
    "bowl-of-cereal",
    "instant-oatmeal",
    "cheese-and-crackers",
    "peanut-butter-and-banana",
    "sandwich-veggie-cheese",
    "sandwich-meat-cheese",
    "sandwich-peanut-butter-jelly",
    "hot-sandwich-toasted-cheese",
    "tacos-black-bean-and-veggies",
    "quesadilla-cheese",
    "hotdog",
    "pizza-bagel-cheese",
    "pizza-bagel-pepperoni",
    "pizza-bagel-veggie",
)

/** The RISE cookbook's recipes, read from the app's resources. */
internal fun bundledCookbook() =
    BundledRecipes(COOKBOOK_FILES, RiseJson) { Res.readBytes("files/recipes/$it.json").decodeToString() }
