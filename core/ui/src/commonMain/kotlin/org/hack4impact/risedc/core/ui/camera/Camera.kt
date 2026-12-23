package org.hack4impact.risedc.core.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.vinceglb.filekit.PlatformFile

/** The longest side, in pixels, of a photo the camera hands on: plenty for a recipe or a place, and ~100-300 KB. */
const val MAX_PHOTO_SIDE = 1024

/**
 * True where the app can open the system camera: Android, and an iPhone or iPad that has one (the simulator doesn't);
 * false in the browser. A camera that can't open still says true: [rememberCamera]'s onError reports that when it's
 * tried.
 */
expect val hasCamera: Boolean

/**
 * Opens the system camera, calling [onPhoto] with the picture taken (a temporary file in the app's camera folder)
 * or [onError] if it couldn't open; cancelling calls neither. Null where there is no camera ([hasCamera] is
 * false: the browser, the iOS simulator).
 */
@Composable
expect fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)?

/**
 * This picture as an upright JPEG at most [maxSide] pixels on a side, without EXIF (no location), or null if it
 * isn't a picture or can't be read. The picture is decoded at a reduced size from the start, so a 50-megapixel photo
 * can't run the app out of memory. With [deleteAfter], the file is deleted afterwards either way: pass it only for
 * the camera's own temporary file, never for a picture the person picked from their gallery. Null in the browser.
 */
expect suspend fun PlatformFile.readDownscaled(maxSide: Int = MAX_PHOTO_SIDE, deleteAfter: Boolean): ByteArray?

/**
 * A photo the camera just took, not yet read. Whoever receives one must call [read] or [discard] exactly once: both
 * delete the camera's file, even if cancelled. Reading is slow (a full-size photo is decoded), so call it from a
 * scope that outlives the screen, such as a ViewModel's.
 */
interface CapturedPhoto {
    /** The photo as downscaled JPEG bytes ([readDownscaled]), or null if it can't be read. */
    suspend fun read(): ByteArray?

    /** Deletes the photo unread. */
    suspend fun discard()
}

/**
 * Opens the camera and hands the photo on unread, as a [CapturedPhoto]; the receiver reads or discards it. A camera
 * that can't open calls [onError]; cancelling calls neither. Null where there is no camera. Nothing here logs or
 * keeps the photo.
 */
@Composable
fun rememberPhotoCapture(onPhoto: (CapturedPhoto) -> Unit, onError: () -> Unit): (() -> Unit)? {
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    return rememberCamera(onPhoto = { file -> currentOnPhoto(CameraPhoto(file)) }, onError = onError)
}

private class CameraPhoto(private val file: PlatformFile) : CapturedPhoto {
    override suspend fun read() = file.readDownscaled(deleteAfter = true)

    override suspend fun discard() = file.deleteQuietly()
}
