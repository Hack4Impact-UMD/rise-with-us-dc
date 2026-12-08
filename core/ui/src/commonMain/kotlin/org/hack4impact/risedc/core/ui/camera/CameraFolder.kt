package org.hack4impact.risedc.core.ui.camera

import io.github.vinceglb.filekit.PlatformFile
import kotlin.time.Duration

/**
 * Deletes the camera's leftover files (a capture the app was closed during) older than [olderThan]. Call once at app
 * start; "older than" keeps a photo the camera delivers right after the app restarts. Nothing to do in the browser.
 */
expect suspend fun clearCameraFolder(olderThan: Duration)

/** Deletes this file if it's there, ignoring failures, even if cancelled. Nothing to delete in the browser. */
internal expect suspend fun PlatformFile.deleteQuietly()
