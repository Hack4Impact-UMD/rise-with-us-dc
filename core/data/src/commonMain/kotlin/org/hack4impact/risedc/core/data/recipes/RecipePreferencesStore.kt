package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.CookingPreferences
import org.hack4impact.risedc.core.data.storage.SettingsJsonValue

/** Persists user preferences for the recipe cooking flow (such as reading steps aloud). */
class RecipePreferencesStore(settings: Settings, json: Json) {
    private val value = SettingsJsonValue(settings, KEY, json, CookingPreferences.serializer(), CookingPreferences())

    fun observePreferences(): Flow<CookingPreferences> = value.observe()

    suspend fun getPreferences(): CookingPreferences = value.get()

    suspend fun setReadStepsAloud(enabled: Boolean) {
        value.update { it.copy(readStepsAloud = enabled) }
    }

    private companion object {
        const val KEY = "recipe_preferences.v1"
    }
}
