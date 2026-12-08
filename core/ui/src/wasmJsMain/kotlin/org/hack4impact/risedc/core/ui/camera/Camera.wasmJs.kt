package org.hack4impact.risedc.core.ui.camera

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile
import kotlin.time.Duration

// The browser has no camera here and no app storage, so there is nothing to take, read or clear.

actual val hasCamera: Boolean = false

@Composable
actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? = null

actual suspend fun PlatformFile.readDownscaled(maxSide: Int, deleteAfter: Boolean): ByteArray? = null

actual suspend fun clearCameraFolder(olderThan: Duration) = Unit

internal actual suspend fun PlatformFile.deleteQuietly() = Unit
