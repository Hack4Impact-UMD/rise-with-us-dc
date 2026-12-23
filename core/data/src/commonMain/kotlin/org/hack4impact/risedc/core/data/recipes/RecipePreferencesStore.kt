package org.hack4impact.risedc.core.data.recipes

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.CookingPreferences
import org.hack4impact.risedc.core.data.storage.SettingsJsonValue

/** The Recipes app's settings, saved on this device: reading steps aloud, and Snap & Cook on or off. */
class RecipePreferencesStore(settings: Settings, json: Json) {
    private val value = SettingsJsonValue(settings, KEY, json, CookingPreferences.serializer(), CookingPreferences())

    fun observePreferences(): Flow<CookingPreferences> = value.observe()

    suspend fun getPreferences(): CookingPreferences = value.get()

    suspend fun setReadStepsAloud(enabled: Boolean) {
        value.update { it.copy(readStepsAloud = enabled) }
    }

    suspend fun setSnapAndCook(enabled: Boolean) {
        value.update { it.copy(snapAndCook = enabled) }
    }

    private companion object {
        const val KEY = "recipe_preferences.v1"
    }
}
