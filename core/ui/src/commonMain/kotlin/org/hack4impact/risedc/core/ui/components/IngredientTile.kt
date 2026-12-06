package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_add_circle
import org.hack4impact.risedc.core.ui.resources.ic_check
import org.jetbrains.compose.resources.painterResource

private val TileShape = RoundedCornerShape(8.dp)
private val PictureHeight = 120.dp

/**
 * Figma "Ingredient Box" (209:701): a picture well above a label strip, with optional corner slots
 * ([topStart] for a checkbox, [topEnd] for a badge). The label wraps and is never cut off; the tile
 * grows taller instead. Pass `Modifier.fillMaxHeight()` in a grid row so the row's tiles line up.
 */
@Composable
fun IngredientTile(
    label: String,
    imageId: String?,
    modifier: Modifier = Modifier,
    topStart: (@Composable BoxScope.() -> Unit)? = null,
    topEnd: (@Composable BoxScope.() -> Unit)? = null,
) {
    Column(
        modifier
            .clip(TileShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(Modifier.fillMaxWidth().height(PictureHeight).background(MaterialTheme.colorScheme.surfaceVariant)) {
            StickerImage(
                imageId = imageId,
                contentDescription = null, // the label names it
                modifier = Modifier.align(Alignment.Center).padding(12.dp).fillMaxHeight(),
            )
            if (topStart != null) Box(Modifier.align(Alignment.TopStart), content = topStart)
            if (topEnd != null) Box(Modifier.align(Alignment.TopEnd), content = topEnd)
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * An [IngredientTile] with a checkbox in its top-left corner. The whole tile is one toggle.
 * The state shows as a tick, not by color alone, and is read out as [stateDescription]
 * (for example "got it" / "still looking").
 */
@Composable
fun CheckTile(
    label: String,
    imageId: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    stateDescription: String,
    modifier: Modifier = Modifier,
) {
    IngredientTile(
        label = label,
        imageId = imageId,
        modifier = modifier
            .clip(TileShape)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { this.stateDescription = stateDescription },
        topStart = { TileCheckbox(checked, Modifier.padding(12.dp)) },
    )
}

/** The 24dp rounded checkbox drawn on tiles. Decorative: the tile carries the toggle semantics. */
@Composable
fun TileCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .size(24.dp)
            .then(
                if (checked) {
                    Modifier.background(colors.primary, shape)
                } else {
                    Modifier.background(colors.surface, shape).border(1.5.dp, colors.outline, shape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                painter = painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Tiles in rows: as many columns as fit at [minTileWidth] (2 on a phone at 100% font), at least 1.
 * The minimum width grows with the font scale, so big text drops to fewer columns instead of being
 * squeezed. Every tile in a row gets the row's height. [trailing] is drawn as the last tile
 * (for example an "add" tile).
 *
 * Not lazy, so it is safe inside a verticalScroll parent; keep it to dozens of tiles.
 */
@Composable
fun <T> IngredientTileGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    spacing: Dp = 16.dp,
    minTileWidth: Dp = 140.dp,
    trailing: (@Composable (Modifier) -> Unit)? = null,
    tile: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val minWidth = minTileWidth * maxOf(1f, fontScale * FONT_WIDTH_FACTOR)
        val columns = ((maxWidth + spacing) / (minWidth + spacing)).toInt().coerceAtLeast(1)
        val count = items.size + if (trailing != null) 1 else 0
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            List(count) { it }.chunked(columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    row.forEach { index ->
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        if (index < items.size) tile(items[index], cell) else trailing?.invoke(cell)
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// At 200% font a 140dp tile becomes 210dp, so a 360dp-wide phone shows one column.
private const val FONT_WIDTH_FACTOR = 0.75f

/** A tile-shaped button with a grey "+" disc, drawn as the last tile of a grid to add more. */
@Composable
fun AddTile(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(TileShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(min = PictureHeight + 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_add_circle),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}
