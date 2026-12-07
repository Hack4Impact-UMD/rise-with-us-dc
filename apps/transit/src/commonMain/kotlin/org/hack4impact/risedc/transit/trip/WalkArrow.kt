package org.hack4impact.risedc.transit.trip

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.hack4impact.risedc.core.common.heading.HeadingProvider
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Maneuver
import org.hack4impact.risedc.core.data.transit.bearingDegrees
import org.hack4impact.risedc.core.data.transit.distanceMetersBetween
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.ic_walk_direction
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

private const val FULL_TURN = 360f
private const val HALF_TURN = 180f
private const val ARROW_TURN_MILLIS = 250
private const val AT_END_METERS = 15.0

/**
 * The walk step's arrow. It points the way to walk when [degrees] (from [rememberDirectionTo]) is known;
 * otherwise it is a picture of the turn. It has no description: the words carry the meaning.
 */
@Composable
internal fun WalkArrow(maneuver: Maneuver, degrees: Float?, color: Color, size: Dp) {
    val turn = degrees?.let { smoothTurn(it) } ?: maneuver.degrees
    Icon(painterResource(Res.drawable.ic_walk_direction), null, Modifier.size(size).rotate(turn), tint = color)
}

/**
 * Degrees to turn the walk arrow from the top of the screen so it points from [here] to [end], by the compass.
 * Null without a fresh position, a compass reading, or when already at [end] (the bearing jumps around there).
 * The compass runs only while this is shown and the app is visible.
 */
@Composable
internal fun rememberDirectionTo(here: LatLng?, end: LatLng?): Float? {
    val headings = koinInject<HeadingProvider>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The first position on this step, only to correct for magnetic north.
    val first = remember(end, here != null) { here }
    val heading by produceState<Double?>(null, end, first) {
        value = null
        if (end == null || first == null) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            headings.headings(first.lat, first.lng).collect { value = it }
        }
    }
    val facing = heading
    if (here == null || end == null || facing == null) return null
    return (bearingDegrees(here, end) - facing).toFloat().takeIf { distanceMetersBetween(here, end) >= AT_END_METERS }
}

/** Turns smoothly to [degrees] the short way round, so 359 to 1 is a small step, not a full spin. */
@Composable
private fun smoothTurn(degrees: Float): Float {
    val last = remember { FloatArray(1) { degrees } }
    val delta = ((degrees - last[0]) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN
    last[0] += delta
    return animateFloatAsState(last[0], tween(ARROW_TURN_MILLIS)).value
}

/** A fixed turn icon, for when the compass can't point the way. */
private val Maneuver.degrees
    get() = when (this) {
        Maneuver.TURN_LEFT -> -90f
        Maneuver.TURN_RIGHT -> 90f
        Maneuver.TURN_SLIGHT_LEFT -> -45f
        Maneuver.TURN_SLIGHT_RIGHT -> 45f
        Maneuver.TURN_SHARP_LEFT -> -135f
        Maneuver.TURN_SHARP_RIGHT -> 135f
        Maneuver.UTURN_LEFT, Maneuver.UTURN_RIGHT -> 180f
        Maneuver.DEPART, Maneuver.STRAIGHT, Maneuver.UNKNOWN -> 0f
    }
