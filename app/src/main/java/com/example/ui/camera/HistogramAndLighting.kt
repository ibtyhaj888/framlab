package com.example.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.LightingMetrics
import com.example.domain.LightingRecommendation
import com.example.domain.LightingStatus
import com.example.domain.RecommendationSeverity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.CoralWarnContainer
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.EmeraldLockContainer
import com.example.ui.theme.GlassPill
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OpticalIvory
import com.example.ui.theme.SkyInfo
import java.util.Locale
import kotlin.math.abs

@Composable
fun LuminanceHistogram(
    bins: List<Float>,
    shadowCrushPct: Float,
    highlightClipPct: Float,
    modifier: Modifier = Modifier,
    showClipIndicators: Boolean = true
) {
    Canvas(modifier = modifier) {
        if (bins.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val step = if (bins.size > 1) w / (bins.size - 1) else w

        // Baseline & quarter guide hairlines
        drawLine(
            color = OpticalIvory.copy(alpha = 0.10f),
            start = Offset(0f, h - 1f),
            end = Offset(w, h - 1f),
            strokeWidth = 1.dp.toPx()
        )
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            drawLine(
                color = OpticalIvory.copy(alpha = 0.08f),
                start = Offset(w * frac, 0f),
                end = Offset(w * frac, h),
                strokeWidth = 0.75.dp.toPx()
            )
        }

        val linePath = Path()
        val fillPath = Path()

        bins.forEachIndexed { idx, value ->
            val x = idx * step
            val y = h - (value.coerceIn(0.02f, 1f) * (h * 0.88f))
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(AmberGold.copy(alpha = 0.42f), OpticalIvory.copy(alpha = 0.06f))
            )
        )
        drawPath(
            path = linePath,
            color = OpticalIvory.copy(alpha = 0.88f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )

        if (showClipIndicators) {
            if (shadowCrushPct > 18f) {
                drawCircle(
                    color = CoralWarn,
                    radius = 3.dp.toPx(),
                    center = Offset(4.dp.toPx(), 6.dp.toPx())
                )
            }
            if (highlightClipPct > 10f) {
                drawCircle(
                    color = CoralWarn,
                    radius = 3.dp.toPx(),
                    center = Offset(w - 4.dp.toPx(), 6.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun statusAccentColor(status: LightingStatus): Color = when (status) {
    LightingStatus.OPTIMAL -> EmeraldLock
    LightingStatus.SOFT -> SkyInfo
    LightingStatus.LOW_CONTRAST -> AmberGold
    LightingStatus.UNDEREXPOSED,
    LightingStatus.OVEREXPOSED,
    LightingStatus.HARSH_SHADOW,
    LightingStatus.BACKLIT -> CoralWarn
}

@Composable
fun CompactLightingRecommendationChip(
    lighting: LightingMetrics,
    supportsEv: Boolean,
    onOpenDetails: () -> Unit,
    onApplyEv: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val rec = lighting.primaryRecommendation
    val accent = when (rec.severity) {
        RecommendationSeverity.GOOD -> EmeraldLock
        RecommendationSeverity.INFO -> SkyInfo
        RecommendationSeverity.WARNING -> CoralWarn
    }
    val icon = when (rec.severity) {
        RecommendationSeverity.GOOD -> Icons.Rounded.CheckCircle
        RecommendationSeverity.INFO -> Icons.Rounded.LightMode
        RecommendationSeverity.WARNING -> Icons.Rounded.WarningAmber
    }

    Surface(
        onClick = onOpenDetails,
        modifier = modifier.testTag("lighting_chip"),
        shape = RoundedCornerShape(16.dp),
        color = GlassPill,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = rec.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalIvory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (supportsEv && rec.suggestedEvDelta != null) {
                val evText = String.format(Locale.US, "%+.1f EV", rec.suggestedEvDelta)
                TextButton(
                    onClick = { onApplyEv(rec.suggestedEvDelta) },
                    modifier = Modifier.testTag("apply_ev_chip_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = AmberGoldContainer,
                        contentColor = AmberGold
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = evText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun LightingCoachPanel(
    visible: Boolean,
    lighting: LightingMetrics,
    evIndex: Int,
    evMinIndex: Int,
    evMaxIndex: Int,
    evStep: Float,
    supportsEv: Boolean,
    onEvIndexChange: (Int) -> Unit,
    onApplyEvDelta: (Float) -> Unit,
    onResetEv: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lighting_coach_panel"),
            shape = RoundedCornerShape(22.dp),
            color = CharcoalSurface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, HairlineBorder),
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Lighting Analysis",
                        style = MaterialTheme.typography.titleMedium,
                        color = OpticalIvory,
                        modifier = Modifier.weight(1f)
                    )
                    val accent = statusAccentColor(lighting.status)
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = lighting.status.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_lighting_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close lighting analysis",
                            tint = MutedSilver,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Histogram
                LuminanceHistogram(
                    bins = lighting.histogramBins,
                    shadowCrushPct = lighting.shadowCrushPct,
                    highlightClipPct = lighting.highlightClipPct,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .background(Obsidian.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )

                Spacer(Modifier.height(10.dp))

                // Metrics strip
                val balanceLabel = when {
                    abs(lighting.leftRightImbalance) < 0.16f -> "Even"
                    lighting.leftRightImbalance > 0f -> "R dark"
                    else -> "L dark"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MetricPill("EXPOSURE", "${(lighting.meanLuminance / 255f * 100).toInt()}%", Modifier.weight(1f))
                    MetricPill(
                        "SHADOW",
                        "${lighting.shadowCrushPct.toInt()}%",
                        Modifier.weight(1f),
                        warn = lighting.shadowCrushPct > 25f
                    )
                    MetricPill(
                        "CLIP",
                        "${lighting.highlightClipPct.toInt()}%",
                        Modifier.weight(1f),
                        warn = lighting.highlightClipPct > 10f
                    )
                    MetricPill(
                        "BALANCE",
                        balanceLabel,
                        Modifier.weight(1f),
                        warn = abs(lighting.leftRightImbalance) > 0.34f
                    )
                }

                if (supportsEv) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Exposure,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "EV %+.1f", evIndex * evStep),
                            style = MaterialTheme.typography.labelLarge,
                            color = OpticalIvory
                        )
                        Spacer(Modifier.width(10.dp))
                        Slider(
                            value = evIndex.toFloat(),
                            onValueChange = { onEvIndexChange(it.toInt()) },
                            valueRange = evMinIndex.toFloat()..evMaxIndex.toFloat(),
                            steps = (evMaxIndex - evMinIndex - 1).coerceAtLeast(0),
                            colors = SliderDefaults.colors(
                                thumbColor = AmberGold,
                                activeTrackColor = AmberGold,
                                inactiveTrackColor = HairlineBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ev_slider")
                        )
                        if (evIndex != 0) {
                            IconButton(onClick = onResetEv, modifier = Modifier.testTag("reset_ev_button")) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset exposure",
                                    tint = MutedSilver,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Actionable recommendation rows
                lighting.recommendations.take(2).forEach { rec ->
                    RecommendationRow(
                        rec = rec,
                        supportsEv = supportsEv,
                        onApplyEv = onApplyEvDelta
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    warn: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (warn) CoralWarnContainer else GraphiteCard
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (warn) CoralWarn.copy(alpha = 0.85f) else MutedSilver,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = if (warn) CoralWarn else OpticalIvory,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RecommendationRow(
    rec: LightingRecommendation,
    supportsEv: Boolean,
    onApplyEv: (Float) -> Unit
) {
    val bg = when (rec.severity) {
        RecommendationSeverity.GOOD -> EmeraldLockContainer.copy(alpha = 0.65f)
        RecommendationSeverity.INFO -> GraphiteCard
        RecommendationSeverity.WARNING -> CoralWarnContainer.copy(alpha = 0.72f)
    }
    val accent = when (rec.severity) {
        RecommendationSeverity.GOOD -> EmeraldLock
        RecommendationSeverity.INFO -> SkyInfo
        RecommendationSeverity.WARNING -> CoralWarn
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(accent, RoundedCornerShape(50))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rec.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalIvory
                )
                Text(
                    text = rec.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSilver
                )
            }
            if (supportsEv && rec.suggestedEvDelta != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = { onApplyEv(rec.suggestedEvDelta) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = AmberGold,
                        contentColor = Obsidian
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%+.1f", rec.suggestedEvDelta),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
