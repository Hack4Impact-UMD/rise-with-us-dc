package org.hack4impact.risedc.recipes.snap

import org.hack4impact.risedc.core.data.snap.FailureReason
import org.hack4impact.risedc.core.data.snap.SnapResult

/**
 * Why the Snap screen shows a message instead of recipes. Each error has one message and one [action] (plan §5).
 */
enum class SnapError(val action: Action) {
    /** No food in the photo ([SnapResult.BadPhoto]). */
    NoFood(Action.TakeAnotherPhoto),

    /** Gemini's reply was unusable or blocked. */
    NoRecipe(Action.TakeAnotherPhoto),

    /** Took longer than the data layer's 90 s. */
    TooSlow(Action.TryAgain),
    NoInternet(Action.TryAgain),

    /** The service is overloaded right now (retried once already). */
    Busy(Action.TryAgain),

    /** A 429: Gemini's rate limit, not retried. */
    TooMany(Action.GoToRecipes),

    /** A request Gemini refused (a bug, not the photo). */
    Broken(Action.GoToRecipes),

    /** The day's photo budget is used up. */
    DailyLimit(Action.GoToRecipes),

    /** Snap & Cook is switched off (no key, or no confirmed safety policy). */
    Off(Action.GoToRecipes),

    /** Turned off on this device, in Settings. */
    TurnedOff(Action.GoToRecipes),
    NoCamera(Action.GoToRecipes),

    /** The camera didn't open, or its photo couldn't be read. */
    CameraFailed(Action.OpenCamera),
    ;

    /** The one button on an error, and what it does. */
    enum class Action {
        /** "Take Another Photo": opens the camera. */
        TakeAnotherPhoto,

        /** "Try Again": sends the same photo again. */
        TryAgain,

        /** "Try Again": opens the camera again. */
        OpenCamera,

        /** "Go to Recipes": opens the Recipes list. */
        GoToRecipes,
    }

    /** The photo is kept for Try Again; every other error drops it. */
    val keepsPhoto: Boolean get() = action == Action.TryAgain

    /** No photo can be taken now: the button leaves Snap, and so does Back unless there are earlier recipes to show. */
    val isFinal: Boolean get() = action == Action.GoToRecipes

    companion object {
        /** The error a result means; null for [SnapResult.Recipes]. */
        fun from(result: SnapResult): SnapError? = when (result) {
            is SnapResult.Recipes -> null
            SnapResult.BadPhoto -> NoFood
            SnapResult.TimedOut -> TooSlow
            SnapResult.LimitReached -> DailyLimit
            is SnapResult.Failed -> from(result.reason)
        }

        fun from(reason: FailureReason): SnapError = when (reason) {
            FailureReason.NOT_CONFIGURED -> Off
            FailureReason.NETWORK -> NoInternet
            FailureReason.SERVICE_UNAVAILABLE -> Busy
            FailureReason.REQUEST -> Broken
            FailureReason.RATE_LIMITED -> TooMany
            FailureReason.INVALID_REPLY, FailureReason.BLOCKED -> NoRecipe
        }
    }
}
