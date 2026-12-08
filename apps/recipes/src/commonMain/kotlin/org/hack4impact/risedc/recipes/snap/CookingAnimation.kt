package org.hack4impact.risedc.recipes.snap

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * While Gemini works: a mixing bowl with a spoon stirring and steam curling up out of it. Decoration only (the
 * message under it says what's happening), so screen readers skip it. A bowl, not a pot on a stove, because the
 * recipes are no-stove ones.
 */
@Composable
fun CookingAnimation(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "cooking")
    // One turn of the spoon; the steam runs on the same clock at its own pace.
    val turn by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(STIR_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "stir",
    )
    val steam by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(STEAM_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "steam",
    )
    val bowl = MaterialTheme.colorScheme.primary
    val inside = MaterialTheme.colorScheme.primaryContainer
    val spoon = MaterialTheme.colorScheme.onSurface
    val wisp = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.size(width = 180.dp, height = 160.dp).clearAndSetSemantics {}) {
        val cx = size.width / 2
        val rimY = size.height * 0.52f
        val r = size.width * 0.36f
        val rimHeight = r * 0.38f

        drawSteam(cx, rimY - rimHeight / 2, r, steam, wisp)

        // The far half of the rim and the food inside.
        drawOval(inside, Offset(cx - r, rimY - rimHeight / 2), Size(r * 2, rimHeight))

        // The spoon goes round: its tip traces a small oval inside the bowl, the handle leans the other way.
        val angle = turn * 2 * PI
        val tip = Offset(cx + (r * 0.45f * cos(angle)).toFloat(), rimY + (rimHeight * 0.18f * sin(angle)).toFloat())
        val handleEnd = Offset(cx - (r * 0.25f * cos(angle)).toFloat() + r * 0.35f, rimY - r * 1.05f)
        drawLine(spoon, handleEnd, tip, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
        drawOval(spoon, Offset(tip.x - 9.dp.toPx(), tip.y - 5.dp.toPx()), Size(18.dp.toPx(), 10.dp.toPx()))

        // The near half of the bowl hides the spoon's head, so it looks like it's in the food.
        val body = Path().apply {
            moveTo(cx - r, rimY)
            arcTo(Rect(cx - r, rimY - r * 0.9f, cx + r, rimY + r * 0.9f), 180f, -180f, false)
            close()
        }
        drawPath(body, bowl)
        drawArc(
            color = bowl,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - r, rimY - rimHeight / 2),
            size = Size(r * 2, rimHeight),
            style = Stroke(width = 5.dp.toPx()),
        )
        // The foot.
        drawRoundRect(
            bowl,
            topLeft = Offset(cx - r * 0.35f, rimY + r * 0.86f),
            size = Size(r * 0.7f, 8.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
        )
    }
}

/** Three wisps that rise from the bowl, sway, and fade, each a third of a cycle behind the last. */
private fun DrawScope.drawSteam(cx: Float, fromY: Float, r: Float, progress: Float, color: Color) {
    val rise = r * 1.1f
    repeat(WISPS) { i ->
        val t = (progress + i.toFloat() / WISPS) % 1f
        val x0 = cx + (i - 1) * r * 0.5f
        val y0 = fromY - t * rise * 0.5f
        val alpha = sin(t * PI).toFloat() * 0.55f
        val path = Path().apply {
            moveTo(x0, y0)
            val steps = 12
            for (s in 1..steps) {
                val f = s.toFloat() / steps
                val y = y0 - f * rise * 0.45f
                val x = x0 + sin((f * 2 + t * 2) * PI).toFloat() * r * 0.09f
                lineTo(x, y)
            }
        }
        drawPath(path, color.copy(alpha = alpha), style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
    }
}

private const val STIR_MILLIS = 1_600
private const val STEAM_MILLIS = 2_400
private const val WISPS = 3
