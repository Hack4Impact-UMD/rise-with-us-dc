package org.hack4impact.risedc.core.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.hack4impact.risedc.core.ui.resources.Res
import org.hack4impact.risedc.core.ui.resources.ic_close
import org.hack4impact.risedc.core.ui.resources.ic_help
import org.hack4impact.risedc.core.ui.resources.ic_listen
import org.hack4impact.risedc.core.ui.theme.RiseNavy
import org.hack4impact.risedc.core.ui.theme.RiseSlate
import org.hack4impact.risedc.core.ui.theme.SecondaryButtonColor
import org.jetbrains.compose.resources.painterResource

private val WIDE_LAYOUT_MIN_WIDTH = 600.dp
private val SIDE_SHEET_WIDTH = 440.dp

private val SHEET_CORNER = 12.dp
private val CARD_CORNER = 8.dp
private val CardColor = Color(0xFFF8F9FE)
private val PictureIconColor = Color(0xFFB4DBFF)
private val CARD_HEIGHT = 80.dp
private val LINE_ICON_SIZE = 24.dp
private val LEG_ICON_SIZE = 22.dp
private val BUTTON_GAP = 20.dp
private val ButtonShape = RoundedCornerShape(4.dp)
private const val STACK_BUTTONS_FONT_SCALE = 1.3f
private val TEXT_SIZE = 20.sp
private val Track = Color(0xFFBBBCC9)
private val HandleColor = Color(0x809294A1)
private const val TAG = "tag"
private val TAG_CORNER = 4.dp
private val TAG_BORDER_INSET = 2.dp
private val TAG_PADDING = 8.dp

// Centers the smaller tag text on the line.
private val TAG_RAISE = BaselineShift(0.1f)

private val CLOSE_SIZE = 56.dp

// Tag padding plus the gap to the next word; doesn't break.
private const val TAG_SPACER = "\u2007"

/** One segment of the progress bar; [filled] is 0 to 1. */
data class TripLegProgress(val icon: Painter, val filled: Float)

/**
 * Shared layout for trip steps. On a wide screen the sheet is a side panel. [backdrop] gets the height the
 * sheet covers (0 beside a side panel).
 */
@Composable
fun TripStepScaffold(
    destination: String,
    heading: String,
    headingIcon: Painter,
    line: AnnotatedString,
    circle: @Composable () -> Unit,
    timeLeft: String?,
    legs: List<TripLegProgress>,
    progressDescription: String,
    onListen: () -> Unit,
    onHelp: () -> Unit,
    confirmingClose: Boolean,
    onClose: () -> Unit,
    onCancelClose: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
    status: String? = null,
    lineIcon: Painter? = null,
    /** The destination's photo, if it has one. */
    picture: Painter? = null,
    /** Who to credit for [picture], shown under the name (Google requires it for its photos). */
    pictureCredit: String? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
    backdrop: @Composable (bottomInset: Dp) -> Unit = {},
) {
    var rootTop by remember { mutableFloatStateOf(0f) }
    var sheetTop by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(
        // Read by screen readers when the step appears.
        modifier.semantics { paneTitle = heading }.fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onGloballyPositioned { rootTop = it.positionInRoot().y },
    ) {
        val sheet = @Composable { sheetModifier: Modifier ->
            Sheet(sheetModifier, content = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(headingIcon, null, Modifier.size(LINE_ICON_SIZE), tint = RiseNavy)
                    Text(
                        heading,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = RiseNavy,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Icon beside the first line; a spacer keeps the text aligned without one.
                    lineIcon?.let {
                        Icon(it, null, Modifier.padding(top = 2.dp).size(LINE_ICON_SIZE), tint = RiseSlate)
                    } ?: Spacer(Modifier.width(LINE_ICON_SIZE))
                    TaggedText(line)
                }
                status?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) { circle() }
                timeLeft?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = TEXT_SIZE,
                        fontWeight = FontWeight.SemiBold,
                        color = RiseNavy,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
                TripProgressBar(legs, progressDescription)
            }, buttons = {
                val buttonText = MaterialTheme.typography.bodyLarge
                ButtonPair(
                    Modifier,
                    {
                        RiseButton(
                            "Listen",
                            onListen,
                            it,
                            shape = ButtonShape,
                            textStyle = buttonText,
                            style = RiseButtonStyle.Dark,
                            leadingIcon = painterResource(Res.drawable.ic_listen),
                        )
                    },
                    {
                        RiseButton(
                            "Help",
                            onHelp,
                            it,
                            shape = ButtonShape,
                            textStyle = buttonText,
                            leadingIcon = painterResource(Res.drawable.ic_help),
                        )
                    },
                )
            })
        }
        if (confirmingClose) LeaveTripDialog(onStay = onCancelClose, onLeave = onLeave)
        val wide = maxWidth >= WIDE_LAYOUT_MIN_WIDTH
        // Fills the area the sheet doesn't cover.
        val height = maxHeight
        val covered = sheetTop?.takeUnless { wide }?.let { with(LocalDensity.current) { height - it.toDp() } }
        Box(if (wide) Modifier.fillMaxHeight().width(maxWidth - SIDE_SHEET_WIDTH) else Modifier.fillMaxSize()) {
            backdrop(covered ?: 0.dp)
        }
        // Draws under the navigation bar; the content inside is inset.
        val content = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        if (wide) {
            Row(content) {
                Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopBar(destination, picture, pictureCredit, onClose)
                    extra()
                }
                sheet(Modifier.width(SIDE_SHEET_WIDTH).fillMaxHeight())
            }
        } else {
            Column(content) {
                Column(
                    Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TopBar(destination, picture, pictureCredit, onClose)
                    extra()
                }
                Spacer(Modifier.weight(1f))
                sheet(Modifier.fillMaxWidth().onGloballyPositioned { sheetTop = it.positionInRoot().y - rootTop })
            }
        }
    }
}

@Composable
private fun TopBar(destination: String, picture: Painter?, credit: String?, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledIconButton(
            onClick = onClose,
            modifier = Modifier.size(CLOSE_SIZE),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = SecondaryButtonColor,
                contentColor = Color.White,
            ),
        ) {
            Icon(painterResource(Res.drawable.ic_close), contentDescription = "Leave trip", Modifier.size(28.dp))
        }
        Surface(
            shape = RoundedCornerShape(CARD_CORNER),
            color = CardColor,
            modifier = Modifier.weight(1f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PictureWell(picture, Modifier.size(CARD_HEIGHT), iconTint = PictureIconColor)
                Column(Modifier.padding(horizontal = 16.dp)) {
                    // Capped so the step stays in view at large font sizes.
                    Text(
                        destination,
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = TEXT_SIZE,
                        fontWeight = FontWeight.SemiBold,
                        color = RiseNavy,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    credit?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = RiseNavy,
                            // Never cut off: Google's terms require the whole credit.
                            modifier = Modifier.semantics { invisibleToUser() },
                        )
                    }
                }
            }
        }
    }
}

/** Appends [text] as a tag, drawn as a rounded box behind it. [bordered] adds a white inner border. */
fun AnnotatedString.Builder.appendTag(
    text: String,
    background: Color,
    textColor: Color,
    fontSize: TextUnit,
    bordered: Boolean = false,
) {
    pushStringAnnotation(TAG, "${background.toArgb()},$bordered")
    withStyle(SpanStyle(color = textColor, fontSize = fontSize, baselineShift = TAG_RAISE)) {
        // No-break spaces keep the tag on one line.
        append(TAG_SPACER + text.replace(' ', '\u00A0') + TAG_SPACER)
    }
    pop()
}

/** The line, with its tags' boxes drawn behind each line of text they cover. */
@Composable
private fun TaggedText(line: AnnotatedString) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        line,
        style = MaterialTheme.typography.titleLarge,
        fontSize = TEXT_SIZE,
        color = RiseSlate,
        onTextLayout = { layout = it },
        modifier = Modifier.drawBehind {
            val text = layout ?: return@drawBehind
            line.getStringAnnotations(TAG, 0, line.length).forEach { tag ->
                val (argb, bordered) = tag.item.split(",")
                for (row in text.getLineForOffset(tag.start)..text.getLineForOffset(tag.end - 1)) {
                    // Measured from the letters, not the spacers.
                    var start = maxOf(tag.start, text.getLineStart(row))
                    var end = minOf(tag.end, text.getLineEnd(row, visibleEnd = true))
                    while (start < end && line[start].isWhitespace()) start++
                    while (end > start && line[end - 1].isWhitespace()) end--
                    if (start >= end) continue
                    // A tag that starts a line aligns with the text edge.
                    val rowStart = text.getLineStart(row)
                    val left = if (line.substring(rowStart, start).isBlank()) {
                        text.getLineLeft(row)
                    } else {
                        text.getBoundingBox(start).left - TAG_PADDING.toPx()
                    }
                    val box = Rect(
                        left,
                        text.getLineTop(row),
                        text.getBoundingBox(end - 1).right + TAG_PADDING.toPx(),
                        text.getLineBottom(row),
                    )
                    drawRoundRect(Color(argb.toInt()), box.topLeft, box.size, CornerRadius(TAG_CORNER.toPx()))
                    if (bordered.toBoolean()) {
                        val inset = box.deflate(TAG_BORDER_INSET.toPx())
                        drawRoundRect(
                            Color.White,
                            inset.topLeft,
                            inset.size,
                            CornerRadius((TAG_CORNER - TAG_BORDER_INSET).toPx()),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                }
            }
        },
    )
}

/** Side by side, or stacked when large text would break the labels. */
@Composable
private fun ButtonPair(
    modifier: Modifier,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (LocalDensity.current.fontScale >= STACK_BUTTONS_FONT_SCALE) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Sheet(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(topStart = SHEET_CORNER, topEnd = SHEET_CORNER),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(horizontal = 28.dp)) {
            // Decorative; the sheet doesn't drag.
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp).size(42.dp, 4.dp)
                    .background(HandleColor, CircleShape),
            )
            // Scrolls when it doesn't fit; the buttons stay in view.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
                content()
            }
            Column(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(top = 28.dp, bottom = 8.dp),
                content = buttons,
            )
        }
    }
}

/** One segment per leg, filled as it is done. */
@Composable
private fun TripProgressBar(legs: List<TripLegProgress>, description: String) {
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        legs.forEach { leg ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Track)) {
                    Box(Modifier.fillMaxWidth(leg.filled.coerceIn(0f, 1f)).height(8.dp).background(RiseNavy))
                }
                Icon(leg.icon, null, Modifier.padding(top = 16.dp).size(LEG_ICON_SIZE), tint = RiseNavy)
            }
        }
    }
}

/** Asks once before leaving the trip. Tapping outside or Back keeps going. */
@Composable
private fun LeaveTripDialog(onStay: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        shape = RoundedCornerShape(12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("Leave this trip?", fontWeight = FontWeight.Bold, color = RiseNavy)
        },
        dismissButton = {
            RiseButton("Keep going", onStay, shape = ButtonShape, style = RiseButtonStyle.Secondary)
        },
        confirmButton = {
            RiseButton("Leave trip", onLeave, Modifier.padding(start = 4.dp), shape = ButtonShape)
        },
    )
}
