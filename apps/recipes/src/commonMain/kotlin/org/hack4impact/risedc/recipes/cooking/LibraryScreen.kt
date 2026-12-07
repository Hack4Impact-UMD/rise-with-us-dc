package org.hack4impact.risedc.recipes.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.BackButtonStyle
import org.hack4impact.risedc.core.ui.components.PictureCardItem
import org.hack4impact.risedc.core.ui.components.PictureCardList
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.recipes_back
import org.hack4impact.risedc.recipes.resources.recipes_empty
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val TabletContentMaxWidth = 960.dp

/**
 * Recipe Library (`Library`) screen matching the Figma "Recipe Home" design:
 * top bar with Back button + orange chef hat + "Recipes" heading, optional "Keep cooking" banner,
 * large tappable recipe picture cards (1 column on phones, grid on tablets), and bottom nav bar.
 */
@Composable
fun LibraryScreen(
    state: LibraryState,
    onBack: () -> Unit,
    onSelectRecipe: (recipeId: String) -> Unit,
    onKeepCooking: (InProgressRecipe) -> Unit,
    onDismissKeepCooking: () -> Unit,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = modifier.fillMaxSize(), color = colors.surface) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LibraryHeader(onBack = onBack)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = TabletContentMaxWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    state.inProgress?.let { active ->
                        KeepCookingBanner(
                            recipeTitle = active.recipe.title,
                            stepNumber = active.stepIndex + 1,
                            totalSteps = active.recipe.steps.size,
                            onResume = { onKeepCooking(active) },
                            onDismiss = onDismissKeepCooking,
                            modifier = Modifier.padding(horizontal = CookingMargin, vertical = 8.dp),
                        )
                    }
                    when {
                        state.loading -> Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                        state.recipes.isEmpty() -> Text(
                            text = stringResource(Res.string.recipes_empty),
                            modifier = Modifier.padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                        )
                        else -> {
                            val cards = state.recipes.map { recipe ->
                                PictureCardItem(
                                    id = recipe.id,
                                    label = recipe.title,
                                    picture = {
                                        RecipeImage(
                                            imageId = recipe.imageId,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize().padding(16.dp),
                                        )
                                    },
                                )
                            }
                            PictureCardList(
                                items = cards,
                                onItemClick = { item -> onSelectRecipe(item.id) },
                                contentPadding = PaddingValues(
                                    horizontal = CookingMargin,
                                    vertical = 12.dp,
                                ),
                                spacing = 20.dp,
                                minCardWidth = 260.dp,
                            )
                        }
                    }
                }
            }
            navBar()
        }
    }
}

@Composable
private fun LibraryHeader(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BackButton(
            onClick = onBack,
            style = BackButtonStyle.OnLight,
            label = stringResource(Res.string.recipes_back),
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
        )
        Row(
            modifier = Modifier
                .padding(horizontal = 72.dp)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_chef_hat),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = colors.primary,
            )
            Text(
                text = stringResource(Res.string.recipes_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
