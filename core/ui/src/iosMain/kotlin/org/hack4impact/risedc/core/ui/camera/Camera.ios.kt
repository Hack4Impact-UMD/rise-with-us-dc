package org.hack4impact.risedc.core.ui.camera

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.ImageFormat
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.div
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// Untested: iOS can only be built on macOS. Mirrors what Transit's iOS photo store did before the move.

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
            orNull { FileKit.compressImage(this@readDownscaled, ImageFormat.JPEG, QUALITY, maxSide, maxSide) }
        } finally {
            // The camera's own full-size file isn't kept, even if this was cancelled.
            if (deleteAfter) withContext(NonCancellable) { orNull { delete(mustExist = false) } }
        }
    }
