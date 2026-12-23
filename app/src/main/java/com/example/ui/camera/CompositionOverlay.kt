package com.example.ui.camera

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.FocalPoint
import com.example.domain.FocalSource
import com.example.domain.GridMode
import com.example.domain.LiveAnalysisState
import com.example.ml.CompositionEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.GridLineIvory
import com.example.ui.theme.GridLineSubtle
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OpticalIvory
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed precision camera overlay rendering:
 * - Rule of Thirds / Golden Ratio / Diagonal composition grid
 * - Glowing power-point reticles
 * - ML Kit focal point corner brackets + labels
 * - Directional adjustment vector arrow toward nearest power point
 * - Sensor-driven horizon level line
 * - Tap-to-focus animated ring
 */
@Composable
fun CompositionOverlay(
    analysis: LiveAnalysisState,
    gridMode: GridMode,
    mlOverlayEnabled: Boolean,
    showVectors: Boolean,
    showHorizon: Boolean,
    focusTapOffset: Offset?,
    focusTapAlpha: Float,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reticle_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Composition grid lines
        when (gridMode) {
            GridMode.THIRDS -> drawGridLines(w, h, 1f / 3f, 2f / 3f)
            GridMode.GOLDEN -> drawGridLines(w, h, 0.382f, 0.618f)
            GridMode.DIAGONAL -> drawDiagonalGrid(w, h)
            GridMode.OFF -> Unit
        }

        // 2. Power points (highlighted when targeted / locked)
        if (gridMode != GridMode.OFF || mlOverlayEnabled) {
            val powerPoints = CompositionEngine.powerPointsFor(gridMode)
            val targetPoint = analysis.framingSuggestion?.targetPoint
            val isLocked = analysis.framingSuggestion?.isLocked == true

            powerPoints.forEach { pp ->
                val cx = pp.x * w
                val cy = pp.y * h
                val isTarget = mlOverlayEnabled && targetPoint != null &&
                    abs(pp.x - targetPoint.x) < 0.01f && abs(pp.y - targetPoint.y) < 0.01f

                if (isTarget) {
                    val accent = if (isLocked) EmeraldLock else AmberGold
                    val ringRadius = (if (isLocked) 15.dp.toPx() else 12.dp.toPx()) * pulse
                    drawCircle(
                        color = accent.copy(alpha = if (isLocked) 0.25f else 0.16f),
                        radius = ringRadius + 5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = accent,
                        radius = ringRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isLocked) 2.2.dp.toPx() else 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = accent,
                        radius = 3.8.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                } else {
                    drawCircle(
                        color = GridLineIvory.copy(alpha = 0.45f),
                        radius = 2.6.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        // 3. Sensor-driven horizon level line
        if (showHorizon && analysis.horizon.isAvailable) {
            drawHorizonIndicator(
                rollDegrees = analysis.horizon.rollDegrees,
                isLevel = analysis.horizon.isLevel,
                w = w,
                h = h
            )
        }

        // 4. ML Focal Point brackets & directional framing arrow
        if (mlOverlayEnabled) {
            val primary = analysis.primaryFocal
            val suggestion = analysis.framingSuggestion

            // Secondary detected objects/faces drawn subtly
            analysis.focalPoints.forEach { fp ->
                if (primary == null || fp.id != primary.id) {
                    drawBracketBox(
                        focal = fp,
                        w = w,
                        h = h,
                        color = OpticalIvory.copy(alpha = 0.38f),
                        strokePx = 1.2.dp.toPx(),
                        drawLabel = false,
                        textMeasurer = textMeasurer
                    )
                }
            }

            if (primary != null) {
                val accent = if (suggestion?.isLocked == true) EmeraldLock else AmberGold
                drawBracketBox(
                    focal = primary,
                    w = w,
                    h = h,
                    color = accent,
                    strokePx = 2.2.dp.toPx(),
                    drawLabel = true,
                    textMeasurer = textMeasurer
                )

                val anchor = Offset(primary.anchorX * w, primary.anchorY * h)
                drawCircle(
                    color = accent.copy(alpha = 0.25f),
                    radius = 10.dp.toPx(),
                    center = anchor
                )
                drawCircle(
                    color = accent,
                    radius = 4.dp.toPx(),
                    center = anchor
                )

                // Directional vector arrow toward optimal power point
                if (showVectors && suggestion != null && !suggestion.isLocked) {
                    val target = Offset(
                        suggestion.targetPoint.x * w,
                        suggestion.targetPoint.y * h
                    )
                    drawAdjustmentVector(
                        from = anchor,
                        to = target,
                        color = AmberGold
                    )
                }
            }
        }

        // 5. Tap-to-focus animated reticle
        if (focusTapOffset != null && focusTapAlpha > 0.01f) {
            val r = 28.dp.toPx() * (1f + (1f - focusTapAlpha) * 0.2f)
            drawCircle(
                color = OpticalIvory.copy(alpha = focusTapAlpha * 0.9f),
                radius = r,
                center = focusTapOffset,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = AmberGold.copy(alpha = focusTapAlpha),
                radius = 3.dp.toPx(),
                center = focusTapOffset
            )
        }
    }
}

private fun DrawScope.drawGridLines(w: Float, h: Float, first: Float, second: Float) {
    val strokePx = 1.dp.toPx()
    val x1 = w * first
    val x2 = w * second
    val y1 = h * first
    val y2 = h * second

    // Subtle outer hairline shadow for bright scenes
    val shadowColor = Color.Black.copy(alpha = 0.22f)
    listOf(x1, x2).forEach { x ->
        drawLine(shadowColor, Offset(x + 1f, 0f), Offset(x + 1f, h), strokeWidth = strokePx)
        drawLine(GridLineIvory, Offset(x, 0f), Offset(x, h), strokeWidth = strokePx)
    }
    listOf(y1, y2).forEach { y ->
        drawLine(shadowColor, Offset(0f, y + 1f), Offset(w, y + 1f), strokeWidth = strokePx)
        drawLine(GridLineIvory, Offset(0f, y), Offset(w, y), strokeWidth = strokePx)
    }
}

private fun DrawScope.drawDiagonalGrid(w: Float, h: Float) {
    val strokePx = 1.dp.toPx()
    drawLine(GridLineIvory, Offset(0f, 0f), Offset(w, h), strokeWidth = strokePx)
    drawLine(GridLineIvory, Offset(w, 0f), Offset(0f, h), strokeWidth = strokePx)
    drawLine(GridLineSubtle, Offset(0f, h * 0.5f), Offset(w * 0.5f, 0f), strokeWidth = strokePx)
    drawLine(GridLineSubtle, Offset(w * 0.5f, h), Offset(w, h * 0.5f), strokeWidth = strokePx)
}

private fun DrawScope.drawHorizonIndicator(
    rollDegrees: Float,
    isLevel: Boolean,
    w: Float,
    h: Float
) {
    val center = Offset(w * 0.5f, h * 0.5f)
    val lineColor = if (isLevel) EmeraldLock else OpticalIvory.copy(alpha = 0.72f)
    val tickColor = if (isLevel) EmeraldLock.copy(alpha = 0.65f) else GridLineSubtle
    val innerGap = 18.dp.toPx()
    val halfSpan = 58.dp.toPx()

    // Fixed reference ticks
    drawLine(
        color = tickColor,
        start = Offset(center.x - halfSpan - 12.dp.toPx(), center.y),
        end = Offset(center.x - halfSpan - 2.dp.toPx(), center.y),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = tickColor,
        start = Offset(center.x + halfSpan + 2.dp.toPx(), center.y),
        end = Offset(center.x + halfSpan + 12.dp.toPx(), center.y),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Rotating horizon line
    rotate(degrees = -rollDegrees, pivot = center) {
        drawLine(
            color = lineColor,
            start = Offset(center.x - halfSpan, center.y),
            end = Offset(center.x - innerGap, center.y),
            strokeWidth = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = lineColor,
            start = Offset(center.x + innerGap, center.y),
            end = Offset(center.x + halfSpan, center.y),
            strokeWidth = if (isLevel) 2.2.dp.toPx() else 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    drawCircle(
        color = lineColor,
        radius = if (isLevel) 3.dp.toPx() else 2.dp.toPx(),
        center = center
    )
}

private fun DrawScope.drawBracketBox(
    focal: FocalPoint,
    w: Float,
    h: Float,
    color: Color,
    strokePx: Float,
    drawLabel: Boolean,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    val l = focal.box.left * w
    val t = focal.box.top * h
    val r = focal.box.right * w
    val b = focal.box.bottom * h
    val boxW = (r - l).coerceAtLeast(24.dp.toPx())
    val boxH = (b - t).coerceAtLeast(24.dp.toPx())
    val corner = (minOf(boxW, boxH) * 0.24f).coerceIn(10.dp.toPx(), 24.dp.toPx())

    val path = Path().apply {
        // Top-left
        moveTo(l, t + corner); lineTo(l, t); lineTo(l + corner, t)
        // Top-right
        moveTo(r - corner, t); lineTo(r, t); lineTo(r, t + corner)
        // Bottom-left
        moveTo(l, b - corner); lineTo(l, b); lineTo(l + corner, b)
        // Bottom-right
        moveTo(r - corner, b); lineTo(r, b); lineTo(r, b - corner)
    }

    drawPath(path, color = Color.Black.copy(alpha = 0.28f), style = Stroke(width = strokePx + 2f, cap = StrokeCap.Round))
    drawPath(path, color = color, style = Stroke(width = strokePx, cap = StrokeCap.Round))

    if (drawLabel) {
        val tag = when (focal.source) {
            FocalSource.FACE -> "EYE-LINE"
            FocalSource.OBJECT -> focal.label.uppercase().take(12)
            FocalSource.SALIENCY -> "FOCUS"
        }
        val measured = textMeasurer.measure(
            text = tag,
            style = TextStyle(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp,
                color = Color(0xFF0D0F12)
            )
        )
        val padX = 5.dp.toPx()
        val padY = 2.dp.toPx()
        val labelTop = (t - measured.size.height - padY * 2 - 4.dp.toPx()).coerceAtLeast(8.dp.toPx())
        val labelLeft = l.coerceIn(6.dp.toPx(), (w - measured.size.width - padX * 2 - 6.dp.toPx()).coerceAtLeast(6.dp.toPx()))
        drawRoundRect(
            color = color.copy(alpha = 0.92f),
            topLeft = Offset(labelLeft, labelTop),
            size = Size(measured.size.width + padX * 2, measured.size.height + padY * 2),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(labelLeft + padX, labelTop + padY)
        )
    }
}

private fun DrawScope.drawAdjustmentVector(
    from: Offset,
    to: Offset,
    color: Color
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = kotlin.math.hypot(dx, dy)
    if (dist < 18.dp.toPx()) return

    val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
    val startPad = 9.dp.toPx()
    val endPad = 16.dp.toPx()
    val start = Offset(from.x + cos(angle) * startPad, from.y + sin(angle) * startPad)
    val end = Offset(to.x - cos(angle) * endPad, to.y - sin(angle) * endPad)

    drawLine(
        color = color.copy(alpha = 0.85f),
        start = start,
        end = end,
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
    )

    // Sleek chevron arrowhead
    val headLen = 9.dp.toPx()
    val spread = 0.52f
    val leftWing = Offset(
        end.x - headLen * cos(angle - spread),
        end.y - headLen * sin(angle - spread)
    )
    val rightWing = Offset(
        end.x - headLen * cos(angle + spread),
        end.y - headLen * sin(angle + spread)
    )
    val arrowPath = Path().apply {
        moveTo(leftWing.x, leftWing.y)
        lineTo(end.x, end.y)
        lineTo(rightWing.x, rightWing.y)
    }
    drawPath(arrowPath, color = color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
}
