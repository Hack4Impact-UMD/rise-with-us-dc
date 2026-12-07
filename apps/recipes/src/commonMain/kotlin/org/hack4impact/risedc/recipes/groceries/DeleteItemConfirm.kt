package org.hack4impact.risedc.recipes.groceries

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
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.ic_back
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_cancel
import org.hack4impact.risedc.recipes.resources.groceries_delete
import org.hack4impact.risedc.recipes.resources.groceries_delete_question
import org.hack4impact.risedc.recipes.resources.groceries_delete_title
import org.hack4impact.risedc.recipes.resources.ic_delete
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/**
 * Groceries screen 5 (Figma 278:1514): "Are you sure you want to delete Bread?" with the item's
 * picture, Cancel on the left and Delete on the right. Tapping outside or Back counts as Cancel.
 * Shows nothing when [item] is null. Screens 2 and 4 both go through this one composable, so
 * switching to an in-place confirm (decision 4) changes one file.
 */
@Composable
fun DeleteItemConfirm(item: GroceryItem?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    if (item == null) return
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
                Text(
                    stringResource(Res.string.groceries_delete_title),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(Res.string.groceries_delete_question, item.name),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
                StickerImage(
                    imageId = item.imageId,
                    contentDescription = null, // the question names it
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
                text = stringResource(Res.string.groceries_cancel),
                onClick = onDismiss,
                shape = GroceriesButtonShape,
                style = RiseButtonStyle.Secondary,
                leadingIcon = painterResource(CoreRes.drawable.ic_back),
            )
        },
        confirmButton = {
            RiseButton(
                text = stringResource(Res.string.groceries_delete),
                onClick = onConfirm,
                modifier = Modifier.padding(start = 4.dp),
                shape = GroceriesButtonShape,
                leadingIcon = painterResource(Res.drawable.ic_delete),
            )
        },
    )
}
