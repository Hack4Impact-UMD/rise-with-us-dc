package org.hack4impact.risedc.recipes.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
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
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The three tabs of [RecipesNavBar]. */
enum class RecipesTab { Snap, Recipes, Groceries }

/**
 * The camera / chef hat / cart bar (Figma "Nav Bar" 106:838): a white bar with a top shadow and
 * three 36dp icons, each a 48dp+ button read as "Take a photo", "Recipes", "Groceries".
 *
 * SHARED PIECE (task 16 owns the design): this minimal version is the phone bottom bar only; the
 * tablet left rail (Figma 113:1563) is still to do. Get it from [navBarFor], which wires the tabs ([onRecipesTab])
 * and leaves the camera out ([showSnap] false) where Snap & Cook can't work.
 */
@Composable
fun RecipesNavBar(
    selected: RecipesTab?,
    onTab: (RecipesTab) -> Unit,
    showSnap: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 14.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showSnap) {
                NavItem(
                    painterResource(Res.drawable.ic_camera),
                    stringResource(Res.string.nav_snap),
                    selected == RecipesTab.Snap,
                ) {
                    onTab(RecipesTab.Snap)
                }
            }
            NavItem(
                painterResource(Res.drawable.ic_chef_hat),
                stringResource(Res.string.nav_recipes),
                selected == RecipesTab.Recipes,
            ) {
                onTab(RecipesTab.Recipes)
            }
            NavItem(
                painterResource(Res.drawable.ic_cart),
                stringResource(Res.string.nav_groceries),
                selected == RecipesTab.Groceries,
            ) {
                onTab(RecipesTab.Groceries)
            }
        }
    }
}

@Composable
private fun NavItem(icon: Painter, label: String, selected: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(56.dp)
            .semantics {
                contentDescription = label
                this.selected = selected
                role = Role.Tab
            },
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(36.dp),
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
