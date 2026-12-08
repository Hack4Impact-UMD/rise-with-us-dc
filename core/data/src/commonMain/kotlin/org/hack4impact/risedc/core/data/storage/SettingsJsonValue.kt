package org.hack4impact.risedc.core.data.storage

import com.russhwolf.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Saves one value as a JSON string under [key]; [default] when nothing is saved or the saved JSON can't be read.
 * Saved JSON this version can't read is backed up first, as [SettingsJsonStore] does (`<key>.unreadable`).
 * For an optional value pass a nullable serializer (`serializer.nullable`) and a null default.
 */
internal class SettingsJsonValue<T>(
    private val settings: Settings,
    private val key: String,
    private val json: Json,
    private val serializer: KSerializer<T>,
    private val default: T,
) {
    private val mutex = Mutex()
    private val state = MutableStateFlow(default)
    private var loaded = false

    fun observe(): Flow<T> = flow {
        mutex.withLock { loadIfNeeded() }
        emitAll(state)
    }

    suspend fun get(): T = mutex.withLock {
        loadIfNeeded()
        state.value
    }

    suspend fun set(value: T) {
        update { value }
    }

    /** Changes the value in one step under the lock, so concurrent edits can't overwrite each other. */
    suspend fun update(transform: (T) -> T): T = mutex.withLock {
        loadIfNeeded()
        val updated = transform(state.value)
        withContext(Dispatchers.Default) {
            settings.putString(key, json.encodeToString(serializer, updated))
            // Keep memory in sync if cancellation follows the write.
            state.value = updated
        }
        updated
    }

    /** Removes the saved value, so [get] returns [default] again. */
    suspend fun clear() {
        mutex.withLock {
            loadIfNeeded()
            withContext(Dispatchers.Default) {
                settings.remove(key)
                state.value = default
            }
        }
    }

    /**
     * Removes the saved value only if [predicate] holds for it, checked and removed in one step under the lock, so a
     * value saved meanwhile is never removed by mistake. True if it was removed.
     */
    suspend fun clearIf(predicate: (T) -> Boolean): Boolean = mutex.withLock {
        loadIfNeeded()
        if (!predicate(state.value)) return@withLock false
        withContext(Dispatchers.Default) {
            settings.remove(key)
            state.value = default
        }
        true
    }

    // Called with the mutex held. Reading and decoding happen off the caller's (often the UI) thread.
    private suspend fun loadIfNeeded() {
        if (loaded) return
        state.value = withContext(Dispatchers.Default) { load() }
        loaded = true
    }

    private fun load(): T {
        val raw = settings.getStringOrNull(key) ?: return default
        return try {
            json.decodeFromString(serializer, raw)
        } catch (ignored: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException: bad JSON or an old shape.
            settings.backUpUnreadable(key, raw)
            default
        }
    }
}
