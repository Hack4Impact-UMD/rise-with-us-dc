@file:Suppress("TooManyFunctions") // the form's small field composables belong together

package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.recipes.rememberSyncedText
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.add_recipe_meal_type
import org.hack4impact.risedc.recipes.resources.add_recipe_meal_type_none
import org.hack4impact.risedc.recipes.resources.add_recipe_remove
import org.hack4impact.risedc.recipes.resources.add_recipe_required
import org.hack4impact.risedc.recipes.resources.add_recipe_step_picture_change
import org.hack4impact.risedc.recipes.resources.add_recipe_step_picture_title
import org.hack4impact.risedc.recipes.resources.ic_add_badge
import org.hack4impact.risedc.recipes.resources.ic_chevron_down
import org.hack4impact.risedc.recipes.resources.ic_delete_badge
import org.hack4impact.risedc.recipes.resources.ic_photos
import org.hack4impact.risedc.recipes.resources.ic_warning
import org.hack4impact.risedc.recipes.ui.PickerEntry
import org.hack4impact.risedc.recipes.ui.mealTypeLabel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Figma "Field": 8dp corners. */
internal val FieldShape = RoundedCornerShape(8.dp)

/** Figma's single-line field height. */
private val FieldHeight = 48.dp

/** Figma's text area height (Add Recipe steps). */
internal val TextAreaHeight = 94.dp

/** Figma's field placeholder: Lexend Light 12/20. Grey is `outline` (#71727A, 4.78:1), Figma's #9294A1 darkened. */
@Composable
private fun placeholderStyle(): TextStyle = MaterialTheme.typography.bodySmall.copy(
    fontSize = 12.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Light,
    color = MaterialTheme.colorScheme.outline,
)

/** What is typed in a field (Figma shows only placeholders; typed text is 14sp so it stays readable). */
@Composable
private fun inputStyle(): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)

/** A section heading inside the form ("Necessary Items"): Lexend SemiBold 24/28. */
@Composable
internal fun FormSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        // Figma: 28dp above (the form's 20dp gap plus 8) and 20dp below.
        modifier = modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 28.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * The label above a field (Lexend Medium 14), with Figma's orange "* " when [required]. Hidden from
 * screen readers: the field itself is read with the same label (see [fieldDescription]).
 */
@Composable
internal fun FieldLabel(text: String, required: Boolean, modifier: Modifier = Modifier) {
    val star = MaterialTheme.colorScheme.primary
    Text(
        text = buildAnnotatedString {
            if (required) withStyle(SpanStyle(color = star)) { append("* ") }
            append(text)
        },
        modifier = modifier.clearAndSetSemantics {},
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** What a screen reader says for a field: its label, and "required" when it is. */
@Composable
internal fun fieldDescription(label: String, required: Boolean): String =
    if (required) "$label, ${stringResource(Res.string.add_recipe_required)}" else label

/** A problem under a field, in words (not color alone), announced when it appears. */
@Composable
internal fun ProblemText(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

/**
 * Figma "Field" / "Text Area": a 1dp light-grey outline (red with a problem), 8dp corners, 16/12dp
 * padding, and a Lexend Light 12 placeholder.
 */
@Composable
internal fun OutlinedInput(
    value: String,
    current: () -> String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    description: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
    minHeight: Dp = FieldHeight,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = MaterialTheme.colorScheme
    val text = rememberSyncedText(value, current, onValueChange)
    BasicTextField(
        value = text.field,
        onValueChange = text::update,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description },
        textStyle = inputStyle(),
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .border(
                        if (isError) 2.dp else 1.dp,
                        if (isError) colors.error else colors.outlineVariant,
                        FieldShape,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (text.field.text.isEmpty()) Text(placeholder, style = placeholderStyle())
                inner()
            }
        },
    )
}

/** Figma "Text Field": label, 8dp, then the field; a problem goes underneath. */
@Composable
internal fun LabeledTextField(
    label: String,
    value: String,
    current: () -> String,
    onValueChange: (String) -> Unit,
    required: Boolean,
    problem: String?,
    placeholder: String = label,
    numeric: Boolean = false,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label, required)
        OutlinedInput(
            value = value,
            current = current,
            onValueChange = onValueChange,
            placeholder = placeholder,
            description = fieldDescription(label, required),
            isError = problem != null,
            keyboardOptions = if (numeric) {
                KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                )
            } else {
                KeyboardOptions.Default
            },
        )
        if (problem != null) ProblemText(problem)
    }
}

/** Figma "Dropdown" (Meal Type): the field look with a 12dp chevron; the five meal types, or none. */
@Composable
internal fun MealTypeField(selected: MealType?, onSelect: (MealType?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.add_recipe_meal_type)
    val shown = selected?.let { mealTypeLabel(it) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label, required = false)
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = FieldHeight)
                    .clip(FieldShape)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, FieldShape)
                    .clickable(role = Role.DropdownList, onClickLabel = label) { open = true }
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            listOfNotNull(label, shown).joinToString()
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    shown ?: label,
                    modifier = Modifier.weight(1f),
                    style = if (shown == null) placeholderStyle() else inputStyle(),
                )
                Icon(
                    painterResource(Res.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.outline,
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(stringResource(Res.string.add_recipe_meal_type_none)) }, onClick = {
                    onSelect(null)
                    open = false
                })
                MealType.entries.forEach { type ->
                    DropdownMenuItem(text = { Text(mealTypeLabel(type)) }, onClick = {
                        onSelect(type)
                        open = false
                    })
                }
            }
        }
    }
}

/**
 * A picked list (Figma "Add Ingredients" / "Add Utensils"): one "Horizontal Card" per item, then the
 * "Add" row, which opens the catalog sheet. Cards and the add row are 8dp apart.
 */
@Composable
internal fun PickedListField(
    title: String,
    addLabel: String,
    items: List<PickerEntry>,
    required: Boolean,
    problem: String?,
    onAdd: () -> Unit,
    onRemove: (id: String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(title, required)
        items.forEach { item ->
            ItemCard(
                item = item,
                removeLabel = stringResource(Res.string.add_recipe_remove, item.name),
                onRemove = { onRemove(item.id) },
            )
        }
        if (problem != null) ProblemText(problem)
        AddRowButton(addLabel, onAdd, isError = problem != null)
    }
}

/**
 * Figma "Horizontal Card": 48dp tall, Neutral/Light/Light with 8dp corners; a 48dp picture square with
 * the item's sticker; the name in Lexend Regular 12 at 20dp; the 24dp delete badge.
 */
@Composable
private fun ItemCard(item: PickerEntry, removeLabel: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FieldHeight)
            .clip(FieldShape)
            .background(colors.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(FieldHeight).clip(FieldShape).background(colors.surfaceVariant), Alignment.Center) {
            StickerImage(
                imageId = item.imageId,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                placeholderSize = 20.dp,
            )
        }
        Spacer(Modifier.width(20.dp))
        Text(
            item.name,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = colors.onSurface,
        )
        RemoveButton(removeLabel, onRemove)
        Spacer(Modifier.width(4.dp))
    }
}

/** One of a step's safety warnings, as an [ItemCard] with the warning sign. Not in Figma. */
@Composable
internal fun WarningCard(text: String, removeLabel: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FieldHeight)
            .clip(FieldShape)
            .background(colors.surfaceContainerLow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(
            painterResource(Res.drawable.ic_warning),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = colors.primary,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
        )
        RemoveButton(removeLabel, onRemove)
        Spacer(Modifier.width(4.dp))
    }
}

/** Figma's 24dp orange trash badge (ep:delete-filled), inside a 48dp touch target. */
@Composable
internal fun RemoveButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Image(painterResource(Res.drawable.ic_delete_badge), contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

/** Figma "Add": a 48dp Neutral/Light/Light row (4dp corners) with the 24dp grey "+" badge in the middle. */
@Composable
internal fun AddRowButton(label: String, onClick: () -> Unit, isError: Boolean = false) {
    val shape = RoundedCornerShape(4.dp)
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FieldHeight)
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .then(if (isError) Modifier.border(2.dp, colors.error, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(Res.drawable.ic_add_badge), contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

/** The picture box icon's colour (Figma's, from its inbox icon). Decorative: the words say what the box does. */
private val PictureBoxIconTint = Color(0xFFF08233)

/**
 * Figma "Upload-Drag" (407:1290), the picture box under a step and for the Recipe Picture:
 * Neutral/Light/Light, 8dp corners, 16dp padding; a 40dp photos icon (in place of Figma's inbox),
 * "Tap to choose a picture" in Lexend Regular 14/24 and the hint in Lexend Light 12/22, centered.
 * Figma's text says "Click to upload a photo or file"; it takes a sticker for now (photo upload is
 * an open question), so the words say that. Once a picture is chosen it shows instead of the icon,
 * with its name; it is removed from the sheet. The whole box is one button, read as
 * "[label], [picture or none]".
 */
@Composable
internal fun PictureBox(
    label: String,
    imageId: String?,
    pictureName: String?,
    emptyHint: String,
    onChoose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val title = pictureName ?: stringResource(Res.string.add_recipe_step_picture_title)
    val hint = if (imageId == null) emptyHint else stringResource(Res.string.add_recipe_step_picture_change)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onChoose)
            .clearAndSetSemantics { contentDescription = listOfNotNull(label, pictureName).joinToString() }
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (imageId == null) {
            Icon(
                painterResource(Res.drawable.ic_photos),
                contentDescription = null, // decorative: the words say what the box does
                modifier = Modifier.size(40.dp),
                tint = PictureBoxIconTint,
            )
        } else {
            StickerImage(imageId = imageId, contentDescription = null, modifier = Modifier.size(64.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 24.sp),
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Light,
            ),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
