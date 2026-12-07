package org.hack4impact.risedc.recipes.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.ScreenHeader
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.recipes_back_to_recipes
import org.hack4impact.risedc.recipes.resources.recipes_instructions
import org.hack4impact.risedc.recipes.resources.recipes_missing
import org.hack4impact.risedc.recipes.resources.recipes_step_announcement
import org.hack4impact.risedc.recipes.resources.recipes_title
import org.jetbrains.compose.resources.stringResource

/**
 * Step-by-step cooking instruction (`Cook`) screen matching the third Figma reference:
 * shared orange header + overlapping dish illustration + recipe title & metadata,
 * Instructions heading + audio controls, step dots, optional safety badges, instruction text,
 * step illustration, and consistent pinned Back / Next (or Finish) buttons above the nav bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CookScreen(
    state: CookState,
    onResumed: () -> Unit,
    onPaused: () -> Unit,
    onBack: () -> Unit,
    onNextOrFinish: () -> Unit,
    onPlayOrResumeAudio: () -> Unit,
    onPauseAudio: () -> Unit,
    onReplayAudio: () -> Unit,
    onMissingBack: () -> Unit,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    LifecycleResumeEffect(Unit) {
        onResumed()
        onPauseOrDispose {
            onPaused()
        }
    }

    when (state) {
        CookState.Loading -> Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(title = stringResource(Res.string.recipes_title), onBack = onMissingBack)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                navBar()
            }
        }
        CookState.Missing -> Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                ScreenHeader(title = stringResource(Res.string.recipes_title), onBack = onMissingBack)
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(CookingMargin),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(Res.string.recipes_missing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    RiseButton(
                        text = stringResource(Res.string.recipes_back_to_recipes),
                        onClick = onMissingBack,
                        shape = CookingButtonShape,
                    )
                }
                navBar()
            }
        }
        is CookState.Loaded -> {
            val recipe = state.recipe
            val totalSteps = recipe.steps.size
            val isLastStep = state.stepIndex >= totalSteps - 1
            val stepAnnouncement = stringResource(
                Res.string.recipes_step_announcement,
                state.stepIndex + 1,
                totalSteps,
                state.step.instruction,
            )

            RecipeHeaderScaffold(
                title = recipe.title,
                imageId = recipe.imageId,
                minutes = recipe.minutes,
                servings = recipe.servings,
                mealTypes = recipe.mealTypes,
                onBack = onBack,
                modifier = modifier,
                bottomBar = {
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
                            CookingNavButtons(
                                isLastStep = isLastStep,
                                onBack = onBack,
                                onNextOrFinish = onNextOrFinish,
                            )
                        }
                        navBar()
                    }
                },
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        text = stringResource(Res.string.recipes_instructions),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .align(Alignment.CenterVertically)
                            .semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    InstructionAudioControls(
                        isSpeaking = state.isSpeaking,
                        isPaused = state.isPaused,
                        hasPlayed = state.hasPlayed,
                        onPlayOrResume = onPlayOrResumeAudio,
                        onPause = onPauseAudio,
                        onReplay = onReplayAudio,
                    )
                }

                Spacer(Modifier.height(12.dp))

                StepIndicatorDots(
                    totalSteps = totalSteps,
                    currentStep = state.stepIndex,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.step.safety.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    SafetyBadgeRow(safety = state.step.safety)
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = state.step.instruction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = stepAnnouncement
                        },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    RecipeImage(
                        imageId = state.step.imageId,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
