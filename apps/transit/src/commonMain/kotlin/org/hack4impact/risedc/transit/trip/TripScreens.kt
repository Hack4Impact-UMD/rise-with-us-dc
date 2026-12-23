package org.hack4impact.risedc.transit.trip

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.common.location.LocationResult
import org.hack4impact.risedc.core.common.speech.Speaker
import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.TripStep
import org.hack4impact.risedc.core.data.transit.progress.Phase
import org.hack4impact.risedc.core.ui.components.TripLegProgress
import org.hack4impact.risedc.core.ui.components.TripStepScaffold
import org.hack4impact.risedc.core.ui.components.appendTag
import org.hack4impact.risedc.core.ui.theme.RiseNavy
import org.hack4impact.risedc.core.ui.theme.RiseSlate
import org.hack4impact.risedc.transit.location.rememberLocationPermission
import org.hack4impact.risedc.transit.map.MapBackdrop
import org.hack4impact.risedc.transit.photos.rememberPhoto
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.ic_board
import org.hack4impact.risedc.transit.resources.ic_bus
import org.hack4impact.risedc.transit.resources.ic_bus_stop
import org.hack4impact.risedc.transit.resources.ic_eye
import org.hack4impact.risedc.transit.resources.ic_hourglass
import org.hack4impact.risedc.transit.resources.ic_seated
import org.hack4impact.risedc.transit.resources.ic_standing
import org.hack4impact.risedc.transit.resources.ic_train
import org.hack4impact.risedc.transit.resources.ic_turn_left
import org.hack4impact.risedc.transit.resources.ic_turn_right
import org.hack4impact.risedc.transit.resources.ic_walk
import org.hack4impact.risedc.transit.resources.trip_ask_staff
import org.hack4impact.risedc.transit.resources.trip_cant_follow
import org.hack4impact.risedc.transit.resources.trip_finding_position
import org.hack4impact.risedc.transit.resources.trip_location_allow
import org.hack4impact.risedc.transit.resources.trip_location_approximate
import org.hack4impact.risedc.transit.resources.trip_location_broken
import org.hack4impact.risedc.transit.resources.trip_location_off
import org.hack4impact.risedc.transit.resources.trip_location_services_off
import org.hack4impact.risedc.transit.resources.trip_location_settings
import org.hack4impact.risedc.transit.resources.trip_practice_pause
import org.hack4impact.risedc.transit.resources.trip_practice_resume
import org.hack4impact.risedc.transit.resources.trip_practice_speed
import org.hack4impact.risedc.transit.resources.trip_try_again
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private val RING_SIZE = 220.dp
private val RING_BAND = 27.5.dp
private val RING_EDGE = 6.dp
private val ICON_SIZE = 90.dp
private val PERSON_SIZE = 74.dp
private val CAPTION_SIZE = 20.sp
private val TAG_SIZE = 16.sp
private const val HIGHLIGHT_SCALE = 1.08f
private const val HIGHLIGHT_MILLIS = 400
private const val FULL_TURN = 360f

/** [ink] colors the icon and [number] the caption number. */
private class RingColors(
    val band: Color,
    val edge: Color,
    val ink: Color,
    val number: Color = ink,
    val edgeWidth: Dp = RING_EDGE,
)

// Figma's grey (Neutral/Dark/Lightest). The band is decoration, so it keeps Figma's shade rather than the
// darker button grey, which exists for white label contrast.
private val NeutralRing = RingColors(Color(0xFF9294A1), RiseSlate, RiseSlate, RiseNavy)
private val WaitRing = RingColors(Color(0xFFF8E4B4), Color(0xFFF0C359), Color(0xFFF0C359), Color(0xFFCD9103))
private val RideRing = RingColors(Color(0xFFDBAFA2), Color(0xFFE17C60), Color(0xFFE17C60), edgeWidth = 4.dp)
private val GoRing = RingColors(Color(0xFFD3E9DE), Color(0xFF65A486), Color(0xFF65A486))

/** Shows the session's current step and calls back when it moves on, arrives, or has no trip. */
@Composable
fun TripStepScreen(
    index: Int,
    onStepChanged: (Int) -> Unit,
    onArrived: () -> Unit,
    onGone: () -> Unit,
    onHelp: () -> Unit,
) {
    val session = koinInject<TripSession>()
    // Only while this screen is in front: with Help open on top, a step change waits until it's closed.
    val active by session.active.collectAsStateWithLifecycle()
    val current = active

    LaunchedEffect(current == null, current?.progress?.stepIndex, current?.progress?.phase == Phase.ARRIVED) {
        when {
            current == null -> onGone()
            current.progress.phase == Phase.ARRIVED -> onArrived()
            current.progress.stepIndex != index -> onStepChanged(current.progress.stepIndex)
        }
    }
    // Back asks before leaving the trip; on a message screen it leaves straight away.
    val showingMessage = current != null && (current.cantFollow || current.locationProblem != null)
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) {
        if (showingMessage) session.stop() else session.askToLeave(true)
    }
    if (current == null || current.progress.phase == Phase.ARRIVED) return

    when {
        current.cantFollow -> TripMessage(
            stringResource(Res.string.trip_cant_follow),
            stringResource(Res.string.trip_ask_staff),
            onLeave = session::stop,
            onHelp = onHelp,
        )
        current.locationProblem != null -> LocationProblem(
            current.locationProblem,
            onRetry = session::retry,
            onLeave = session::stop,
            onHelp = onHelp,
        )
        else -> StepContent(current, current.confirmingLeave, session::askToLeave, onHelp, session)
    }
}

@Composable
private fun StepContent(
    active: ActiveTrip,
    confirmingClose: Boolean,
    setConfirmingClose: (Boolean) -> Unit,
    onHelp: () -> Unit,
    session: TripSession,
) {
    val speaker = koinInject<Speaker>()
    val scope = rememberCoroutineScope()
    val progress = active.progress
    val view = stepView(active.trip, progress, active.nextArrival)
    val legs = active.trip.legs()

    // Stops when the step changes.
    DisposableEffect(progress.stepIndex, progress.phase) { onDispose { speaker.stop() } }
    val walkEnd = (active.trip.steps[progress.stepIndex] as? TripStep.Walk)?.end
    val walkFrom = progress.here.takeIf { progress.positionKnown }
    val own = rememberPhoto(active.trip.coverPhoto)

    TripStepScaffold(
        destination = active.trip.name,
        picture = own,
        heading = view.heading,
        headingIcon = painterResource(view.icon.drawable),
        line = taggedLine(view.line, view.tag),
        lineIcon = view.lineIcon?.let { painterResource(it.drawable) },
        circle = { StepCircleView(view, changeKey = progress.stepIndex to progress.phase, walkFrom, walkEnd) },
        timeLeft = timeLeft(active.trip, progress.stepIndex),
        legs = legs.map {
            TripLegProgress(painterResource(it.kind.icon), it.filled(active.trip, progress))
        },
        progressDescription = progressDescription(legs, progress),
        onListen = { scope.launch { speaker.speak(view.spoken) } },
        onHelp = onHelp,
        confirmingClose = confirmingClose,
        onClose = { setConfirmingClose(true) },
        onCancelClose = { setConfirmingClose(false) },
        onLeave = session::stop,
        status = if (view.findingPosition) stringResource(Res.string.trip_finding_position) else null,
        modifier = Modifier.keepScreenOn(),
        backdrop = { inset ->
            MapBackdrop(progress.here, active.trip.steps[progress.stepIndex].endsAt(), inset, Modifier.fillMaxSize())
        },
        extra = { active.practice?.let { PracticeControlsRow(it, session::setPractice) } },
    )
}

private val StepIcon.drawable
    get() = when (this) {
        StepIcon.WALK -> Res.drawable.ic_walk
        StepIcon.BUS_STOP -> Res.drawable.ic_bus_stop
        StepIcon.BUS -> Res.drawable.ic_bus
        StepIcon.TRAIN -> Res.drawable.ic_train
    }

private val LineIcon.drawable
    get() = when (this) {
        LineIcon.LOOK -> Res.drawable.ic_eye
        LineIcon.TURN_LEFT -> Res.drawable.ic_turn_left
        LineIcon.TURN_RIGHT -> Res.drawable.ic_turn_right
    }

private val LegKind.icon
    get() = when (this) {
        LegKind.WALK -> Res.drawable.ic_walk
        LegKind.BUS -> Res.drawable.ic_bus
        LegKind.TRAIN -> Res.drawable.ic_train
    }

/** The line with its tag drawn in the tag's colors. */
@Composable
private fun taggedLine(line: String, tag: LineTag?): AnnotatedString {
    // The tag ends the phrase, so take the last match.
    // The first time it appears: a route can also be part of the words after it ("Bus 10 to 10th St").
    val at = tag?.let { line.indexOf(it.text) } ?: -1
    if (tag == null || at < 0) return AnnotatedString(line)
    val (background, text) = when (tag) {
        is LineTag.Rail ->
            tag.line.color to
                if (tag.line == RailLine.RD) Color.White else MaterialTheme.colorScheme.onSurface
        is LineTag.BusRoute -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        is LineTag.Street -> GoRing.edge to Color.White
        is LineTag.Stop -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    }
    return buildAnnotatedString {
        append(line.substring(0, at))
        appendTag(tag.text, background, text, TAG_SIZE, bordered = tag is LineTag.Street)
        append(line.substring(at + tag.text.length))
    }
}

@Composable
private fun StepCircleView(view: StepView, changeKey: Any, walkFrom: LatLng?, walkEnd: LatLng?) {
    val colors = when (view.tone) {
        StepTone.NEUTRAL -> NeutralRing
        StepTone.WAIT, StepTone.GET_READY -> WaitRing
        StepTone.RIDING -> RideRing
        StepTone.GO -> GoRing
    }
    // Brief highlight when the step or phase changes.
    val highlight = remember(changeKey) { Animatable(HIGHLIGHT_SCALE) }
    LaunchedEffect(changeKey) { highlight.animateTo(1f, tween(HIGHLIGHT_MILLIS)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(RING_SIZE)
                .graphicsLayer {
                    scaleX = highlight.value
                    scaleY = highlight.value
                }
                .drawBehind { drawRing(view.ring, colors) },
            contentAlignment = Alignment.Center,
        ) {
            when (val circle = view.circle) {
                is StepCircle.Arrow -> WalkArrow(circle.maneuver, walkFrom, walkEnd, colors.ink, ICON_SIZE)
                StepCircle.Waiting -> CircleIcon(Res.drawable.ic_hourglass, colors.ink, ICON_SIZE)
                StepCircle.Boarding -> CircleIcon(Res.drawable.ic_board, colors.ink, ICON_SIZE)
                // Seated while far, standing to get ready, getting off at 0.
                StepCircle.Riding -> when (view.tone) {
                    StepTone.GO -> CircleIcon(Res.drawable.ic_board, colors.ink, ICON_SIZE)
                    StepTone.GET_READY -> CircleIcon(Res.drawable.ic_standing, colors.ink, PERSON_SIZE)
                    else -> CircleIcon(Res.drawable.ic_seated, colors.ink, PERSON_SIZE)
                }
            }
        }
        view.caption?.let {
            Text(
                numberInColor(it, colors.number),
                fontSize = CAPTION_SIZE,
                fontWeight = FontWeight.Medium,
                color = RiseSlate,
            )
        }
    }
}

/** A band clockwise from 3 o'clock, [fraction] of the way round, with a darker inner edge. */
private fun DrawScope.drawRing(fraction: Float, colors: RingColors) {
    if (fraction <= 0f) return
    val band = RING_BAND.toPx()
    val outer = Rect(Offset.Zero, size)
    val inner = outer.deflate(band)
    val sweep = FULL_TURN * fraction.coerceAtMost(1f)
    val shape = Path().apply {
        if (sweep >= FULL_TURN) {
            fillType = PathFillType.EvenOdd
            addOval(outer)
            addOval(inner)
        } else {
            arcTo(outer, 0f, sweep, forceMoveTo = true)
            arcTo(inner, sweep, -sweep, forceMoveTo = false)
            close()
        }
    }
    drawPath(shape, colors.band)
    // Double width, clipped to the band, so only the inner half shows.
    clipPath(shape) { drawPath(shape, colors.edge, style = Stroke(colors.edgeWidth.toPx() * 2)) }
}

/** The caption with its first number in [color]. */
private fun numberInColor(caption: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(caption)
    Regex("""\d+(:\d\d)?""").find(caption)?.range?.let { addStyle(SpanStyle(color = color), it.first, it.last + 1) }
}

/** The circle's picture. The words carry the meaning, so it has no description of its own. */
@Composable
private fun CircleIcon(icon: DrawableResource, color: Color, size: Dp, degrees: Float = 0f) {
    Icon(painterResource(icon), null, Modifier.size(size).rotate(degrees), tint = color)
}

private val RailLine.color
    get() = when (this) {
        RailLine.RD -> Color(0xFFBF0D3E)
        RailLine.BL -> Color(0xFF009CDE)
        RailLine.OR -> Color(0xFFED8B00)
        RailLine.SV -> Color(0xFF919D9D)
        RailLine.GR -> Color(0xFF00B140)
        RailLine.YL -> Color(0xFFFFD100)
    }

@Composable
private fun PracticeControlsRow(controls: PracticeControls, onChange: (PracticeControls) -> Unit) {
    // Own surface so it stays readable over the map.
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
        FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val padding = PaddingValues(horizontal = 12.dp)
            OutlinedButton({ onChange(controls.copy(paused = !controls.paused)) }, contentPadding = padding) {
                val label = if (controls.paused) Res.string.trip_practice_resume else Res.string.trip_practice_pause
                Text(stringResource(label))
            }
            PRACTICE_SPEEDS.forEach { speed ->
                OutlinedButton(
                    { onChange(controls.copy(speed = speed)) },
                    enabled = controls.speed != speed,
                    contentPadding = padding,
                ) { Text(stringResource(Res.string.trip_practice_speed, speed)) }
            }
        }
    }
}

@Composable
private fun LocationProblem(problem: LocationResult, onRetry: () -> Unit, onLeave: () -> Unit, onHelp: () -> Unit) {
    val permission = rememberLocationPermission()
    // A phone that won't ask again needs Settings, then Allow location.
    val allow = stringResource(Res.string.trip_location_allow) to { permission.request { onRetry() } }
    val settings = stringResource(Res.string.trip_location_settings)
    when (problem) {
        LocationResult.PermissionDenied ->
            TripMessage(stringResource(Res.string.trip_location_off), settings, onLeave, allow, onHelp = onHelp)
        LocationResult.ApproximateOnly ->
            TripMessage(stringResource(Res.string.trip_location_approximate), settings, onLeave, allow, onHelp = onHelp)
        is LocationResult.Unavailable if problem.reason == LocationResult.Unavailable.Reason.ServicesDisabled ->
            TripMessage(
                stringResource(Res.string.trip_location_services_off),
                null,
                onLeave,
                stringResource(Res.string.trip_try_again) to onRetry,
                onHelp = onHelp,
            )
        else -> TripMessage(
            stringResource(Res.string.trip_location_broken),
            stringResource(Res.string.trip_ask_staff),
            onLeave,
            onHelp = onHelp,
        )
    }
}

/** Where a step leads, for the map: a walk's end, the stop to wait at, or the stop to get off at. */
private fun TripStep.endsAt(): LatLng? = when (this) {
    is TripStep.Walk -> end
    is TripStep.WaitBus -> stop.position
    is TripStep.WaitRail -> station.position
    is TripStep.RideBus -> stops.last().position
    is TripStep.RideRail -> stops.last().position
    is TripStep.WaitOther -> stop.position
    is TripStep.RideOther -> exitAt.position
}
