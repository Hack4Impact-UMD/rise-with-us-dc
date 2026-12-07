package org.hack4impact.risedc.transit.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.launch
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.LatLng
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.PictureCard
import org.hack4impact.risedc.core.ui.components.PictureWell
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.resources.ic_search
import org.hack4impact.risedc.core.ui.resources.rise_logo
import org.hack4impact.risedc.transit.location.rememberLocationPermission
import org.hack4impact.risedc.transit.map.MapBackdrop
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_back_to_places
import org.hack4impact.risedc.transit.resources.home_locating
import org.hack4impact.risedc.transit.resources.home_location_button
import org.hack4impact.risedc.transit.resources.home_location_explain
import org.hack4impact.risedc.transit.resources.home_location_off
import org.hack4impact.risedc.transit.resources.home_no_matches
import org.hack4impact.risedc.transit.resources.home_no_saved_places
import org.hack4impact.risedc.transit.resources.home_remove
import org.hack4impact.risedc.transit.resources.home_remove_confirm
import org.hack4impact.risedc.transit.resources.home_remove_keep
import org.hack4impact.risedc.transit.resources.home_remove_yes
import org.hack4impact.risedc.transit.resources.home_rise_logo
import org.hack4impact.risedc.transit.resources.home_route_cant_plan
import org.hack4impact.risedc.transit.resources.home_route_loading
import org.hack4impact.risedc.transit.resources.home_route_unavailable
import org.hack4impact.risedc.transit.resources.home_save
import org.hack4impact.risedc.transit.resources.home_search
import org.hack4impact.risedc.transit.resources.home_search_or_address
import org.hack4impact.risedc.transit.resources.home_staff_tools
import org.hack4impact.risedc.transit.resources.home_start
import org.hack4impact.risedc.transit.resources.home_try_again
import org.hack4impact.risedc.transit.resources.ic_navigation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

private const val SHEET_HEIGHT_FRACTION = 0.75f
private const val PICTURE_ASPECT_RATIO = 8f / 5f

/** Space between the sheet's header (search bar, or Back) and what's below it, kept in the collapsed sheet. */
private val HeaderBottomGap = 8.dp
private val RoundedShape = RoundedCornerShape(8.dp)

/** Home's callbacks. The ones marked staff mode are only offered when [HomeScreen]'s staffMode is on. */
class HomeActions(
    val onQueryChange: (String) -> Unit,
    val onSelect: (Place?) -> Unit,
    val onStart: (Place) -> Unit,
    /** Look up the position; permission is already settled. */
    val onLocate: () -> Unit,
    val onLocationDenied: () -> Unit,
    val onRetryRoute: () -> Unit,
    /** Staff mode: open the typed text as an address. */
    val onSearchAddress: () -> Unit,
    /** Staff mode. */
    val onSave: (Place) -> Unit,
    /** Staff mode: true shows the in-sheet confirmation, false cancels it. */
    val onAskToRemove: (Boolean) -> Unit,
    /** Staff mode. */
    val onRemove: (Place) -> Unit,
    /** Staff mode: the staff screens (and Dev), opened from the RISE logo. */
    val onOpenStaff: () -> Unit,
)

/**
 * Transit Home: the map with a sheet of places, or the picked place with its trip summary and Start.
 *
 * The sheet collapses to its handle and the search bar (or Back, on a place) and expands to three quarters of the
 * screen. Picking a place expands it. Tapping the handle, or TalkBack's expand and collapse actions on it, do the
 * same as dragging.
 *
 * @param staffMode shows address entry and Save / Remove, and makes the RISE logo open the staff screens.
 *   On in debug builds only, until there is a staff gate (task 19, "Needs a decision first").
 */
@OptIn(ExperimentalMaterial3Api::class) // BottomSheetScaffold and its state
@Composable
fun HomeScreen(state: HomeState, staffMode: Boolean, actions: HomeActions) {
    // System back on the place sheet returns to the list, like the Back control, instead of leaving the app.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.selected != null,
        onBackCompleted = { actions.onSelect(null) },
    )

    // Already allowed: look up the position on open. Otherwise the sheet explains first (task 19).
    val permission = rememberLocationPermission()
    LaunchedEffect(Unit) {
        if (permission.granted) actions.onLocate()
    }
    val askForLocation = {
        permission.request { granted -> if (granted) actions.onLocate() else actions.onLocationDenied() }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val sheetHeight = maxHeight * SHEET_HEIGHT_FRACTION
        // Never hidden: the sheet is how Home works, so it only collapses to the search bar.
        val sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Expanded,
            enabledValues = setOf(SheetValue.PartiallyExpanded, SheetValue.Expanded),
        )
        val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
        var handlePx by remember { mutableIntStateOf(0) }
        var headerPx by remember { mutableIntStateOf(0) }
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Collapsed, the sheet shows its handle and the header (search bar, or Back on a place), above the nav bar.
        val peekHeight = with(density) { (handlePx + headerPx).toDp() } + HeaderBottomGap + navigationBar
        val scope = rememberCoroutineScope()

        // Picking a place opens the sheet all the way, so its summary and Start are in view.
        LaunchedEffect(state.selected) {
            if (state.selected != null) sheetState.expand()
        }

        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = peekHeight,
            sheetShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            sheetContainerColor = MaterialTheme.colorScheme.surface,
            sheetDragHandle = {
                Box(Modifier.onSizeChanged { handlePx = it.height }) { BottomSheetDefaults.DragHandle() }
            },
            sheetContent = {
                Column(
                    Modifier.fillMaxWidth().height(sheetHeight).navigationBarsPadding().padding(horizontal = 24.dp),
                ) {
                    val place = state.selected
                    Box(Modifier.onSizeChanged { headerPx = it.height }.padding(bottom = HeaderBottomGap)) {
                        if (place == null) {
                            SearchField(
                                state.query,
                                staffMode,
                                actions,
                                // Typing needs the list in view.
                                onFocused = { scope.launch { sheetState.expand() } },
                            )
                        } else {
                            BackButton(
                                onClick = { actions.onSelect(null) },
                                label = stringResource(Res.string.home_back_to_places),
                            )
                        }
                    }
                    if (place == null) {
                        PlaceList(state, actions, askForLocation)
                    } else {
                        PlaceDetail(place, state, staffMode, actions, askForLocation)
                    }
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                MapBackdrop(
                    here = state.here,
                    place = state.selected?.let { LatLng(it.lat, it.lng) },
                    // Frame the markers above where the sheet is settling, not where a drag happens to be.
                    bottomInset = if (sheetState.targetValue == SheetValue.Expanded) sheetHeight else peekHeight,
                    modifier = Modifier.fillMaxSize(),
                )
                RiseLogo(staffMode, actions.onOpenStaff, Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

/** The RISE logo. In staff mode it is the way into the staff screens and Dev; otherwise just the logo. */
@Composable
private fun RiseLogo(staffMode: Boolean, onOpenStaff: () -> Unit, modifier: Modifier = Modifier) {
    val staffLabel = stringResource(Res.string.home_staff_tools)
    Image(
        painter = painterResource(CoreRes.drawable.rise_logo),
        contentDescription = if (staffMode) staffLabel else stringResource(Res.string.home_rise_logo),
        modifier = modifier
            .statusBarsPadding()
            .padding(16.dp)
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .then(
                if (staffMode) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = staffLabel,
                        onClick = onOpenStaff,
                    )
                } else {
                    Modifier
                },
            )
            .padding(8.dp),
    )
}

@Composable
private fun ColumnScope.PlaceList(state: HomeState, actions: HomeActions, askForLocation: () -> Unit) {
    if (state.location == LocationState.NotAsked) {
        LocationPrompt(askForLocation, Modifier.padding(top = 8.dp))
    }
    if (!state.loading && state.places.isEmpty()) {
        Text(
            stringResource(if (state.placeCount > 0) Res.string.home_no_matches else Res.string.home_no_saved_places),
            modifier = Modifier.padding(top = 24.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.places, key = { it.id }) { place ->
            PictureCard(
                label = place.name,
                painter = null, // TODO(photos): load place.photo
                onClick = { actions.onSelect(place) },
                modifier = Modifier.fillMaxWidth(),
                horizontal = true,
            )
        }
    }
}

@Composable
private fun SearchField(query: String, staffMode: Boolean, actions: HomeActions, onFocused: () -> Unit) {
    TextField(
        value = query,
        onValueChange = actions.onQueryChange,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocused() },
        placeholder = {
            Text(stringResource(if (staffMode) Res.string.home_search_or_address else Res.string.home_search))
        },
        leadingIcon = { Icon(painterResource(CoreRes.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        shape = RoundedShape,
        // Participants only filter the list; typing an address is staff-only.
        keyboardOptions = KeyboardOptions(imeAction = if (staffMode) ImeAction.Search else ImeAction.Done),
        keyboardActions = KeyboardActions(onSearch = { actions.onSearchAddress() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    )
}

/** One sentence on why, then the button that brings up the system prompt (task 19). */
@Composable
private fun LocationPrompt(askForLocation: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.home_location_explain),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        RiseButton(
            text = stringResource(Res.string.home_location_button),
            onClick = askForLocation,
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
            shape = RoundedShape,
            style = RiseButtonStyle.Secondary,
        )
    }
}

@Composable
private fun ColumnScope.PlaceDetail(
    place: Place,
    state: HomeState,
    staffMode: Boolean,
    actions: HomeActions,
    askForLocation: () -> Unit,
) {
    // Scrolls at large font sizes and in landscape so the buttons below always stay on screen.
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        PictureWell(
            painter = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(PICTURE_ASPECT_RATIO).clip(RoundedShape),
        )
        Text(
            place.name,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TripSummary(state, actions, askForLocation, Modifier.padding(top = 4.dp, bottom = 16.dp))
    }
    if (state.confirmingRemove) {
        RemoveConfirmation(place, actions)
    } else {
        if (staffMode && state.selectedKind != PlaceKind.Bundled) {
            val saved = state.selectedKind == PlaceKind.Saved
            RiseButton(
                text = stringResource(if (saved) Res.string.home_remove else Res.string.home_save),
                onClick = { if (saved) actions.onAskToRemove(true) else actions.onSave(place) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedShape,
                style = RiseButtonStyle.Secondary,
            )
            Spacer(Modifier.height(12.dp))
        }
        RiseButton(
            text = stringResource(Res.string.home_start),
            onClick = { actions.onStart(place) },
            modifier = Modifier.fillMaxWidth(),
            // Disabled until the summary is in; the summary line says why in words.
            enabled = state.canStart,
            shape = RoundedShape,
            leadingIcon = painterResource(Res.drawable.ic_navigation),
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** The summary line: one row of task 19's state table, always in words, never just a spinner or a color. */
@Composable
private fun TripSummary(state: HomeState, actions: HomeActions, askForLocation: () -> Unit, modifier: Modifier) {
    // Read out when it changes, so a screen reader hears the time arrive without moving focus.
    val announce = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Column(modifier) {
        when (state.location) {
            LocationState.NotAsked -> LocationPrompt(askForLocation)
            LocationState.Locating -> SummaryText(stringResource(Res.string.home_locating), announce)
            LocationState.Off -> {
                SummaryText(stringResource(Res.string.home_location_off), announce)
                TextButton(onClick = askForLocation) { Text(stringResource(Res.string.home_location_button)) }
            }
            is LocationState.Found -> RouteSummary(state.route, actions, announce)
        }
    }
}

@Composable
private fun RouteSummary(route: RouteState, actions: HomeActions, announce: Modifier) {
    when (route) {
        RouteState.Idle, RouteState.Loading -> SummaryText(stringResource(Res.string.home_route_loading), announce)
        is RouteState.Ready -> SummaryText(
            route.text.shown,
            announce.semantics { contentDescription = route.text.spoken },
        )
        RouteState.CantPlan -> SummaryText(stringResource(Res.string.home_route_cant_plan), announce)
        RouteState.Unavailable -> {
            SummaryText(stringResource(Res.string.home_route_unavailable), announce)
            TextButton(onClick = actions.onRetryRoute) { Text(stringResource(Res.string.home_try_again)) }
        }
    }
}

@Composable
private fun SummaryText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Staff mode: asks inside the sheet, with the two answers where Start was (design rule 3: no popups). */
@Composable
private fun RemoveConfirmation(place: Place, actions: HomeActions) {
    Text(
        stringResource(Res.string.home_remove_confirm, place.name),
        modifier = Modifier.padding(bottom = 12.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    RiseButton(
        text = stringResource(Res.string.home_remove_yes),
        onClick = { actions.onRemove(place) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedShape,
    )
    Spacer(Modifier.height(12.dp))
    RiseButton(
        text = stringResource(Res.string.home_remove_keep),
        onClick = { actions.onAskToRemove(false) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedShape,
        style = RiseButtonStyle.Secondary,
    )
    Spacer(Modifier.height(16.dp))
}
