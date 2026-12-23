package com.example.domain

enum class AnalysisMode(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    SUBJECT("Subject"),
    SCENE("Scene")
}

enum class GridMode(val shortLabel: String, val label: String) {
    THIRDS("3×3", "Thirds"),
    GOLDEN("φ", "Golden"),
    DIAGONAL("×", "Diagonal"),
    OFF("Off", "Off")
}

enum class FlashOption(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class FocalSource(val displayName: String) {
    FACE("Face"),
    OBJECT("Subject"),
    SALIENCY("Light & Detail")
}

enum class LightingStatus(val badge: String, val displayName: String) {
    OPTIMAL("IDEAL", "Balanced Light"),
    SOFT("SOFT", "Soft Light"),
    UNDEREXPOSED("DARK", "Underexposed"),
    OVEREXPOSED("CLIP", "Overexposed"),
    HARSH_SHADOW("HARSH", "Harsh Shadows"),
    BACKLIT("BACKLIT", "Backlit Subject"),
    LOW_CONTRAST("FLAT", "Low Contrast")
}

enum class RecommendationSeverity {
    GOOD,
    INFO,
    WARNING
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height
}

data class PowerPoint(
    val x: Float,
    val y: Float,
    val name: String
)

data class FocalPoint(
    val id: Int,
    val label: String,
    val box: NormalizedRect,
    val anchorX: Float,
    val anchorY: Float,
    val source: FocalSource,
    val confidence: Float
)

data class FramingSuggestion(
    val title: String,
    val detail: String,
    val arrowDx: Float,
    val arrowDy: Float,
    val targetPoint: PowerPoint,
    val distanceNorm: Float,
    val isLocked: Boolean
)

data class LightingRecommendation(
    val title: String,
    val detail: String,
    val severity: RecommendationSeverity,
    val suggestedEvDelta: Float? = null,
    val actionTag: String? = null
)

data class LightingMetrics(
    val meanLuminance: Float = 128f,
    val shadowCrushPct: Float = 0f,
    val highlightClipPct: Float = 0f,
    val contrastStdDev: Float = 45f,
    /** Negative = left side darker, positive = right side darker (-1..1). */
    val leftRightImbalance: Float = 0f,
    /** Positive = edges significantly brighter than center (backlit). */
    val centerVsEdgeDelta: Float = 0f,
    /** -1 cool blue .. 0 neutral .. +1 warm golden */
    val warmthIndex: Float = 0f,
    val status: LightingStatus = LightingStatus.SOFT,
    val histogramBins: List<Float> = List(32) { 0.1f },
    val primaryRecommendation: LightingRecommendation = LightingRecommendation(
        title = "Analyzing light",
        detail = "Point camera at your scene to measure exposure and shadows.",
        severity = RecommendationSeverity.INFO
    ),
    val recommendations: List<LightingRecommendation> = emptyList()
)

data class HorizonReading(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val isAvailable: Boolean = false
) {
    val isLevel: Boolean get() = kotlin.math.abs(rollDegrees) <= 1.5f
}

data class LiveAnalysisState(
    val focalPoints: List<FocalPoint> = emptyList(),
    val primaryFocal: FocalPoint? = null,
    val framingSuggestion: FramingSuggestion? = null,
    val lighting: LightingMetrics = LightingMetrics(),
    val compositionScore: Int = 70,
    val lightingScore: Int = 70,
    val horizonScore: Int = 95,
    val totalScore: Int = 74,
    val isShotLocked: Boolean = false,
    val frameLatencyMs: Long = 0L,
    val hasFrame: Boolean = false,
    val horizon: HorizonReading = HorizonReading()
)

data class CoachSettings(
    val showVectors: Boolean = true,
    val showHistogram: Boolean = true,
    val showHorizon: Boolean = true,
    val enableHaptics: Boolean = true,
    val autoCaptureEnabled: Boolean = false,
    val autoCaptureThreshold: Int = 85,
    val mlOverlayEnabled: Boolean = true
)

data class ShotRecord(
    val id: Long = 0L,
    val uriString: String,
    val sourceType: String, // "CAPTURED" or "IMPORTED"
    val timestampMs: Long,
    val totalScore: Int,
    val compositionScore: Int,
    val lightingScore: Int,
    val horizonScore: Int,
    val lightingStatus: String,
    val primaryRecommendation: String,
    val secondaryRecommendation: String,
    val framingSummary: String,
    val focalLabel: String,
    val focalAnchorX: Float,
    val focalAnchorY: Float,
    val focalBoxLeft: Float,
    val focalBoxTop: Float,
    val focalBoxRight: Float,
    val focalBoxBottom: Float,
    val meanLuminance: Float,
    val shadowCrushPct: Float,
    val highlightClipPct: Float,
    val leftRightImbalance: Float,
    val evUsed: Float,
    val histogramBins: List<Float>,
    val analysisMode: String
)
