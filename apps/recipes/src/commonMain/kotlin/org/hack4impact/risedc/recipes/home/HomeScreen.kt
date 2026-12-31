package org.hack4impact.risedc.recipes.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.BrandHeader
import org.hack4impact.risedc.core.ui.components.PictureCard
import org.hack4impact.risedc.core.ui.components.PictureCardSize
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_add_circle
import org.hack4impact.risedc.core.ui.resources.ic_settings
import org.hack4impact.risedc.core.ui.resources.rise_logo
import org.hack4impact.risedc.recipes.resources.add_recipe_title
import org.hack4impact.risedc.recipes.resources.groceries_title
import org.hack4impact.risedc.recipes.resources.home_app_name
import org.hack4impact.risedc.recipes.resources.home_create_recipe
import org.hack4impact.risedc.recipes.resources.home_groceries
import org.hack4impact.risedc.recipes.resources.home_recipes
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.hack4impact.risedc.recipes.resources.settings_title
import org.hack4impact.risedc.recipes.resources.snap_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.recipes.resources.Res as RecipesRes

private const val TABLET_BAND_FRACTION = 0.33f

// The card pictures are exported at 960 x 420, Figma's 320 x 140 phone picture area at 3x.
// Phone and stacked tablet cards show them uncropped.
private const val CARD_PICTURE_ASPECT_RATIO = 320f / 140f

// Tablet ratios are our own: Figma's tablet Home Page (77:343) still has placeholder pictures.
// Pictures are centre-cropped to fit. Revisit once that frame has real pictures.
private const val TABLET_HERO_CARD_ASPECT_RATIO = 2.6f
private const val TABLET_PAIR_CARD_ASPECT_RATIO = 1.35f

private val TabletWidthBreakpoint = 600.dp
private val MinTabletBandWidth = 220.dp
private val MaxTabletBandWidth = 340.dp

// Side-by-side cards need this much pane width per unit of font scale (360dp at 100%, 720dp at 200%).
private val MinSideBySideWidthPerFontScale = 360.dp
private val HomeButtonShape = RoundedCornerShape(8.dp)

@Composable
fun HomeScreen(
    onCreateRecipeClick: () -> Unit,
    onRecipesClick: () -> Unit,
    onGroceriesClick: () -> Unit,
    onAddRecipeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    /** False where Snap & Cook can't work: the Create Recipe card is left out. */
    showCreateRecipe: Boolean,
    modifier: Modifier = Modifier,
) {
    val logo = painterResource(Res.drawable.rise_logo)
    val addIcon = painterResource(Res.drawable.ic_add_circle)
    val settingsIcon = painterResource(Res.drawable.ic_settings)
    val pictures = HomePictures(
        createRecipe = painterResource(RecipesRes.drawable.home_create_recipe),
        recipes = painterResource(RecipesRes.drawable.home_recipes),
        groceries = painterResource(RecipesRes.drawable.home_groceries),
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth < TabletWidthBreakpoint) {
                HomePhoneLayout(
                    logo = logo,
                    addIcon = addIcon,
                    settingsIcon = settingsIcon,
                    pictures = pictures,
                    onCreateRecipeClick = onCreateRecipeClick,
                    onRecipesClick = onRecipesClick,
                    onGroceriesClick = onGroceriesClick,
                    onAddRecipeClick = onAddRecipeClick,
                    onSettingsClick = onSettingsClick,
                    showCreateRecipe = showCreateRecipe,
                    minHeight = maxHeight,
                )
            } else {
                val bandWidth = (maxWidth * TABLET_BAND_FRACTION).coerceIn(
                    MinTabletBandWidth,
                    MaxTabletBandWidth,
                )
                HomeTabletLayout(
                    logo = logo,
                    addIcon = addIcon,
                    settingsIcon = settingsIcon,
                    pictures = pictures,
                    onCreateRecipeClick = onCreateRecipeClick,
                    onRecipesClick = onRecipesClick,
                    onGroceriesClick = onGroceriesClick,
                    onAddRecipeClick = onAddRecipeClick,
                    onSettingsClick = onSettingsClick,
                    showCreateRecipe = showCreateRecipe,
                    bandWidth = bandWidth,
                    minHeight = maxHeight,
                )
            }
        }
    }
}

/** The three Figma card illustrations. */
@Immutable
private data class HomePictures(val createRecipe: Painter, val recipes: Painter, val groceries: Painter)

@Composable
private fun HomePhoneLayout(
    logo: Painter,
    addIcon: Painter,
    settingsIcon: Painter,
    pictures: HomePictures,
    onCreateRecipeClick: () -> Unit,
    onRecipesClick: () -> Unit,
    onGroceriesClick: () -> Unit,
    onAddRecipeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    showCreateRecipe: Boolean,
    minHeight: Dp,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .heightIn(min = minHeight)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BrandHeader(
            logo = logo,
            appName = stringResource(RecipesRes.string.home_app_name),
            contentColor = colors.primary,
            logoHeight = 60.dp,
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showCreateRecipe) {
                PictureCard(
                    label = stringResource(RecipesRes.string.snap_title),
                    painter = pictures.createRecipe,
                    onClick = onCreateRecipeClick,
                    modifier = Modifier.fillMaxWidth(),
                    size = PictureCardSize.Compact,
                    imageAspectRatio = CARD_PICTURE_ASPECT_RATIO,
                )
            }
            PictureCard(
                label = stringResource(RecipesRes.string.recipes_title),
                painter = pictures.recipes,
                onClick = onRecipesClick,
                modifier = Modifier.fillMaxWidth(),
                size = PictureCardSize.Compact,
                imageAspectRatio = CARD_PICTURE_ASPECT_RATIO,
            )
            PictureCard(
                label = stringResource(RecipesRes.string.groceries_title),
                painter = pictures.groceries,
                onClick = onGroceriesClick,
                modifier = Modifier.fillMaxWidth(),
                size = PictureCardSize.Compact,
                imageAspectRatio = CARD_PICTURE_ASPECT_RATIO,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RiseButton(
                text = stringResource(RecipesRes.string.add_recipe_title),
                onClick = onAddRecipeClick,
                modifier = Modifier.fillMaxWidth(),
                shape = HomeButtonShape,
                leadingIcon = addIcon,
            )
            RiseButton(
                text = stringResource(RecipesRes.string.settings_title),
                onClick = onSettingsClick,
                modifier = Modifier.fillMaxWidth(),
                shape = HomeButtonShape,
                leadingIcon = settingsIcon,
            )
        }
    }
}

@Composable
private fun HomeTabletLayout(
    logo: Painter,
    addIcon: Painter,
    settingsIcon: Painter,
    pictures: HomePictures,
    onCreateRecipeClick: () -> Unit,
    onRecipesClick: () -> Unit,
    onGroceriesClick: () -> Unit,
    onAddRecipeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    showCreateRecipe: Boolean,
    bandWidth: Dp,
    minHeight: Dp,
) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale

    Row(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(bandWidth)
                .fillMaxHeight()
                .background(colors.primary)
                .verticalScroll(rememberScrollState())
                .heightIn(min = minHeight)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                )
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            BrandHeader(
                logo = logo,
                appName = stringResource(RecipesRes.string.home_app_name),
                contentColor = colors.onPrimary,
                logoBadgeColor = colors.surface,
                logoHeight = 64.dp,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RiseButton(
                    text = stringResource(RecipesRes.string.add_recipe_title),
                    leadingIcon = addIcon,
                    onClick = onAddRecipeClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = HomeButtonShape,
                    style = RiseButtonStyle.OnColor,
                )
                RiseButton(
                    text = stringResource(RecipesRes.string.settings_title),
                    leadingIcon = settingsIcon,
                    onClick = onSettingsClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = HomeButtonShape,
                    style = RiseButtonStyle.OnColor,
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val stackBottomCards = maxWidth < MinSideBySideWidthPerFontScale * fontScale

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minHeight)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End),
                    )
                    .padding(horizontal = 32.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                if (showCreateRecipe) {
                    PictureCard(
                        label = stringResource(RecipesRes.string.snap_title),
                        painter = pictures.createRecipe,
                        onClick = onCreateRecipeClick,
                        modifier = Modifier.fillMaxWidth(),
                        size = PictureCardSize.Large,
                        imageAspectRatio = if (stackBottomCards) {
                            CARD_PICTURE_ASPECT_RATIO
                        } else {
                            TABLET_HERO_CARD_ASPECT_RATIO
                        },
                    )
                }

                if (stackBottomCards) {
                    PictureCard(
                        label = stringResource(RecipesRes.string.recipes_title),
                        painter = pictures.recipes,
                        onClick = onRecipesClick,
                        modifier = Modifier.fillMaxWidth(),
                        size = PictureCardSize.Large,
                        imageAspectRatio = CARD_PICTURE_ASPECT_RATIO,
                    )
                    PictureCard(
                        label = stringResource(RecipesRes.string.groceries_title),
                        painter = pictures.groceries,
                        onClick = onGroceriesClick,
                        modifier = Modifier.fillMaxWidth(),
                        size = PictureCardSize.Large,
                        imageAspectRatio = CARD_PICTURE_ASPECT_RATIO,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        PictureCard(
                            label = stringResource(RecipesRes.string.recipes_title),
                            painter = pictures.recipes,
                            onClick = onRecipesClick,
                            modifier = Modifier.weight(1f),
                            size = PictureCardSize.Large,
                            imageAspectRatio = TABLET_PAIR_CARD_ASPECT_RATIO,
                        )
                        PictureCard(
                            label = stringResource(RecipesRes.string.groceries_title),
                            painter = pictures.groceries,
                            onClick = onGroceriesClick,
                            modifier = Modifier.weight(1f),
                            size = PictureCardSize.Large,
                            imageAspectRatio = TABLET_PAIR_CARD_ASPECT_RATIO,
                        )
                    }
                }
            }
        }
    }
}
