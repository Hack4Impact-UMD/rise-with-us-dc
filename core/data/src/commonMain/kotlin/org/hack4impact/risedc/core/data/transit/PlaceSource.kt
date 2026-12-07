package org.hack4impact.risedc.core.data.transit

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.hack4impact.risedc.core.data.model.Place

/**
 * The places Transit offers: [bundled] first (read-only), then the ones saved on this device. A saved place
 * with a bundled place's id is left out: the bundled one wins.
 */
class PlaceSource(private val store: PlaceStore, private val bundled: List<Place> = BundledPlaces.all) {
    private val bundledById = bundled.associateBy { it.id }

    fun observeAll(): Flow<List<Place>> = store.observeAll().map { saved ->
        bundled + saved.filterNot { it.id in bundledById }
    }

    suspend fun get(id: String): Place? = bundledById[id] ?: store.get(id)

    fun isBundled(id: String): Boolean = id in bundledById
}
