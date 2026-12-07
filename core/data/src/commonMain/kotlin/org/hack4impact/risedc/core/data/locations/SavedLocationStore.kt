package org.hack4impact.risedc.core.data.locations

import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.SavedLocation
import org.hack4impact.risedc.core.data.storage.LocalStore
import org.hack4impact.risedc.core.data.storage.SettingsJsonStore

class SavedLocationStore(settings: Settings, json: Json) :
    LocalStore<SavedLocation> by SettingsJsonStore(
        settings,
        "saved-locations.v1",
        json,
        SavedLocation.serializer(),
        SavedLocation::id,
    )
