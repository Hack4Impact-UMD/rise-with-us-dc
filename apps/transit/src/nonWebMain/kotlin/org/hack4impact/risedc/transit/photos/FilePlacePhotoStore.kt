package org.hack4impact.risedc.transit.photos

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.ImageFormat
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.compressImage
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.delete
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.exists
import io.github.vinceglb.filekit.filesDir
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import org.hack4impact.risedc.core.data.model.PhotoRef
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val FOLDER = "place-photos"
private const val MAX_SIZE_PX = 1024
private const val QUALITY = 85

/** Photos in the app's private files folder, as JPEGs at most 1024 px on a side (a phone photo is ~4000). */
internal object FilePlacePhotoStore : PlacePhotoStore {
    override val canKeep = true

    private val folder get() = FileKit.filesDir / FOLDER

    // A stored ref names only the file; the folder is this store's.
    private fun fileOf(ref: PhotoRef) = folder / ref.path.substringAfterLast('/')

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun keep(picked: PlatformFile): PhotoRef? = orNull {
        val bytes = FileKit.compressImage(picked, ImageFormat.JPEG, QUALITY, MAX_SIZE_PX, MAX_SIZE_PX)
        folder.createDirectories()
        val name = "${Uuid.random()}.jpg"
        (folder / name).write(bytes)
        PhotoRef("$FOLDER/$name")
    }

    override suspend fun bytes(ref: PhotoRef): ByteArray? = orNull { fileOf(ref).takeIf { it.exists() }?.readBytes() }

    override suspend fun delete(ref: PhotoRef) {
        orNull { fileOf(ref).delete(mustExist = false) }
    }

    // A photo that can't be read or written is no photo; the place still works without one.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> orNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

internal actual fun placePhotoStore(): PlacePhotoStore = FilePlacePhotoStore
