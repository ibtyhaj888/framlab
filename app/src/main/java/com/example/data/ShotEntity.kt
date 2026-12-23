package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.domain.ShotRecord
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "shots")
data class ShotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uriString: String,
    val sourceType: String,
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
    val histogramCsv: String,
    val analysisMode: String
)

fun ShotEntity.toDomain(): ShotRecord = ShotRecord(
    id = id,
    uriString = uriString,
    sourceType = sourceType,
    timestampMs = timestampMs,
    totalScore = totalScore,
    compositionScore = compositionScore,
    lightingScore = lightingScore,
    horizonScore = horizonScore,
    lightingStatus = lightingStatus,
    primaryRecommendation = primaryRecommendation,
    secondaryRecommendation = secondaryRecommendation,
    framingSummary = framingSummary,
    focalLabel = focalLabel,
    focalAnchorX = focalAnchorX,
    focalAnchorY = focalAnchorY,
    focalBoxLeft = focalBoxLeft,
    focalBoxTop = focalBoxTop,
    focalBoxRight = focalBoxRight,
    focalBoxBottom = focalBoxBottom,
    meanLuminance = meanLuminance,
    shadowCrushPct = shadowCrushPct,
    highlightClipPct = highlightClipPct,
    leftRightImbalance = leftRightImbalance,
    evUsed = evUsed,
    histogramBins = histogramCsv.split(",")
        .mapNotNull { it.toFloatOrNull() }
        .ifEmpty { List(32) { 0.1f } },
    analysisMode = analysisMode
)

fun ShotRecord.toEntity(): ShotEntity = ShotEntity(
    id = id,
    uriString = uriString,
    sourceType = sourceType,
    timestampMs = timestampMs,
    totalScore = totalScore,
    compositionScore = compositionScore,
    lightingScore = lightingScore,
    horizonScore = horizonScore,
    lightingStatus = lightingStatus,
    primaryRecommendation = primaryRecommendation,
    secondaryRecommendation = secondaryRecommendation,
    framingSummary = framingSummary,
    focalLabel = focalLabel,
    focalAnchorX = focalAnchorX,
    focalAnchorY = focalAnchorY,
    focalBoxLeft = focalBoxLeft,
    focalBoxTop = focalBoxTop,
    focalBoxRight = focalBoxRight,
    focalBoxBottom = focalBoxBottom,
    meanLuminance = meanLuminance,
    shadowCrushPct = shadowCrushPct,
    highlightClipPct = highlightClipPct,
    leftRightImbalance = leftRightImbalance,
    evUsed = evUsed,
    histogramCsv = histogramBins.joinToString(",") { "%.3f".format(java.util.Locale.US, it) },
    analysisMode = analysisMode
)

@Dao
interface ShotDao {
    @Query("SELECT * FROM shots ORDER BY timestampMs DESC")
    fun observeAllShots(): Flow<List<ShotEntity>>

    @Query("SELECT * FROM shots WHERE id = :id LIMIT 1")
    fun observeShotById(id: Long): Flow<ShotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShot(shot: ShotEntity): Long

    @Query("DELETE FROM shots WHERE id = :id")
    suspend fun deleteShotById(id: Long)
}
