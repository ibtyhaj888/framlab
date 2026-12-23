package com.example.ml

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.example.domain.FocalPoint
import com.example.domain.FocalSource
import com.example.domain.LightingMetrics
import com.example.domain.LightingRecommendation
import com.example.domain.LightingStatus
import com.example.domain.NormalizedRect
import com.example.domain.RecommendationSeverity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class LumaFrameAnalysis(
    val lighting: LightingMetrics,
    val saliencyFocal: FocalPoint?
)

/**
 * Fast, real-time on-device lighting, exposure, shadow balance, and visual saliency analyzer.
 * Operates on a strided luminance grid (< 2ms per frame) in upright normalized display space.
 */
object LightingAnalyzer {

    private const val GRID_W = 48
    private const val GRID_H = 36
    private const val HIST_BINS = 32

    fun analyzeImageProxy(
        image: ImageProxy,
        rotationDegrees: Int,
        isFrontCamera: Boolean
    ): LumaFrameAnalysis {
        val yPlane = image.planes.firstOrNull()
            ?: return LumaFrameAnalysis(LightingMetrics(), null)

        val srcW = image.width
        val srcH = image.height
        val yBuf = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride

        // Optional UV sampling for warm/cool light estimation
        val hasChroma = image.planes.size >= 3
        val uPlane = if (hasChroma) image.planes[1] else null
        val vPlane = if (hasChroma) image.planes[2] else null
        val uBuf = uPlane?.buffer
        val vBuf = vPlane?.buffer

        val lumaGrid = FloatArray(GRID_W * GRID_H)
        var warmthAccum = 0f
        var warmthSamples = 0

        for (gy in 0 until GRID_H) {
            val ny = (gy + 0.5f) / GRID_H
            for (gx in 0 until GRID_W) {
                val nx = (gx + 0.5f) / GRID_W
                // Map upright display (nx, ny) back to raw sensor buffer coordinate
                val (sxNorm, syNorm) = inverseRotateAndMirror(nx, ny, rotationDegrees, isFrontCamera)
                val sx = (sxNorm * (srcW - 1)).toInt().coerceIn(0, srcW - 1)
                val sy = (syNorm * (srcH - 1)).toInt().coerceIn(0, srcH - 1)

                val yIndex = sy * rowStride + sx * pixelStride
                val yVal = if (yIndex in 0 until yBuf.capacity()) {
                    (yBuf.get(yIndex).toInt() and 0xFF).toFloat()
                } else {
                    128f
                }
                lumaGrid[gy * GRID_W + gx] = yVal

                // Subsample chroma for color warmth estimate (V - U approximates amber vs cool)
                if (hasChroma && (gx % 4 == 0) && (gy % 4 == 0) && uPlane != null && vPlane != null && uBuf != null && vBuf != null) {
                    val uvX = (sx / 2).coerceIn(0, (srcW / 2) - 1)
                    val uvY = (sy / 2).coerceIn(0, (srcH / 2) - 1)
                    val uIdx = uvY * uPlane.rowStride + uvX * uPlane.pixelStride
                    val vIdx = uvY * vPlane.rowStride + uvX * vPlane.pixelStride
                    if (uIdx in 0 until uBuf.capacity() && vIdx in 0 until vBuf.capacity()) {
                        val uVal = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                        val vVal = (vBuf.get(vIdx).toInt() and 0xFF) - 128
                        // Positive when red/yellow (V high, U low)
                        warmthAccum += (vVal - uVal) / 128f
                        warmthSamples++
                    }
                }
            }
        }

        val warmth = if (warmthSamples > 0) (warmthAccum / warmthSamples).coerceIn(-1f, 1f) else 0f
        return computeFromLumaGrid(lumaGrid, warmth)
    }

    fun analyzeBitmap(bitmap: Bitmap): LumaFrameAnalysis {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val lumaGrid = FloatArray(GRID_W * GRID_H)
        var warmthAccum = 0f
        var warmthSamples = 0

        for (gy in 0 until GRID_H) {
            val py = (((gy + 0.5f) / GRID_H) * (h - 1)).toInt().coerceIn(0, h - 1)
            for (gx in 0 until GRID_W) {
                val px = (((gx + 0.5f) / GRID_W) * (w - 1)).toInt().coerceIn(0, w - 1)
                val color = bitmap.getPixel(px, py)
                val r = Color.red(color).toFloat()
                val g = Color.green(color).toFloat()
                val b = Color.blue(color).toFloat()
                lumaGrid[gy * GRID_W + gx] = 0.299f * r + 0.587f * g + 0.114f * b
                if (gx % 3 == 0 && gy % 3 == 0) {
                    warmthAccum += (r - b) / 255f
                    warmthSamples++
                }
            }
        }
        val warmth = if (warmthSamples > 0) (warmthAccum / warmthSamples).coerceIn(-1f, 1f) else 0f
        return computeFromLumaGrid(lumaGrid, warmth)
    }

    private fun inverseRotateAndMirror(
        nx: Float,
        ny: Float,
        rotationDegrees: Int,
        isFrontCamera: Boolean
    ): Pair<Float, Float> {
        val x = if (isFrontCamera) 1f - nx else nx
        val y = ny
        return when ((rotationDegrees % 360 + 360) % 360) {
            90 -> y to (1f - x)
            180 -> (1f - x) to (1f - y)
            270 -> (1f - y) to x
            else -> x to y
        }
    }

    internal fun computeFromLumaGrid(lumaGrid: FloatArray, warmthIndex: Float): LumaFrameAnalysis {
        val total = lumaGrid.size
        val bins = IntArray(HIST_BINS)
        var sum = 0f
        var shadows = 0
        var highlights = 0
        var leftSum = 0f
        var leftCount = 0
        var rightSum = 0f
        var rightCount = 0
        var centerSum = 0f
        var centerCount = 0
        var edgeSum = 0f
        var edgeCount = 0

        for (gy in 0 until GRID_H) {
            for (gx in 0 until GRID_W) {
                val y = lumaGrid[gy * GRID_W + gx].coerceIn(0f, 255f)
                sum += y
                if (y < 30f) shadows++
                if (y > 234f) highlights++
                val bin = ((y / 256f) * HIST_BINS).toInt().coerceIn(0, HIST_BINS - 1)
                bins[bin]++

                if (gx < GRID_W / 3) {
                    leftSum += y
                    leftCount++
                } else if (gx >= (GRID_W * 2) / 3) {
                    rightSum += y
                    rightCount++
                }

                val inCenter = gx in (GRID_W / 4)..((GRID_W * 3) / 4) &&
                    gy in (GRID_H / 4)..((GRID_H * 3) / 4)
                if (inCenter) {
                    centerSum += y
                    centerCount++
                } else if (gx < GRID_W / 6 || gx >= (GRID_W * 5) / 6 || gy < GRID_H / 6 || gy >= (GRID_H * 5) / 6) {
                    edgeSum += y
                    edgeCount++
                }
            }
        }

        val mean = sum / total
        var varianceSum = 0f
        for (y in lumaGrid) {
            val d = y - mean
            varianceSum += d * d
        }
        val stdDev = sqrt(varianceSum / total)
        val shadowPct = (shadows.toFloat() / total) * 100f
        val highlightPct = (highlights.toFloat() / total) * 100f

        val leftMean = if (leftCount > 0) leftSum / leftCount else mean
        val rightMean = if (rightCount > 0) rightSum / rightCount else mean
        // Positive = right side darker (light coming from left), negative = left side darker
        val imbalance = ((leftMean - rightMean) / max(mean, 48f)).coerceIn(-1f, 1f)

        val centerMean = if (centerCount > 0) centerSum / centerCount else mean
        val edgeMean = if (edgeCount > 0) edgeSum / edgeCount else mean
        val centerVsEdgeDelta = (edgeMean - centerMean) / 255f // Positive when edges brighter than center (backlit)

        val maxBin = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
        val normalizedHist = bins.map { (it.toFloat() / maxBin).coerceIn(0f, 1f) }

        val (status, recommendations) = diagnoseLighting(
            mean = mean,
            shadowPct = shadowPct,
            highlightPct = highlightPct,
            stdDev = stdDev,
            imbalance = imbalance,
            centerVsEdgeDelta = centerVsEdgeDelta,
            warmthIndex = warmthIndex
        )

        val lighting = LightingMetrics(
            meanLuminance = mean,
            shadowCrushPct = shadowPct,
            highlightClipPct = highlightPct,
            contrastStdDev = stdDev,
            leftRightImbalance = imbalance,
            centerVsEdgeDelta = centerVsEdgeDelta,
            warmthIndex = warmthIndex,
            status = status,
            histogramBins = normalizedHist,
            primaryRecommendation = recommendations.first(),
            recommendations = recommendations
        )

        val saliencyFocal = detectSaliencyFocal(lumaGrid, mean)
        return LumaFrameAnalysis(lighting = lighting, saliencyFocal = saliencyFocal)
    }

    private fun diagnoseLighting(
        mean: Float,
        shadowPct: Float,
        highlightPct: Float,
        stdDev: Float,
        imbalance: Float,
        centerVsEdgeDelta: Float,
        warmthIndex: Float
    ): Pair<LightingStatus, List<LightingRecommendation>> {
        val recs = mutableListOf<LightingRecommendation>()

        val isBacklit = centerVsEdgeDelta > 0.20f && mean > 80f && shadowPct > 8f
        val isOverexposed = highlightPct > 11f || mean > 192f
        val isUnderexposed = mean < 72f || shadowPct > 30f
        val isHarshDirectional = abs(imbalance) > 0.34f && stdDev > 44f
        val isHighContrast = stdDev > 68f && shadowPct > 14f && highlightPct > 5f
        val isFlat = stdDev < 27f && mean in 75f..185f

        val primaryStatus = when {
            isBacklit -> LightingStatus.BACKLIT
            isHarshDirectional -> LightingStatus.HARSH_SHADOW
            isOverexposed -> LightingStatus.OVEREXPOSED
            isUnderexposed -> LightingStatus.UNDEREXPOSED
            isHighContrast -> LightingStatus.HARSH_SHADOW
            isFlat -> LightingStatus.LOW_CONTRAST
            highlightPct < 4f && shadowPct < 10f && abs(imbalance) < 0.22f && mean in 95f..165f -> LightingStatus.OPTIMAL
            else -> LightingStatus.SOFT
        }

        if (isBacklit) {
            recs.add(
                LightingRecommendation(
                    title = "Backlit subject",
                    detail = "Bright edges are overpowering the center. Reposition so light hits at 45° or tap subject to meter.",
                    severity = RecommendationSeverity.WARNING,
                    suggestedEvDelta = 0.7f,
                    actionTag = "REPOSITION"
                )
            )
        }

        if (isHarshDirectional) {
            val darkSide = if (imbalance > 0f) "right" else "left"
            val brightSide = if (imbalance > 0f) "left" else "right"
            recs.add(
                LightingRecommendation(
                    title = "Harsh shadow on $darkSide",
                    detail = "Strong side light from the $brightSide. Rotate 30° toward the $brightSide or step into open shade.",
                    severity = RecommendationSeverity.WARNING,
                    suggestedEvDelta = null,
                    actionTag = "SHADOWS"
                )
            )
        }

        if (isOverexposed) {
            val ev = if (highlightPct > 20f || mean > 210f) -1.3f else -0.7f
            recs.add(
                LightingRecommendation(
                    title = "Highlights clipping",
                    detail = "${highlightPct.toInt()}% of the frame is blown out. Lower exposure to keep bright detail.",
                    severity = RecommendationSeverity.WARNING,
                    suggestedEvDelta = ev,
                    actionTag = "EXPOSURE"
                )
            )
        }

        if (isUnderexposed && !isHarshDirectional) {
            val ev = if (mean < 50f) 1.3f else 0.7f
            recs.add(
                LightingRecommendation(
                    title = "Scene is underexposed",
                    detail = "Shadows are losing detail (${shadowPct.toInt()}% crushed). Move toward light or boost exposure.",
                    severity = RecommendationSeverity.WARNING,
                    suggestedEvDelta = ev,
                    actionTag = "EXPOSURE"
                )
            )
        }

        if (!isHarshDirectional && isHighContrast) {
            recs.add(
                LightingRecommendation(
                    title = "Harsh contrast",
                    detail = "Deep shadows and bright peaks compete. Shift into softer diffused shade or angle away from glare.",
                    severity = RecommendationSeverity.WARNING,
                    suggestedEvDelta = -0.3f,
                    actionTag = "SHADOWS"
                )
            )
        }

        if (isFlat) {
            recs.add(
                LightingRecommendation(
                    title = "Flat, even light",
                    detail = "Add gentle depth by angling near a window or side-lighting your subject by 30°.",
                    severity = RecommendationSeverity.INFO,
                    suggestedEvDelta = null,
                    actionTag = "ANGLE"
                )
            )
        }

        if (warmthIndex > 0.24f) {
            recs.add(
                LightingRecommendation(
                    title = "Warm golden tone",
                    detail = "Rich warm light detected — ideal for portraits, textures, and cozy interiors.",
                    severity = RecommendationSeverity.GOOD,
                    actionTag = "TONE"
                )
            )
        } else if (warmthIndex < -0.22f) {
            recs.add(
                LightingRecommendation(
                    title = "Cool ambient tone",
                    detail = "Blue/shade cast detected. Great for crisp architectural lines or moody scenes.",
                    severity = RecommendationSeverity.INFO,
                    actionTag = "TONE"
                )
            )
        }

        if (recs.isEmpty() || recs.none { it.severity == RecommendationSeverity.WARNING }) {
            val ideal = if (primaryStatus == LightingStatus.OPTIMAL) {
                LightingRecommendation(
                    title = "Balanced soft light",
                    detail = "Exposure, highlights, and shadow detail are well balanced for a clean capture.",
                    severity = RecommendationSeverity.GOOD,
                    actionTag = "READY"
                )
            } else {
                LightingRecommendation(
                    title = "Pleasant natural light",
                    detail = "Minor contrast variation looks natural. Frame your focal point on a power point.",
                    severity = RecommendationSeverity.GOOD,
                    actionTag = "READY"
                )
            }
            recs.add(0, ideal)
        }

        return primaryStatus to recs.take(4)
    }

    /**
     * Lightweight visual saliency + edge-energy detector for scenes without discrete faces/objects.
     * Finds the strongest region of local contrast/detail away from the very edge.
     */
    private fun detectSaliencyFocal(lumaGrid: FloatArray, mean: Float): FocalPoint? {
        val energy = FloatArray(GRID_W * GRID_H)
        var maxEnergy = 0f
        var sumW = 0f
        var cx = 0f
        var cy = 0f

        for (gy in 2 until GRID_H - 2) {
            val ny = (gy + 0.5f) / GRID_H
            for (gx in 2 until GRID_W - 2) {
                val nx = (gx + 0.5f) / GRID_W
                val idx = gy * GRID_W + gx
                val dx = abs(lumaGrid[idx + 1] - lumaGrid[idx - 1])
                val dy = abs(lumaGrid[idx + GRID_W] - lumaGrid[idx - GRID_W])
                val edge = dx + dy
                val lumContrast = abs(lumaGrid[idx] - mean) * 0.45f
                // Mild border penalty so HUD corners / lens vignetting don't dominate
                val distEdge = min(min(nx, 1f - nx), min(ny, 1f - ny))
                val borderWeight = (distEdge / 0.14f).coerceIn(0.25f, 1f)
                val e = (edge + lumContrast) * borderWeight
                energy[idx] = e
                if (e > maxEnergy) maxEnergy = e
            }
        }

        if (maxEnergy < 22f) return null

        val threshold = maxEnergy * 0.58f
        var minGx = GRID_W
        var maxGx = 0
        var minGy = GRID_H
        var maxGy = 0
        var strongCount = 0

        for (gy in 2 until GRID_H - 2) {
            for (gx in 2 until GRID_W - 2) {
                val e = energy[gy * GRID_W + gx]
                if (e >= threshold) {
                    sumW += e
                    cx += gx * e
                    cy += gy * e
                    minGx = min(minGx, gx)
                    maxGx = max(maxGx, gx)
                    minGy = min(minGy, gy)
                    maxGy = max(maxGy, gy)
                    strongCount++
                }
            }
        }

        if (sumW <= 0f || strongCount < 4) return null

        val anchorX = ((cx / sumW) + 0.5f) / GRID_W
        val anchorY = ((cy / sumW) + 0.5f) / GRID_H

        val left = (minGx.toFloat() / GRID_W).coerceIn(0.02f, 0.88f)
        val top = (minGy.toFloat() / GRID_H).coerceIn(0.02f, 0.88f)
        val right = ((maxGx + 1).toFloat() / GRID_W).coerceIn(left + 0.10f, 0.98f)
        val bottom = ((maxGy + 1).toFloat() / GRID_H).coerceIn(top + 0.10f, 0.98f)

        return FocalPoint(
            id = -99,
            label = "Visual Focus",
            box = NormalizedRect(
                left = max(left, anchorX - 0.14f),
                top = max(top, anchorY - 0.14f),
                right = min(right, anchorX + 0.14f),
                bottom = min(bottom, anchorY + 0.14f)
            ),
            anchorX = anchorX.coerceIn(0.06f, 0.94f),
            anchorY = anchorY.coerceIn(0.06f, 0.94f),
            source = FocalSource.SALIENCY,
            confidence = ((maxEnergy - 18f) / 140f).coerceIn(0.35f, 0.82f)
        )
    }
}
