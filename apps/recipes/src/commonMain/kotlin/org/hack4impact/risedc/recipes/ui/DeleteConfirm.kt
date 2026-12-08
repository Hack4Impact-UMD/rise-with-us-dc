package org.hack4impact.risedc.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.ic_back
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_delete
import org.jetbrains.compose.resources.painterResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/**
 * The delete confirmation (Figma Groceries "Delete Pop-Up" 278:1514): the trash disc and [title], [message] with
 * the thing's picture ([imageId]), [cancelLabel] on the left and [confirmLabel] on the right. Tapping outside or Back
 * counts as Cancel. Groceries (an item) and Edit Cookbook (a recipe) both go through this one composable, so
 * switching to an in-place confirm (the open question about rule 3) changes one file.
 */
@Composable
internal fun DeleteConfirm(
    title: String,
    message: String,
    imageId: String?,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(12.dp),
        containerColor = colors.surface,
        icon = null,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(28.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.ic_delete), null, Modifier.size(18.dp), tint = colors.onPrimary)
                }
                Text(title, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            }
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(message, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                StickerImage(
                    imageId = imageId,
                    contentDescription = null, // the message names it
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(100.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(8.dp),
                )
            }
        },
        dismissButton = {
            RiseButton(
                text = cancelLabel,
                onClick = onDismiss,
                shape = PageButtonShape,
                style = RiseButtonStyle.Secondary,
                leadingIcon = painterResource(CoreRes.drawable.ic_back),
            )
        },
        confirmButton = {
            RiseButton(
                text = confirmLabel,
                onClick = onConfirm,
                modifier = Modifier.padding(start = 4.dp),
                shape = PageButtonShape,
                leadingIcon = painterResource(Res.drawable.ic_delete),
            )
        },
    )
}
