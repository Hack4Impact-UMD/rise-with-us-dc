package org.hack4impact.risedc.core.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.ScreenHeader

/**
 * The shared components on one page (task 07), opened from Transit's Dev page: debug builds only, so its words aren't
 * string resources. It shows the same samples as the `@Preview`s in ComponentSamples.kt. The whole-screen scaffolds
 * (BandSheetScaffold, TripStepScaffold) only have previews or their own screens.
 */
@Composable
fun ComponentGallery(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        ScreenHeader("Components", onBack = onBack)
        GallerySection("RiseButton") { RiseButtonSamples() }
        GallerySection("BackButton") { BackButtonSamples() }
        GallerySection("ScreenHeader") { ScreenHeaderSample() }
        GallerySection("BrandHeader") { BrandHeaderSample() }
        GallerySection("CheckRow") { CheckRowSamples() }
        GallerySection("IngredientTile, CheckTile, AddTile") { TileSamples() }
        GallerySection("PictureCard") { PictureCardSamples() }
        GallerySection("PictureCardList") { PictureCardListSample() }
        GallerySection("StickerImage") { StickerImageSamples() }
        GallerySection("StepTemplateImage") { StepTemplateSample() }
    }
}

@Composable
private fun GallerySection(name: String, sample: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        HorizontalDivider()
        Text(
            name,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        sample()
    }
}
