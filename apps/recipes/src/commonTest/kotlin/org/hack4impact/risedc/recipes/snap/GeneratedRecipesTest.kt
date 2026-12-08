package org.hack4impact.risedc.recipes.snap

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.recipes.BundledRecipes
import org.hack4impact.risedc.core.data.recipes.RecipeLookup
import org.hack4impact.risedc.core.data.recipes.RecipeStore
import org.hack4impact.risedc.core.data.recipes.lookup
import org.hack4impact.risedc.recipes.groceries.GroceriesTestData.recipe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GeneratedRecipesTest {
    private val generated = GeneratedRecipes()
    private fun snap(id: String) = recipe(id).copy(source = RecipeSource.GENERATED, status = RecipeStatus.PENDING)

    @Test
    fun withGeneratedResolvesGeneratedBundledAndSavedInTheOrderAsked() = runTest {
        val store = RecipeStore(MapSettings(), RiseJson)
        store.save(recipe("saved"))
        generated.replace(emptySet(), listOf(snap("gen")))
        val bundled = BundledRecipes.all.first()

        val found = store.lookup().withGenerated(generated).recipes(listOf("saved", "unknown", "gen", bundled.id))

        assertEquals(listOf("saved", "gen", bundled.id), found.map { it.id })
        assertEquals(RecipeSource.GENERATED, found[1].source)
    }

    @Test
    fun markFinishedPublishesInMemoryAndIgnoresUnknownIds() {
        generated.replace(emptySet(), listOf(snap("gen")))
        generated.markFinished("unknown")
        generated.markSaved("unknown")
        assertEquals(setOf("gen"), generated.entries.value.keys)
        assertFalse(generated.entries.value.getValue("gen").finished)

        generated.markFinished("gen")
        val entry = generated.entries.value.getValue("gen")
        assertTrue(entry.finished)
        assertFalse(entry.saved)
        assertEquals(RecipeStatus.PUBLISHED, generated.get("gen")?.status)
    }

    @Test
    fun removeAndReplaceTouchOnlyTheGivenIds() {
        generated.replace(emptySet(), listOf(snap("a"), snap("b")))
        generated.replace(emptySet(), listOf(snap("other-session")))

        generated.replace(setOf("a", "b"), listOf(snap("c")))
        assertEquals(setOf("other-session", "c"), generated.entries.value.keys)

        generated.remove(setOf("c"))
        assertEquals(setOf("other-session"), generated.entries.value.keys)
        assertNull(generated.get("c"))
    }

    @Test
    fun withGeneratedLooksAtTheHolderOnceSoARecipeSavedMeanwhileIsntLost() = runTest {
        generated.replace(emptySet(), listOf(snap("gen")))
        val asked = mutableListOf<List<String>>()
        // While the lookup runs, the recipe is saved and its Snap screen goes away.
        val racing = RecipeLookup { ids ->
            asked += ids
            generated.remove(setOf("gen"))
            listOf(recipe("saved")).filter { it.id in ids }
        }

        val found = racing.withGenerated(generated).recipes(listOf("gen", "saved"))

        assertEquals(listOf("gen", "saved"), found.map { it.id })
        assertEquals(listOf(listOf("saved")), asked)
    }

    @Test
    fun withGeneratedSkipsTheLookupWhenTheHolderHasEveryId() = runTest {
        generated.replace(emptySet(), listOf(snap("a"), snap("b")))
        var lookups = 0
        val counting = RecipeLookup {
            lookups++
            emptyList()
        }

        assertEquals(listOf("b", "a"), counting.withGenerated(generated).recipes(listOf("b", "a")).map { it.id })
        assertEquals(0, lookups)
    }
}
