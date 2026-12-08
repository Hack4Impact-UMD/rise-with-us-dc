package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.CookingProgress
import org.hack4impact.risedc.core.data.storage.SettingsJsonValue

/** Persists the user's in-progress recipe and zero-based step so cooking can be resumed across launches. */
class CookingProgressStore(settings: Settings, json: Json) {
    private val value = SettingsJsonValue(settings, KEY, json, CookingProgress.serializer().nullable, null)

    fun observeProgress(): Flow<CookingProgress?> = value.observe()

    suspend fun getProgress(): CookingProgress? = value.get()

    suspend fun saveProgress(recipeId: String, stepIndex: Int, updatedAtMillis: Long = 0L) {
        value.set(CookingProgress(recipeId, stepIndex.coerceAtLeast(0), updatedAtMillis))
    }

    suspend fun clearProgress() {
        value.clear()
    }

    private companion object {
        const val KEY = "cooking_progress.v1"
    }
}
