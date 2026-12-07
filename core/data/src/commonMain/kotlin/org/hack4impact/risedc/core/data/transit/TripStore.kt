package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.Settings
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.Trip
import org.hack4impact.risedc.core.data.model.TripSource
import org.hack4impact.risedc.core.data.storage.LocalStore
import org.hack4impact.risedc.core.data.storage.SettingsJsonStore

/** Stores trips on this device. */
class TripStore private constructor(private val store: SettingsJsonStore<Trip>) : LocalStore<Trip> by store {
    constructor(settings: Settings, json: Json) :
        this(SettingsJsonStore(settings, "trips.v1", json, Trip.serializer(), Trip::id))

    /**
     * Keeps [trip] as the planned trip on this device, removing any planned before it except [keep] (the trip a
     * "Keep going" checkpoint points at, if any), in one write. Saved (staff) trips stay. A planned trip's first
     * walk names a street near where the person started, so planned trips are also deleted when they end
     * (TripSession).
     */
    /** Deletes every planned trip except [keep] (the one "Keep going" points at), in one write. */
    suspend fun deletePlanned(keep: String?) = store.edit { trips ->
        trips.filterNot { it.source == TripSource.AD_HOC && it.id != keep }
    }

    suspend fun savePlanned(trip: Trip, keep: String? = null) = store.edit { trips ->
        trips.filterNot { it.id == trip.id || (it.source == TripSource.AD_HOC && it.id != keep) } + trip
    }
}
