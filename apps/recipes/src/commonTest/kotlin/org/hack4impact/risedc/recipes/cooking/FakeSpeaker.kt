package org.hack4impact.risedc.recipes.cooking

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.hack4impact.risedc.core.common.speech.SpeakResult
import org.hack4impact.risedc.core.common.speech.Speaker

internal class FakeSpeaker : Speaker {
    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    val spoken = mutableListOf<String>()
    var stopCount = 0
    var autoComplete: Boolean = false
    private var currentDeferred: CompletableDeferred<SpeakResult>? = null

    override suspend fun speak(text: String): SpeakResult {
        if (text.isBlank() || autoComplete) {
            if (text.isNotBlank()) spoken += text
            return SpeakResult.Done
        }
        spoken += text
        currentDeferred?.complete(SpeakResult.Stopped)
        val deferred = CompletableDeferred<SpeakResult>()
        currentDeferred = deferred
        _isSpeaking.value = true
        return try {
            deferred.await()
        } finally {
            if (currentDeferred === deferred) {
                currentDeferred = null
                _isSpeaking.value = false
            }
        }
    }

    override fun stop() {
        stopCount++
        val deferred = currentDeferred
        currentDeferred = null
        _isSpeaking.value = false
        deferred?.complete(SpeakResult.Stopped)
    }

    fun finishCurrent(result: SpeakResult = SpeakResult.Done) {
        val deferred = currentDeferred
        currentDeferred = null
        _isSpeaking.value = false
        deferred?.complete(result)
    }
}
