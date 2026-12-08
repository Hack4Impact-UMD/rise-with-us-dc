package org.hack4impact.risedc.core.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val QUALITY = 85

actual val hasCamera: Boolean = true

@OptIn(ExperimentalUuidApi::class)
@Composable
// Launching can throw anything (no camera app, a storage or provider error): all of it is "couldn't open".
@Suppress("TooGenericExceptionCaught")
actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? {
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    val currentOnError by rememberUpdatedState(onError)
    val scope = rememberCoroutineScope()
    // The file the open camera writes to; set while a capture is in flight, so a second tap doesn't open another.
    var pending by remember { mutableStateOf<PlatformFile?>(null) }
    fun dropPending() {
        pending?.let { file -> scope.launch { file.deleteQuietly() } }
        pending = null
    }
    // Cancelling gives null: nothing changes. A failure (no camera, denied) says so instead of doing nothing.
    val camera = rememberCameraPickerLauncher(
        onError = {
            dropPending()
            currentOnError()
        },
    ) { photo ->
        if (photo != null) {
            pending = null
            currentOnPhoto(photo)
        } else {
            dropPending()
        }
    }
    return open@{
        if (pending != null) return@open
        try {
            // Into the app's own camera folder, which is emptied after each capture and at app start.
            val file = cameraFolder().also { it.createDirectories() } / "${Uuid.random()}.jpg"
            pending = file
            camera.launch(destinationFile = file)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            dropPending()
            currentOnError()
        }
    }
}

actual suspend fun PlatformFile.readDownscaled(maxSide: Int, deleteAfter: Boolean): ByteArray? =
    withContext(Dispatchers.IO) {
        try {
            orNull { downscaled(readBytes(), maxSide) }
        } finally {
            // The camera's own full-size file (with its location data) isn't kept, even if this was cancelled.
            if (deleteAfter) withContext(NonCancellable) { orNull { delete(mustExist = false) } }
        }
    }

/** [bytes] as an upright JPEG at most [maxSide] on a side, or null if they aren't a picture or can't be encoded. */
internal fun downscaled(bytes: ByteArray, maxSide: Int): ByteArray? {
    val decoded = sampleSize(bytes, maxSide)?.let { sample ->
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    // Every bitmap is recycled however this ends (an out-of-memory error included), so none leaks native memory.
    var upright: Bitmap? = null
    try {
        val scale = maxSide.toFloat() / max(decoded.width, decoded.height)
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            postRotate(rotationOf(bytes).toFloat())
        }
        val turned = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        upright = turned
        return ByteArrayOutputStream().use { out ->
            if (turned.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) out.toByteArray() else null
        }
    } finally {
        upright?.takeIf { it !== decoded }?.recycle()
        decoded.recycle()
    }
}

/**
 * The power of two to shrink by while decoding, so the decoded picture is no bigger than needed; null if [bytes]
 * aren't a picture or [maxSide] isn't positive.
 */
private fun sampleSize(bytes: ByteArray, maxSide: Int): Int? {
    // No size to shrink to: not a picture to make (and the loop below would never end).
    if (maxSide <= 0) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longest = max(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest / (sample * 2) >= maxSide) sample *= 2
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
