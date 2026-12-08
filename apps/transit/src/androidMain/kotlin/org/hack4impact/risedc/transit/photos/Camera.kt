package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import io.github.vinceglb.filekit.div
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
@Composable
internal actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? {
    // Cancelling gives null: nothing changes. A failure (no camera, denied) says so instead of doing nothing.
    val camera = rememberCameraPickerLauncher(onError = { onError() }) { photo -> photo?.let(onPhoto) }
    return {
        // Into the app's own camera folder, which is emptied after each capture and at app start.
        val folder = cameraFolder().also { it.createDirectories() }
        camera.launch(destinationFile = folder / "${Uuid.random()}.jpg")
    }
}
