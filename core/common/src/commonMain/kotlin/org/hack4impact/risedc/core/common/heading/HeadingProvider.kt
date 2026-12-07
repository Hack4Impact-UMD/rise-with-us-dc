package org.hack4impact.risedc.core.common.heading

import kotlinx.coroutines.flow.Flow

interface HeadingProvider {
    /**
     * Which way the top of the screen faces, in degrees clockwise from true north (0 to 360), while collected;
     * null while the compass says it can't be trusted (near metal or magnets, or before it settles). [lat] and
     * [lng] correct magnetic north to true north; they aren't kept. Emits nothing on a device without a compass.
     * Collecting starts the sensor and cancelling stops it.
     */
    fun headings(lat: Double, lng: Double): Flow<Double?>
}

/** Worse than this either way and the arrow could send someone the wrong way down a block. */
const val MAX_HEADING_ERROR_DEGREES = 30.0
