package org.hack4impact.risedc.core.common.heading

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

// No compass on web yet, so the walk arrow shows the turn instead.
internal class WebHeadingProvider : HeadingProvider {
    override fun headings(lat: Double, lng: Double): Flow<Double?> = emptyFlow()
}
