package com.example

import com.example.domain.AnalysisMode
import com.example.domain.FocalPoint
import com.example.domain.FocalSource
import com.example.domain.GridMode
import com.example.domain.HorizonReading
import com.example.domain.LightingStatus
import com.example.domain.NormalizedRect
import com.example.ml.CompositionEngine
import com.example.ml.LightingAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionLightingUnitTest {

    @Test
    fun `focal point near upper-left third locks and scores high`() {
        val focal = FocalPoint(
            id = 1,
            label = "Face",
            box = NormalizedRect(0.22f, 0.22f, 0.44f, 0.52f),
            anchorX = 0.34f,
            anchorY = 0.34f,
            source = FocalSource.FACE,
            confidence = 0.95f
        )
        val suggestion = CompositionEngine.computeFramingSuggestion(focal, GridMode.THIRDS)
        assertNotNull(suggestion)
        assertTrue("Expected focal point to lock on upper-left third", suggestion!!.isLocked)
        val compScore = CompositionEngine.scoreComposition(focal, suggestion)
        assertTrue("Expected high composition score, got $compScore", compScore >= 88)
    }

    @Test
    fun `centered focal point yields directional shift suggestion`() {
        val focal = FocalPoint(
            id = 2,
            label = "Cup",
            box = NormalizedRect(0.40f, 0.40f, 0.60f, 0.60f),
            anchorX = 0.50f,
            anchorY = 0.50f,
            source = FocalSource.OBJECT,
            confidence = 0.8f
        )
        val suggestion = CompositionEngine.computeFramingSuggestion(focal, GridMode.THIRDS)
        assertNotNull(suggestion)
        assertFalse(suggestion!!.isLocked)
        assertTrue(suggestion.title.contains("subject", ignoreCase = true))
    }

    @Test
    fun `portrait mode prioritizes face over larger object`() {
        val face = FocalPoint(1, "Face", NormalizedRect(0.3f, 0.2f, 0.45f, 0.4f), 0.375f, 0.276f, FocalSource.FACE, 0.9f)
        val couch = FocalPoint(2, "Furniture", NormalizedRect(0.1f, 0.4f, 0.9f, 0.9f), 0.5f, 0.65f, FocalSource.OBJECT, 0.8f)
        val selected = CompositionEngine.selectPrimaryFocal(listOf(face), listOf(couch), null, AnalysisMode.PORTRAIT)
        assertEquals(FocalSource.FACE, selected?.source)
    }

    @Test
    fun `harsh side shadow grid is detected with reposition tip`() {
        val grid = FloatArray(48 * 36)
        for (y in 0 until 36) {
            for (x in 0 until 48) {
                grid[y * 48 + x] = if (x < 24) 210f else 28f
            }
        }
        val result = LightingAnalyzer.computeFromLumaGrid(grid, warmthIndex = 0f)
        assertEquals(LightingStatus.HARSH_SHADOW, result.lighting.status)
        assertTrue(result.lighting.primaryRecommendation.title.contains("Harsh shadow", ignoreCase = true))
        assertTrue(result.lighting.leftRightImbalance > 0.3f)
    }

    @Test
    fun `overexposed grid suggests negative ev`() {
        val grid = FloatArray(48 * 36) { 246f }
        val result = LightingAnalyzer.computeFromLumaGrid(grid, warmthIndex = 0f)
        assertEquals(LightingStatus.OVEREXPOSED, result.lighting.status)
        val ev = result.lighting.primaryRecommendation.suggestedEvDelta
        assertNotNull(ev)
        assertTrue(ev!! < 0f)
    }

    @Test
    fun `underexposed grid suggests positive ev`() {
        val grid = FloatArray(48 * 36) { 24f }
        val result = LightingAnalyzer.computeFromLumaGrid(grid, warmthIndex = 0f)
        assertEquals(LightingStatus.UNDEREXPOSED, result.lighting.status)
        val ev = result.lighting.primaryRecommendation.suggestedEvDelta
        assertNotNull(ev)
        assertTrue(ev!! > 0f)
    }

    @Test
    fun `level horizon scores 100 and tilted scores lower`() {
        assertEquals(100, CompositionEngine.scoreHorizon(HorizonReading(0.5f, 0f, true)))
        val tilted = CompositionEngine.scoreHorizon(HorizonReading(14f, 0f, true))
        assertTrue("Expected tilted horizon score < 60, got $tilted", tilted < 60)
    }
}
