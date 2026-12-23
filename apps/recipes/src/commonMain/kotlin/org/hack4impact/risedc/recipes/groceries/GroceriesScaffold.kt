package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_title
import org.hack4impact.risedc.recipes.resources.ic_cart
import org.hack4impact.risedc.recipes.ui.PageButtonShape
import org.hack4impact.risedc.recipes.ui.PageMargin
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.hack4impact.risedc.recipes.ui.WidePageMaxWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Side margin of the groceries screens (Figma: 28dp on a 375dp phone). */
internal val GroceriesMargin = PageMargin

/** Widest the content grows on a tablet: room for a second column of cards or more tiles in a row. */
internal val GroceriesMaxWidth = WidePageMaxWidth

/** Figma's buttons are 4dp-rounded rectangles, not pills. */
internal val GroceriesButtonShape = PageButtonShape

/**
 * The layout shared by Groceries screens 1, 2 and 4 (design rule 1): the shared [PageScaffold] with the
 * cart icon and the "Groceries" title; [top] (screen 1's Use Last-Made List); a section heading; the
 * content, which scrolls itself; a full-width [primaryButton] pinned above the [navBar].
 */
@Composable
fun GroceriesScaffold(
    sectionIcon: Painter,
    sectionTitle: String,
    onBack: () -> Unit,
    primaryButton: @Composable () -> Unit,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    PageScaffold(
        title = stringResource(Res.string.groceries_title),
        titleIcon = painterResource(Res.drawable.ic_cart),
        sectionIcon = sectionIcon,
        sectionTitle = sectionTitle,
        onBack = onBack,
        primaryButton = primaryButton,
        navBar = navBar,
        modifier = modifier,
        maxWidth = GroceriesMaxWidth,
        top = top,
        content = content,
    )
}

/** Padding for a groceries screen's scrolling content. */
internal val GroceriesContentPadding = PaddingValues(start = GroceriesMargin, end = GroceriesMargin, bottom = 8.dp)

/** A full-width pinned groceries button (Figma "Button Primary"). */
@Composable
internal fun GroceriesButton(
    text: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: RiseButtonStyle = RiseButtonStyle.Primary,
) {
    RiseButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        shape = GroceriesButtonShape,
        style = style,
        leadingIcon = icon,
    )
}
