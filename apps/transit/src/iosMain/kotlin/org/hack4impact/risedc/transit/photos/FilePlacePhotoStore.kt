package org.hack4impact.risedc.transit.photos

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.ImageFormat
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.cacheDir
import io.github.vinceglb.filekit.compressImage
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
import platform.Foundation.NSURLIsExcludedFromBackupKey
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val FOLDER = "place-photos"
private const val MAX_SIZE_PX = 1024
private const val QUALITY = 85

/**
 * Photos in the app's private files folder, as JPEGs at most 1024 px on a side; the copy has no EXIF (no
 * location). Files are read and written off the main thread. Untested: this can only be built on macOS.
 */
internal object FilePlacePhotoStore : PlacePhotoStore {
    override val canKeep = true

    private val folder get() = FileKit.filesDir / FOLDER

    @OptIn(ExperimentalUuidApi::class, ExperimentalForeignApi::class)
    override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = withContext(Dispatchers.IO) {
        try {
            orNull {
                val bytes = FileKit.compressImage(picked, ImageFormat.JPEG, QUALITY, MAX_SIZE_PX, MAX_SIZE_PX)
                folder.createDirectories()
                // Kept on this device (places may be backed up; their photos needn't be). Best effort.
                folder.nsUrl.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
                val name = "${Uuid.random()}.jpg"
                (folder / name).write(bytes)
                PhotoRef("$FOLDER/$name")
            }
        } finally {
            // The camera's own full-size file isn't kept.
            if (temporary) orNull { picked.delete(mustExist = false) }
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
            orNull {
                cameraFolder().let { if (it.exists()) it.list().forEach { file -> file.delete(mustExist = false) } }
            }
        }
    }
}

/** Where the camera writes before a photo is resized and kept; emptied after each capture and at app start. */
internal fun cameraFolder() = FileKit.cacheDir / "camera"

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
