package org.hack4impact.risedc.recipes.cookbook

import kotlinx.coroutines.runBlocking
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import java.io.File

/** The recipe files as they ship, read from the source tree (host tests can't read Compose resources). */
internal object CookbookTestFiles {
    val directory = File("src/commonMain/composeResources/files/recipes")

    fun text(name: String): String = File(directory, "$name.json").readText()

    /** The same loader as the app's bundledCookbook(), over the files on disk. */
    val source = BundledRecipes(COOKBOOK_FILES, RiseJson, ::text)

    val recipes: List<Recipe> = runBlocking { source.recipes() }

    fun recipe(id: String): Recipe = recipes.single { it.id == id }
}
