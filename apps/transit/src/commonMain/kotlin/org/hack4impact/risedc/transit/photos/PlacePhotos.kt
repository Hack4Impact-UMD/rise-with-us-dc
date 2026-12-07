package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.rememberAsyncImagePainter
import io.github.vinceglb.filekit.PlatformFile
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_photo_credit
import org.hack4impact.risedc.transit.resources.home_photo_google
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Staff photos of places, kept in the app's own storage on this device (never backed up: allowBackup is off).
 * The browser can't keep them, so [canKeep] is false there.
 */
interface PlacePhotoStore {
    val canKeep: Boolean

    /** A resized copy of [picked] (camera or file), kept for good; null if it couldn't be read or written. */
    suspend fun keep(picked: PlatformFile): PhotoRef?

    suspend fun bytes(ref: PhotoRef): ByteArray?

    suspend fun delete(ref: PhotoRef)
}

/** This platform's store. */
internal expect fun placePhotoStore(): PlacePhotoStore

/** Opens the camera, calling [onPhoto] with the picture taken; null where there is no camera (the browser). */
@Composable
internal expect fun rememberCamera(onPhoto: (PlatformFile) -> Unit): (() -> Unit)?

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

/** The credit Google requires with its photos. */
@Composable
internal fun googleCredit(author: String?): String =
    author?.let { stringResource(Res.string.home_photo_credit, it) } ?: stringResource(Res.string.home_photo_google)
