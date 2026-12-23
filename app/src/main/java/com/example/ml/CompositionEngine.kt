package com.example.ml

import com.example.domain.AnalysisMode
import com.example.domain.FocalPoint
import com.example.domain.FocalSource
import com.example.domain.FramingSuggestion
import com.example.domain.GridMode
import com.example.domain.HorizonReading
import com.example.domain.LightingMetrics
import com.example.domain.LightingStatus
import com.example.domain.PowerPoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Computes Rule of Thirds / Golden Ratio focal point scoring, directional framing vectors,
 * and composite shot readiness scores.
 */
object CompositionEngine {

    private val thirdsPowerPoints = listOf(
        PowerPoint(1f / 3f, 1f / 3f, "upper-left third"),
        PowerPoint(2f / 3f, 1f / 3f, "upper-right third"),
        PowerPoint(1f / 3f, 2f / 3f, "lower-left third"),
        PowerPoint(2f / 3f, 2f / 3f, "lower-right third")
    )

    private val goldenPowerPoints = listOf(
        PowerPoint(0.382f, 0.382f, "upper-left golden"),
        PowerPoint(0.618f, 0.382f, "upper-right golden"),
        PowerPoint(0.382f, 0.618f, "lower-left golden"),
        PowerPoint(0.618f, 0.618f, "lower-right golden")
    )

    private val diagonalPowerPoints = listOf(
        PowerPoint(0.28f, 0.28f, "upper-left diagonal"),
        PowerPoint(0.72f, 0.28f, "upper-right diagonal"),
        PowerPoint(0.28f, 0.72f, "lower-left diagonal"),
        PowerPoint(0.72f, 0.72f, "lower-right diagonal")
    )

    fun powerPointsFor(gridMode: GridMode): List<PowerPoint> = when (gridMode) {
        GridMode.GOLDEN -> goldenPowerPoints
        GridMode.DIAGONAL -> diagonalPowerPoints
        GridMode.THIRDS, GridMode.OFF -> thirdsPowerPoints
    }

    fun selectPrimaryFocal(
        faces: List<FocalPoint>,
        objects: List<FocalPoint>,
        saliency: FocalPoint?,
        mode: AnalysisMode
    ): FocalPoint? {
        return when (mode) {
            AnalysisMode.PORTRAIT -> {
                faces.maxByOrNull { it.box.area }
                    ?: objects.maxByOrNull { it.confidence * it.box.area }
                    ?: saliency
            }
            AnalysisMode.SUBJECT -> {
                objects.maxByOrNull { it.box.area * it.confidence.coerceAtLeast(0.4f) }
                    ?: faces.maxByOrNull { it.box.area }
                    ?: saliency
            }
            AnalysisMode.SCENE -> {
                saliency
                    ?: objects.maxByOrNull { it.box.area }
                    ?: faces.maxByOrNull { it.box.area }
            }
            AnalysisMode.AUTO -> {
                faces.maxByOrNull { it.box.area }
                    ?: objects.maxByOrNull { it.box.area * it.confidence.coerceAtLeast(0.45f) }
                    ?: saliency
            }
        }
    }

    fun computeFramingSuggestion(
        focal: FocalPoint?,
        gridMode: GridMode
    ): FramingSuggestion? {
        focal ?: return null
        val points = powerPointsFor(gridMode)
        val nearest = points.minByOrNull { hypot(it.x - focal.anchorX, it.y - focal.anchorY) }
            ?: return null

        val dx = nearest.x - focal.anchorX
        val dy = nearest.y - focal.anchorY
        val distance = hypot(dx, dy)
        val isLocked = distance <= 0.068f

        if (isLocked) {
            val subjectWord = when (focal.source) {
                FocalSource.FACE -> "Eye-line"
                FocalSource.OBJECT -> focal.label
                FocalSource.SALIENCY -> "Focal point"
            }
            return FramingSuggestion(
                title = "Locked on ${nearest.name}",
                detail = "$subjectWord is aligned with a strong power point.",
                arrowDx = dx,
                arrowDy = dy,
                targetPoint = nearest,
                distanceNorm = distance,
                isLocked = true
            )
        }

        val horiz = when {
            dx < -0.045f -> "left"
            dx > 0.045f -> "right"
            else -> null
        }
        val vert = when {
            dy < -0.045f -> "up"
            dy > 0.045f -> "down"
            else -> null
        }

        val movePhrase = listOfNotNull(horiz, vert).joinToString(" & ").ifEmpty { "slightly" }
        val stepWord = when {
            distance > 0.20f -> "Shift"
            else -> "Nudge"
        }
        val arrowGlyph = buildString {
            if (dx < -0.045f) append("←")
            if (dx > 0.045f) append("→")
            if (dy < -0.045f) append("↑")
            if (dy > 0.045f) append("↓")
        }

        return FramingSuggestion(
            title = "$stepWord subject $movePhrase $arrowGlyph".trim(),
            detail = "Aim ${focal.label.lowercase()} toward the ${nearest.name}.",
            arrowDx = dx,
            arrowDy = dy,
            targetPoint = nearest,
            distanceNorm = distance,
            isLocked = false
        )
    }

    fun scoreComposition(focal: FocalPoint?, suggestion: FramingSuggestion?): Int {
        if (focal == null || suggestion == null) return 60
        // 1. Thirds / power-point proximity (0..62)
        val dist = suggestion.distanceNorm
        val thirdsScore = (1f - (dist / 0.42f).coerceIn(0f, 1f)) * 62f

        // 2. Subject breathing room / avoiding clipped borders (0..18)
        val edgeClearance = minOf(
            focal.box.left,
            focal.box.top,
            1f - focal.box.right,
            1f - focal.box.bottom
        ).coerceAtLeast(0f)
        val marginScore = ((edgeClearance / 0.07f).coerceIn(0.25f, 1f)) * 18f

        // 3. Subject scale sweet spot (0..20)
        val area = focal.box.area
        val scaleScore = when {
            focal.source == FocalSource.SALIENCY -> 16f
            area in 0.05f..0.48f -> 20f
            area in 0.02f..0.65f -> 15f
            else -> 10f
        }

        return (thirdsScore + marginScore + scaleScore).roundToInt().coerceIn(25, 100)
    }

    fun scoreLighting(lighting: LightingMetrics): Int {
        var score = 100f

        // Penalize deviation from ideal mid-tone luminance (105..155)
        val lumDev = when {
            lighting.meanLuminance < 105f -> (105f - lighting.meanLuminance) * 0.55f
            lighting.meanLuminance > 155f -> (lighting.meanLuminance - 155f) * 0.6f
            else -> 0f
        }
        score -= lumDev.coerceAtMost(36f)

        // Penalize crushed shadows and clipped highlights
        score -= (lighting.shadowCrushPct * 0.85f).coerceAtMost(24f)
        score -= (lighting.highlightClipPct * 1.45f).coerceAtMost(30f)

        // Penalize harsh directional shadow imbalance
        val imbalancePenalty = ((abs(lighting.leftRightImbalance) - 0.18f).coerceAtLeast(0f)) * 42f
        score -= imbalancePenalty.coerceAtMost(22f)

        // Penalize backlighting
        val backlitPenalty = ((lighting.centerVsEdgeDelta - 0.14f).coerceAtLeast(0f)) * 85f
        score -= backlitPenalty.coerceAtMost(20f)

        // Contrast sweetness (32..62 ideal)
        if (lighting.contrastStdDev < 28f) {
            score -= ((28f - lighting.contrastStdDev) * 0.7f).coerceAtMost(14f)
        } else if (lighting.contrastStdDev > 68f) {
            score -= ((lighting.contrastStdDev - 68f) * 0.55f).coerceAtMost(14f)
        }

        // Small bonus for explicitly balanced status
        if (lighting.status == LightingStatus.OPTIMAL) score += 4f

        return score.roundToInt().coerceIn(20, 100)
    }

    fun scoreHorizon(horizon: HorizonReading): Int {
        if (!horizon.isAvailable) return 92
        val absRoll = abs(horizon.rollDegrees)
        return when {
            absRoll <= 1.2f -> 100
            absRoll <= 2.5f -> 94
            absRoll <= 5.0f -> (94 - ((absRoll - 2.5f) * 6f)).roundToInt()
            absRoll <= 12.0f -> (79 - ((absRoll - 5.0f) * 3.8f)).roundToInt()
            else -> (52 - ((absRoll - 12.0f) * 1.2f)).roundToInt()
        }.coerceIn(25, 100)
    }

    fun computeTotalScore(
        compositionScore: Int,
        lightingScore: Int,
        horizonScore: Int,
        hasHorizon: Boolean
    ): Int {
        val raw = if (hasHorizon) {
            compositionScore * 0.50f + lightingScore * 0.36f + horizonScore * 0.14f
        } else {
            compositionScore * 0.56f + lightingScore * 0.44f
        }
        return raw.roundToInt().coerceIn(0, 100)
    }
}
