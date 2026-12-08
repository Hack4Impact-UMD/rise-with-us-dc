package org.hack4impact.risedc.transit.map

import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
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
import org.hack4impact.risedc.core.data.model.LatLng as RiseLatLng
import org.maplibre.android.geometry.LatLng as MapLatLng

// OpenFreeMap: free OpenStreetMap tiles with no key or account. The OpenMapTiles schema (CC-BY) and OSM's
// licence need MAP_CREDIT to stay visible on the map (their shortest form, on one line); it is plain text
// because the app never leaves itself.
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val MAP_CREDIT = "© OpenMapTiles © OpenStreetMap"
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

/** The camera always keeps at least this much map between its top and bottom padding (landscape, split screen). */
private val MinVisibleMap = 96.dp
private val CreditMargin = 6.dp
private val CreditBackground = Color(0xB3FFFFFF)

@Composable
internal actual fun PlatformMap(here: RiseLatLng?, place: RiseLatLng?, bottomInset: Dp, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var heightPx by remember { mutableIntStateOf(0) }
    val topPx = WindowInsets.statusBars.getTop(density) + with(density) { EdgeMargin.roundToPx() }
    val edgePx = with(density) { EdgeMargin.roundToPx() }
    val wantedBottomPx = with(density) { (bottomInset + EdgeMargin).roundToPx() }
    // Padding bigger than the map makes MapLibre frame the whole world, so leave a band of map in view.
    val roomPx = heightPx - topPx - with(density) { MinVisibleMap.roundToPx() }
    val bottomPx = if (heightPx > 0) wantedBottomPx.coerceAtMost(roomPx.coerceAtLeast(0)) else wantedBottomPx

    // Failed shows the plain background; the view stays attached, so the map comes back if a later load works.
    var failed by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val mapView = remember(context) {
        createMapView(
            context,
            onFailed = { failed = true },
            onLoaded = { failed = false },
            onReady = { map = it },
        )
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

    Box(
        modifier
            .background(MapFallbackColor)
            .onSizeChanged { heightPx = it.height }
            .clearAndSetSemantics { },
    ) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize().alpha(if (failed) 0f else 1f))
        if (!failed) {
            // Small and quiet, just above the sheet's top edge on the right, clear of "Call for help" (top-left).
            Text(
                MAP_CREDIT,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    // Clear of the navigation bar when nothing (no sheet) covers it, as in the wide layout.
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = CreditMargin, end = CreditMargin, bottom = bottomInset + CreditMargin)
                    .background(CreditBackground, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                // One line where it fits; it wraps rather than being cut off on a narrow map.
                color = Color(0xFF3D3D3D),
            )
        }
    }
}

private fun createMapView(
    context: Context,
    onFailed: () -> Unit,
    onLoaded: () -> Unit,
    onReady: (MapLibreMap) -> Unit,
): MapView {
    MapLibre.getInstance(context)
    val options = MapLibreMapOptions.createFromAttributes(context)
        .textureMode(true) // Draws in the Compose layer, so the sheet's rounded corners sit cleanly on top.
        .compassEnabled(false)
        // No MapLibre logo (nothing requires it), and our own plain-text credit instead of the "i" button.
        .logoEnabled(false)
        .attributionEnabled(false)
    return MapView(context, options).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addOnDidFailLoadingMapListener { onFailed() }
        // The GPU can't draw the map (old or unusual hardware): the screen never depends on the map (task 19).
        addOnRenderErrorListener { onFailed() }
        addOnDidFinishLoadingStyleListener { onLoaded() }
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

/**
 * MapView needs the screen's lifecycle forwarded to it, and its native resources freed when Home goes away.
 * Destroy has its own effect, declared first so it is disposed last, after the lifecycle observer's pause and
 * stop, and so a changed lifecycle owner never destroys the view twice.
 */
@Composable
private fun ForwardLifecycle(mapView: MapView) {
    DisposableEffect(mapView) {
        onDispose { mapView.onDestroy() }
    }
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
