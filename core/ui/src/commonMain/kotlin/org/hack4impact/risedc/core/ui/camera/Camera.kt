package org.hack4impact.risedc.core.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.launch

/** The longest side, in pixels, of a photo the camera hands on: plenty for a recipe or a place, and ~100-300 KB. */
const val MAX_PHOTO_SIDE = 1024

/**
 * True where the app can open the system camera (Android and iOS); false in the browser. A phone whose camera
 * can't open still says true: [rememberCamera]'s onError reports that when it's tried.
 */
expect val hasCamera: Boolean

/**
 * Opens the system camera, calling [onPhoto] with the picture taken (a temporary file in the app's camera folder)
 * or [onError] if it couldn't open; cancelling calls neither. Null where there is no camera (the browser).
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
 * Opens the camera and hands the photo on as downscaled JPEG bytes ([readDownscaled]); the camera's file is deleted
 * straight away. A photo that can't be read calls [onError], as a camera that can't open does; cancelling calls
 * neither. Null where there is no camera. The bytes are only passed on: nothing here logs or keeps them.
 */
@Composable
fun rememberPhotoCapture(onPhoto: (ByteArray) -> Unit, onError: () -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    val currentOnError by rememberUpdatedState(onError)
    return rememberCamera(
        onPhoto = { file ->
            scope.launch {
                val bytes = file.readDownscaled(deleteAfter = true)
                if (bytes != null) currentOnPhoto(bytes) else currentOnError()
            }
        },
        onError = { currentOnError() },
    )
}
