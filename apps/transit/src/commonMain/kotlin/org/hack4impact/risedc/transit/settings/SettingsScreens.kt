package org.hack4impact.risedc.transit.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.PlatformFile
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.PictureWell
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.resources.ic_add_circle
import org.hack4impact.risedc.core.ui.resources.ic_settings
import org.hack4impact.risedc.transit.home.AddressRow
import org.hack4impact.risedc.transit.home.AddressSearch
import org.hack4impact.risedc.transit.home.PhotoButtons
import org.hack4impact.risedc.transit.home.RoundedShape
import org.hack4impact.risedc.transit.photos.rememberPhoto
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_addresses_credit
import org.hack4impact.risedc.transit.resources.home_addresses_failed
import org.hack4impact.risedc.transit.resources.home_addresses_none
import org.hack4impact.risedc.transit.resources.home_addresses_searching
import org.hack4impact.risedc.transit.resources.home_addresses_unavailable
import org.hack4impact.risedc.transit.resources.home_try_again
import org.hack4impact.risedc.transit.resources.ic_edit
import org.hack4impact.risedc.transit.resources.meal_breakfast
import org.hack4impact.risedc.transit.resources.meal_dessert
import org.hack4impact.risedc.transit.resources.meal_dinner
import org.hack4impact.risedc.transit.resources.meal_lunch
import org.hack4impact.risedc.transit.resources.meal_snack
import org.hack4impact.risedc.transit.resources.settings_add
import org.hack4impact.risedc.transit.resources.settings_address
import org.hack4impact.risedc.transit.resources.settings_address_pick
import org.hack4impact.risedc.transit.resources.settings_edit_heading
import org.hack4impact.risedc.transit.resources.settings_edit_place
import org.hack4impact.risedc.transit.resources.settings_meal_none
import org.hack4impact.risedc.transit.resources.settings_meal_type
import org.hack4impact.risedc.transit.resources.settings_missing
import org.hack4impact.risedc.transit.resources.settings_name
import org.hack4impact.risedc.transit.resources.settings_none
import org.hack4impact.risedc.transit.resources.settings_photo
import org.hack4impact.risedc.transit.resources.settings_photo_web
import org.hack4impact.risedc.transit.resources.settings_pinned
import org.hack4impact.risedc.transit.resources.settings_required
import org.hack4impact.risedc.transit.resources.settings_save_changes
import org.hack4impact.risedc.transit.resources.settings_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

// One column, kept to a readable width on tablets.
private val MaxContentWidth = 600.dp
private val RowPictureWidth = 88.dp
private const val PREVIEW_ASPECT_RATIO = 8f / 5f

/**
 * Settings (Figma "Add Pinned Location", list): the places saved on this device, each opening Edit Location, and
 * Add Location. Bundled places are read-only, so they aren't listed. Removing stays on Home's place sheet.
 */
@Composable
fun SettingsScreen(places: List<Place>, onBack: () -> Unit, onAdd: () -> Unit, onEdit: (Place) -> Unit) {
    SettingsPage(onBack) {
        Heading(Res.string.settings_pinned)
        if (places.isEmpty()) {
            Text(
                stringResource(Res.string.settings_none),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        places.forEach { place -> PinnedRow(place) { onEdit(place) } }
        // The design's "+" row, with its words: an icon alone doesn't say what it does.
        Surface(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(CoreRes.drawable.ic_add_circle), contentDescription = null)
                Text(
                    stringResource(Res.string.settings_add),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** A pinned place: its picture, name and address. The whole row opens Edit Location (a bigger target). */
@Composable
private fun PinnedRow(place: Place, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        shape = RoundedShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PictureWell(
                rememberPhoto(place.photo),
                Modifier.width(RowPictureWidth).fillMaxHeight().heightIn(min = 72.dp),
            )
            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    place.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                place.address?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painterResource(Res.drawable.ic_edit),
                contentDescription = stringResource(Res.string.settings_edit_place, place.name),
                modifier = Modifier.padding(end = 16.dp).size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Add Location / Edit Location's callbacks. */
class EditPlaceActions(
    val onBack: () -> Unit,
    val onName: (String) -> Unit,
    val onMealType: (MealType?) -> Unit,
    val onAddress: (String) -> Unit,
    val onSearchAddress: () -> Unit,
    val onPickAddress: (PlaceSuggestion) -> Unit,
    val onAddPhoto: (PlatformFile, Boolean) -> Unit,
    val onPhotoFailed: () -> Unit,
    val onRemovePhoto: () -> Unit,
    val onSave: () -> Unit,
    /** Saved: back to the list. */
    val onDone: () -> Unit,
)

/**
 * Add Location / Edit Location (Figma "Add Pinned Location", form): title, meal type, address and photo, then
 * Add Location (or Save Changes). Meal type is optional, as in the design. Its choices are buttons rather than the
 * design's dropdown, which would be a popup (design rule 3).
 */
@Composable
fun EditPlaceScreen(isNew: Boolean, state: EditPlaceState, actions: EditPlaceActions) {
    LaunchedEffect(state.saved) { if (state.saved) actions.onDone() }
    SettingsPage(actions.onBack) {
        Heading(if (isNew) Res.string.settings_add else Res.string.settings_edit_heading)
        when {
            state.loading -> CircularProgressIndicator()
            state.missing -> Text(
                stringResource(Res.string.settings_missing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            else -> EditPlaceForm(isNew, state, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun ColumnScope.EditPlaceForm(isNew: Boolean, state: EditPlaceState, actions: EditPlaceActions) {
    val required = stringResource(Res.string.settings_required)
    OutlinedTextField(
        value = state.name,
        onValueChange = actions.onName,
        label = { Text("${stringResource(Res.string.settings_name)} ($required)") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedShape,
    )

    FieldLabel(Res.string.settings_meal_type)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf<MealType?>(null) + MealType.entries).forEach { type ->
            FilterChip(
                selected = state.mealType == type,
                onClick = { actions.onMealType(type) },
                label = { Text(stringResource(type?.label ?: Res.string.settings_meal_none)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }

    OutlinedTextField(
        value = state.address,
        onValueChange = actions.onAddress,
        label = { Text("${stringResource(Res.string.settings_address)} ($required)") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { actions.onSearchAddress() }),
    )
    AddressMatches(state, actions)

    FieldLabel(Res.string.settings_photo, required = state.canAddPhotos)
    PictureWell(
        rememberPhoto(state.photo),
        Modifier.fillMaxWidth().aspectRatio(PREVIEW_ASPECT_RATIO).clip(RoundedShape),
    )
    if (state.canAddPhotos) {
        PhotoButtons(
            hasPhoto = state.photo != null,
            failed = state.photoFailed,
            onAddPhoto = actions.onAddPhoto,
            onFailed = actions.onPhotoFailed,
            onRemovePhoto = actions.onRemovePhoto,
            modifier = Modifier,
        )
    } else {
        Text(
            stringResource(Res.string.settings_photo_web),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    RiseButton(
        text = stringResource(if (isNew) Res.string.settings_add else Res.string.settings_save_changes),
        onClick = actions.onSave,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        enabled = state.canSave,
        shape = RoundedShape,
        leadingIcon = if (isNew) painterResource(CoreRes.drawable.ic_add_circle) else null,
    )
}

/** How the address lookup is going, then OpenStreetMap's matches to pick from (credited where shown). */
@Composable
private fun AddressMatches(state: EditPlaceState, actions: EditPlaceActions) {
    val addresses = state.addresses
    val status = when (addresses) {
        AddressSearch.Searching -> Res.string.home_addresses_searching
        AddressSearch.Failed -> Res.string.home_addresses_failed
        AddressSearch.Unavailable -> Res.string.home_addresses_unavailable
        is AddressSearch.Found -> if (addresses.matches.isEmpty()) Res.string.home_addresses_none else null
        AddressSearch.Idle -> if (state.at == null &&
            state.address.isNotBlank()
        ) {
            Res.string.settings_address_pick
        } else {
            null
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        status?.let {
            Text(
                stringResource(it),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (addresses == AddressSearch.Failed) {
            RiseButton(stringResource(Res.string.home_try_again), actions.onSearchAddress)
        }
        val matches = (addresses as? AddressSearch.Found)?.matches.orEmpty()
        matches.forEach { match -> AddressRow(match) { actions.onPickAddress(match) } }
        if (matches.isNotEmpty()) {
            Text(
                stringResource(Res.string.home_addresses_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Both Settings screens: Back, the Settings title, then [content] in one scrolling column. */
@Composable
private fun SettingsPage(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackButton(onClick = onBack)
                    Icon(
                        painterResource(CoreRes.drawable.ic_settings),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(Res.string.settings_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                content()
            }
        }
    }
}

@Composable
private fun Heading(text: StringResource) {
    Text(
        stringResource(text),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun FieldLabel(text: StringResource, required: Boolean = false) {
    val label = stringResource(text)
    Text(
        if (required) "$label (${stringResource(Res.string.settings_required)})" else label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

private val MealType.label: StringResource
    get() = when (this) {
        MealType.BREAKFAST -> Res.string.meal_breakfast
        MealType.LUNCH -> Res.string.meal_lunch
        MealType.DINNER -> Res.string.meal_dinner
        MealType.SNACK -> Res.string.meal_snack
        MealType.DESSERT -> Res.string.meal_dessert
    }
