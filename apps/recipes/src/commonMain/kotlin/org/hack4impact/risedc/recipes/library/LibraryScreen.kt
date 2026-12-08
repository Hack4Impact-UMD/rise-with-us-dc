package org.hack4impact.risedc.recipes.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import org.hack4impact.risedc.core.ui.components.PictureCardItem
import org.hack4impact.risedc.core.ui.components.PictureCardList
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.RecipesTab
import org.hack4impact.risedc.recipes.navigation.backFrom
import org.hack4impact.risedc.recipes.navigation.ifResumed
import org.hack4impact.risedc.recipes.navigation.navBarFor
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.recipe_loading
import org.hack4impact.risedc.recipes.resources.recipes_empty
import org.hack4impact.risedc.recipes.resources.recipes_load_failed
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.hack4impact.risedc.recipes.ui.PageMargin
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The Recipes list ([RecipesRoute.Library]). Tapping a card opens its checklist; taps go through [ifResumed]. */
fun NavGraphBuilder.libraryScreen(navController: NavController) {
    val navBar = navController.navBarFor(RecipesTab.Recipes)
    composable<RecipesRoute.Library> { entry ->
        val viewModel = koinViewModel<LibraryViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LibraryScreen(
            state = state,
            onBack = navController.backFrom(entry),
            onOpen = { recipeId -> entry.ifResumed { navController.navigate(RecipesRoute.GetReady(recipeId)) } },
            navBar = navBar,
        )
    }
}

/**
 * Recipes (Figma 1:68 phone, 113:1263 tablet): Back, the chef hat and "Recipes", then a large picture
 * card per recipe (its dish sticker above the title), one column on phones and a grid on tablets.
 */
@Composable
fun LibraryScreen(
    state: LibraryState,
    onBack: () -> Unit,
    onOpen: (recipeId: String) -> Unit,
    navBar: @Composable () -> Unit,
) {
    PageScaffold(
        title = stringResource(Res.string.recipes_title),
        titleIcon = painterResource(Res.drawable.ic_chef_hat),
        sectionIcon = null,
        sectionTitle = null,
        onBack = onBack,
        primaryButton = null,
        navBar = navBar,
    ) {
        when {
            state.loading -> {
                val loading = stringResource(Res.string.recipe_loading)
                Box(Modifier.fillMaxWidth().padding(PageMargin), contentAlignment = Alignment.TopCenter) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }
            state.failed || state.recipes.isEmpty() -> Text(
                text = stringResource(if (state.failed) Res.string.recipes_load_failed else Res.string.recipes_empty),
                modifier = Modifier.padding(PageMargin),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            else -> {
                val cards = remember(state.recipes) {
                    state.recipes.map { PictureCardItem(id = it.id, label = it.title, stickerId = it.imageId) }
                }
                PictureCardList(
                    items = cards,
                    onItemClick = { onOpen(it.id) },
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    contentPadding = PaddingValues(start = PageMargin, end = PageMargin, top = 16.dp, bottom = 24.dp),
                )
            }
        }
    }
}
