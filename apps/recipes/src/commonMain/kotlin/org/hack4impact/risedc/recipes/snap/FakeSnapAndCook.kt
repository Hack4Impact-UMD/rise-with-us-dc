package org.hack4impact.risedc.recipes.snap

import kotlinx.coroutines.delay
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.RecipeStatus
import org.hack4impact.risedc.core.data.recipes.BundledRecipeSource
import org.hack4impact.risedc.core.data.snap.FailureReason
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapResult
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Debug builds only (bound by `recipesModule(debugBuild = true)`): Snap & Cook without Gemini, so every state of the
 * Snap screen can be tried on a phone. Never sends or reads the photo. Each photo waits [wait], then successive photos
 * cycle through recipes and every kind of failure.
 */
class FakeSnapAndCook(private val bundled: BundledRecipeSource, private val wait: Duration = 3.seconds) : SnapAndCook {
    override val isAvailable = true

    private var next = 0

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun recipesFrom(photo: ByteArray): SnapResult {
        delay(wait)
        val result = CYCLE[next % CYCLE.size]
        next++
        if (result != null) return result
        // Two bundled recipes dressed as unsaved generated ones, so the banner and the save question show.
        return SnapResult.Recipes(
            bundled.recipes().take(2).map {
                it.copy(id = Uuid.random().toString(), source = RecipeSource.GENERATED, status = RecipeStatus.PENDING)
            },
        )
    }

    private companion object {
        /** null stands for the recipes. */
        val CYCLE: List<SnapResult?> = listOf(
            null,
            SnapResult.BadPhoto,
            SnapResult.TimedOut,
            SnapResult.Failed(FailureReason.NETWORK),
            SnapResult.Failed(FailureReason.SERVICE_UNAVAILABLE),
            SnapResult.Failed(FailureReason.RATE_LIMITED),
            SnapResult.Failed(FailureReason.INVALID_REPLY),
            SnapResult.Failed(FailureReason.REQUEST),
            SnapResult.LimitReached,
        )
    }
}
