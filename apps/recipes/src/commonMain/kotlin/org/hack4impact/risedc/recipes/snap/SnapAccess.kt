package org.hack4impact.risedc.recipes.snap

import org.hack4impact.risedc.core.data.snap.SnapAndCook

/**
 * Whether Snap & Cook can work here at all: this build has it, and the device has a camera. Where it can't, Home's
 * Create Recipe card and the nav bar's camera are left out, since they'd only lead to a message. Turning it off in
 * Settings is different: both stay, and Snap says where to turn it back on (decision 0018).
 */
class SnapAccess(snap: SnapAndCook, hasCamera: Boolean) {
    val offered: Boolean = snap.isAvailable && hasCamera
}
