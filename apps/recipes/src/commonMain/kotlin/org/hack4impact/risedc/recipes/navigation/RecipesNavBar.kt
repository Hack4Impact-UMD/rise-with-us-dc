package org.hack4impact.risedc.recipes.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_camera
import org.hack4impact.risedc.recipes.resources.ic_cart
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.nav_groceries
import org.hack4impact.risedc.recipes.resources.nav_recipes
import org.hack4impact.risedc.recipes.resources.nav_snap
import org.hack4impact.risedc.recipes.ui.isTabletWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The three tabs of [RecipesNavBar]. */
enum class RecipesTab { Snap, Recipes, Groceries }

/**
 * The camera / chef hat / cart bar (Figma "Nav Bar" 106:838): a white bar with a top shadow and
 * three 36dp icons, each a 48dp+ button read as "Take a photo", "Recipes", "Groceries". On a tablet
 * ([isTabletWidth]) it is a rail down the left side instead (Figma 113:1563), with bigger buttons.
 *
 * Give it to a page as its `navBar`; [NavBarLayout][org.hack4impact.risedc.recipes.ui.NavBarLayout] puts it at the
 * bottom or the side. Get it from [navBarFor], which wires the tabs ([onRecipesTab]) and leaves the camera out
 * ([showSnap] false) where Snap & Cook can't work.
 */
@Composable
fun RecipesNavBar(
    selected: RecipesTab?,
    onTab: (RecipesTab) -> Unit,
    showSnap: Boolean,
    modifier: Modifier = Modifier,
) {
    val tabs = RecipesTab.entries.filter { showSnap || it != RecipesTab.Snap }
    val rail = isTabletWidth()
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        if (rail) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                    )
                    // Three buttons fit a phone on its side, but not every split-screen window.
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { NavItems(tabs, selected, onTab, buttonSize = 72.dp, iconSize = 44.dp) }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(vertical = 14.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) { NavItems(tabs, selected, onTab, buttonSize = 56.dp, iconSize = 36.dp) }
        }
    }
}

/** The tabs, in the same order on the bar and the rail. */
@Composable
private fun NavItems(
    tabs: List<RecipesTab>,
    selected: RecipesTab?,
    onTab: (RecipesTab) -> Unit,
    buttonSize: Dp,
    iconSize: Dp,
) {
    tabs.forEach { tab ->
        val (icon, label) = when (tab) {
            RecipesTab.Snap -> Res.drawable.ic_camera to Res.string.nav_snap
            RecipesTab.Recipes -> Res.drawable.ic_chef_hat to Res.string.nav_recipes
            RecipesTab.Groceries -> Res.drawable.ic_cart to Res.string.nav_groceries
        }
        NavItem(painterResource(icon), stringResource(label), selected == tab, buttonSize, iconSize) { onTab(tab) }
    }
}

@Composable
private fun NavItem(
    icon: Painter,
    label: String,
    selected: Boolean,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(buttonSize)
            .semantics {
                contentDescription = label
                this.selected = selected
                role = Role.Tab
            },
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Every nav-bar tab. Leaving a tab drops its screens; nothing is saved or restored. The one exception is [keepSnap]
 * (Snap has unsaved recipes): the tab opens above an open Snap, so its recipes aren't lost.
 */
fun NavController.navigateToTab(route: RecipesRoute, keepSnap: Boolean = false) = navigate(route) {
    if (keepSnap && runCatching { getBackStackEntry<RecipesRoute.Snap>() }.isSuccess) {
        popUpTo<RecipesRoute.Snap> { inclusive = false }
    } else {
        popUpTo<RecipesRoute.Home> { inclusive = false }
    }
    launchSingleTop = true
    // No saveState/restoreState on purpose: a half-made grocery draft must not reappear later.
}

/**
 * What a tab tap does. The camera goes back to an open Snap (keeping its recipes) and the cart to an open
 * Groceries Home (keeping its meal ticks) if there is one, dropping whatever was above it. With [keepSnap], Recipes
 * and Groceries open above an open Snap (see [navigateToTab]), so Back from them, like the camera, returns to it.
 */
fun NavController.onRecipesTab(tab: RecipesTab, keepSnap: Boolean) {
    when (tab) {
        // Back to an open Snap as it is (its results, or the save question); a fresh one otherwise.
        RecipesTab.Snap -> when {
            currentBackStackEntry?.destination?.hasRoute<RecipesRoute.Snap>() == true -> Unit
            popBackStack<RecipesRoute.Snap>(inclusive = false) -> Unit
            else -> navigateToTab(RecipesRoute.Snap)
        }
        RecipesTab.Recipes -> navigateToTab(RecipesRoute.Library, keepSnap)
        RecipesTab.Groceries -> when {
            currentBackStackEntry?.destination?.hasRoute<RecipesRoute.GroceriesHome>() == true -> Unit
            popBackStack<RecipesRoute.GroceriesHome>(inclusive = false) -> Unit
            else -> navigateToTab(RecipesRoute.GroceriesHome, keepSnap)
        }
    }
}
