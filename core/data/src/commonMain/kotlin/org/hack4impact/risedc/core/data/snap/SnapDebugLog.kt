package org.hack4impact.risedc.core.data.snap

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Debug builds only: what the last Snap & Cook request did (HTTP status, the API's raw reply, any exception), so a
 * failure can be read on the device. Why the validator turned a recipe down is in the function's own logs. Never
 * holds the photo or a token. Release builds don't make one, and [KeyApiSnapAndCook] writes nothing without it.
 */
class SnapDebugLog {
    private val lines = MutableStateFlow<List<String>>(emptyList())

    /** Everything noted since the last [clear], oldest first. */
    val text: String get() = lines.value.joinToString("\n\n")

    internal fun clear() {
        lines.value = emptyList()
    }

    internal fun note(line: String) = lines.update { it + line }
}
