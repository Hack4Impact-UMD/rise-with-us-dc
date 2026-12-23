package org.hack4impact.risedc.transit.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.resources.ic_help
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.trip_done
import org.hack4impact.risedc.transit.resources.trip_help
import org.hack4impact.risedc.transit.resources.trip_help_ask_staff_member
import org.hack4impact.risedc.transit.resources.trip_help_back
import org.hack4impact.risedc.transit.resources.trip_help_back_to_trip
import org.hack4impact.risedc.transit.resources.trip_help_show_screen
import org.hack4impact.risedc.transit.resources.trip_help_show_screen_keeps_going
import org.hack4impact.risedc.transit.resources.trip_help_start_part_again
import org.hack4impact.risedc.transit.resources.trip_leave
import org.hack4impact.risedc.transit.resources.trip_made_it
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/** A full-screen message in place of the step, with a way to leave the trip ([leaveLabel]). */
@Composable
internal fun TripMessage(
    title: String,
    detail: String?,
    onLeave: () -> Unit,
    action: Pair<String, () -> Unit>? = null,
    leaveLabel: String = stringResource(Res.string.trip_leave),
    onHelp: (() -> Unit)? = null,
) {
    MessageScreen(title, detail) {
        action?.let { (label, onClick) -> RiseButton(label, onClick) }
        RiseButton(leaveLabel, onLeave, style = RiseButtonStyle.Secondary)
        // Help in the same place as on the steps: after the screen's own buttons.
        onHelp?.let {
            RiseButton(
                stringResource(Res.string.trip_help),
                it,
                leadingIcon = painterResource(CoreRes.drawable.ic_help),
            )
        }
    }
}

@Composable
internal fun MessageScreen(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit,
) {
    Column(
        // The pane title is read when the screen replaces another (a plan that failed, a lost position).
        modifier.semantics { paneTitle = title }.fillMaxSize().background(
            MaterialTheme.colorScheme.background,
        ).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        detail?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        buttons()
    }
}

/** The end of the trip. Done, or system Back, ends it and goes back to Home. */
@Composable
fun YouMadeItScreen(onDone: () -> Unit) {
    val session = koinInject<TripSession>()
    val active by session.active.collectAsState()
    val done = {
        session.stop()
        onDone()
    }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { done() }
    MessageScreen(stringResource(Res.string.trip_made_it), active?.trip?.name) {
        RiseButton(stringResource(Res.string.trip_done), done)
    }
}

/**
 * Help from any step, or from the plan screen before there is a trip. With a trip, it keeps going underneath and
 * "Start this part again" restarts the current part.
 */
@Composable
fun TripHelpScreen(onBack: () -> Unit) {
    val session = koinInject<TripSession>()
    val active by session.active.collectAsState()
    if (active == null) {
        MessageScreen(
            stringResource(Res.string.trip_help_ask_staff_member),
            stringResource(Res.string.trip_help_show_screen),
            Modifier.keepScreenOn(),
        ) {
            RiseButton(stringResource(Res.string.trip_help_back), onBack)
        }
        return
    }
    MessageScreen(
        stringResource(Res.string.trip_help_ask_staff_member),
        stringResource(Res.string.trip_help_show_screen_keeps_going),
        Modifier.keepScreenOn(),
    ) {
        RiseButton(stringResource(Res.string.trip_help_back_to_trip), onBack)
        RiseButton(stringResource(Res.string.trip_help_start_part_again), {
            session.startPartAgain()
            onBack()
        }, style = RiseButtonStyle.Secondary)
    }
}
