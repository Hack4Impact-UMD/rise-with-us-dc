package org.hack4impact.risedc.transit.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import org.hack4impact.risedc.core.data.model.LatLng
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.MapKit.MKMapPointForCoordinate
import platform.MapKit.MKMapPointsPerMeterAtLatitude
import platform.MapKit.MKMapRectMake
import platform.MapKit.MKMapView
import platform.MapKit.MKPointAnnotation
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.accessibilityElementsHidden
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Half the width of the area shown around a single point. */
private const val AROUND_ONE_POINT_METERS = 700.0
private const val AROUND_CITY_METERS = 6_000.0
private val EdgeMargin = 48.dp

/** MapKit: no key needed. Points are the same size as dp, so insets pass straight through. */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun PlatformMap(here: LatLng?, place: LatLng?, bottomInset: Dp, modifier: Modifier) {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) / density.density + EdgeMargin.value
    val bottom = (bottomInset + EdgeMargin).value
    Box(modifier.background(MapFallbackColor).clearAndSetSemantics { }) {
        UIKitView(
            // A backdrop: nothing on it is the only way to do something, so it isn't touched.
            factory = {
                MKMapView().apply {
                    accessibilityElementsHidden = true
                    userInteractionEnabled = false
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { map -> map.show(here, place, top.toDouble(), bottom.toDouble()) },
        )
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun MKMapView.show(here: LatLng?, place: LatLng?, top: Double, bottomWanted: Double) {
    // Moved in place, not removed and added again on every position (they'd flicker).
    pinAt("Destination", place)
    pinAt("You are here", here)
    // On a short screen or with large text the sheet can cover most of the map: keep a strip in view to frame in.
    val bottom = min(bottomWanted, max(0.0, bounds.useContents { size.height } - top - MIN_VISIBLE_MAP))

    val points = listOfNotNull(place, here)
    val around = if (points.isEmpty()) AROUND_CITY_METERS else AROUND_ONE_POINT_METERS
    val framed = points.ifEmpty { listOf(DowntownDc) }
    var minX = Double.MAX_VALUE
    var minY = Double.MAX_VALUE
    var maxX = -Double.MAX_VALUE
    var maxY = -Double.MAX_VALUE
    for (point in framed) {
        MKMapPointForCoordinate(CLLocationCoordinate2DMake(point.lat, point.lng)).useContents {
            minX = min(minX, x)
            minY = min(minY, y)
            maxX = max(maxX, x)
            maxY = max(maxY, y)
        }
    }
    // Pad to at least [around] on each side so one point, or two close together, isn't zoomed in all the way.
    val pad = MKMapPointsPerMeterAtLatitude(framed.first().lat) * around
    val width = max(abs(maxX - minX), pad * 2)
    val height = max(abs(maxY - minY), pad * 2)
    val centerX = (minX + maxX) / 2
    val centerY = (minY + maxY) / 2
    val edge = EdgeMargin.value.toDouble()
    setVisibleMapRect(
        MKMapRectMake(centerX - width / 2, centerY - height / 2, width, height),
        edgePadding = UIEdgeInsetsMake(top, edge, bottom, edge),
        animated = true,
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun MKMapView.pinAt(title: String, at: LatLng?) {
    val existing = annotations.filterIsInstance<MKPointAnnotation>().firstOrNull { it.title == title }
    when {
        at == null -> existing?.let { removeAnnotation(it) }
        existing != null -> existing.setCoordinate(CLLocationCoordinate2DMake(at.lat, at.lng))
        else -> addAnnotation(
            MKPointAnnotation().apply {
                setCoordinate(CLLocationCoordinate2DMake(at.lat, at.lng))
                setTitle(title)
            },
        )
    }
}

private const val MIN_VISIBLE_MAP = 120.0
