package org.hack4impact.risedc.transit.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.map_credit
import org.jetbrains.compose.resources.stringResource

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
fun MapBackdrop(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier = Modifier) {
    Box(modifier) {
        PlatformMap(here, place, bottomInset, Modifier.fillMaxSize())
        // OpenStreetMap's and OpenMapTiles' credit, required wherever the map shows: just above the sheet.
        Text(
            stringResource(Res.string.map_credit),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = bottomInset + 4.dp)
                .background(Color.White.copy(alpha = CREDIT_BACKGROUND_ALPHA)).padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Black,
        )
    }
}

private const val CREDIT_BACKGROUND_ALPHA = 0.8f

/** This platform's map (MapLibre with OpenFreeMap's tiles, or the plain fallback). */
@Composable
internal expect fun PlatformMap(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier = Modifier)
