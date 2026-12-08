package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile
import org.hack4impact.risedc.core.data.model.PhotoRef

/** The browser has no app storage to keep photos in, so places have none on web. */
private object NoPlacePhotos : PlacePhotoStore {
    override val canKeep = false

    override suspend fun keep(picked: PlatformFile, temporary: Boolean): PhotoRef? = null

    override suspend fun bytes(ref: PhotoRef): ByteArray? = null

    override suspend fun delete(ref: PhotoRef) = Unit

    override suspend fun keepOnly(used: Set<PhotoRef>) = Unit
}

internal actual fun placePhotoStore(): PlacePhotoStore = NoPlacePhotos

@Composable
internal actual fun rememberCamera(onPhoto: (PlatformFile) -> Unit, onError: () -> Unit): (() -> Unit)? = null
