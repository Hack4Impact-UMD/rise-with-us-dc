package org.hack4impact.risedc.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Primary-color band across the top (drawn under the status bar; [bandContent] can
 * hold the recipe photo later) with BackButton(OnColor) on it. A white sheet with
 * rounded top corners overlaps the band and holds the title, optional subtitle and a
 * scrolling content slot.
 *
 * Needs edge-to-edge so the band reaches behind the status bar.
 * [content] sits inside a verticalScroll Column, so don't put a LazyColumn in it.
 * [bottomBar], if given, is pinned under the scrolling content (for example a button); the caller then
 * handles the navigation-bar inset. [centerTitle] centers the title. [contentMaxWidth] is the widest the
 * sheet's content grows, centered on the sheet (its 28dp margins included); by default it fills the sheet.
 */
@Composable
fun BandSheetScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    bandHeight: Dp = 200.dp, // band height below the status bar
    sheetOverlap: Dp = 24.dp, // how far the sheet rises over the band
    bandContent: @Composable BoxScope.() -> Unit = {},
    centerTitle: Boolean = false,
    contentMaxWidth: Dp = Dp.Unspecified,
    bottomBar: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxSize().background(colors.surface)) {
        val compact = maxHeight < 480.dp
        val effectiveBandHeight = if (compact) minOf(bandHeight, 80.dp) else bandHeight
        // Band: background first so it also covers the status bar area.
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.primary)
                .statusBarsPadding()
                .height(effectiveBandHeight),
            content = bandContent,
        )

        // Sheet
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(Modifier.height(effectiveBandHeight - sheetOverlap))
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = colors.surface,
            ) {
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .wrapContentWidth()
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                    ) {
                        Text(
                            text = title,
                            modifier = Modifier
                                .then(if (centerTitle) Modifier.fillMaxWidth() else Modifier)
                                .padding(top = 36.dp)
                                .semantics { heading() },
                            textAlign = if (centerTitle) TextAlign.Center else TextAlign.Start,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                modifier = Modifier.padding(top = 12.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        content()
                        if (bottomBar == null) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    }
                    if (bottomBar != null) Box(Modifier.fillMaxWidth(), content = bottomBar)
                }
            }
        }

        // Back button on the band (same place as ScreenHeader's)
        BackButton(
            onClick = onBack,
            style = BackButtonStyle.OnColor,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 16.dp, top = 8.dp)
                .align(Alignment.TopStart),
        )
    }
}
