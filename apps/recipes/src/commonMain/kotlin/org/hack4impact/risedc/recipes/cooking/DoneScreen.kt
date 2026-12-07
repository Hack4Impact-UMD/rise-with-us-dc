package org.hack4impact.risedc.recipes.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.recipes_back_to_recipes
import org.hack4impact.risedc.recipes.resources.recipes_done_subtitle
import org.hack4impact.risedc.recipes.resources.recipes_missing
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Completed recipe (`Done`) screen: shows the completed recipe title, a large dish picture,
 * and one primary button to return to the recipe list (`Library`).
 */
@Composable
fun DoneScreen(
    state: DoneState,
    onBackToRecipes: () -> Unit,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        DoneState.Loading -> Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                navBar()
            }
        }
        DoneState.Missing -> RecipeHeaderScaffold(
            title = stringResource(Res.string.recipes_title),
            imageId = null,
            minutes = null,
            servings = null,
            mealTypes = emptyList(),
            onBack = null,
            showDivider = false,
            modifier = modifier,
            bottomBar = { DoneBottomBar(onBackToRecipes = onBackToRecipes, navBar = navBar) },
        ) {
            Text(
                text = stringResource(Res.string.recipes_missing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        is DoneState.Loaded -> {
            val recipe = state.recipe
            RecipeHeaderScaffold(
                title = recipe.title,
                imageId = null,
                minutes = null,
                servings = null,
                mealTypes = emptyList(),
                onBack = null,
                showDivider = false,
                modifier = modifier,
                bottomBar = { DoneBottomBar(onBackToRecipes = onBackToRecipes, navBar = navBar) },
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    RecipeImage(
                        imageId = recipe.imageId,
                        contentDescription = recipe.title,
                        modifier = Modifier.size(200.dp),
                    )
                    Text(
                        text = stringResource(Res.string.recipes_done_subtitle),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DoneBottomBar(onBackToRecipes: () -> Unit, navBar: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = CookingMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = CookingMargin, vertical = 12.dp),
        ) {
            RiseButton(
                text = stringResource(Res.string.recipes_back_to_recipes),
                onClick = onBackToRecipes,
                modifier = Modifier.fillMaxWidth(),
                shape = CookingButtonShape,
                style = RiseButtonStyle.Primary,
                leadingIcon = painterResource(Res.drawable.ic_chef_hat),
            )
        }
        navBar()
    }
}
