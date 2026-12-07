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
import org.hack4impact.risedc.core.data.model.CookingPreferences

/** Persists user preferences for the recipe cooking flow (such as instruction audio autoplay). */
class RecipePreferencesStore(private val settings: Settings, private val json: Json) {
    private val mutex = Mutex()
    private val state = MutableStateFlow(CookingPreferences())
    private var loaded = false

    fun observePreferences(): Flow<CookingPreferences> = flow {
        mutex.withLock { loadIfNeeded() }
        emitAll(state)
    }

    suspend fun getPreferences(): CookingPreferences = mutex.withLock {
        loadIfNeeded()
        state.value
    }

    suspend fun setAutoplayAudio(enabled: Boolean) {
        mutex.withLock {
            loadIfNeeded()
            val updated = state.value.copy(autoplayAudio = enabled)
            withContext(Dispatchers.Default) {
                settings.putString(KEY, json.encodeToString(CookingPreferences.serializer(), updated))
            }
            state.value = updated
        }
    }

    private suspend fun loadIfNeeded() {
        if (loaded) return
        state.value = withContext(Dispatchers.Default) {
            val raw = settings.getStringOrNull(KEY) ?: return@withContext CookingPreferences()
            try {
                json.decodeFromString(CookingPreferences.serializer(), raw)
            } catch (_: IllegalArgumentException) {
                CookingPreferences()
            }
        }
        loaded = true
    }

    private companion object {
        const val KEY = "recipe_preferences.v1"
    }
}
