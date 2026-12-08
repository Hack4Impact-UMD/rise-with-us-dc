package org.hack4impact.risedc.transit.photos

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.exists
import io.github.vinceglb.filekit.filesDir
import io.github.vinceglb.filekit.list
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.ui.camera.clearCameraFolder
import org.hack4impact.risedc.core.ui.camera.readDownscaled
import platform.Foundation.NSURLIsExcludedFromBackupKey
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val FOLDER = "place-photos"

/**
 * Photos in the app's private files folder, as JPEGs at most 1024 px on a side, resized by the shared camera's
 * [readDownscaled] (no EXIF, so no location). Files are read and written off the main thread. Untested: this can
 * only be built on macOS.
 */
internal object FilePlacePhotoStore : PlacePhotoStore {
    override val canKeep = true

    private val folder get() = FileKit.filesDir / FOLDER

    @OptIn(ExperimentalUuidApi::class, ExperimentalForeignApi::class)
    override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = withContext(Dispatchers.IO) {
        // Only the camera's own full-size file is deleted; a gallery pick never is.
        val bytes = picked.readDownscaled(deleteAfter = temporary) ?: return@withContext null
        orNull {
            folder.createDirectories()
            // Kept on this device (places may be backed up; their photos needn't be). Best effort.
            folder.nsUrl.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
            val name = "${Uuid.random()}.jpg"
            (folder / name).write(bytes)
            PhotoRef("$FOLDER/$name")
        }
    }

    override suspend fun bytes(ref: PhotoRef): ByteArray? = withContext(Dispatchers.IO) {
        orNull { fileOf(ref)?.takeIf { it.exists() }?.readBytes() }
    }

    override suspend fun delete(ref: PhotoRef) {
        withContext(Dispatchers.IO) { orNull { fileOf(ref)?.delete(mustExist = false) } }
    }

    override suspend fun keepOnly(used: Set<PhotoRef>) {
        val names = used.mapNotNull { fileName(it) }.toSet()
        withContext(Dispatchers.IO) {
            orNull {
                if (folder.exists()) folder.list().filter { it.name !in names }.forEach { it.delete(mustExist = false) }
            }
        }
        // Left by a camera capture the app was closed during.
        clearCameraFolder(olderThan = CAMERA_LEFTOVER_AGE)
    }
}

/** A camera file older than this at app start is a leftover; a newer one may still be on its way in. */
internal val CAMERA_LEFTOVER_AGE = 10.minutes

private fun fileOf(ref: PhotoRef) = fileName(ref)?.let { FileKit.filesDir / FOLDER / it }

/** A stored ref names only the file, and only a plain name ("abc.jpg"), so it can't point elsewhere. */
private fun fileName(ref: PhotoRef): String? =
    ref.path.substringAfterLast('/').takeIf { it.matches(SAFE_NAME) && it != "." && it != ".." }

private val SAFE_NAME = Regex("""[A-Za-z0-9._-]+""")

// A photo that can't be read or written is no photo; the place still works without one.
@Suppress("TooGenericExceptionCaught")
private suspend fun <T> orNull(block: suspend () -> T?): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

internal actual fun placePhotoStore(): PlacePhotoStore = FilePlacePhotoStore
