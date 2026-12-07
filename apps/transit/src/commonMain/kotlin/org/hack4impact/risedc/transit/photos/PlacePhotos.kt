package org.hack4impact.risedc.transit.photos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import coil3.compose.rememberAsyncImagePainter
import io.github.vinceglb.filekit.PlatformFile
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.transit.PhotoCredit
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

    /** Deletes every kept photo not in [used]: files left behind by a closed app or a failed save. */
    suspend fun keepOnly(used: Set<PhotoRef>)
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

/** The credit Google requires with its photos: "Photo: A, B, Google Maps". */
@Composable
internal fun googleCredit(credits: List<PhotoCredit>): String = if (credits.isEmpty()) {
    stringResource(Res.string.home_photo_google)
} else {
    stringResource(Res.string.home_photo_credit, credits.joinToString { it.name })
}

/** [googleCredit] with each name linked to the page Google gives for it, as its terms ask. */
@Composable
internal fun googleCreditLinks(credits: List<PhotoCredit>): AnnotatedString {
    val text = googleCredit(credits)
    return buildAnnotatedString {
        append(text)
        for (credit in credits) {
            val uri = credit.uri ?: continue
            val start = text.indexOf(credit.name)
            if (start >= 0) addLink(LinkAnnotation.Url(uri), start, start + credit.name.length)
        }
    }
}
