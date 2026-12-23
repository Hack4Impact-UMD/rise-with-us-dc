package org.hack4impact.risedc.recipes.recipe

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.data.model.Recipe
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.back
import org.hack4impact.risedc.recipes.resources.ic_clock
import org.hack4impact.risedc.recipes.resources.ic_fork_plate
import org.hack4impact.risedc.recipes.resources.ic_people
import org.hack4impact.risedc.recipes.resources.recipe_loading
import org.hack4impact.risedc.recipes.resources.recipe_minutes
import org.hack4impact.risedc.recipes.resources.recipe_missing
import org.hack4impact.risedc.recipes.resources.recipe_servings
import org.hack4impact.risedc.recipes.ui.NavBarLayout
import org.hack4impact.risedc.recipes.ui.PageMaxWidth
import org.hack4impact.risedc.recipes.ui.mealTypeLabel
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Figma: the band shows 156dp below the status bar before the sheet starts. */
private val BandHeight = 156.dp

/** Figma: the sheet's top corners. */
private val SheetShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)

/** Figma "image 14": the dish picture, 28dp below the status bar, overlapping the sheet by 32dp. */
private val DishPictureTop = 28.dp
private val DishPictureWidth = 157.dp
private val DishPictureHeight = 160.dp

/** Figma's side margin on the sheet. */
internal val RecipePageMargin = 28.dp

/**
 * The recipe pages (Figma Checklist 15:434 and Recipe 138:397): an orange band under the status bar
 * with the back button and the dish picture, which overlaps a white sheet with 12dp corners. The sheet
 * holds the title (Lexend Bold 36, primary, centered), the time / servings / meal type row and
 * [content]. The band, picture and sheet scroll together; [bottomBar] (if any) stays at
 * the bottom and [navBar] where [NavBarLayout] puts it.
 *
 * With [openAtContent], the page opens scrolled so [content] starts at the top of the screen: the band, title
 * and facts above it are the same on every step, so each step opens on its own dots, warnings and instruction.
 * Only the first time: coming back to the page keeps where it was scrolled to.
 */
@Composable
internal fun RecipePage(
    recipe: Recipe,
    onBack: () -> Unit,
    navBar: @Composable () -> Unit,
    openAtContent: Boolean = false,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    var scrolled by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var contentStart by remember { mutableStateOf<LayoutCoordinates?>(null) }
    if (openAtContent) {
        var opened by rememberSaveable { mutableStateOf(false) }
        val statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current)
        LaunchedEffect(scrolled, contentStart) {
            val from = scrolled ?: return@LaunchedEffect
            val to = contentStart ?: return@LaunchedEffect
            if (!opened && from.isAttached && to.isAttached) {
                // Below the status bar's band, which the page scrolls under.
                scrollState.scrollTo((from.localPositionOf(to, Offset.Zero).y - statusBarTop).roundToInt())
                opened = true
            }
        }
    }
    RecipePageFrame(
        imageId = recipe.imageId,
        onBack = onBack,
        navBar = navBar,
        scrollState = scrollState,
        bottomBar = bottomBar,
        onScrolledContentPlaced = { scrolled = it },
    ) {
        Text(
            text = recipe.title,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 45.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        RecipeFacts(recipe)
        Spacer(Modifier.height(20.dp))
        Spacer(Modifier.onGloballyPositioned { contentStart = it })
        content()
        Spacer(Modifier.height(36.dp))
    }
}

/** Centered and no wider than [PageMaxWidth], so text and buttons don't stretch across a tablet. */
private fun Modifier.pageWidth() = wrapContentWidth().widthIn(max = PageMaxWidth).fillMaxWidth()

/** What a recipe page shows while the recipe loads, or when there is no such recipe. */
@Composable
internal fun RecipePageStatus(state: RecipePageState, onBack: () -> Unit, navBar: @Composable () -> Unit) {
    RecipePageFrame(imageId = null, onBack = onBack, navBar = navBar) {
        if (state is RecipePageState.Missing) {
            Text(
                stringResource(Res.string.recipe_missing),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            val loading = stringResource(Res.string.recipe_loading)
            CircularProgressIndicator(
                Modifier.align(Alignment.CenterHorizontally).semantics { this.contentDescription = loading },
            )
        }
    }
}

@Composable
private fun RecipePageFrame(
    imageId: String?,
    onBack: () -> Unit,
    navBar: @Composable () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    bottomBar: (@Composable () -> Unit)? = null,
    onScrolledContentPlaced: (LayoutCoordinates) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavBarLayout(navBar) {
        Column(Modifier.fillMaxSize().background(colors.surface)) {
            Box(
                Modifier.weight(
                    1f,
                ).fillMaxWidth().verticalScroll(scrollState).onGloballyPositioned(onScrolledContentPlaced),
            ) {
                // The band runs on under the sheet's rounded corners.
                Box(Modifier.fillMaxWidth().background(colors.primary).statusBarsPadding().height(BandHeight + 24.dp))
                Column(
                    Modifier
                        .statusBarsPadding()
                        .padding(top = BandHeight)
                        .fillMaxWidth()
                        .clip(SheetShape)
                        .background(colors.surface)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .pageWidth()
                        .padding(start = RecipePageMargin, end = RecipePageMargin, top = 48.dp),
                    content = content,
                )
                if (imageId != null) {
                    StickerImage(
                        imageId = imageId,
                        contentDescription = null, // the title names the dish
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = DishPictureTop)
                            .size(DishPictureWidth, DishPictureHeight),
                    )
                }
                // Figma's 40dp disc sits 28dp in; its 48dp touch target reaches 4dp further.
                BackButton(
                    onClick = onBack,
                    label = stringResource(Res.string.back),
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(start = RecipePageMargin - 4.dp, top = DishPictureTop - 4.dp),
                )
            }
            if (bottomBar != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .pageWidth()
                        .padding(horizontal = RecipePageMargin, vertical = 12.dp),
                ) { bottomBar() }
            }
        }
        // The band's color stays behind the status bar, so scrolled content never runs under its icons.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(colors.primary))
    }
}

/**
 * Figma "Frame 24": time, servings and meal type between two lines, each with a 16dp icon. The
 * numbers and the meal type are highlighted. Figma's highlight is #F08233, 2.6:1 on white, below
 * the 4.5:1 text needs, so it is the primary orange (5.56:1). Wraps at large font sizes.
 */
@Composable
private fun RecipeFacts(recipe: Recipe) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.onSurfaceVariant)
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = 15.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Fact(painterResource(Res.drawable.ic_clock), 16.dp, recipe.minutes, Res.plurals.recipe_minutes)
            Fact(painterResource(Res.drawable.ic_people), 18.dp, recipe.servings, Res.plurals.recipe_servings)
            recipe.mealTypes.firstOrNull()?.let { meal ->
                FactRow(painterResource(Res.drawable.ic_fork_plate), 16.dp) {
                    Text(
                        mealTypeLabel(meal),
                        style = FactStyle(),
                        fontWeight = FontWeight.Medium,
                        color = colors.primary,
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.onSurfaceVariant)
    }
}

/** "5 minutes" with the number highlighted. */
@Composable
private fun Fact(icon: Painter, iconWidth: Dp, count: Int, words: PluralStringResource) {
    val text = pluralStringResource(words, count, count)
    val number = count.toString()
    val start = text.indexOf(number)
    FactRow(icon, iconWidth) {
        Text(
            buildAnnotatedString {
                append(text)
                if (start >= 0) {
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary),
                        start,
                        start + number.length,
                    )
                }
            },
            style = FactStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FactRow(icon: Painter, iconWidth: Dp, text: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(iconWidth, 16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(8.dp))
        text()
    }
}

@Composable
private fun FactStyle() = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp)

/** Figma's section headings ("Ingredients", "Instructions"): Lexend SemiBold 24. */
@Composable
internal fun RecipeSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().semantics { heading() },
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 30.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}
