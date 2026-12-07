package org.hack4impact.risedc.recipes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * The text and cursor a text field shows, for a value kept in a ViewModel's StateFlow.
 *
 * The flow reaches the screen a frame after each change, so a field fed straight from it ([value]) can
 * be handed an older text while the user is still typing; on iOS the cursor then jumps ("bread" came
 * out as "readb"). Instead, each change goes to [onValueChange] and the field at once shows what the
 * ViewModel kept, read straight from it with [current] (StateFlow updates are synchronous): the
 * typed text with its cursor, or the ViewModel's own text (say, a number field that dropped a letter)
 * with the cursor at the end. A [value] that differs from the field is only taken when it is the
 * ViewModel's current text, so set elsewhere (the search was cleared); older ones are ignored.
 */
@Composable
internal fun rememberSyncedText(value: String, current: () -> String, onValueChange: (String) -> Unit): SyncedText {
    val synced = remember { SyncedText(value) }
    synced.current = current
    synced.onValueChange = onValueChange
    synced.receive(value)
    return synced
}

internal class SyncedText(initial: String) {
    var field by mutableStateOf(atEnd(initial))
        private set

    internal var current: () -> String = { field.text }
    internal var onValueChange: (String) -> Unit = {}

    /** What the field reports. A cursor move is kept as is; a text change goes through the ViewModel. */
    fun update(next: TextFieldValue) {
        if (next.text == field.text) {
            field = next
            return
        }
        onValueChange(next.text)
        val kept = current()
        field = if (kept == next.text) next else atEnd(kept)
    }

    /** The ViewModel's value as the screen last saw it. */
    internal fun receive(value: String) {
        if (value != field.text && value == current()) field = atEnd(value)
    }

    private companion object {
        fun atEnd(text: String) = TextFieldValue(text, TextRange(text.length))
    }
}
