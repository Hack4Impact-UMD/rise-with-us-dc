package org.hack4impact.risedc.core.data.snap

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Debug builds only: what the last Snap & Cook request did, step by step (HTTP status, Gemini's raw reply, any
 * exception, why the validator turned a recipe down), so a failure can be read on the device. Never holds the photo
 * or the API key. Release builds don't make one, and [GeminiSnapAndCook] writes nothing without it.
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
