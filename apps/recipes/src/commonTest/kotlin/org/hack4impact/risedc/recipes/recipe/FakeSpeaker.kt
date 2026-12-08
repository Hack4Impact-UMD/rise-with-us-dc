package org.hack4impact.risedc.recipes.recipe

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.hack4impact.risedc.core.common.speech.SpeakResult
import org.hack4impact.risedc.core.common.speech.Speaker

/** Records what is spoken; each request plays until it is cancelled, as a long sentence would. */
class FakeSpeaker : Speaker {
    val spoken = mutableListOf<String>()
    private val speaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = speaking

    /** Requests still playing; more than one would be speech overlapping. */
    var playing = 0
        private set

    override suspend fun speak(text: String): SpeakResult {
        spoken += text
        playing++
        speaking.value = true
        try {
            awaitCancellation()
        } finally {
            playing--
            speaking.value = playing > 0
        }
    }

    override fun stop() {
        speaking.value = false
    }
}
