package org.hack4impact.risedc.core.common.heading

import kotlinx.coroutines.flow.Flow

interface HeadingProvider {
    /**
     * Which way the top of the screen faces, in degrees clockwise from true north (0 to 360), while collected.
     * [lat] and [lng] correct the compass's magnetic north to true north; they aren't kept. Emits nothing on a
     * device without a compass. Collecting starts the sensor and cancelling stops it.
     */
    fun headings(lat: Double, lng: Double): Flow<Double>
}
