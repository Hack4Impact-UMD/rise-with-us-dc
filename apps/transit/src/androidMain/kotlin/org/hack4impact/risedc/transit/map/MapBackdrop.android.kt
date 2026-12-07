package org.hack4impact.risedc.transit.map

import android.content.Context
import android.view.Gravity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.hack4impact.risedc.core.data.transit.LatLng as RiseLatLng
import org.maplibre.android.geometry.LatLng as MapLatLng

// OpenFreeMap: free OpenStreetMap tiles with no key or account. The map shows the OSM attribution itself.
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val PLACE_SOURCE = "rise-place"
private const val HERE_SOURCE = "rise-here"
private const val PLACE_COLOR = "#BB3B00"
private const val HERE_COLOR = "#1A73E8"
private const val PLACE_ZOOM = 15.0
private const val CITY_ZOOM = 12.0
private const val EASE_MILLIS = 600
private const val HERE_RADIUS = 8f
private const val PLACE_RADIUS = 11f
private const val DOT_STROKE = 3f

/** Below this, the two points are one for framing (LatLngBounds needs two distinct points). */
private const val SAME_POINT_METERS = 30.0

private val EdgeMargin = 48.dp

@Composable
actual fun MapBackdrop(here: RiseLatLng?, place: RiseLatLng?, bottomInset: Dp, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val topPx = WindowInsets.statusBars.getTop(density) + with(density) { EdgeMargin.roundToPx() }
    val edgePx = with(density) { EdgeMargin.roundToPx() }
    val bottomPx = with(density) { (bottomInset + EdgeMargin).roundToPx() }

    var failed by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val mapView = remember(context) {
        createMapView(context, edgePx, topPx, onFailed = { failed = true }, onReady = { map = it })
    }
    ForwardLifecycle(mapView)

    LaunchedEffect(map, here, place, topPx, bottomPx) {
        val ready = map ?: return@LaunchedEffect
        ready.style?.let { style ->
            style.getSourceAs<GeoJsonSource>(PLACE_SOURCE)?.setGeoJson(place.toFeatures())
            style.getSourceAs<GeoJsonSource>(HERE_SOURCE)?.setGeoJson(here.toFeatures())
        }
        ready.easeCamera(cameraFor(here, place, edgePx, topPx, bottomPx), EASE_MILLIS)
    }

    Box(modifier.background(MapFallbackColor).clearAndSetSemantics { }) {
        if (!failed) AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
    }
}

/** Top-start keeps the OSM credit visible above the sheet. Task 19 saves the top-left corner for "Call for help";
 * move these when that button lands. */
private fun createMapView(
    context: Context,
    edgePx: Int,
    topPx: Int,
    onFailed: () -> Unit,
    onReady: (MapLibreMap) -> Unit,
): MapView {
    MapLibre.getInstance(context)
    val options = MapLibreMapOptions.createFromAttributes(context)
        .textureMode(true) // Draws in the Compose layer, so the sheet's rounded corners sit cleanly on top.
        .compassEnabled(false)
        .logoGravity(Gravity.TOP or Gravity.START)
        .logoMargins(intArrayOf(edgePx / 2, topPx, 0, 0))
        .attributionGravity(Gravity.TOP or Gravity.START)
        .attributionMargins(intArrayOf(edgePx * 2, topPx, 0, 0))
    return MapView(context, options).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addOnDidFailLoadingMapListener { onFailed() }
        onCreate(null)
        getMapAsync { ready ->
            ready.setStyle(
                Style.Builder()
                    .fromUri(STYLE_URL)
                    .withSource(GeoJsonSource(PLACE_SOURCE, FeatureCollection.fromFeatures(emptyList())))
                    .withSource(GeoJsonSource(HERE_SOURCE, FeatureCollection.fromFeatures(emptyList())))
                    .withLayer(dot("rise-here-dot", HERE_SOURCE, HERE_COLOR, HERE_RADIUS))
                    .withLayer(dot("rise-place-dot", PLACE_SOURCE, PLACE_COLOR, PLACE_RADIUS)),
            ) { onReady(ready) }
        }
    }
}

/** MapView needs the screen's lifecycle forwarded to it, and its native resources freed when Home goes away. */
@Composable
private fun ForwardLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
}

private fun dot(id: String, source: String, color: String, radius: Float) = CircleLayer(id, source).withProperties(
    circleColor(color),
    circleRadius(radius),
    circleStrokeColor("#FFFFFF"),
    circleStrokeWidth(DOT_STROKE),
)

private fun RiseLatLng?.toFeatures(): FeatureCollection = FeatureCollection.fromFeatures(
    listOfNotNull(this?.let { Feature.fromGeometry(Point.fromLngLat(it.lng, it.lat)) }),
)

private fun cameraFor(here: RiseLatLng?, place: RiseLatLng?, edge: Int, top: Int, bottom: Int) =
    if (here != null && place != null && distanceMetersBetween(here, place) > SAME_POINT_METERS) {
        val bounds = LatLngBounds.Builder().include(here.toMap()).include(place.toMap()).build()
        CameraUpdateFactory.newLatLngBounds(bounds, edge, top, edge, bottom)
    } else {
        val center = place ?: here ?: DowntownDc
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(center.toMap())
                .zoom(if (place ?: here != null) PLACE_ZOOM else CITY_ZOOM)
                .padding(0.0, top.toDouble(), 0.0, bottom.toDouble())
                .build(),
        )
    }

private fun RiseLatLng.toMap() = MapLatLng(lat, lng)
