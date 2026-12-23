package org.hack4impact.risedc.transit.dev

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/** What the last Dev page button returned, or its error, and when it finished. */
data class DevResult(val text: String, val atMillis: Long)

/** Runs the Dev page's buttons one at a time: a new one cancels the last, so a slow job can't replace its result. */
class DevJobs(
    private val scope: CoroutineScope,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private var job: Job? = null
    private val mutableResult = MutableStateFlow<DevResult?>(null)

    /** Null before the first button, and after [clear]. */
    val result: StateFlow<DevResult?> = mutableResult.asStateFlow()

    @Suppress("TooGenericExceptionCaught") // Whatever fails is shown on the page instead of crashing the app.
    fun run(block: suspend () -> String) {
        job?.cancel()
        show("Running…")
        job = scope.launch {
            show(
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "Error: ${e.reason()}"
                },
            )
        }
    }

    fun clear() {
        job?.cancel()
        mutableResult.value = null
    }

    private fun show(text: String) {
        mutableResult.value = DevResult(text, now())
    }
}

/** The message, or the kind of error when it has none. */
internal fun Throwable.reason(): String =
    message?.takeIf { it.isNotBlank() } ?: this::class.simpleName ?: "Unknown error"
