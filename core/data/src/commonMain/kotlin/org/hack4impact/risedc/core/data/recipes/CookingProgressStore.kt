package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.CookingProgress

/** Persists the user's in-progress recipe and zero-based step so cooking can be resumed across launches. */
class CookingProgressStore(private val settings: Settings, private val json: Json) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<CookingProgress?>(null)
    private var loaded = false

    fun observeProgress(): Flow<CookingProgress?> = flow {
        mutex.withLock { loadIfNeeded() }
        emitAll(state)
    }

    suspend fun getProgress(): CookingProgress? = mutex.withLock {
        loadIfNeeded()
        state.value
    }

    suspend fun saveProgress(recipeId: String, stepIndex: Int, updatedAtMillis: Long = 0L) {
        val progress = CookingProgress(
            recipeId = recipeId,
            stepIndex = stepIndex.coerceAtLeast(0),
            updatedAtMillis = updatedAtMillis,
        )
        mutex.withLock {
            loadIfNeeded()
            withContext(Dispatchers.Default) {
                settings.putString(KEY, json.encodeToString(CookingProgress.serializer(), progress))
            }
            state.value = progress
        }
    }

    suspend fun clearProgress() {
        mutex.withLock {
            loadIfNeeded()
            withContext(Dispatchers.Default) {
                settings.remove(KEY)
            }
            state.value = null
        }
    }

    private suspend fun loadIfNeeded() {
        if (loaded) return
        state.value = withContext(Dispatchers.Default) {
            val raw = settings.getStringOrNull(KEY) ?: return@withContext null
            try {
                json.decodeFromString(CookingProgress.serializer(), raw)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        loaded = true
    }

    private companion object {
        const val KEY = "cooking_progress.v1"
    }
}
