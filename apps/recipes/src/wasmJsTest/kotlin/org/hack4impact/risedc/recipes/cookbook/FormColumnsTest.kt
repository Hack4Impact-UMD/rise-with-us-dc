package org.hack4impact.risedc.recipes.cookbook

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Window = Size(1000f, 800f)

@OptIn(ExperimentalTestApi::class)
class FormColumnsTest {
    /** Turning or resizing the window while typing: the columns move, but the field is the same one. */
    @Test
    fun theFieldBeingTypedInKeepsItsFocusWhenTheColumnsChange() = runSkikoComposeUiTest(Window) {
        var width by mutableStateOf(400.dp)
        var fieldsMade = 0
        setContent {
            Box(Modifier.width(width)) {
                FormColumns(
                    first = { BasicTextField(remember { TextFieldState("one") }, Modifier.testTag("first")) },
                    second = {
                        val text = remember {
                            fieldsMade++
                            TextFieldState("two")
                        }
                        BasicTextField(text, Modifier.testTag("second"))
                    },
                )
            }
        }
        onNodeWithTag("second").performClick()
        listOf(800.dp to true, 400.dp to false).forEach { (newWidth, sideBySide) ->
            width = newWidth
            waitForIdle()
            onNodeWithTag("second").assertIsFocused()
            val first = onNodeWithTag("first").getBoundsInRoot()
            val second = onNodeWithTag("second").getBoundsInRoot()
            assertEquals(sideBySide, second.top == first.top)
            assertTrue(if (sideBySide) second.left > first.right else second.top >= first.bottom)
        }
        assertEquals(1, fieldsMade)
    }
}
