package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.storage.LocalStore
import org.hack4impact.risedc.core.data.storage.SettingsJsonStore

/** Stores trips on this device. */
class TripStore(settings: Settings, json: Json) :
    LocalStore<Trip> by SettingsJsonStore(settings, "trips.v1", json, Trip.serializer(), Trip::id) {
    /**
     * Keeps [trip] as the one planned trip on this device, replacing any planned before it. Planning happens on
     * every Start, so only the latest is kept: the one "Keep going" can resume. Saved (staff) trips stay.
     */
    suspend fun savePlanned(trip: Trip) {
        observeAll().first()
            .filter { it.source == TripSource.AD_HOC && it.id != trip.id }
            .forEach { delete(it.id) }
        save(trip)
    }
}
