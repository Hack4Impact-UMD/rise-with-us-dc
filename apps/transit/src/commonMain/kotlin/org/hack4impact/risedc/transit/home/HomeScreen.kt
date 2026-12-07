package org.hack4impact.risedc.transit.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.PictureCard
import org.hack4impact.risedc.core.ui.components.PictureWell
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.resources.ic_search
import org.hack4impact.risedc.core.ui.resources.rise_logo
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_back_to_places
import org.hack4impact.risedc.transit.resources.home_dev
import org.hack4impact.risedc.transit.resources.home_estimate_placeholder
import org.hack4impact.risedc.transit.resources.home_no_matches
import org.hack4impact.risedc.transit.resources.home_no_saved_places
import org.hack4impact.risedc.transit.resources.home_remove
import org.hack4impact.risedc.transit.resources.home_rise_logo
import org.hack4impact.risedc.transit.resources.home_save
import org.hack4impact.risedc.transit.resources.home_search
import org.hack4impact.risedc.transit.resources.home_search_or_address
import org.hack4impact.risedc.transit.resources.home_staff
import org.hack4impact.risedc.transit.resources.home_start
import org.hack4impact.risedc.transit.resources.ic_navigation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

private const val SHEET_HEIGHT_FRACTION = 0.75f
private const val PICTURE_ASPECT_RATIO = 8f / 5f
private val RoundedShape = RoundedCornerShape(8.dp)

// TODO(maps): replace with a native map (Google Maps on Android, MapKit on iOS).
private val MapPlaceholderColor = Color(0xFF9294A1)

/** Home's callbacks. The ones marked staff mode are only offered when [HomeScreen]'s staffMode is on. */
class HomeActions(
    val onQueryChange: (String) -> Unit,
    val onSelect: (Place?) -> Unit,
    val onStart: (Place) -> Unit,
    /** Staff mode: open the typed text as an address. */
    val onSearchAddress: () -> Unit,
    /** Staff mode. */
    val onSave: (Place) -> Unit,
    /** Staff mode. */
    val onRemove: (Place) -> Unit,
    /** Staff mode: the developer page. */
    val onOpenDev: () -> Unit,
    /** Staff mode: the staff screens. */
    val onOpenStaff: () -> Unit,
)

/**
 * Transit Home: the map with a sheet of saved places, or the picked place with Start.
 *
 * @param staffMode shows address entry, Save / Remove and the Dev and Staff links. On in debug builds
 *   only, until there is a staff gate (task 19, "Needs a decision first").
 */
@Composable
fun HomeScreen(state: HomeState, staffMode: Boolean, actions: HomeActions) {
    // System back on the place sheet returns to the list, like the Back control, instead of leaving the app.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.selected != null,
        onBackCompleted = { actions.onSelect(null) },
    )

    Box(Modifier.fillMaxSize().background(MapPlaceholderColor)) {
        Image(
            painter = painterResource(CoreRes.drawable.rise_logo),
            contentDescription = stringResource(Res.string.home_rise_logo),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(64.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .padding(8.dp),
        )
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(SHEET_HEIGHT_FRACTION),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp)) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 12.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                val place = state.selected
                if (place == null) {
                    PlaceList(state = state, staffMode = staffMode, actions = actions)
                } else {
                    PlaceDetail(
                        place = place,
                        isSaved = state.selectedIsSaved,
                        staffMode = staffMode,
                        actions = actions,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PlaceList(state: HomeState, staffMode: Boolean, actions: HomeActions) {
    TextField(
        value = state.query,
        onValueChange = actions.onQueryChange,
        modifier = Modifier.fillMaxWidth(),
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
    if (!state.loading && state.places.isEmpty()) {
        Text(
            stringResource(if (state.hasSavedPlaces) Res.string.home_no_matches else Res.string.home_no_saved_places),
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
    if (staffMode) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = actions.onOpenStaff) { Text(stringResource(Res.string.home_staff)) }
            TextButton(onClick = actions.onOpenDev) { Text(stringResource(Res.string.home_dev)) }
        }
    }
}

@Composable
private fun ColumnScope.PlaceDetail(place: Place, isSaved: Boolean, staffMode: Boolean, actions: HomeActions) {
    BackButton(onClick = { actions.onSelect(null) }, label = stringResource(Res.string.home_back_to_places))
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
        Text(
            stringResource(Res.string.home_estimate_placeholder),
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (staffMode) {
        RiseButton(
            text = stringResource(if (isSaved) Res.string.home_remove else Res.string.home_save),
            onClick = { if (isSaved) actions.onRemove(place) else actions.onSave(place) },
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
        shape = RoundedShape,
        leadingIcon = painterResource(Res.drawable.ic_navigation),
    )
    Spacer(Modifier.height(16.dp))
}
