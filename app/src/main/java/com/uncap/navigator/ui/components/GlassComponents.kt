package com.uncap.navigator.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uncap.navigator.ui.theme.UncapTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    accentBorder: Boolean = false,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val uc = UncapTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val bgBrush = Brush.linearGradient(
        listOf(uc.glassElevated, uc.glass)
    )
    val borderColor = if (accentBorder) uc.glassBorderAccent else uc.glassBorder
    Column(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .border(1.dp, borderColor, shape)
            .let { if (onClick != null) it.clickable { onClick() } else it }
            .padding(padding),
        content = content
    )
}

@Composable
fun UncapLogoMark(size: Dp = 44.dp, unlockProgress: Float = 1f) {
    val uc = UncapTheme.colors
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.40f
        val stroke = w * 0.085f

        drawCircle(
            brush = Brush.radialGradient(listOf(uc.primary.copy(alpha = 0.28f), Color.Transparent), center = Offset(cx, cy), radius = r * 1.45f),
            radius = r * 1.45f,
            center = Offset(cx, cy)
        )

        // Unlocked glowing electric-blue-to-cyan arc
        val sweep = 290f * unlockProgress.coerceIn(0.15f, 1f)
        drawArc(
            brush = Brush.sweepGradient(listOf(uc.primary, uc.secondary, uc.primary)),
            startAngle = -15f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2, r * 2),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Bright cyan spark in the unlocked gap
        val dotAngle = Math.toRadians(-46.0)
        val dx = cx + (r * cos(dotAngle)).toFloat()
        val dy = cy + (r * sin(dotAngle)).toFloat()
        drawCircle(uc.secondary, radius = stroke * 0.65f, center = Offset(dx, dy))

        // Inner U glyph
        val uStroke = Stroke(width = stroke * 0.72f, cap = StrokeCap.Round)
        val ux = w * 0.14f
        val utop = cy - h * 0.13f
        val ubot = cy + h * 0.04f
        drawLine(uc.textPrimary, Offset(cx - ux, utop), Offset(cx - ux, ubot), strokeWidth = uStroke.width, cap = StrokeCap.Round)
        drawLine(uc.textPrimary, Offset(cx + ux, utop), Offset(cx + ux, ubot), strokeWidth = uStroke.width, cap = StrokeCap.Round)
        drawArc(
            color = uc.textPrimary,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - ux, ubot - ux),
            size = Size(ux * 2, ux * 2),
            style = uStroke
        )
    }
}

@Composable
fun AiAnalysisOrb(active: Boolean, size: Dp = 44.dp) {
    val uc = UncapTheme.colors
    val inf = rememberInfiniteTransition(label = "orb")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "rot"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Canvas(modifier = Modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val r = (minOf(this.size.width, this.size.height) * 0.38f) * if (active) pulse else 0.92f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    (if (active) uc.secondary else uc.primary).copy(alpha = if (active) 0.5f else 0.2f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = r * 1.6f
            ),
            radius = r * 1.6f,
            center = Offset(cx, cy)
        )
        drawArc(
            brush = Brush.sweepGradient(listOf(uc.primary, uc.secondary, uc.primary)),
            startAngle = if (active) angle else 0f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2, r * 2),
            style = Stroke(width = 6f, cap = StrokeCap.Round)
        )
        drawCircle(if (active) uc.secondary else uc.primary, radius = r * 0.32f, center = Offset(cx, cy))
    }
}

@Composable
fun CountdownRing(
    remainingSeconds: Int,
    totalSeconds: Int,
    size: Dp = 64.dp
) {
    val uc = UncapTheme.colors
    val frac = if (totalSeconds > 0) (remainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f) else 0f
    val col = when {
        remainingSeconds <= 0 -> uc.success
        remainingSeconds <= 3 -> uc.warning
        else -> uc.secondary
    }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7f
            val inset = stroke / 2f
            val sz = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(uc.glassBorder, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(stroke))
            drawArc(col, -90f, 360f * frac, false, Offset(inset, inset), sz, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(
            text = if (remainingSeconds > 0) "${remainingSeconds}s" else "OK",
            color = uc.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
fun StatusBadge(text: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(0.8.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
