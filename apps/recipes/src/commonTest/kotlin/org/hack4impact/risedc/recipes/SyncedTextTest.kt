package org.hack4impact.risedc.recipes

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncedTextTest {
    private fun typed(text: String, cursor: Int = text.length) = TextFieldValue(text, TextRange(cursor))

    /** A stand-in ViewModel value: [accept] decides what it keeps of each change. */
    private class FakeViewModel(var text: String = "", val accept: (String) -> String = { it })

    private fun synced(vm: FakeViewModel) = SyncedText(vm.text).apply {
        current = { vm.text }
        onValueChange = { vm.text = vm.accept(it) }
    }

    @Test
    fun aScreenThatLagsBehindDoesNotMoveTheCursor() {
        val vm = FakeViewModel()
        val field = synced(vm)

        // Typing "bread" while the screen's copy of the ViewModel's value is always one letter behind.
        var seen = ""
        for (text in listOf("b", "br", "bre", "brea", "bread")) {
            field.receive(seen)
            field.update(typed(text))
            seen = vm.text.dropLast(1)
        }
        field.receive("brea")

        assertEquals(typed("bread"), field.field)
        assertEquals("bread", vm.text)
    }

    @Test
    fun typingInTheMiddleKeepsTheCursorThere() {
        val vm = FakeViewModel("bead")
        val field = synced(vm)
        field.update(typed("bread", cursor = 2))
        field.receive("bead") // a late redraw

        assertEquals(typed("bread", cursor = 2), field.field)
    }

    @Test
    fun whatTheViewModelDropsIsDroppedOnScreen() {
        val vm = FakeViewModel(accept = { text -> text.filter(Char::isDigit) })
        val field = synced(vm)
        field.update(typed("1"))
        field.update(typed("1a"))

        assertEquals(typed("1"), field.field)
    }

    @Test
    fun aValueSetElsewhereReplacesTheText() {
        val vm = FakeViewModel("bread")
        val field = synced(vm)
        vm.text = "" // the search was cleared
        field.receive("")

        assertEquals(typed(""), field.field)
    }
}
