package org.hack4impact.risedc.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.CheckRow
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.ic_search
import org.hack4impact.risedc.recipes.rememberSyncedText
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_add
import org.hack4impact.risedc.recipes.resources.picker_clear_search
import org.hack4impact.risedc.recipes.resources.picker_nothing_found
import org.hack4impact.risedc.recipes.resources.picker_search
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/** Most a sheet grows on a tablet. */
private val SheetMaxWidth = 600.dp

private const val SHEET_HEIGHT_FRACTION = 0.85f

/**
 * One item a [CatalogPickerSheet] offers: its sticker id (also the picture) and its name. An item of a saved recipe
 * being edited can have no sticker, or share one: then [id] is made up and [imageId] is its picture, or null.
 */
data class PickerEntry(val id: String, val name: String, val imageId: String? = id)

/**
 * The picker sheet (Figma 241:1037, Groceries' Add Ingredient sheet; also Add Recipe's ingredients,
 * kitchenware and pictures): a search field over a flat list of [entries] (checkbox, picture, name).
 * Items [isAlreadyAdded] are ticked, can't be changed and say [alreadyAddedLabel]. [query] is the
 * ViewModel's search as the screen last saw it and [currentQuery] reads it now (see
 * [rememberSyncedText]). Dismissing keeps the ticks; there is no "are you sure" pop-up (design rule 3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogPickerSheet(
    entries: List<PickerEntry>,
    query: String,
    currentQuery: () -> String,
    onQueryChange: (String) -> Unit,
    selection: Set<String>,
    onToggle: (id: String) -> Unit,
    onDismiss: () -> Unit,
    addLabel: String,
    onAdd: () -> Unit,
    isAlreadyAdded: (PickerEntry) -> Boolean = { false },
    alreadyAddedLabel: String? = null,
    addIcon: Painter = painterResource(Res.drawable.ic_add),
    addEnabled: Boolean = selection.isNotEmpty(),
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val search = rememberSyncedText(query, currentQuery, onQueryChange)
    // Filter on what is on screen, so the list never lags behind the search field.
    val trimmed = search.field.text.trim()
    val rows = remember(entries, trimmed) {
        entries.filter { trimmed.isEmpty() || it.name.contains(trimmed, ignoreCase = true) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = SheetMaxWidth,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(SHEET_HEIGHT_FRACTION).imePadding().padding(horizontal = 24.dp)) {
            TextField(
                value = search.field,
                onValueChange = search::update,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(Res.string.picker_search)) },
                leadingIcon = { Icon(painterResource(CoreRes.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
            if (rows.isEmpty()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(Res.string.picker_nothing_found),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    RiseButton(
                        text = stringResource(Res.string.picker_clear_search),
                        onClick = { search.update(TextFieldValue("")) },
                        shape = PageButtonShape,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                ) {
                    items(rows, key = { it.id }) { entry ->
                        PickerRow(entry, isAlreadyAdded(entry), entry.id in selection, alreadyAddedLabel, onToggle)
                    }
                }
            }
            RiseButton(
                text = addLabel,
                onClick = onAdd,
                modifier = Modifier.padding(vertical = 16.dp).fillMaxWidth(),
                enabled = addEnabled,
                shape = PageButtonShape,
                leadingIcon = addIcon,
            )
        }
    }
}

@Composable
private fun PickerRow(
    entry: PickerEntry,
    already: Boolean,
    selected: Boolean,
    alreadyAddedLabel: String?,
    onToggle: (id: String) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp),
    ) {
        CheckRow(
            label = entry.name,
            checked = already || selected,
            onCheckedChange = { onToggle(entry.id) },
            minHeight = 80.dp,
            enabled = !already,
            supportingText = if (already) alreadyAddedLabel else null,
            leading = {
                StickerImage(
                    imageId = entry.imageId,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 64.dp, height = 60.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    placeholderSize = 24.dp,
                )
            },
        )
    }
}
