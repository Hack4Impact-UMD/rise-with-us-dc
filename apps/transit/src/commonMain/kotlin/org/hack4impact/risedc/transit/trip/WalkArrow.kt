package org.hack4impact.risedc.transit.trip

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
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
private const val AT_END_METERS = 15.0
private const val HOLD_MILLIS = 5_000L

/**
 * The walk step's arrow. It points the way from [here] to [end] by the compass when it can; otherwise it is a
 * picture of the turn. The compass is read here, so its many updates redraw only the arrow. It has no
 * description: the words carry the meaning.
 */
@Composable
internal fun WalkArrow(maneuver: Maneuver, here: LatLng?, end: LatLng?, color: Color, size: Dp) {
    val target = rememberDirectionTo(here, end) ?: maneuver.degrees
    val turn = remember { Animatable(target) }
    // A spring keeps its speed as new readings arrive many times a second, so the arrow follows smoothly; the
    // short way round, so 359 to 1 is a small step, not a full spin.
    LaunchedEffect(target) {
        val delta = ((target - turn.value) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN
        turn.animateTo(turn.value + delta, spring(stiffness = Spring.StiffnessMediumLow))
    }
    // Rotated when drawn, so each reading doesn't recompose.
    Icon(
        painterResource(Res.drawable.ic_walk_direction),
        null,
        Modifier.size(size).graphicsLayer { rotationZ = turn.value },
        tint = color,
    )
}

/**
 * Degrees to turn the walk arrow from the top of the screen so it points from [here] to [end], by the compass.
 * Null without a position or a trusted compass reading, or when already at [end] (the bearing jumps around
 * there). A short drop-out of the compass keeps the last reading, so the arrow doesn't flip between meanings.
 * The compass runs only while this is shown and the app is visible.
 */
@Composable
private fun rememberDirectionTo(here: LatLng?, end: LatLng?): Float? {
    val headings = koinInject<HeadingProvider>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The first position on this step, only to correct for magnetic north.
    val first = remember(end, here != null) { here }
    val heading by produceState<Double?>(null, end, first) {
        value = null
        if (end == null || first == null) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                headings.headings(first.lat, first.lng).distinctUntilChanged().collectLatest { reading ->
                    if (reading == null) delay(HOLD_MILLIS)
                    value = reading
                }
            } finally {
                // Away from the screen the person may have turned round: an old reading isn't held on return.
                value = null
            }
        }
    }
    val facing = heading
    if (here == null || end == null || facing == null) return null
    return (bearingDegrees(here, end) - facing).toFloat().takeIf { distanceMetersBetween(here, end) >= AT_END_METERS }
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
