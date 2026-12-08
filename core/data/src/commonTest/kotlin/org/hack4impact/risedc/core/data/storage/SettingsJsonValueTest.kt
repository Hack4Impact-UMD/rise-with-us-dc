package org.hack4impact.risedc.core.data.storage

import com.russhwolf.settings.MapSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.Job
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
import kotlin.test.assertTrue

class SettingsJsonValueTest {
    @Serializable
    private data class Counter(val count: Int = 0)

    private val backing = MapSettings()
    private var afterWrite: () -> Unit = {}
    private val settings = object : Settings by backing {
        override fun putString(key: String, value: String) {
            backing.putString(key, value)
            afterWrite()
        }

        override fun remove(key: String) {
            backing.remove(key)
            afterWrite()
        }
    }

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
    fun unreadableJsonIsBackedUpBeforeTheNextSave() = runTest {
        settings.putString(KEY, "{not valid json")
        val value = newValue()
        assertEquals(Counter(), value.get())
        value.set(Counter(1))
        assertEquals("{not valid json", settings.getStringOrNull("$KEY.unreadable"))

        settings.putString(KEY, """{"count":"many"}""")
        assertEquals(Counter(), newValue().get())
        assertEquals("{not valid json", settings.getStringOrNull("$KEY.unreadable"))
        assertEquals("""{"count":"many"}""", settings.getStringOrNull("$KEY.unreadable.2"))
    }

    @Test
    fun cancellationAfterWriteKeepsMemoryAndStorageTogether() = runTest {
        val value = newOptional()
        value.set(Counter(1))
        val writer: Job = launch { value.set(Counter(2)) }
        afterWrite = { writer.cancel() }
        writer.join()
        assertTrue(writer.isCancelled)
        assertEquals(Counter(2), value.get())
        assertEquals(Counter(2), newOptional().get())

        val clearer: Job = launch { value.clear() }
        afterWrite = { clearer.cancel() }
        clearer.join()
        afterWrite = {}
        assertTrue(clearer.isCancelled)
        assertNull(value.get())
        assertNull(newOptional().get())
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
