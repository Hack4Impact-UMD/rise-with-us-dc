package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest

/** Tile units (of 256) the well's corners are rounded by. */
private const val WELL_CORNER = 22f
private const val TILE = 256f

/**
 * A step-action picture drawn as a function call: the [verb]'s template (StepTemplates) with a sticker in each
 * input slot, such as SPREAD with `food` = a jelly sticker and `onto` = a bread slice. [inputs] maps slot names
 * to sticker ids; a slot with no input stays empty. The template's back layer is drawn first, then the inputs
 * (clipped to the tile's well), then its front layer, so tools stay in front of the food.
 *
 * Drawn as the largest square that fits, centred. The tile art isn't mirrored right to left, so neither are the
 * slots. If a template layer fails to load, [fallbackImageId] (the step's plain picture) is shown instead.
 * Check [canDrawStepTemplate] first: this draws nothing for a verb with no template.
 */
@Composable
fun StepTemplateImage(
    verb: String,
    inputs: Map<String, String>,
    fallbackImageId: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val slots = StepTemplates.slots[verb] ?: return
    var failed by remember(verb) { mutableStateOf(false) }
    if (failed) {
        return StickerImage(fallbackImageId, contentDescription, modifier)
    }
    val context = LocalPlatformContext.current
    val loader = remember(context) { stickerImageLoader(context) }
    BoxWithConstraints(
        modifier.semantics {
            if (contentDescription != null) {
                this.contentDescription = contentDescription
                role = Role.Image
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        val unit = side / TILE
        val well = StepTemplates.well
        Box(Modifier.size(side)) {
            TemplateLayer(verb, "back", loader, onError = { failed = true })
            Box(
                Modifier
                    .absoluteOffset(unit * well.x, unit * well.y)
                    .size(unit * well.width, unit * well.height)
                    .clip(RoundedCornerShape(unit * WELL_CORNER)),
            ) {
                slots.forEach { slot ->
                    val id = inputs[slot.name] ?: return@forEach
                    StickerImage(
                        imageId = id,
                        contentDescription = null,
                        modifier = Modifier
                            .absoluteOffset(unit * (slot.rect.x - well.x), unit * (slot.rect.y - well.y))
                            .size(unit * slot.rect.width, unit * slot.rect.height),
                    )
                }
            }
            TemplateLayer(verb, "front", loader, onError = { failed = true })
        }
    }
}

/** One of [verb]'s template layers ([part] is back or front), filling the tile. */
@Composable
private fun TemplateLayer(verb: String, part: String, loader: ImageLoader, onError: () -> Unit) {
    val context = LocalPlatformContext.current
    val request = remember(context, verb, part) {
        ImageRequest.Builder(context).data(BundledSvg("files/step-templates/$verb-$part.svg")).build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        imageLoader = loader,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Fit,
        onState = { if (it is AsyncImagePainter.State.Error) onError() },
    )
}

/**
 * Whether [StepTemplateImage] can draw [verb] with [inputs]: the verb has a template, and every one of its slots
 * has an input whose sticker is bundled. Otherwise show the step's plain picture instead.
 */
fun canDrawStepTemplate(verb: String, inputs: Map<String, String>): Boolean {
    val slots = StepTemplates.slots[verb] ?: return false
    return slots.all { inputs[it.name]?.let { id -> id in BundledStickers.ids } == true }
}
