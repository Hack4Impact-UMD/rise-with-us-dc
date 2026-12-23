package org.hack4impact.risedc.core.data.recipes

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.Recipe

/** The read-only recipes that ship with the app, in cookbook order. Never fails; see [BundledRecipes]. */
fun interface BundledRecipeSource {
    suspend fun recipes(): List<Recipe>
}

/**
 * The RISE cookbook's recipes, one JSON file each (a serialized [Recipe]), in the order of [files]. [read] returns a
 * file's text and throws if it can't; the app passes one that reads its bundled resources.
 *
 * Files are read once and kept. One that is missing or doesn't decode is left out, so the other recipes still show,
 * and is tried again on the next call: on the web a file is a download, which can fail for a moment.
 */
class BundledRecipes(
    private val files: List<String>,
    private val json: Json,
    private val read: suspend (file: String) -> String,
) : BundledRecipeSource {
    private val mutex = Mutex()
    private val loaded = mutableMapOf<String, Recipe>()

    override suspend fun recipes(): List<Recipe> = mutex.withLock {
        coroutineScope {
            files.filterNot { it in loaded }.map { file -> async { file to load(file) } }.awaitAll()
        }.forEach { (file, recipe) -> if (recipe != null) loaded[file] = recipe }
        files.mapNotNull { loaded[it] }
    }

    // Whatever is wrong with one file (which exception a missing resource throws differs by platform) mustn't take
    // the app or the other recipes down with it. The app's tests decode every file that ships.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun load(file: String): Recipe? = try {
        json.decodeFromString(Recipe.serializer(), read(file))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
