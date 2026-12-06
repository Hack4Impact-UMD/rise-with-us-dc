package org.hack4impact.risedc.transit.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import org.hack4impact.risedc.transit.resources.home_estimate_placeholder
import org.hack4impact.risedc.transit.resources.home_no_saved_places
import org.hack4impact.risedc.transit.resources.home_remove
import org.hack4impact.risedc.transit.resources.home_rise_logo
import org.hack4impact.risedc.transit.resources.home_save
import org.hack4impact.risedc.transit.resources.home_search
import org.hack4impact.risedc.transit.resources.home_start
import org.hack4impact.risedc.transit.resources.ic_navigation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

private const val SHEET_HEIGHT_FRACTION = 0.75f
private const val PICTURE_ASPECT_RATIO = 8f / 5f
private val PlaceCardHeight = 104.dp
private val RoundedShape = RoundedCornerShape(8.dp)

// TODO(maps): replace with a native map (Google Maps on Android, MapKit on iOS).
private val MapPlaceholderColor = Color(0xFF9294A1)

@Composable
fun HomeScreen(
    state: HomeState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (Place?) -> Unit,
    onSave: (Place) -> Unit,
    onRemove: (Place) -> Unit,
    onStart: (Place) -> Unit,
) {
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
                    PlaceList(state = state, onQueryChange = onQueryChange, onSearch = onSearch, onSelect = onSelect)
                } else {
                    PlaceDetail(
                        place = place,
                        isSaved = state.selectedIsSaved,
                        onBack = { onSelect(null) },
                        onSave = onSave,
                        onRemove = onRemove,
                        onStart = onStart,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceList(
    state: HomeState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (Place) -> Unit,
) {
    TextField(
        value = state.query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(Res.string.home_search)) },
        leadingIcon = { Icon(painterResource(CoreRes.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        shape = RoundedShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    )
    if (!state.loading && state.places.isEmpty()) {
        Text(
            stringResource(Res.string.home_no_saved_places),
            modifier = Modifier.padding(top = 24.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.places, key = { it.id }) { place ->
            PictureCard(
                label = place.name,
                painter = null, // TODO(photos): load place.photo
                onClick = { onSelect(place) },
                modifier = Modifier.fillMaxWidth().height(PlaceCardHeight),
                horizontal = true,
            )
        }
    }
}

@Composable
private fun ColumnScope.PlaceDetail(
    place: Place,
    isSaved: Boolean,
    onBack: () -> Unit,
    onSave: (Place) -> Unit,
    onRemove: (Place) -> Unit,
    onStart: (Place) -> Unit,
) {
    BackButton(onClick = onBack, label = stringResource(Res.string.home_back_to_places))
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
        modifier = Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.weight(1f))
    RiseButton(
        text = stringResource(if (isSaved) Res.string.home_remove else Res.string.home_save),
        onClick = { if (isSaved) onRemove(place) else onSave(place) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedShape,
        style = RiseButtonStyle.Secondary,
    )
    Spacer(Modifier.height(12.dp))
    RiseButton(
        text = stringResource(Res.string.home_start),
        onClick = { onStart(place) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedShape,
        leadingIcon = painterResource(Res.drawable.ic_navigation),
    )
    Spacer(Modifier.height(16.dp))
}
