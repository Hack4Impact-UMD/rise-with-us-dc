package org.hack4impact.risedc.core.data.recipes

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.hack4impact.risedc.core.data.TestData
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The loader, over made-up files. The files that ship are checked in apps/recipes (BundledCookbookTest). */
class BundledRecipesTest {
    private val files = mutableMapOf(
        "a" to RiseJson.encodeToString(Recipe.serializer(), TestData.recipe("a")),
        "b" to RiseJson.encodeToString(Recipe.serializer(), TestData.recipe("b")),
        "c" to RiseJson.encodeToString(Recipe.serializer(), TestData.recipe("c")),
    )
    private val reads = mutableListOf<String>()
    private val bundled = BundledRecipes(listOf("c", "a", "b"), RiseJson) {
        reads += it
        files[it] ?: error("no file $it")
    }

    private suspend fun ids() = bundled.recipes().map { it.id }

    @Test
    fun recipesComeInTheOrderListedAndEachFileIsReadOnce() = runTest {
        assertEquals(listOf("c", "a", "b"), ids())
        assertEquals(listOf("c", "a", "b"), ids())
        assertEquals(listOf("a", "b", "c"), reads.sorted())
    }

    @Test
    fun aMissingFileIsLeftOutAndTriedAgainNextTime() = runTest {
        val a = files.remove("a")!!
        assertEquals(listOf("c", "b"), ids())

        files["a"] = a
        assertEquals(listOf("c", "a", "b"), ids())
    }

    @Test
    fun brokenFilesAreLeftOut() = runTest {
        files["a"] = "{ not json"
        files["b"] = """{"id":"b","title":"No minutes, servings or source"}"""
        assertEquals(listOf("c"), ids())
    }

    @Test
    fun cancellingIsNotABrokenFile() = runTest {
        val cancelled = BundledRecipes(listOf("a"), RiseJson) { throw CancellationException("gone") }
        assertFailsWith<CancellationException> { cancelled.recipes() }
    }
}
