package org.hack4impact.risedc.core.ui.camera

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.cacheDir
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.exists
import io.github.vinceglb.filekit.lastModified
import io.github.vinceglb.filekit.list
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration

/** Where the camera writes before a photo is read; emptied after each capture and at app start. */
internal fun cameraFolder() = FileKit.cacheDir / "camera"

actual suspend fun clearCameraFolder(olderThan: Duration) {
    withContext(Dispatchers.IO) {
        val folder = cameraFolder()
        val files = orNull { if (folder.exists()) folder.list() else null }.orEmpty()
        val cutoff = Clock.System.now() - olderThan
        // One file at a time, so one that can't be read or deleted doesn't keep the rest.
        files.forEach { file -> orNull { if (file.lastModified() < cutoff) file.delete(mustExist = false) } }
    }
}

internal actual suspend fun PlatformFile.deleteQuietly() {
    withContext(NonCancellable + Dispatchers.IO) { orNull { delete(mustExist = false) } }
}

// A photo that can't be read or written (or is too big to decode) is no photo.
@Suppress("TooGenericExceptionCaught")
internal suspend fun <T> orNull(block: suspend () -> T?): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}
