package org.hack4impact.risedc.transit.trip

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.transit.location.rememberLocationPermission

/** What the plan screen does; [onHome] leaves it, from every state. */
class PlanTripActions(
    val onPlan: () -> Unit,
    val onLocationDenied: () -> Unit,
    val onReady: (tripId: String) -> Unit,
    val onHome: () -> Unit,
)

/**
 * Between Start on Home and the first step: finds where the person is, plans the trip and opens it. If location
 * isn't allowed yet it explains first and asks only when tapped (task 19's explain-then-ask). Every problem is
 * a full-screen message with a way back to Home; there are no popups.
 */
@Composable
fun PlanTripScreen(state: PlanState, actions: PlanTripActions) {
    val permission = rememberLocationPermission()
    val ask = { permission.request { granted -> if (granted) actions.onPlan() else actions.onLocationDenied() } }
    LaunchedEffect(Unit) {
        if (permission.granted) actions.onPlan()
    }
    LaunchedEffect(state) {
        if (state is PlanState.Ready) actions.onReady(state.tripId)
    }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { actions.onHome() }

    when (state) {
        PlanState.Asking -> TripMessage(
            "Turn on location to plan this trip.",
            "The app uses where you are to find the way.",
            onLeave = actions.onHome,
            action = "Allow location" to ask,
            leaveLabel = BACK_HOME,
        )
        PlanState.Planning, is PlanState.Ready -> MessageScreen(
            "Planning your trip…",
            null,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            CircularProgressIndicator()
            RiseButton(BACK_HOME, actions.onHome, style = RiseButtonStyle.Secondary)
        }
        is PlanState.Failed -> PlanProblemMessage(state.problem, ask, actions)
    }
}

@Composable
private fun PlanProblemMessage(problem: PlanProblem, ask: () -> Unit, actions: PlanTripActions) {
    val home = actions.onHome
    val tryAgain = "Try again" to actions.onPlan
    when (problem) {
        PlanProblem.NoLocation ->
            TripMessage(
                "Turn on location to plan this trip.",
                "Or turn it on in Settings.",
                home,
                "Allow location" to ask,
                BACK_HOME,
            )
        PlanProblem.NoFix -> TripMessage("We can't find where you are.", ASK_STAFF, home, tryAgain, BACK_HOME)
        PlanProblem.NoRoute -> TripMessage("We can't plan this trip.", ASK_STAFF, home, leaveLabel = BACK_HOME)
        PlanProblem.NoNetwork ->
            TripMessage("No internet connection.", "Check the Wi-Fi, then try again.", home, tryAgain, BACK_HOME)
        PlanProblem.CantPlan ->
            TripMessage("We can't plan this trip right now.", ASK_STAFF, home, tryAgain, BACK_HOME)
        PlanProblem.CantFollow ->
            TripMessage("This trip can't be followed yet.", ASK_STAFF, home, leaveLabel = BACK_HOME)
        PlanProblem.NoPlace -> TripMessage("We can't find this place.", ASK_STAFF, home, leaveLabel = BACK_HOME)
    }
}

private const val BACK_HOME = "Back to Home"
private const val ASK_STAFF = "Ask staff for help."
