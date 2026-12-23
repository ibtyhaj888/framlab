package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.domain.AnalysisMode
import com.example.domain.GridMode
import com.example.domain.LiveAnalysisState
import com.example.domain.ShotRecord
import com.example.ml.LiveFrameAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

class ShotRepository(
    private val context: Context,
    private val shotDao: ShotDao
) {
    fun observeShots(): Flow<List<ShotRecord>> =
        shotDao.observeAllShots().map { list -> list.map { it.toDomain() } }

    fun observeShotById(id: Long): Flow<ShotRecord?> =
        shotDao.observeShotById(id).map { it?.toDomain() }

    suspend fun saveCapturedShot(
        uri: Uri,
        analysis: LiveAnalysisState,
        mode: AnalysisMode,
        evUsed: Float
    ): Long {
        val focal = analysis.primaryFocal
        val lighting = analysis.lighting
        val secondaryRec = lighting.recommendations.getOrNull(1)?.detail ?: ""
        val record = ShotRecord(
            uriString = uri.toString(),
            sourceType = "CAPTURED",
            timestampMs = System.currentTimeMillis(),
            totalScore = analysis.totalScore,
            compositionScore = analysis.compositionScore,
            lightingScore = analysis.lightingScore,
            horizonScore = analysis.horizonScore,
            lightingStatus = lighting.status.displayName,
            primaryRecommendation = lighting.primaryRecommendation.let { "${it.title}: ${it.detail}" },
            secondaryRecommendation = secondaryRec,
            framingSummary = analysis.framingSuggestion?.let { "${it.title} — ${it.detail}" }
                ?: "Balanced overall composition.",
            focalLabel = focal?.label ?: "Center Frame",
            focalAnchorX = focal?.anchorX ?: 0.5f,
            focalAnchorY = focal?.anchorY ?: 0.5f,
            focalBoxLeft = focal?.box?.left ?: 0.35f,
            focalBoxTop = focal?.box?.top ?: 0.35f,
            focalBoxRight = focal?.box?.right ?: 0.65f,
            focalBoxBottom = focal?.box?.bottom ?: 0.65f,
            meanLuminance = lighting.meanLuminance,
            shadowCrushPct = lighting.shadowCrushPct,
            highlightClipPct = lighting.highlightClipPct,
            leftRightImbalance = lighting.leftRightImbalance,
            evUsed = evUsed,
            histogramBins = lighting.histogramBins,
            analysisMode = mode.label
        )
        return shotDao.insertShot(record.toEntity())
    }

    /**
     * Imports a photo selected via Android Photo Picker into app-private cache (so Coil can always
     * reload it even after process restart without broad storage permissions), runs full ML Kit
     * Object + Face + Lighting + Rule of Thirds analysis, and saves the breakdown to Room.
     */
    suspend fun importAndAnalyzePhoto(
        sourceUri: Uri,
        mode: AnalysisMode = AnalysisMode.AUTO,
        gridMode: GridMode = GridMode.THIRDS
    ): ShotRecord? = withContext(Dispatchers.IO) {
        val bitmap = decodeOrientedBitmap(sourceUri, maxDimension = 1280) ?: return@withContext null
        try {
            val savedFile = persistBitmapLocally(bitmap)
            val analysis = LiveFrameAnalyzer.analyzeStaticBitmap(
                bitmap = bitmap,
                mode = mode,
                gridMode = gridMode
            )
            val focal = analysis.primaryFocal
            val lighting = analysis.lighting
            val secondaryRec = lighting.recommendations.getOrNull(1)?.detail ?: ""
            val record = ShotRecord(
                uriString = Uri.fromFile(savedFile).toString(),
                sourceType = "IMPORTED",
                timestampMs = System.currentTimeMillis(),
                totalScore = analysis.totalScore,
                compositionScore = analysis.compositionScore,
                lightingScore = analysis.lightingScore,
                horizonScore = analysis.horizonScore,
                lightingStatus = lighting.status.displayName,
                primaryRecommendation = lighting.primaryRecommendation.let { "${it.title}: ${it.detail}" },
                secondaryRecommendation = secondaryRec,
                framingSummary = analysis.framingSuggestion?.let { "${it.title} — ${it.detail}" }
                    ?: "Balanced overall composition.",
                focalLabel = focal?.label ?: "Center Frame",
                focalAnchorX = focal?.anchorX ?: 0.5f,
                focalAnchorY = focal?.anchorY ?: 0.5f,
                focalBoxLeft = focal?.box?.left ?: 0.35f,
                focalBoxTop = focal?.box?.top ?: 0.35f,
                focalBoxRight = focal?.box?.right ?: 0.65f,
                focalBoxBottom = focal?.box?.bottom ?: 0.65f,
                meanLuminance = lighting.meanLuminance,
                shadowCrushPct = lighting.shadowCrushPct,
                highlightClipPct = lighting.highlightClipPct,
                leftRightImbalance = lighting.leftRightImbalance,
                evUsed = 0f,
                histogramBins = lighting.histogramBins,
                analysisMode = mode.label
            )
            val insertedId = shotDao.insertShot(record.toEntity())
            record.copy(id = insertedId)
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun deleteShot(shot: ShotRecord) = withContext(Dispatchers.IO) {
        shotDao.deleteShotById(shot.id)
        if (shot.sourceType == "IMPORTED") {
            runCatching {
                val uri = Uri.parse(shot.uriString)
                if (uri.scheme == "file") {
                    uri.path?.let { File(it).delete() }
                }
            }
        }
    }

    private fun persistBitmapLocally(bitmap: Bitmap): File {
        val dir = File(context.filesDir, "imported_shots").apply { mkdirs() }
        val file = File(dir, "framelab_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return file
    }

    private fun decodeOrientedBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (max(rawW, rawH) / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val exifOrientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        }

        val oriented = if (!matrix.isIdentity) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded

        val scale = maxDimension.toFloat() / max(oriented.width, oriented.height).coerceAtLeast(1)
        return if (scale < 1f) {
            Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * scale).toInt().coerceAtLeast(1),
                (oriented.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== oriented) oriented.recycle() }
        } else oriented
    }
}
