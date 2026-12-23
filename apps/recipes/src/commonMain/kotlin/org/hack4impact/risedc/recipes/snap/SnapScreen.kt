package org.hack4impact.risedc.recipes.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.ui.components.PictureCardItem
import org.hack4impact.risedc.core.ui.components.PictureCardList
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_camera
import org.hack4impact.risedc.recipes.resources.ic_chef_hat
import org.hack4impact.risedc.recipes.resources.snap_body
import org.hack4impact.risedc.recipes.resources.snap_err_broken
import org.hack4impact.risedc.recipes.resources.snap_err_busy
import org.hack4impact.risedc.recipes.resources.snap_err_camera
import org.hack4impact.risedc.recipes.resources.snap_err_limit
import org.hack4impact.risedc.recipes.resources.snap_err_no_camera
import org.hack4impact.risedc.recipes.resources.snap_err_no_food
import org.hack4impact.risedc.recipes.resources.snap_err_no_recipe
import org.hack4impact.risedc.recipes.resources.snap_err_off
import org.hack4impact.risedc.recipes.resources.snap_err_offline
import org.hack4impact.risedc.recipes.resources.snap_err_slow
import org.hack4impact.risedc.recipes.resources.snap_err_turned_off
import org.hack4impact.risedc.recipes.resources.snap_go_recipes
import org.hack4impact.risedc.recipes.resources.snap_heading
import org.hack4impact.risedc.recipes.resources.snap_pick
import org.hack4impact.risedc.recipes.resources.snap_save_no
import org.hack4impact.risedc.recipes.resources.snap_save_question
import org.hack4impact.risedc.recipes.resources.snap_save_where
import org.hack4impact.risedc.recipes.resources.snap_save_yes
import org.hack4impact.risedc.recipes.resources.snap_take_another
import org.hack4impact.risedc.recipes.resources.snap_take_photo
import org.hack4impact.risedc.recipes.resources.snap_title
import org.hack4impact.risedc.recipes.resources.snap_try_again
import org.hack4impact.risedc.recipes.resources.snap_working
import org.hack4impact.risedc.recipes.ui.FlowButton
import org.hack4impact.risedc.recipes.ui.PageMargin
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What the Snap screen's buttons do. */
class SnapActions(
    /** Opens the camera (Take Photo, Take Another Photo, Try Again after the camera failed). */
    val onTakePhoto: () -> Unit,
    /** Try Again with the same photo. */
    val onTryAgain: () -> Unit,
    val onOpen: (recipeId: String) -> Unit,
    val onSave: () -> Unit,
    val onDontSave: () -> Unit,
    /** Go to Recipes, after a final error. */
    val onGoToRecipes: () -> Unit,
    val onBack: () -> Unit,
)

/**
 * Snap & Cook's screen ([org.hack4impact.risedc.recipes.navigation.RecipesRoute.Snap]): "Create Recipe" with the
 * camera, in the shared page layout. One state at a time (plan §4): Take Photo; a cooking animation while Gemini
 * works; one message with one button; the recipes as picture cards; after Finish, Save this recipe? Figma has no
 * frames for these yet (gaps G1-G9), so they're built from the pieces it has. Nothing here reads aloud on its own
 * (rule 2); the working message and errors are announced to screen readers.
 */
@Composable
fun SnapScreen(state: SnapState, actions: SnapActions, navBar: @Composable () -> Unit) {
    val camera = painterResource(Res.drawable.ic_camera)
    val chefHat = painterResource(Res.drawable.ic_chef_hat)
    val (sectionIcon, sectionTitle) = when (state) {
        SnapState.Ready -> camera to stringResource(Res.string.snap_heading)
        is SnapState.Results -> chefHat to stringResource(Res.string.snap_pick)
        is SnapState.AskSave -> chefHat to stringResource(Res.string.snap_save_question)
        SnapState.Loading, SnapState.Working, is SnapState.Error -> null to null
    }
    PageScaffold(
        title = stringResource(Res.string.snap_title),
        titleIcon = camera,
        sectionIcon = sectionIcon,
        sectionTitle = sectionTitle,
        onBack = actions.onBack,
        primaryButton = primaryButton(state, actions),
        navBar = navBar,
    ) {
        when (state) {
            // Only the title and Back: too short for a message, which a screen reader would start reading.
            SnapState.Loading -> Unit
            SnapState.Ready -> Message(stringResource(Res.string.snap_body), announce = false)
            SnapState.Working -> Working()
            is SnapState.Error -> Message(stringResource(state.error.message), announce = true, details = state.details)
            is SnapState.Results -> RecipeCards(state.recipes, onOpen = actions.onOpen)
            is SnapState.AskSave -> AskSaveContent(state.recipe)
        }
    }
}

/** The pinned button(s) for [state]; none while working. */
private fun primaryButton(state: SnapState, actions: SnapActions): (@Composable () -> Unit)? = when (state) {
    SnapState.Ready -> {
        {
            FlowButton(
                text = stringResource(Res.string.snap_take_photo),
                onClick = actions.onTakePhoto,
                leadingIcon = painterResource(Res.drawable.ic_camera),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    SnapState.Loading, SnapState.Working -> null
    is SnapState.Error -> {
        {
            val (label, onClick) = when (state.error.action) {
                SnapError.Action.TakeAnotherPhoto -> Res.string.snap_take_another to actions.onTakePhoto
                SnapError.Action.TryAgain -> Res.string.snap_try_again to actions.onTryAgain
                SnapError.Action.OpenCamera -> Res.string.snap_try_again to actions.onTakePhoto
                SnapError.Action.GoToRecipes -> Res.string.snap_go_recipes to actions.onGoToRecipes
            }
            FlowButton(text = stringResource(label), onClick = onClick, modifier = Modifier.fillMaxWidth())
        }
    }
    is SnapState.Results -> {
        {
            FlowButton(
                text = stringResource(Res.string.snap_take_another),
                onClick = actions.onTakePhoto,
                leadingIcon = painterResource(Res.drawable.ic_camera),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    is SnapState.AskSave -> {
        {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowButton(
                    text = stringResource(Res.string.snap_save_yes),
                    onClick = actions.onSave,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowButton(
                    text = stringResource(Res.string.snap_save_no),
                    onClick = actions.onDontSave,
                    style = RiseButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The message for each error (plan §5). */
private val SnapError.message: StringResource
    get() = when (this) {
        SnapError.NoFood -> Res.string.snap_err_no_food
        SnapError.NoRecipe -> Res.string.snap_err_no_recipe
        SnapError.TooSlow -> Res.string.snap_err_slow
        SnapError.NoInternet -> Res.string.snap_err_offline
        SnapError.Busy, SnapError.TooMany -> Res.string.snap_err_busy
        SnapError.Broken -> Res.string.snap_err_broken
        SnapError.DailyLimit -> Res.string.snap_err_limit
        SnapError.Off -> Res.string.snap_err_off
        SnapError.TurnedOff -> Res.string.snap_err_turned_off
        SnapError.NoCamera -> Res.string.snap_err_no_camera
        SnapError.CameraFailed -> Res.string.snap_err_camera
    }

/** [details]: debug builds only, Gemini's full output under the message, selectable for copying. */
@Composable
private fun Message(text: String, announce: Boolean, details: String? = null) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PageMargin)) {
        Spacer(Modifier.height(16.dp))
        Text(
            text,
            modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (details != null) {
            Spacer(Modifier.height(24.dp))
            Text(
                "Debug build: full output",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    details,
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Working() {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PageMargin),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        // Decoration: the message says what is happening.
        CookingAnimation()
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(Res.string.snap_working),
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** One picture card per recipe (title only, as in Figma: D5), the same cards as the Recipes list. */
@Composable
private fun RecipeCards(recipes: List<Recipe>, onOpen: (String) -> Unit) {
    val cards = remember(recipes) { recipes.map { it.toCard() } }
    PictureCardList(
        items = cards,
        onItemClick = { onOpen(it.id) },
        modifier = Modifier.verticalScroll(rememberScrollState()),
        contentPadding = PaddingValues(start = PageMargin, end = PageMargin, top = 0.dp, bottom = 24.dp),
    )
}

/** The finished recipe on its own, not tappable, and where a saved recipe goes. */
@Composable
private fun AskSaveContent(recipe: Recipe) {
    val card = remember(recipe) { listOf(recipe.toCard()) }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        PictureCardList(
            items = card,
            // Only shows which recipe: not a button, not focusable, read as its title.
            onItemClick = null,
            modifier = Modifier.clearAndSetSemantics { contentDescription = recipe.title },
            contentPadding = PaddingValues(start = PageMargin, end = PageMargin, top = 0.dp, bottom = 16.dp),
        )
        Text(
            stringResource(Res.string.snap_save_where),
            modifier = Modifier.padding(horizontal = PageMargin).padding(bottom = 24.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun Recipe.toCard() = PictureCardItem(id = id, label = title, stickerId = imageId)
