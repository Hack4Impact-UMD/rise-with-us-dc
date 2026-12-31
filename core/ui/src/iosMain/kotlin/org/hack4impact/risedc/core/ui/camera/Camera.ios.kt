package org.hack4impact.risedc.core.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.ImageFormat
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.div
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerSourceType
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// Untested: iOS can only be built on macOS. Mirrors what Transit's iOS photo store did before the move.

private const val QUALITY = 85

actual val hasCamera: Boolean
    get() = UIImagePickerController.isSourceTypeAvailable(
        UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera,
    )

@OptIn(ExperimentalUuidApi::class)
@Composable
// Launching can throw anything (no camera app, a storage or provider error): all of it is "couldn't open".
@Suppress("TooGenericExceptionCaught")
actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? {
    // Asked once, so the answer can't change between recompositions and skip the remembers below.
    val available = remember { hasCamera }
    if (!available) return null
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    val currentOnError by rememberUpdatedState(onError)
    val scope = rememberCoroutineScope()
    // The file the open camera writes to; set while a capture is in flight, so a second tap doesn't open another.
    var pending by remember { mutableStateOf<PlatformFile?>(null) }
    fun dropPending() {
        pending?.let { file -> scope.launch { file.deleteQuietly() } }
        pending = null
    }
    // Cancelling gives null: nothing changes. A failure (denied, say) says so instead of doing nothing.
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
            orNull { FileKit.compressImage(this@readDownscaled, ImageFormat.JPEG, QUALITY, maxSide, maxSide) }
        } finally {
            // The camera's own full-size file isn't kept, even if this was cancelled.
            if (deleteAfter) withContext(NonCancellable) { orNull { delete(mustExist = false) } }
        }
    }
