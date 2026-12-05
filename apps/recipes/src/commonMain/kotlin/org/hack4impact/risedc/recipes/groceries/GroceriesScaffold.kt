package org.hack4impact.risedc.recipes.groceries

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.BackButtonStyle
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.groceries_back
import org.hack4impact.risedc.recipes.resources.groceries_title
import org.hack4impact.risedc.recipes.resources.ic_cart
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Side margin of the groceries screens (Figma: 28dp on a 375dp phone). */
internal val GroceriesMargin = 28.dp

/** Widest the content grows on a tablet, so rows and buttons don't stretch across the screen. */
internal val GroceriesMaxWidth = 720.dp

/** Figma's buttons are 4dp-rounded rectangles, not pills. */
internal val GroceriesButtonShape = RoundedCornerShape(4.dp)

/**
 * The layout shared by Groceries screens 1, 2 and 4 (design rule 1): back button, cart icon and the
 * "Groceries" title; [top] (screen 1's Use Last-Made List); a section heading; the content, which
 * scrolls itself; a full-width [primaryButton] pinned above the [navBar].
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
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().background(colors.surface)) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = GroceriesMaxWidth).fillMaxWidth().weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = GroceriesMargin - 4.dp, end = GroceriesMargin, top = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BackButton(
                        onClick = onBack,
                        style = BackButtonStyle.OnLight,
                        label = stringResource(Res.string.groceries_back),
                    )
                    Icon(
                        painterResource(Res.drawable.ic_cart),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = colors.primary,
                    )
                    Text(
                        text = stringResource(Res.string.groceries_title),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                }
                Column(Modifier.padding(horizontal = GroceriesMargin).padding(top = 16.dp), content = top)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = GroceriesMargin, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        sectionIcon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = colors.onSurface,
                    )
                    Text(
                        text = sectionTitle,
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                Box(Modifier.fillMaxWidth().padding(horizontal = GroceriesMargin, vertical = 16.dp)) { primaryButton() }
            }
        }
        navBar()
    }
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

@Composable
internal fun VerticalGap() = Spacer(Modifier.height(16.dp))
