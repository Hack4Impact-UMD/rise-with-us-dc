package org.hack4impact.risedc.recipes.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController

/** Runs [block] only while this screen is the resumed top of the stack; a tap during a transition is dropped. */
internal inline fun NavBackStackEntry.ifResumed(block: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) block()
}

/** A screen's Back: pops [entry], through [ifResumed], so a double tap can't pop twice. */
internal fun NavController.backFrom(entry: NavBackStackEntry): () -> Unit = { entry.ifResumed { popBackStack() } }

/** The nav bar for a graph's screens, with [selected] highlighted (null: none, as on Settings). */
internal fun NavController.navBarFor(selected: RecipesTab?): @Composable () -> Unit = {
    RecipesNavBar(selected = selected, onTab = ::onRecipesTab)
}
