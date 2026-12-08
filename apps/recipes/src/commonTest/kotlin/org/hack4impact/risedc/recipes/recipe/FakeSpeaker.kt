package org.hack4impact.risedc.recipes.recipe

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.hack4impact.risedc.core.common.speech.SpeakResult
import org.hack4impact.risedc.core.common.speech.Speaker

/** Records what is spoken; each request plays until it is cancelled, as a long sentence would, or [finishAll]. */
class FakeSpeaker : Speaker {
    val spoken = mutableListOf<String>()
    private val speaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = speaking

    /** Requests still playing; more than one would be speech overlapping. */
    var playing = 0
        private set

    private val pending = mutableListOf<CompletableDeferred<Unit>>()

    /** Every request still playing reaches its end. */
    fun finishAll() {
        pending.toList().forEach { it.complete(Unit) }
    }

    override suspend fun speak(text: String): SpeakResult {
        spoken += text
        playing++
        speaking.value = true
        val end = CompletableDeferred<Unit>().also { pending += it }
        try {
            end.await()
            return SpeakResult.Done
        } finally {
            pending -= end
            playing--
            speaking.value = playing > 0
        }
    }

    override fun stop() {
        speaking.value = false
    }
}
