package com.example.ml

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.domain.AnalysisMode
import com.example.domain.FocalPoint
import com.example.domain.FocalSource
import com.example.domain.GridMode
import com.example.domain.LiveAnalysisState
import com.example.domain.NormalizedRect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Combined real-time CameraX ImageAnalysis pipeline running:
 * 1. ML Kit Object Detection & Tracking (bundled on-device model)
 * 2. ML Kit Face Detection (eye-line anchor for Portrait & Auto modes)
 * 3. Real-time YUV luminance lighting, shadow balance, histogram & saliency analysis
 */
class LiveFrameAnalyzer(
    private val getAnalysisMode: () -> AnalysisMode,
    private val getGridMode: () -> GridMode,
    private val isFrontCamera: () -> Boolean,
    private val onResult: (LiveAnalysisState) -> Unit
) : ImageAnalysis.Analyzer {

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f)
            .build()
    )

    private val isProcessing = AtomicBoolean(false)

    // Temporal smoothing state so overlays glide silkily
    private var smoothAnchorX = 0.5f
    private var smoothAnchorY = 0.5f
    private var smoothLeft = 0.3f
    private var smoothTop = 0.3f
    private var smoothRight = 0.7f
    private var smoothBottom = 0.7f
    private var hasSmoothFocal = false
    private var lastFocalId: Int? = null
    private var smoothCompScore = 70f
    private var smoothLightScore = 70f
    private var lastDispatchMs = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastDispatchMs < 75L) { // ~13 Hz sweet spot: super responsive, cool battery
            isProcessing.set(false)
            imageProxy.close()
            return
        }
        lastDispatchMs = now

        val startMs = now
        val rotation = imageProxy.imageInfo.rotationDegrees
        val front = isFrontCamera()
        val mode = getAnalysisMode()
        val grid = getGridMode()

        // Upright buffer dimensions after ML Kit applies rotationDegrees
        val uprightW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

        // 1. Fast luminance / lighting / saliency pass directly on Y-plane (synchronously < 2ms)
        val lumaAnalysis = runCatching {
            LightingAnalyzer.analyzeImageProxy(imageProxy, rotation, front)
        }.getOrElse {
            LumaFrameAnalysis(com.example.domain.LightingMetrics(), null)
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        // 2. Run Face Detection + Object Detection concurrently via ML Kit Tasks
        val faceTask = faceDetector.process(inputImage)
        val objectTask = objectDetector.process(inputImage)

        Tasks.whenAllComplete(faceTask, objectTask)
            .addOnCompleteListener {
                try {
                    val faces = if (faceTask.isSuccessful) {
                        faceTask.result.orEmpty().mapIndexed { idx, face ->
                            val norm = mapRect(face.boundingBox, uprightW, uprightH, front)
                            // Portrait eye-line sits ~38% down from top of face box
                            val eyeY = (norm.top + norm.height * 0.38f).coerceIn(0.05f, 0.95f)
                            FocalPoint(
                                id = face.trackingId ?: (1000 + idx),
                                label = "Face",
                                box = norm,
                                anchorX = norm.centerX,
                                anchorY = eyeY,
                                source = FocalSource.FACE,
                                confidence = 0.95f
                            )
                        }
                    } else emptyList()

                    val objects = if (objectTask.isSuccessful) {
                        objectTask.result.orEmpty().mapIndexedNotNull { idx, obj ->
                            val norm = mapRect(obj.boundingBox, uprightW, uprightH, front)
                            // Skip tiny noise boxes or whole-frame background detections
                            if (norm.area < 0.012f || norm.area > 0.88f) return@mapIndexedNotNull null
                            val bestLabel = obj.labels.maxByOrNull { it.confidence }
                            val labelText = bestLabel?.text?.takeIf { it.isNotBlank() && it != "Unknown" }
                                ?: "Subject"
                            FocalPoint(
                                id = obj.trackingId ?: (2000 + idx),
                                label = labelText,
                                box = norm,
                                anchorX = norm.centerX,
                                anchorY = norm.centerY,
                                source = FocalSource.OBJECT,
                                confidence = bestLabel?.confidence ?: 0.65f
                            )
                        }
                    } else emptyList()

                    val allFocals = buildList {
                        addAll(faces)
                        addAll(objects)
                        if (isEmpty() && lumaAnalysis.saliencyFocal != null) {
                            add(lumaAnalysis.saliencyFocal)
                        }
                    }

                    val rawPrimary = CompositionEngine.selectPrimaryFocal(
                        faces = faces,
                        objects = objects,
                        saliency = lumaAnalysis.saliencyFocal,
                        mode = mode
                    )

                    val primary = rawPrimary?.let { smoothFocal(it) } ?: run {
                        hasSmoothFocal = false
                        null
                    }

                    val framing = CompositionEngine.computeFramingSuggestion(primary, grid)
                    val compRaw = CompositionEngine.scoreComposition(primary, framing)
                    val lightRaw = CompositionEngine.scoreLighting(lumaAnalysis.lighting)

                    smoothCompScore += (compRaw - smoothCompScore) * 0.25f
                    smoothLightScore += (lightRaw - smoothLightScore) * 0.25f

                    val latency = SystemClock.elapsedRealtime() - startMs

                    onResult(
                        LiveAnalysisState(
                            focalPoints = allFocals.take(5),
                            primaryFocal = primary,
                            framingSuggestion = framing,
                            lighting = lumaAnalysis.lighting,
                            compositionScore = smoothCompScore.toInt(),
                            lightingScore = smoothLightScore.toInt(),
                            frameLatencyMs = latency,
                            hasFrame = true
                        )
                    )
                } finally {
                    isProcessing.set(false)
                    imageProxy.close()
                }
            }
    }

    private fun smoothFocal(raw: FocalPoint): FocalPoint {
        val jump = if (hasSmoothFocal) {
            abs(raw.anchorX - smoothAnchorX) + abs(raw.anchorY - smoothAnchorY)
        } else 1f

        if (!hasSmoothFocal || raw.id != lastFocalId || jump > 0.35f) {
            smoothAnchorX = raw.anchorX
            smoothAnchorY = raw.anchorY
            smoothLeft = raw.box.left
            smoothTop = raw.box.top
            smoothRight = raw.box.right
            smoothBottom = raw.box.bottom
            hasSmoothFocal = true
            lastFocalId = raw.id
            return raw
        }

        val a = 0.28f
        smoothAnchorX += (raw.anchorX - smoothAnchorX) * a
        smoothAnchorY += (raw.anchorY - smoothAnchorY) * a
        smoothLeft += (raw.box.left - smoothLeft) * a
        smoothTop += (raw.box.top - smoothTop) * a
        smoothRight += (raw.box.right - smoothRight) * a
        smoothBottom += (raw.box.bottom - smoothBottom) * a

        return raw.copy(
            anchorX = smoothAnchorX,
            anchorY = smoothAnchorY,
            box = NormalizedRect(smoothLeft, smoothTop, smoothRight, smoothBottom)
        )
    }

    fun close() {
        runCatching { objectDetector.close() }
        runCatching { faceDetector.close() }
    }

    companion object {
        internal fun mapRect(
            rect: Rect,
            frameW: Int,
            frameH: Int,
            mirrorX: Boolean
        ): NormalizedRect {
            val w = frameW.coerceAtLeast(1).toFloat()
            val h = frameH.coerceAtLeast(1).toFloat()
            var l = (rect.left / w).coerceIn(0f, 1f)
            var r = (rect.right / w).coerceIn(0f, 1f)
            val t = (rect.top / h).coerceIn(0f, 1f)
            val b = (rect.bottom / h).coerceIn(0f, 1f)
            if (mirrorX) {
                val newL = 1f - r
                val newR = 1f - l
                l = newL
                r = newR
            }
            return NormalizedRect(l, t, r.coerceAtLeast(l + 0.01f), b.coerceAtLeast(t + 0.01f))
        }

        /**
         * Runs the identical on-device ML Kit + Lighting + Rule of Thirds analyzer on a static Bitmap
         * (for captured photos or photos picked via Android Photo Picker).
         */
        suspend fun analyzeStaticBitmap(
            bitmap: Bitmap,
            mode: AnalysisMode = AnalysisMode.AUTO,
            gridMode: GridMode = GridMode.THIRDS
        ): LiveAnalysisState = withContext(Dispatchers.Default) {
            val startMs = SystemClock.elapsedRealtime()
            val lumaAnalysis = LightingAnalyzer.analyzeBitmap(bitmap)

            val staticObjDetector = ObjectDetection.getClient(
                ObjectDetectorOptions.Builder()
                    .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                    .enableMultipleObjects()
                    .enableClassification()
                    .build()
            )
            val staticFaceDetector = FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                    .setMinFaceSize(0.06f)
                    .build()
            )

            try {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                val faceTask = staticFaceDetector.process(inputImage)
                val objectTask = staticObjDetector.process(inputImage)
                Tasks.await(Tasks.whenAllComplete(faceTask, objectTask))

                val w = bitmap.width
                val h = bitmap.height

                val faces = if (faceTask.isSuccessful) {
                    faceTask.result.orEmpty().mapIndexed { idx, face ->
                        val norm = mapRect(face.boundingBox, w, h, false)
                        FocalPoint(
                            id = 1000 + idx,
                            label = "Face",
                            box = norm,
                            anchorX = norm.centerX,
                            anchorY = (norm.top + norm.height * 0.38f).coerceIn(0.05f, 0.95f),
                            source = FocalSource.FACE,
                            confidence = 0.95f
                        )
                    }
                } else emptyList()

                val objects = if (objectTask.isSuccessful) {
                    objectTask.result.orEmpty().mapIndexedNotNull { idx, obj ->
                        val norm = mapRect(obj.boundingBox, w, h, false)
                        if (norm.area < 0.015f || norm.area > 0.90f) return@mapIndexedNotNull null
                        val best = obj.labels.maxByOrNull { it.confidence }
                        FocalPoint(
                            id = 2000 + idx,
                            label = best?.text?.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Subject",
                            box = norm,
                            anchorX = norm.centerX,
                            anchorY = norm.centerY,
                            source = FocalSource.OBJECT,
                            confidence = best?.confidence ?: 0.7f
                        )
                    }
                } else emptyList()

                val allFocals = buildList {
                    addAll(faces)
                    addAll(objects)
                    if (isEmpty() && lumaAnalysis.saliencyFocal != null) {
                        add(lumaAnalysis.saliencyFocal)
                    }
                }

                val primary = CompositionEngine.selectPrimaryFocal(
                    faces = faces,
                    objects = objects,
                    saliency = lumaAnalysis.saliencyFocal,
                    mode = mode
                )

                val framing = CompositionEngine.computeFramingSuggestion(primary, gridMode)
                val compScore = CompositionEngine.scoreComposition(primary, framing)
                val lightScore = CompositionEngine.scoreLighting(lumaAnalysis.lighting)
                val total = CompositionEngine.computeTotalScore(compScore, lightScore, 95, hasHorizon = false)

                LiveAnalysisState(
                    focalPoints = allFocals,
                    primaryFocal = primary,
                    framingSuggestion = framing,
                    lighting = lumaAnalysis.lighting,
                    compositionScore = compScore,
                    lightingScore = lightScore,
                    horizonScore = 95,
                    totalScore = total,
                    isShotLocked = total >= 82 || (framing?.isLocked == true && lightScore >= 75),
                    frameLatencyMs = SystemClock.elapsedRealtime() - startMs,
                    hasFrame = true
                )
            } finally {
                runCatching { staticObjDetector.close() }
                runCatching { staticFaceDetector.close() }
            }
        }
    }
}
