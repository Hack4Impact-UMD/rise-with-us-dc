package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher

@Composable
internal actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit): (() -> Unit)? {
    // Cancelling gives null: nothing changes.
    val camera = rememberCameraPickerLauncher { photo -> photo?.let(onPhoto) }
    return { camera.launch() }
}
