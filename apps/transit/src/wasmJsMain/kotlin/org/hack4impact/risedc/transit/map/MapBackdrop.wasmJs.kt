package org.hack4impact.risedc.transit.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import org.hack4impact.risedc.core.data.model.LatLng

/** A real web map isn't needed for the pilot (task 19): a plain surface; the sheet names the place. */
@Composable
internal actual fun PlatformMap(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier) {
    Box(modifier.background(MapFallbackColor))
}
