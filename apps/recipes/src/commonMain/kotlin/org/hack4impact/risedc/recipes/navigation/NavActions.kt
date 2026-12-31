package org.hack4impact.risedc.recipes.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import org.hack4impact.risedc.recipes.snap.GeneratedRecipes
import org.hack4impact.risedc.recipes.snap.SnapAccess
import org.koin.compose.koinInject

/** Runs [block] only while this screen is the resumed top of the stack; a tap during a transition is dropped. */
internal inline fun NavBackStackEntry.ifResumed(block: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) block()
}

/** A screen's Back: pops [entry], through [ifResumed], so a double tap can't pop twice. */
internal fun NavController.backFrom(entry: NavBackStackEntry): () -> Unit = { entry.ifResumed { popBackStack() } }

/**
 * The nav bar for a graph's screens, with [selected] highlighted (null: none, as on Settings). No camera where Snap &
 * Cook can't work ([SnapAccess]). [onLeave] runs when a tab other than [selected] is tapped.
 */
internal fun NavController.navBarFor(selected: RecipesTab?, onLeave: () -> Unit = {}): @Composable () -> Unit = {
    val generated = koinInject<GeneratedRecipes>()
    RecipesNavBar(
        selected = selected,
        onTab = { tab ->
            onRecipesTab(tab, keepSnap = generated.hasUnsaved)
            if (tab != selected) onLeave()
        },
        showSnap = koinInject<SnapAccess>().offered,
    )
}
