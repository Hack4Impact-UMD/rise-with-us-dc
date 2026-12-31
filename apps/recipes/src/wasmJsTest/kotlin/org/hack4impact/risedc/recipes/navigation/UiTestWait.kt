package org.hack4impact.risedc.recipes.navigation

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val WAIT = 10.seconds
private val POLL = 50.milliseconds

/**
 * Waits until one node matches (two do while one screen slides over another). It waits on the real clock, giving the
 * browser its turn: resources and the stores load on it, and the test API's own waitUntil would block it.
 */
@OptIn(ExperimentalTestApi::class)
internal suspend fun ComposeUiTest.waitFor(matcher: SemanticsMatcher) {
    val shown = withContext(Dispatchers.Default) {
        withTimeoutOrNull(WAIT) {
            while (onAllNodes(matcher).fetchSemanticsNodes().size != 1) delay(POLL)
            true
        }
    }
    assertTrue(shown == true, "Never shown: ${matcher.description}")
}
