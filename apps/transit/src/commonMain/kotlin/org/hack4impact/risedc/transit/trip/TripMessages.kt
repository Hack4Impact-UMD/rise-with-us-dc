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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.koin.compose.koinInject

/** A full-screen message in place of the step, with a way to leave the trip ([leaveLabel]). */
@Composable
internal fun TripMessage(
    title: String,
    detail: String?,
    onLeave: () -> Unit,
    action: Pair<String, () -> Unit>? = null,
    leaveLabel: String = "Leave trip",
) {
    MessageScreen(title, detail) {
        action?.let { (label, onClick) -> RiseButton(label, onClick) }
        RiseButton(leaveLabel, onLeave, style = RiseButtonStyle.Secondary)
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
        modifier.fillMaxSize().background(
            MaterialTheme.colorScheme.background,
        ).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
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
    MessageScreen("You made it!", active?.trip?.name) { RiseButton("Done", done) }
}

/** Help from any step. The trip keeps going underneath; "Start this part again" restarts the current part. */
@Composable
fun TripHelpScreen(onBack: () -> Unit) {
    val session = koinInject<TripSession>()
    MessageScreen(
        "Ask a staff member for help.",
        "Show them this screen. Your trip keeps going.",
        Modifier.keepScreenOn(),
    ) {
        RiseButton("Back to my trip", onBack)
        RiseButton("Start this part again", {
            session.startPartAgain()
            onBack()
        }, style = RiseButtonStyle.Secondary)
    }
}
