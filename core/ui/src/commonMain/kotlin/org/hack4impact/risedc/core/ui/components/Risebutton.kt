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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Color scheme for [RiseButton]. [OnColor] is for buttons placed on a primary-colored background.
 * [Secondary] is Figma's grey button (Groceries "Use Last-Made List", dialog Cancel): grey fill, dark label.
 */
enum class RiseButtonStyle {
    Primary,
    OnColor,
    Secondary,
}

/**
 * Figma's grey button fill (#9294A1). It has no role in the Material color scheme. Its label and icon
 * are `colorScheme.onSurface` (#1F2024), 5.40:1 on it; Figma's white label is only 3.01:1, below WCAG AA.
 */
val SecondaryButtonColor = Color(0xFF9294A1)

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
            contentColor = colors.onSurface,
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
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}
