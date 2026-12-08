package org.hack4impact.risedc.core.data.storage

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import org.hack4impact.risedc.core.data.network.RiseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsJsonValueTest {
    @Serializable
    private data class Counter(val count: Int = 0)

    private val settings = MapSettings()

    private fun newValue() = SettingsJsonValue(settings, KEY, RiseJson, Counter.serializer(), Counter())

    private fun newOptional() = SettingsJsonValue(settings, KEY, RiseJson, Counter.serializer().nullable, null)

    @Test
    fun defaultWhenNothingSaved() = runTest {
        assertEquals(Counter(), newValue().get())
        assertEquals(Counter(), newValue().observe().first())
    }

    @Test
    fun savedValueSurvivesRelaunch() = runTest {
        newValue().set(Counter(3))
        assertEquals(Counter(3), newValue().get())

        assertEquals(Counter(4), newValue().update { it.copy(count = it.count + 1) })
        assertEquals(Counter(4), newValue().get())
    }

    @Test
    fun badJsonFallsBackToDefault() = runTest {
        settings.putString(KEY, "{not valid json")
        assertEquals(Counter(), newValue().get())
        settings.putString(KEY, """{"count":"many"}""")
        assertEquals(Counter(), newValue().get())
    }

    @Test
    fun clearRemovesTheSavedValue() = runTest {
        newOptional().set(Counter(1))
        assertEquals(Counter(1), newOptional().get())

        newOptional().clear()
        assertNull(newOptional().get())
        assertNull(settings.getStringOrNull(KEY))
    }

    @Test
    fun observeEmitsUpdates() = runTest {
        val value = newValue()
        val seen = mutableListOf<Counter>()
        val job = launch { value.observe().take(3).toList(seen) }
        yield()
        value.set(Counter(1))
        yield()
        value.set(Counter(2))
        job.join()
        assertEquals(listOf(Counter(), Counter(1), Counter(2)), seen)
    }

    private companion object {
        const val KEY = "test_value.v1"
    }
}
