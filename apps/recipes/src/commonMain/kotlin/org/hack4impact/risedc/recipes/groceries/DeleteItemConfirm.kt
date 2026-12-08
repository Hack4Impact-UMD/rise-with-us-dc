package org.hack4impact.risedc.recipes.groceries

import androidx.compose.runtime.Composable
import org.hack4impact.risedc.core.data.model.GroceryItem
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_cancel
import org.hack4impact.risedc.recipes.resources.groceries_delete
import org.hack4impact.risedc.recipes.resources.groceries_delete_question
import org.hack4impact.risedc.recipes.resources.groceries_delete_title
import org.hack4impact.risedc.recipes.ui.DeleteConfirm
import org.jetbrains.compose.resources.stringResource

/**
 * Groceries screen 5 (Figma 278:1514): "Are you sure you want to delete Bread?" with the item's picture, through the
 * shared [DeleteConfirm]. Shows nothing when [item] is null. Screens 2 and 4 both use it.
 */
@Composable
fun DeleteItemConfirm(item: GroceryItem?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    if (item == null) return
    DeleteConfirm(
        title = stringResource(Res.string.groceries_delete_title),
        message = stringResource(Res.string.groceries_delete_question, item.name),
        imageId = item.imageId,
        confirmLabel = stringResource(Res.string.groceries_delete),
        cancelLabel = stringResource(Res.string.groceries_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
