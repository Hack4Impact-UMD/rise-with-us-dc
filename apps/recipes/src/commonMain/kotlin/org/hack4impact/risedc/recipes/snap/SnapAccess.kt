package org.hack4impact.risedc.recipes.snap

import org.hack4impact.risedc.core.data.snap.SnapAndCook

/** Whether Snap & Cook can work here at all, and if not, why. */
enum class SnapAvailability {
    /** This build has it, and the device has a camera. */
    Offered,

    /** This build doesn't have it yet, with or without a camera. */
    NotReady,

    /** This build has it, but the device has no camera (the browser, the iOS simulator). */
    NoCamera,
}

/**
 * Whether Snap & Cook can work here. Where it can't, Home's Create Recipe card and the nav bar's camera are left out,
 * since they'd only lead to a message. Settings' row says so where it isn't ready, and is left out where there is no
 * camera. Turning it off in Settings is different: everything stays, and Snap says where to turn it back on
 * (decision 0018).
 */
class SnapAccess(snap: SnapAndCook, hasCamera: Boolean) {
    val availability: SnapAvailability = when {
        !snap.isAvailable -> SnapAvailability.NotReady
        !hasCamera -> SnapAvailability.NoCamera
        else -> SnapAvailability.Offered
    }

    val offered: Boolean = availability == SnapAvailability.Offered
}
