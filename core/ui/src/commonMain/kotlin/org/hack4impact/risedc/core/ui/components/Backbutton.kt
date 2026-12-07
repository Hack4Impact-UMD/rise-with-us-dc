package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_arrow_back_eva
import org.hack4impact.risedc.core.ui.resources.ic_back
import org.jetbrains.compose.resources.painterResource

enum class BackButtonStyle {
    /** Figma's back button on white: a 40dp white disc with a soft shadow and a 24dp arrow. */
    OnLight,

    /** White disc, for use on the primary-color band. */
    OnColor,
}

/** Round back arrow inside a 48dp touch target: 40dp on white, 32dp on the band. Reads "Back". */
@Composable
fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BackButtonStyle = BackButtonStyle.OnLight,
    label: String = "Back",
) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp) // minimum touch target
            .semantics { contentDescription = label },
    ) {
        val onLight = style == BackButtonStyle.OnLight
        val discModifier = if (onLight) {
            // Figma: 8dp blur, no offset, 10% black.
            Modifier
                .size(40.dp)
                .dropShadow(CircleShape, Shadow(radius = 8.dp, color = Color.Black.copy(alpha = 0.1f)))
                .background(colors.surface, CircleShape)
        } else {
            Modifier.size(32.dp).background(colors.surface, CircleShape)
        }
        Box(modifier = discModifier, contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(if (onLight) Res.drawable.ic_arrow_back_eva else Res.drawable.ic_back),
                contentDescription = null, // described on the button
                modifier = Modifier.size(if (onLight) 24.dp else 18.dp),
                tint = colors.onSurface,
            )
        }
    }
}
