package org.hack4impact.risedc.core.data.di

import org.hack4impact.risedc.core.data.BuildKonfig
import org.hack4impact.risedc.core.data.snap.GeminiSnapAndCook
import org.hack4impact.risedc.core.data.snap.HttpGeminiClient
import org.hack4impact.risedc.core.data.snap.SafetyPolicy
import org.hack4impact.risedc.core.data.snap.SnapAndCook
import org.hack4impact.risedc.core.data.snap.SnapDebugLog
import org.koin.core.scope.Scope

/** True when this build has a Gemini key (from `local.properties` or the environment; never on web). */
val hasGeminiKey: Boolean get() = BuildKonfig.GEMINI_API_KEY.isNotBlank()

/**
 * A made-up policy for trying Snap & Cook on a developer's device. It is **not** RISE's policy: the project lead
 * hasn't confirmed the never-use ingredients or the allowed tools yet, which is why [dataModule] still passes
 * `policy = null`. Cookbook-style tools only, no stovetop or oven.
 */
val DEBUG_TEST_POLICY = SafetyPolicy(
    neverUseIngredients = setOf("peanut"),
    allowedTools = setOf(
        "spoon", "fork", "butter knife", "knife", "cutting board", "bowl", "plate", "cup", "mug",
        "measuring cup", "measuring spoon", "whisk", "spatula", "peeler", "can opener", "microwave", "toaster",
    ),
)

/**
 * Debug builds only: the real Gemini Snap & Cook with [DEBUG_TEST_POLICY], so the screens can be tried end to end
 * with a developer's own key, writing each request's details to [log]. Uses the same daily cap as the real one.
 * Release builds must never bind this.
 */
fun Scope.debugGeminiSnapAndCook(log: SnapDebugLog): SnapAndCook = GeminiSnapAndCook(
    client = HttpGeminiClient(get(), BuildKonfig.GEMINI_API_KEY, log = log),
    budget = get(),
    policy = DEBUG_TEST_POLICY,
    hasKey = hasGeminiKey,
    log = log,
)
