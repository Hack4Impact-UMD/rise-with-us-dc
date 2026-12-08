package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.rememberAsyncImagePainter
import io.github.vinceglb.filekit.PlatformFile
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.koin.compose.koinInject

/**
 * Staff photos of places, kept in the app's own storage on this device (never backed up: allowBackup is off).
 * The browser can't keep them, so [canKeep] is false there.
 */
interface PlacePhotoStore {
    val canKeep: Boolean

    /**
     * A resized copy of [picked] (camera or file), kept for good; null if it couldn't be read or written.
     * [temporary] is the camera's own file, deleted afterwards either way.
     */
    suspend fun keep(picked: PlatformFile, temporary: Boolean = false): PhotoRef?

    suspend fun bytes(ref: PhotoRef): ByteArray?

    suspend fun delete(ref: PhotoRef)

    /** Deletes every kept photo not in [used]: files left behind by a closed app or a failed save. */
    suspend fun keepOnly(used: Set<PhotoRef>)
}

/** This platform's store. */
internal expect fun placePhotoStore(): PlacePhotoStore

/**
 * Opens the camera, calling [onPhoto] with the picture taken (a temporary file) or [onError] if it couldn't open;
 * null where there is no camera (the browser).
 */
@Composable
internal expect fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)?

/** The photo [ref] points at, ready to draw, or null while loading, when missing, or when [ref] is null. */
@Composable
internal fun rememberPhoto(ref: PhotoRef?): Painter? {
    val store = koinInject<PlacePhotoStore>()
    val bytes by produceState<ByteArray?>(null, ref) { value = ref?.let { store.bytes(it) } }
    return rememberBytes(bytes)
}

/** [bytes] as a picture, or null without them. */
@Composable
internal fun rememberBytes(bytes: ByteArray?): Painter? {
    val painter = rememberAsyncImagePainter(bytes)
    return if (bytes != null) painter else null
}
