package org.hack4impact.risedc.recipes.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle

/**
 * Figma "Button Primary" on the Add Recipe and recipe pages: 4dp corners, Lexend Regular 16, white label,
 * 24dp icons. Figma draws it 40dp tall; it stays 48dp, the minimum touch target.
 */
@Composable
internal fun FlowButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: RiseButtonStyle = RiseButtonStyle.Primary,
    leadingIcon: Painter? = null,
    trailingIcon: Painter? = null,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
) {
    RiseButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        style = style,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        textStyle = MaterialTheme.typography.bodyLarge,
        iconSize = iconSize,
    )
}
