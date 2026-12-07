package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.theme.RiseSlate
import org.hack4impact.risedc.core.ui.theme.SecondaryButtonColor

/**
 * Color scheme for [RiseButton]. [OnColor] is for buttons placed on a primary-colored background.
 * [Secondary] is Figma's grey button (Groceries "Use Last-Made List", dialog Cancel): [SecondaryButtonColor]
 * fill with a white label. [Dark] is [RiseSlate] with a white label.
 */
enum class RiseButtonStyle {
    Primary,
    OnColor,
    Secondary,
    Dark,
}

/**
 * Filled button. This REPLACES Task 1's RiseButton (same name, don't keep both):
 * if callers use other parameters, keep them and just swap in the styling below.
 * Mockup button is ~30dp tall; we use at least 48dp.
 */
@Composable
fun RiseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    style: RiseButtonStyle = RiseButtonStyle.Primary,
    leadingIcon: Painter? = null,
    minHeight: Dp = 48.dp,
    /** The label's style; null is `labelLarge` in Medium weight. */
    textStyle: TextStyle? = null,
    iconSize: Dp = 18.dp,
    /** An icon after the label (for example Next's arrow), [iconSize] like [leadingIcon]. */
    trailingIcon: Painter? = null,
) {
    val colors = MaterialTheme.colorScheme
    val buttonColors = when (style) {
        RiseButtonStyle.Primary -> ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
        )
        RiseButtonStyle.OnColor -> ButtonDefaults.buttonColors(
            containerColor = colors.surface,
            contentColor = colors.onSurface,
        )
        RiseButtonStyle.Secondary -> ButtonDefaults.buttonColors(
            containerColor = SecondaryButtonColor,
            contentColor = Color.White,
        )
        RiseButtonStyle.Dark -> ButtonDefaults.buttonColors(
            containerColor = RiseSlate,
            contentColor = Color.White,
        )
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        shape = shape,
        colors = buttonColors,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                painter = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = textStyle ?: MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center,
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
