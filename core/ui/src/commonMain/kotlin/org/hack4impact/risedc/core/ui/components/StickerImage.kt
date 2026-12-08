package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.svg.SvgDecoder
import okio.Buffer
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_image_placeholder
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.painterResource

/**
 * Tint of the stand-in picture: Figma's image placeholder (Highlight/Light), drawn on the image well
 * (`colorScheme.surfaceVariant`). Decorative, and no theme role fits it, so it stays a fixed accent.
 */
private val PlaceholderTint = Color(0xFFB4DBFF)

/**
 * A sticker picture by manifest id ([imageId], the same id as `StickerCatalog` and `imageId` on the
 * models). The SVGs are bundled in `files/stickers/<id>.svg` by `scripts/copy-stickers.sh`.
 *
 * A null id, an id that isn't bundled, or a picture that fails to load shows the image placeholder
 * instead; it never throws. Pass [contentDescription] = null where a label already names the item.
 */
@Composable
fun StickerImage(
    imageId: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderSize: Dp = 32.dp,
) {
    val context = LocalPlatformContext.current
    val loader = remember(context) { stickerImageLoader(context) }
    var failed by remember(imageId) { mutableStateOf(imageId == null) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (failed) {
            Icon(
                painter = painterResource(Res.drawable.ic_image_placeholder),
                contentDescription = null,
                modifier = Modifier
                    .size(placeholderSize)
                    .then(
                        if (contentDescription != null) {
                            Modifier.semantics { this.contentDescription = contentDescription }
                        } else {
                            Modifier
                        },
                    ),
                tint = PlaceholderTint,
            )
        } else {
            val request = remember(context, imageId) {
                val path = "files/stickers/${requireNotNull(imageId)}.svg"
                ImageRequest.Builder(context).data(BundledSvg(path)).build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                imageLoader = loader,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onState = { if (it is AsyncImagePainter.State.Error) failed = true },
            )
        }
    }
}

/** Coil model for an SVG bundled in core/ui's compose resources, by its [path] there (files/...). */
internal data class BundledSvg(val path: String)

private class BundledSvgFetcher(private val path: String, private val options: Options) : Fetcher {
    @OptIn(ExperimentalResourceApi::class)
    override suspend fun fetch(): FetchResult {
        // Throws for a file that isn't bundled; Coil turns that into an error state.
        val bytes = Res.readBytes(path)
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = "image/svg+xml",
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<BundledSvg> {
        override fun create(data: BundledSvg, options: Options, imageLoader: ImageLoader): Fetcher =
            BundledSvgFetcher(data.path, options)
    }
}

private val BundledSvgKeyer = Keyer<BundledSvg> { data, _ -> "bundled:${data.path}" }

// One loader for every sticker and step template layer on screen, so decoded pictures are shared through its
// memory cache. It is private to core/ui rather than the app's singleton loader, so StickerImage works in any app
// without setup and doesn't change how other images load.
private var stickerLoader: ImageLoader? = null

internal fun stickerImageLoader(context: PlatformContext): ImageLoader = stickerLoader ?: ImageLoader.Builder(context)
    .components {
        add(BundledSvgKeyer, BundledSvg::class)
        add(BundledSvgFetcher.Factory(), BundledSvg::class)
        add(SvgDecoder.Factory())
    }
    .build()
    .also { stickerLoader = it }
