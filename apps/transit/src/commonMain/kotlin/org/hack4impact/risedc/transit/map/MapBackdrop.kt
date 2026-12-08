package org.hack4impact.risedc.transit.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import org.hack4impact.risedc.core.data.model.LatLng

/** Shown under the map while it loads, and instead of it when it can't load. */
internal val MapFallbackColor = Color(0xFF9294A1)

/** Downtown DC, for when there is neither a position nor a place to show. */
internal val DowntownDc = LatLng(38.9007, -77.0300)

/**
 * The map behind Transit Home (task 19): the participant's position and the picked place, framed in the part
 * of the screen above [bottomInset] (the sheet). It is only a backdrop: nothing on it is the only way to do
 * something, and screen readers skip it. If it can't load, a plain [MapFallbackColor] surface shows instead.
 */
@Composable
fun MapBackdrop(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier = Modifier) =
    PlatformMap(here, place, bottomInset, modifier)

/**
 * This platform's map, with its own credit: MapLibre with OpenFreeMap's tiles on Android, Apple's MapKit on iOS,
 * a plain surface on web.
 */
@Composable
internal expect fun PlatformMap(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier = Modifier)
