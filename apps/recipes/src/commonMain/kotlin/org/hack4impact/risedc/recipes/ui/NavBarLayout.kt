package org.hack4impact.risedc.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Width at which a window leaves the Compact size class (Material: 600dp), as on Home. */
private val TabletWidth = 600.dp

/** Smallest picture tile on a phone (two in a row) and, bigger to see and to tap, on a tablet. */
private val PhoneTileWidth = 140.dp
private val TabletTileWidth = 180.dp

/** True on a window as wide as a tablet's; so also on a phone on its side, which has no height to spare for a bar. */
@Composable
internal fun isTabletWidth(): Boolean =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= TabletWidth

/** The smallest tile for this window's picture grids. */
@Composable
internal fun pageTileWidth(): Dp = if (isTabletWidth()) TabletTileWidth else PhoneTileWidth

/**
 * A screen with the nav bar: under [content] on a phone, or as a rail before it on a tablet ([isTabletWidth]; the bar
 * itself, `RecipesNavBar`, asks the same question). [content] gets the rest of the window, clear of the system's
 * navigation bar.
 *
 * One layout for both, so turning or resizing the window moves things without rebuilding [content] (which would lose
 * its scroll position and the focused text field).
 */
@Composable
internal fun NavBarLayout(
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val rail = isTabletWidth()
    val systemBar = WindowInsets.navigationBars
    val contentInsets = if (rail) {
        // The rail has already moved the content clear of the starting edge.
        Modifier
            .consumeWindowInsets(systemBar.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start))
            .windowInsetsPadding(systemBar.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
    } else {
        Modifier.consumeWindowInsets(systemBar.only(WindowInsetsSides.Bottom))
    }
    Layout(
        contents = listOf({ Box(contentInsets, content = content) }, navBar),
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
    ) { (contentMeasurables, navMeasurables), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val nav = navMeasurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val navWidth = if (rail) nav.maxOfOrNull { it.width } ?: 0 else 0
        val navHeight = if (rail) 0 else nav.maxOfOrNull { it.height } ?: 0
        val room = Constraints.fixed((width - navWidth).coerceAtLeast(0), (height - navHeight).coerceAtLeast(0))
        val page = contentMeasurables.map { it.measure(room) }
        layout(width, height) {
            page.forEach { it.placeRelative(navWidth, 0) }
            // After the content, so its shadow falls on it.
            nav.forEach { it.placeRelative(0, height - it.height) }
        }
    }
}
