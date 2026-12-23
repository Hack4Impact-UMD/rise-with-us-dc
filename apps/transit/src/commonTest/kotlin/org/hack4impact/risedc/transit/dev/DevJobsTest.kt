package org.hack4impact.risedc.transit.dev

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DevJobsTest {
    @Test
    fun aSlowJobDoesNotReplaceANewerResult() = runTest {
        val jobs = DevJobs(this) { testScheduler.currentTime }
        jobs.run {
            delay(30_000)
            "Location"
        }
        jobs.run { "Pong" }
        advanceUntilIdle()
        assertEquals("Pong", jobs.result.value?.text)
    }

    @Test
    fun anErrorWithNoMessageShowsItsKind() = runTest {
        val jobs = DevJobs(this) { 5 }
        jobs.run { throw IllegalStateException() }
        advanceUntilIdle()
        assertEquals(DevResult("Error: IllegalStateException", 5), jobs.result.value)
        jobs.run { error("offline") }
        advanceUntilIdle()
        assertEquals("Error: offline", jobs.result.value?.text)
    }

    @Test
    fun clearEmptiesTheResultAndStopsTheJob() = runTest {
        val jobs = DevJobs(this) { 0 }
        jobs.run {
            delay(1_000)
            "Late"
        }
        jobs.clear()
        advanceUntilIdle()
        assertNull(jobs.result.value)
    }
}
