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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.transit.PlacePhoto
import org.hack4impact.risedc.core.ui.components.PictureWell
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.core.ui.components.RiseButtonStyle
import org.hack4impact.risedc.transit.photos.googleCreditLinks
import org.hack4impact.risedc.transit.photos.rememberBytes
import org.hack4impact.risedc.transit.photos.rememberCamera
import org.hack4impact.risedc.transit.photos.rememberPhoto
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_choose_photo
import org.hack4impact.risedc.transit.resources.home_photo_failed
import org.hack4impact.risedc.transit.resources.home_photo_guidance
import org.hack4impact.risedc.transit.resources.home_remove_photo
import org.hack4impact.risedc.transit.resources.home_take_photo
import org.jetbrains.compose.resources.stringResource

/**
 * The open place's picture: its staff photo, else Google's (with the credit Google requires), else the empty
 * picture. The name beside it carries the meaning, so the picture has no description.
 */
@Composable
internal fun PlacePicture(place: Place, googlePhoto: PlacePhoto?, modifier: Modifier) {
    val own = rememberPhoto(place.photo)
    val google = rememberBytes(googlePhoto?.bytes?.takeIf { place.photo == null })
    Column {
        PictureWell(own ?: google, modifier)
        if (own == null && google != null && googlePhoto != null) {
            Text(
                googleCreditLinks(googlePhoto.credits),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Staff mode: take or choose the place's photo, or remove it. Only where photos can be kept (not the browser). */
@Composable
internal fun PhotoButtons(place: Place, state: HomeState, actions: HomeActions) {
    val camera = rememberCamera(actions.onAddPhoto)
    val files = rememberFilePickerLauncher(type = FileKitType.Image) { picked -> picked?.let(actions.onAddPhoto) }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The project's rule: no participant photos anywhere.
        Text(
            stringResource(Res.string.home_photo_guidance),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            camera?.let {
                RiseButton(
                    stringResource(Res.string.home_take_photo),
                    it,
                    Modifier.weight(1f),
                    style = RiseButtonStyle.Secondary,
                )
            }
            RiseButton(
                stringResource(Res.string.home_choose_photo),
                { files.launch() },
                Modifier.weight(1f),
                style = RiseButtonStyle.Secondary,
            )
        }
        if (place.photo != null) {
            RiseButton(
                stringResource(Res.string.home_remove_photo),
                actions.onRemovePhoto,
                Modifier.fillMaxWidth(),
                style = RiseButtonStyle.Secondary,
            )
        }
        if (state.photoFailed) {
            Text(
                stringResource(Res.string.home_photo_failed),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
