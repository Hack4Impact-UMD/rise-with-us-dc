package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_image_placeholder
import org.jetbrains.compose.resources.painterResource
enum class PictureCardSize { Large, Compact }

/** Shortest a horizontal [PictureCard] gets; a label that wraps at large font sizes makes it taller. */
private val HorizontalCardMinHeight = 104.dp

/**
 * A tappable card with a picture and a centred label. The whole card is one button; with no [onClick] it's just a
 * picture and a label: not a button, not focusable, no ripple.
 *
 * @param onClick what tapping does; null for a card that only shows something.
 * @param painter the picture, centre-cropped to fill its area; null shows a placeholder icon.
 * @param stickerId a sticker to show instead of [painter], fitted inside the picture area with
 *   [StickerImage] (which shows the placeholder for an unknown id).
 * @param imageAspectRatio width / height of the picture area; null uses the size default
 *   (8:5 for [PictureCardSize.Large], 2:1 for [PictureCardSize.Compact]). Not used when [horizontal].
 * @param horizontal picture on the left half and label on the right half (Transit saved places).
 *   The card is at least [HorizontalCardMinHeight] tall and grows when the label wraps.
 */
@Composable
fun PictureCard(
    label: String,
    painter: Painter?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: PictureCardSize = PictureCardSize.Large,
    imageAspectRatio: Float? = null,
    horizontal: Boolean = false,
    stickerId: String? = null,
) {
    val large = size == PictureCardSize.Large
    val ratio = imageAspectRatio ?: if (large) 8f / 5f else 2f
    val shape = RoundedCornerShape(12.dp)
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )
    val content: @Composable () -> Unit = {
        if (horizontal) {
            // Intrinsic height lets the picture fill the row while a wrapped label sets how tall it is.
            Row(
                Modifier.fillMaxWidth().heightIn(min = HorizontalCardMinHeight).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CardPicture(painter, stickerId, Modifier.weight(1f).fillMaxHeight())
                PictureCardLabel(label, large, Modifier.weight(1f))
            }
        } else {
            Column {
                CardPicture(painter, stickerId, Modifier.fillMaxWidth().aspectRatio(ratio))
                PictureCardLabel(label, large, Modifier.fillMaxWidth())
            }
        }
    }

    if (onClick == null) {
        Card(modifier = modifier, shape = shape, colors = colors) { content() }
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // The whole card is one button. Pressed = built-in ripple; focused = outline.
    Card(
        onClick = onClick,
        // Card sets no role, so screen readers wouldn't say "button" (task 19: read each card as a button).
        modifier = modifier.semantics { role = Role.Button },
        shape = shape,
        interactionSource = interactionSource,
        border = if (focused) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        colors = colors,
    ) { content() }
}

/**
 * [painter] centre-cropped to fill [modifier]'s size, or a tinted well with an image icon when null.
 * The picture never sizes itself: [modifier] decides, so a large photo can't stretch a horizontal card.
 */
@Composable
fun PictureWell(
    painter: Painter?,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    if (painter != null) {
        Box(modifier.clipToBounds().paint(painter, sizeToIntrinsics = false, contentScale = ContentScale.Crop))
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
            Icon(
                painter = painterResource(Res.drawable.ic_image_placeholder),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = iconTint,
            )
        }
    }
}

/** [stickerId] fitted on the image well, else [PictureWell] with [painter]. */
@Composable
private fun CardPicture(painter: Painter?, stickerId: String?, modifier: Modifier) {
    if (stickerId == null) {
        PictureWell(painter, modifier)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            StickerImage(stickerId, contentDescription = null, modifier = Modifier.fillMaxSize().padding(16.dp))
        }
    }
}

@Composable
private fun PictureCardLabel(label: String, large: Boolean, modifier: Modifier) {
    Text(
        text = label,
        // Horizontal padding keeps wrapped labels off the card edges at large font scales.
        modifier = modifier.padding(horizontal = 16.dp, vertical = if (large) 20.dp else 16.dp),
        style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
}
