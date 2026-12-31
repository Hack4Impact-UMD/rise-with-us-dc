@file:Suppress("TooManyFunctions") // one sample and one preview per shared component

package org.hack4impact.risedc.core.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.AddTile
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.BackButtonStyle
import org.hack4impact.risedc.core.ui.components.BandSheetScaffold
import org.hack4impact.risedc.core.ui.components.BrandHeader
import org.hack4impact.risedc.core.ui.components.CheckRow
import org.hack4impact.risedc.core.ui.components.CheckTile
import org.hack4impact.risedc.core.ui.components.IngredientTile
import org.hack4impact.risedc.core.ui.components.IngredientTileGrid
import org.hack4impact.risedc.core.ui.components.PictureCard
import org.hack4impact.risedc.core.ui.components.PictureCardItem
import org.hack4impact.risedc.core.ui.components.PictureCardList
import org.hack4impact.risedc.core.ui.components.PictureCardSize
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.ScreenHeader
import org.hack4impact.risedc.core.ui.components.StepTemplateImage
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_check
import org.hack4impact.risedc.core.ui.resources.ic_plus_circle
import org.hack4impact.risedc.core.ui.resources.rise_logo
import org.hack4impact.risedc.core.ui.theme.RiseTheme
import org.jetbrains.compose.resources.painterResource

// One sample per shared component, used by its @Preview below and by [ComponentGallery]. Stickers don't draw in an IDE
// preview (they load from the app's files): it shows their placeholder.

private const val BREAD = "R01"
private const val TOAST = "D05"

@Composable
internal fun RiseButtonSamples() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RiseButtonStyle.entries.forEach { style ->
            val onColor = style == RiseButtonStyle.OnColor
            Box(if (onColor) Modifier.background(MaterialTheme.colorScheme.primary).padding(12.dp) else Modifier) {
                RiseButton(style.name, onClick = {
                }, style = style, leadingIcon = painterResource(Res.drawable.ic_check))
            }
        }
        RiseButton("Disabled", onClick = {}, enabled = false)
        RiseButton("Trailing icon", onClick = {}, trailingIcon = painterResource(Res.drawable.ic_plus_circle))
    }
}

@Composable
internal fun BackButtonSamples() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BackButton(onClick = {})
        Box(Modifier.background(MaterialTheme.colorScheme.primary)) {
            BackButton(onClick = {}, style = BackButtonStyle.OnColor)
        }
    }
}

@Composable
internal fun ScreenHeaderSample() = ScreenHeader("Screen title", onBack = {})

@Composable
internal fun BrandHeaderSample() = BrandHeader(painterResource(Res.drawable.rise_logo), appName = "App name")

@Composable
internal fun CheckRowSamples() {
    var checked by remember { mutableStateOf(true) }
    Column {
        CheckRow("Tap to change", checked = checked, onCheckedChange = { checked = it })
        CheckRow("Not ticked", checked = false, onCheckedChange = {})
        CheckRow("Disabled", checked = true, onCheckedChange = {}, enabled = false, supportingText = "On your list")
    }
}

@Composable
internal fun TileSamples() {
    var checked by remember { mutableStateOf(true) }
    IngredientTileGrid(
        items = listOf(false, true),
        trailing = { tileModifier -> AddTile("Add an item", onClick = {}, modifier = tileModifier) },
    ) { ticks, tileModifier ->
        if (ticks) {
            CheckTile(
                label = "Bread",
                imageId = BREAD,
                checked = checked,
                onCheckedChange = { checked = it },
                stateDescription = if (checked) "got it" else "still looking",
                modifier = tileModifier,
            )
        } else {
            IngredientTile("Bread", imageId = BREAD, modifier = tileModifier)
        }
    }
}

@Composable
internal fun PictureCardSamples() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PictureCard("Large", painter = null, onClick = {}, stickerId = TOAST)
        PictureCard("Compact, no picture", painter = null, onClick = {}, size = PictureCardSize.Compact)
        PictureCard("Horizontal", painter = null, onClick = {}, horizontal = true)
    }
}

@Composable
internal fun PictureCardListSample() = PictureCardList(
    items = listOf("One", "Two", "Three").map { PictureCardItem(id = it, label = it, stickerId = TOAST) },
    onItemClick = {},
    contentPadding = PaddingValues(0.dp),
)

@Composable
internal fun StickerImageSamples() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StickerImage(BREAD, contentDescription = "Bread", modifier = Modifier.size(96.dp))
        StickerImage(null, contentDescription = "No sticker", modifier = Modifier.size(96.dp))
    }
}

@Composable
internal fun StepTemplateSample() = StepTemplateImage(
    verb = "TOAST",
    inputs = mapOf("food" to BREAD),
    fallbackImageId = null,
    contentDescription = "Bread going in the toaster",
    modifier = Modifier.size(200.dp),
)

@Composable
private fun PreviewSurface(content: @Composable () -> Unit) = RiseTheme {
    Surface { Box(Modifier.fillMaxWidth().padding(16.dp)) { content() } }
}

@Preview
@Composable
private fun RiseButtonPreview() = PreviewSurface { RiseButtonSamples() }

@Preview
@Composable
private fun BackButtonPreview() = PreviewSurface { BackButtonSamples() }

@Preview
@Composable
private fun ScreenHeaderPreview() = PreviewSurface { ScreenHeaderSample() }

@Preview
@Composable
private fun BrandHeaderPreview() = PreviewSurface { BrandHeaderSample() }

@Preview
@Composable
private fun CheckRowPreview() = PreviewSurface { CheckRowSamples() }

@Preview
@Composable
private fun TilePreview() = PreviewSurface { TileSamples() }

@Preview
@Composable
private fun PictureCardPreview() = PreviewSurface { PictureCardSamples() }

@Preview(widthDp = 800)
@Composable
private fun PictureCardListTabletPreview() = PreviewSurface { PictureCardListSample() }

@Preview
@Composable
private fun StickerImagePreview() = PreviewSurface { StickerImageSamples() }

@Preview
@Composable
private fun StepTemplatePreview() = PreviewSurface { StepTemplateSample() }

@Preview(widthDp = 375, heightDp = 700)
@Composable
private fun BandSheetScaffoldPreview() = RiseTheme {
    BandSheetScaffold(title = "Title", onBack = {}, subtitle = "Subtitle") {
        Text("Content", style = MaterialTheme.typography.bodyLarge)
    }
}
