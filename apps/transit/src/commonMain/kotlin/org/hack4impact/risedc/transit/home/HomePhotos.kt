package org.hack4impact.risedc.transit.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.ui.components.PictureWell
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.transit.photos.rememberCamera
import org.hack4impact.risedc.transit.photos.rememberPhoto
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_choose_photo
import org.hack4impact.risedc.transit.resources.home_photo_failed
import org.hack4impact.risedc.transit.resources.home_photo_guidance
import org.hack4impact.risedc.transit.resources.home_remove_photo
import org.hack4impact.risedc.transit.resources.home_take_photo
import org.jetbrains.compose.resources.stringResource

/** The open place's picture: its photo, or the empty picture. The name beside it carries the meaning. */
@Composable
internal fun PlacePicture(place: Place, modifier: Modifier) {
    PictureWell(rememberPhoto(place.photo), modifier)
}

/** Take or choose the place's photo, or remove it. Only where photos can be kept (not the browser). */
@Composable
internal fun PhotoButtons(place: Place, state: HomeState, actions: HomeActions) {
    PhotoButtons(
        hasPhoto = place.photo != null,
        failed = state.photoFailed,
        onAddPhoto = actions.onAddPhoto,
        onFailed = actions.onPhotoFailed,
        onRemovePhoto = actions.onRemovePhoto,
    )
}

/**
 * Take or choose a photo (the camera's is a temporary file: true), or remove the one there is. Shared by Home and
 * Settings' Add Location. Only where photos can be kept (not the browser).
 */
@Composable
internal fun PhotoButtons(
    hasPhoto: Boolean,
    failed: Boolean,
    onAddPhoto: (PlatformFile, Boolean) -> Unit,
    onFailed: () -> Unit,
    onRemovePhoto: () -> Unit,
    modifier: Modifier = Modifier.padding(top = 12.dp),
) {
    val camera = rememberCamera({ onAddPhoto(it, true) }, onFailed)
    val files = rememberFilePickerLauncher(type = FileKitType.Image) { picked -> picked?.let { onAddPhoto(it, false) } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The project's rule: no participant photos anywhere.
        Text(
            stringResource(Res.string.home_photo_guidance),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // Side by side, or one above the other at large text sizes, where two labels won't fit across.
        val stacked = LocalDensity.current.fontScale >= LARGE_TEXT
        val width = if (stacked) Modifier.fillMaxWidth() else Modifier
        val buttons: @Composable (Modifier) -> Unit = { each ->
            camera?.let {
                RiseButton(stringResource(Res.string.home_take_photo), it, each, style = RiseButtonStyle.Secondary)
            }
            RiseButton(stringResource(Res.string.home_choose_photo), {
                files.launch()
            }, each, style = RiseButtonStyle.Secondary)
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons(width) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons(Modifier.weight(1f)) }
        }
        if (hasPhoto) {
            RiseButton(
                stringResource(Res.string.home_remove_photo),
                onRemovePhoto,
                Modifier.fillMaxWidth(),
                style = RiseButtonStyle.Secondary,
            )
        }
        if (failed) {
            Text(
                stringResource(Res.string.home_photo_failed),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private const val LARGE_TEXT = 1.3f
