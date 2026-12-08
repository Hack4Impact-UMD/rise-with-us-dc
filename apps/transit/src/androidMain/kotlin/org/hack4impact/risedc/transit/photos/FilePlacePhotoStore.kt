package org.hack4impact.risedc.transit.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.cacheDir
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.exists
import io.github.vinceglb.filekit.filesDir
import io.github.vinceglb.filekit.list
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hack4impact.risedc.core.data.model.PhotoRef
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val FOLDER = "place-photos"
private const val MAX_SIZE_PX = 1024
private const val QUALITY = 85

/**
 * Photos in the app's private files folder, as JPEGs at most 1024 px on a side (a phone photo is ~4000). The
 * picture is decoded at a reduced size from the start, so a 50-megapixel photo can't run the app out of memory;
 * the copy has no EXIF (no location). Files are read and written off the main thread.
 */
internal object FilePlacePhotoStore : PlacePhotoStore {
    override val canKeep = true

    private val folder get() = FileKit.filesDir / FOLDER

    override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = withContext(Dispatchers.IO) {
        try {
            orNull { resized(picked.readBytes())?.let { save(it) } }
        } finally {
            // The camera's own full-size file (with its location data) isn't kept.
            if (temporary) orNull { picked.delete(mustExist = false) }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun save(jpeg: ByteArray): PhotoRef {
        folder.createDirectories()
        val name = "${Uuid.random()}.jpg"
        (folder / name).write(jpeg)
        return PhotoRef("$FOLDER/$name")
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
            // Left by a camera capture the app was closed during.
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

/** [bytes] as an upright JPEG at most [MAX_SIZE_PX] on a side, or null if they aren't a picture. */
private fun resized(bytes: ByteArray): ByteArray? {
    val decoded = sampleSize(bytes)?.let { sample ->
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = MAX_SIZE_PX.toFloat() / max(decoded.width, decoded.height)
    val matrix = Matrix().apply {
        if (scale < 1f) postScale(scale, scale)
        postRotate(rotationOf(bytes).toFloat())
    }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (upright !== decoded) decoded.recycle()
    return ByteArrayOutputStream().use { out ->
        upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
        upright.recycle()
        out.toByteArray()
    }
}

/** The power of two to shrink by while decoding, so the decoded picture is no bigger than needed; null if not one. */
private fun sampleSize(bytes: ByteArray): Int? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longest = max(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / (sample * 2) >= MAX_SIZE_PX) sample *= 2
    return sample.takeIf { longest > 0 }
}

private fun rotationOf(bytes: ByteArray): Int {
    val orientation = try {
        ExifInterface(
            ByteArrayInputStream(bytes),
        ).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: java.io.IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }
    return when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> QUARTER_TURN
        ExifInterface.ORIENTATION_ROTATE_180 -> HALF_TURN
        ExifInterface.ORIENTATION_ROTATE_270 -> THREE_QUARTER_TURN
        else -> 0
    }
}

private const val QUARTER_TURN = 90
private const val HALF_TURN = 180
private const val THREE_QUARTER_TURN = 270

// A photo that can't be read or written (or is too big to decode) is no photo; the place still works without one.
@Suppress("TooGenericExceptionCaught")
private suspend fun <T> orNull(block: suspend () -> T?): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

internal actual fun placePhotoStore(): PlacePhotoStore = FilePlacePhotoStore
