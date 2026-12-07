package org.hack4impact.risedc.recipes.cooking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.BackButtonStyle
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.core.ui.components.StickerImage
import org.hack4impact.risedc.core.ui.resources.ic_back
import org.hack4impact.risedc.core.ui.resources.ic_check
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.ic_clock
import org.hack4impact.risedc.recipes.resources.ic_close
import org.hack4impact.risedc.recipes.resources.ic_forward
import org.hack4impact.risedc.recipes.resources.ic_meal_type
import org.hack4impact.risedc.recipes.resources.ic_pause
import org.hack4impact.risedc.recipes.resources.ic_replay
import org.hack4impact.risedc.recipes.resources.ic_servings
import org.hack4impact.risedc.recipes.resources.ic_volume_up
import org.hack4impact.risedc.recipes.resources.ic_warning
import org.hack4impact.risedc.recipes.resources.ill_step_toast
import org.hack4impact.risedc.recipes.resources.ill_toast_jelly
import org.hack4impact.risedc.recipes.resources.recipes_audio_listen
import org.hack4impact.risedc.recipes.resources.recipes_audio_listen_cd
import org.hack4impact.risedc.recipes.resources.recipes_audio_pause
import org.hack4impact.risedc.recipes.resources.recipes_audio_pause_cd
import org.hack4impact.risedc.recipes.resources.recipes_audio_replay
import org.hack4impact.risedc.recipes.resources.recipes_audio_replay_cd
import org.hack4impact.risedc.recipes.resources.recipes_audio_resume
import org.hack4impact.risedc.recipes.resources.recipes_audio_resume_cd
import org.hack4impact.risedc.recipes.resources.recipes_back
import org.hack4impact.risedc.recipes.resources.recipes_finish
import org.hack4impact.risedc.recipes.resources.recipes_keep_cooking
import org.hack4impact.risedc.recipes.resources.recipes_keep_cooking_dismiss
import org.hack4impact.risedc.recipes.resources.recipes_keep_cooking_step
import org.hack4impact.risedc.recipes.resources.recipes_meal_breakfast
import org.hack4impact.risedc.recipes.resources.recipes_meal_dessert
import org.hack4impact.risedc.recipes.resources.recipes_meal_dinner
import org.hack4impact.risedc.recipes.resources.recipes_meal_lunch
import org.hack4impact.risedc.recipes.resources.recipes_meal_snack
import org.hack4impact.risedc.recipes.resources.recipes_minutes
import org.hack4impact.risedc.recipes.resources.recipes_next
import org.hack4impact.risedc.recipes.resources.recipes_safety_cd
import org.hack4impact.risedc.recipes.resources.recipes_safety_hot
import org.hack4impact.risedc.recipes.resources.recipes_safety_sharp
import org.hack4impact.risedc.recipes.resources.recipes_servings
import org.hack4impact.risedc.recipes.resources.recipes_step_progress
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

internal val CookingMargin = 24.dp
internal val CookingMaxWidth = 720.dp
internal val CookingButtonShape = RoundedCornerShape(8.dp)

private val CompactHeightBreakpoint = 480.dp
private val InactiveStepDotColor = Color(0xFF6B6D78) // 5.1:1 contrast against white text

/**
 * Draws a recipe dish or step illustration, using the exact Figma reference assets where available
 * and falling back to [StickerImage] for all other bundled sticker ids.
 */
@Composable
fun RecipeImage(imageId: String?, contentDescription: String?, modifier: Modifier = Modifier) {
    when (imageId) {
        "D01" -> Image(
            painter = painterResource(Res.drawable.ill_toast_jelly),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
        "STEP12" -> Image(
            painter = painterResource(Res.drawable.ill_step_toast),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
        else -> StickerImage(
            imageId = imageId,
            contentDescription = contentDescription,
            modifier = modifier,
        )
    }
}

/**
 * Shared recipe screen scaffold matching the Figma Checklist and Recipe designs:
 * an orange header band with an overlapping dish illustration, a rounded white content sheet,
 * centered recipe title and metadata, and a pinned [bottomBar].
 */
@Composable
fun RecipeHeaderScaffold(
    title: String,
    imageId: String?,
    minutes: Int?,
    servings: Int?,
    mealTypes: List<MealType>,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxSize().background(colors.surface)) {
        val compact = maxHeight < CompactHeightBreakpoint
        val bandHeight = if (compact) 88.dp else 144.dp
        val sheetOverlap = if (compact) 18.dp else 24.dp
        val dishSize = if (compact) 82.dp else 132.dp
        val dishTopOffset = if (compact) 6.dp else 16.dp
        val dishIntoSheet = if (imageId != null) {
            (dishTopOffset + dishSize - (bandHeight - sheetOverlap)).coerceAtLeast(8.dp)
        } else {
            16.dp
        }

        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    // Orange header band extending behind the status bar
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.primary)
                            .statusBarsPadding()
                            .height(bandHeight),
                    )
                    // White sheet with rounded top corners
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                        Spacer(Modifier.height(bandHeight - sheetOverlap))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = colors.surface,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(
                                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = CookingMaxWidth)
                                        .fillMaxWidth()
                                        .padding(horizontal = CookingMargin),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Spacer(Modifier.height(dishIntoSheet + 12.dp))
                                    Text(
                                        text = title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics { heading() },
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (minutes != null && servings != null) {
                                        Spacer(Modifier.height(10.dp))
                                        RecipeMetadata(
                                            minutes = minutes,
                                            servings = servings,
                                            mealTypes = mealTypes,
                                        )
                                    }
                                    if (showDivider) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(top = 14.dp, bottom = 16.dp),
                                            color = colors.outlineVariant,
                                        )
                                    } else {
                                        Spacer(Modifier.height(16.dp))
                                    }
                                    content()
                                    Spacer(Modifier.height(16.dp))
                                }
                            }
                        }
                    }

                    // Dish illustration overlapping the orange band and white sheet
                    if (imageId != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(top = dishTopOffset),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            RecipeImage(
                                imageId = imageId,
                                contentDescription = null,
                                modifier = Modifier.size(dishSize),
                            )
                        }
                    }

                    if (onBack != null) {
                        BackButton(
                            onClick = onBack,
                            style = BackButtonStyle.OnColor,
                            label = stringResource(Res.string.recipes_back),
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(start = 16.dp, top = 8.dp)
                                .align(Alignment.TopStart),
                        )
                    }
                }
                if (bottomBar == null) {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
            bottomBar?.invoke()
        }
    }
}

/**
 * Displays preparation time, serving count, and meal category in a wrapping row
 * so large font scales and narrow screens never clip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeMetadata(minutes: Int, servings: Int, mealTypes: List<MealType>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val mealLabel = mealTypes.map { mealTypeLabel(it) }.distinct().joinToString(", ")
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MetadataChip(
            icon = painterResource(Res.drawable.ic_clock),
            text = pluralStringResource(Res.plurals.recipes_minutes, minutes, minutes),
            textColor = colors.onSurfaceVariant,
        )
        MetadataChip(
            icon = painterResource(Res.drawable.ic_servings),
            text = pluralStringResource(Res.plurals.recipes_servings, servings, servings),
            textColor = colors.onSurfaceVariant,
        )
        if (mealLabel.isNotBlank()) {
            MetadataChip(
                icon = painterResource(Res.drawable.ic_meal_type),
                text = mealLabel,
                textColor = colors.primary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun MetadataChip(
    icon: androidx.compose.ui.graphics.painter.Painter,
    text: String,
    textColor: Color,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = fontWeight,
            color = textColor,
        )
    }
}

@Composable
private fun mealTypeLabel(mealType: MealType): String = when (mealType) {
    MealType.BREAKFAST -> stringResource(Res.string.recipes_meal_breakfast)
    MealType.LUNCH -> stringResource(Res.string.recipes_meal_lunch)
    MealType.DINNER -> stringResource(Res.string.recipes_meal_dinner)
    MealType.SNACK -> stringResource(Res.string.recipes_meal_snack)
    MealType.DESSERT -> stringResource(Res.string.recipes_meal_dessert)
}

/**
 * Numbered step dots matching the reference ("1", "2", "3"). The active step uses primary orange;
 * inactive steps use a WCAG AA dark gray.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StepIndicatorDots(totalSteps: Int, currentStep: Int, modifier: Modifier = Modifier) {
    if (totalSteps <= 0) return
    val progressDescription = stringResource(
        Res.string.recipes_step_progress,
        currentStep + 1,
        totalSteps,
    )
    FlowRow(
        modifier = modifier.semantics {
            contentDescription = progressDescription
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (index in 0 until totalSteps) {
            val active = index == currentStep
            val background = if (active) MaterialTheme.colorScheme.primary else InactiveStepDotColor
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 30.dp, minHeight = 30.dp)
                    .clip(CircleShape)
                    .background(background)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (index + 1).toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * High-contrast safety badges displayed only when the current step has safety tags (such as HOT or SHARP).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafetyBadgeRow(safety: List<String>, modifier: Modifier = Modifier) {
    if (safety.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        safety.forEach { tag ->
            val label = when (tag.uppercase()) {
                "HOT" -> stringResource(Res.string.recipes_safety_hot)
                "SHARP" -> stringResource(Res.string.recipes_safety_sharp)
                else -> tag
            }
            val accessibilityText = stringResource(Res.string.recipes_safety_cd, label)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primaryContainer)
                    .border(1.5.dp, colors.primary, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = accessibilityText
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_warning),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.primary,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer,
                )
            }
        }
    }
}

/**
 * Speaker controls for reading the current step aloud, pausing, resuming, or replaying.
 */
@Composable
fun InstructionAudioControls(
    isSpeaking: Boolean,
    isPaused: Boolean,
    hasPlayed: Boolean,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            isSpeaking -> {
                val pauseCd = stringResource(Res.string.recipes_audio_pause_cd)
                val replayCd = stringResource(Res.string.recipes_audio_replay_cd)
                OutlinedButton(
                    onClick = onPause,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = pauseCd },
                    shape = CookingButtonShape,
                    border = BorderStroke(1.5.dp, colors.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_pause),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.recipes_audio_pause),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = onReplay,
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.dp, colors.outline, CookingButtonShape)
                        .semantics { contentDescription = replayCd },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_replay),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.onSurface,
                    )
                }
            }
            isPaused -> {
                val resumeCd = stringResource(Res.string.recipes_audio_resume_cd)
                val replayCd = stringResource(Res.string.recipes_audio_replay_cd)
                OutlinedButton(
                    onClick = onPlayOrResume,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = resumeCd },
                    shape = CookingButtonShape,
                    border = BorderStroke(1.5.dp, colors.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_volume_up),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.recipes_audio_resume),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = onReplay,
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.dp, colors.outline, CookingButtonShape)
                        .semantics { contentDescription = replayCd },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_replay),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = colors.onSurface,
                    )
                }
            }
            else -> {
                val actionLabel = stringResource(
                    if (hasPlayed) Res.string.recipes_audio_replay else Res.string.recipes_audio_listen,
                )
                val actionCd = stringResource(
                    if (hasPlayed) Res.string.recipes_audio_replay_cd else Res.string.recipes_audio_listen_cd,
                )
                OutlinedButton(
                    onClick = if (hasPlayed) onReplay else onPlayOrResume,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = actionCd },
                    shape = CookingButtonShape,
                    border = BorderStroke(1.5.dp, colors.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        painter = painterResource(if (hasPlayed) Res.drawable.ic_replay else Res.drawable.ic_volume_up),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Consistent Back + Next/Finish action row pinned at the bottom of the Cook screen.
 */
@Composable
fun CookingNavButtons(
    isLastStep: Boolean,
    onBack: () -> Unit,
    onNextOrFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiseButton(
            text = stringResource(Res.string.recipes_back),
            onClick = onBack,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            shape = CookingButtonShape,
            style = RiseButtonStyle.Secondary,
            leadingIcon = painterResource(CoreRes.drawable.ic_back),
        )
        RiseButton(
            text = stringResource(if (isLastStep) Res.string.recipes_finish else Res.string.recipes_next),
            onClick = onNextOrFinish,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            shape = CookingButtonShape,
            style = RiseButtonStyle.Primary,
            trailingIcon = painterResource(if (isLastStep) CoreRes.drawable.ic_check else Res.drawable.ic_forward),
        )
    }
}

/**
 * Resume banner offered when the participant previously left a recipe mid-way.
 */
@Composable
fun KeepCookingBanner(
    recipeTitle: String,
    stepNumber: Int,
    totalSteps: Int,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, colors.primary),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.recipes_keep_cooking),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                    Text(
                        text = stringResource(
                            Res.string.recipes_keep_cooking_step,
                            recipeTitle,
                            stepNumber,
                            totalSteps,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                }
                val dismissLabel = stringResource(Res.string.recipes_keep_cooking_dismiss)
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = dismissLabel },
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_close),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
            RiseButton(
                text = stringResource(Res.string.recipes_keep_cooking),
                onClick = onResume,
                modifier = Modifier.fillMaxWidth(),
                shape = CookingButtonShape,
                leadingIcon = painterResource(Res.drawable.ic_forward),
            )
        }
    }
}
