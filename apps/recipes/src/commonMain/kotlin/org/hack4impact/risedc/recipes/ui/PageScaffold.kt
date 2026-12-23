package org.hack4impact.risedc.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.ui.components.BackButton
import org.hack4impact.risedc.core.ui.components.BackButtonStyle
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.back
import org.jetbrains.compose.resources.stringResource

/** Side margin of a page (Figma: 28dp on a 375dp phone). */
internal val PageMargin = 28.dp

/** Widest a page's content grows on a tablet, so rows and buttons don't stretch across the screen. */
internal val PageMaxWidth = 720.dp

/** The same for pages that use the room: a second column (Groceries' numbers, Add Recipe) or more tiles in a row. */
internal val WidePageMaxWidth = 960.dp

/** Figma's buttons are 4dp-rounded rectangles, not pills. */
internal val PageButtonShape = RoundedCornerShape(4.dp)

/**
 * The page layout shared by Groceries, the custom recipe screens and the Recipes list (design rule 1):
 * back button, [titleIcon] and [title]; [top] (Groceries Home's Use Last-Made List); a section heading
 * (left out when [sectionTitle] is null; the content then sets its own top gap); the content, which
 * scrolls itself; an optional full-width [primaryButton] pinned at the bottom. The [navBar] goes where
 * [NavBarLayout] puts it, and the page grows up to [maxWidth] in the rest of the screen. On a short screen
 * (landscape phone, big font) the part above the content scrolls with it, so the content always has
 * room. [spacing] sets the gaps in the heading.
 */
@Composable
internal fun PageScaffold(
    title: String,
    titleIcon: Painter,
    sectionIcon: Painter?,
    sectionTitle: String?,
    onBack: () -> Unit,
    primaryButton: (@Composable () -> Unit)?,
    navBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.headlineLarge,
    spacing: HeadingSpacing = HeadingSpacing.Groceries,
    maxWidth: Dp = PageMaxWidth,
    top: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavBarLayout(navBar, modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.surface)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = maxWidth).fillMaxWidth().weight(1f)) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // The heading is mostly text, so it grows with the font size.
                    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val available = maxHeight
                    // Short screen, big font, or the keyboard is up: the heading scrolls away so the
                    // content keeps a full screen of room (it scrolls itself once the heading is gone).
                    // Only the modifiers change between the two, never the tree, so switching (as the
                    // keyboard opens) doesn't rebuild the content and take the focus off a text field.
                    val compact = available < CompactContentHeight * fontScale
                    val scroll = rememberScrollState()
                    Column(Modifier.fillMaxSize().then(if (compact) Modifier.verticalScroll(scroll) else Modifier)) {
                        PageHeading(onBack, title, titleIcon, titleStyle, sectionIcon, sectionTitle, spacing, top)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .then(if (compact) Modifier.height(available) else Modifier.weight(1f)),
                        ) { content() }
                    }
                }
                if (primaryButton != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 16.dp)) {
                        primaryButton()
                    }
                }
            }
        }
    }
}

/**
 * The gaps in a [PageScaffold] heading: above the title row, after the back button and the title icon,
 * above [top], above the section heading (with and without [top]) and below it.
 */
internal data class HeadingSpacing(
    val aboveTitle: Dp,
    val afterBack: Dp,
    val afterTitleIcon: Dp,
    val aboveTop: Dp,
    val aboveSection: Dp,
    val aboveSectionAfterTop: Dp,
    val belowSection: Dp,
) {
    companion object {
        val Groceries = HeadingSpacing(20.dp, 8.dp, 8.dp, 16.dp, 16.dp, 16.dp, 16.dp)
    }
}

/**
 * Below this height (what is left above the pinned button, at 100% font; it is scaled by the font size),
 * the heading would leave too little room for the content: the heading alone is about 200dp at 100%.
 */
private val CompactContentHeight = 480.dp

/** Back button, [titleIcon] and [title]; then [top]; then the section heading, if there is one. */
@Composable
private fun PageHeading(
    onBack: () -> Unit,
    title: String,
    titleIcon: Painter,
    titleStyle: TextStyle,
    sectionIcon: Painter?,
    sectionTitle: String?,
    spacing: HeadingSpacing,
    top: (@Composable ColumnScope.() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = PageMargin - 4.dp, end = PageMargin, top = spacing.aboveTitle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = onBack, style = BackButtonStyle.OnLight, label = stringResource(Res.string.back))
            Spacer(Modifier.width(spacing.afterBack))
            Icon(titleIcon, contentDescription = null, modifier = Modifier.size(24.dp), tint = colors.primary)
            Spacer(Modifier.width(spacing.afterTitleIcon))
            Text(
                text = title,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = titleStyle,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
        if (top != null) {
            Column(Modifier.padding(horizontal = PageMargin).padding(top = spacing.aboveTop), content = top)
        }
        if (sectionTitle != null) {
            SectionHeading(
                sectionIcon,
                sectionTitle,
                top = if (top != null) spacing.aboveSectionAfterTop else spacing.aboveSection,
                bottom = spacing.belowSection,
            )
        }
    }
}

@Composable
private fun SectionHeading(icon: Painter?, title: String, top: Dp, bottom: Dp) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = PageMargin, end = PageMargin, top = top, bottom = bottom),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = colors.onSurface)
        }
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
    }
}
