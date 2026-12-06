package org.hack4impact.risedc.core.data.grocery

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.GroceryList
import org.hack4impact.risedc.core.data.model.newest
import org.hack4impact.risedc.core.data.storage.LocalStore
import org.hack4impact.risedc.core.data.storage.SettingsJsonStore

class GroceryListStore(settings: Settings, json: Json) :
    LocalStore<GroceryList> by SettingsJsonStore(
        settings,
        "grocery_lists.v1",
        json,
        GroceryList.serializer(),
        GroceryList::id,
    )

/** The most recently made list ("Use Last-Made List"), or null when none has been saved. */
fun LocalStore<GroceryList>.observeNewest(): Flow<GroceryList?> = observeAll().map { it.newest() }
