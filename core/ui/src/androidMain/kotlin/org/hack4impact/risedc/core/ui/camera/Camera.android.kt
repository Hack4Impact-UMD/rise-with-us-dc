package org.hack4impact.risedc.core.ui.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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
actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? {
    // Cancelling gives null: nothing changes. A failure (no camera, denied) says so instead of doing nothing.
    val camera = rememberCameraPickerLauncher(onError = { onError() }) { photo -> photo?.let(onPhoto) }
    return {
        // Into the app's own camera folder, which is emptied after each capture and at app start.
        val folder = cameraFolder().also { it.createDirectories() }
        camera.launch(destinationFile = folder / "${Uuid.random()}.jpg")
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

/** [bytes] as an upright JPEG at most [maxSide] on a side, or null if they aren't a picture. */
internal fun downscaled(bytes: ByteArray, maxSide: Int): ByteArray? {
    val decoded = sampleSize(bytes, maxSide)?.let { sample ->
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = maxSide.toFloat() / max(decoded.width, decoded.height)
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
private fun sampleSize(bytes: ByteArray, maxSide: Int): Int? {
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
