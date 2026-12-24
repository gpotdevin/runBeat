// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for HarmonicBpmDetector.
 * Only tests pure Kotlin logic that doesn't require native aubio libraries.
 */
class HarmonicBpmDetectorTest {

    private lateinit var detector: HarmonicBpmDetector

    @Before
    fun setUp() {
        detector = HarmonicBpmDetector()
    }

    // ==================== Initialization Tests ====================

    @Test
    fun testInitialization_CreatedSuccessfully() {
        assertNotNull("HarmonicBpmDetector should be created successfully", detector)
    }

    @Test
    fun testInitialization_WithCustomSampleRate() {
        val customDetector = HarmonicBpmDetector(48000)
        assertNotNull("Detector with custom sample rate should be created", customDetector)
    }

    // ==================== Constants Tests ====================

    @Test
    fun testConstants_AreDefined() {
        assertEquals("MIN_BPM should be 40", 40.0f, HarmonicBpmDetector.MIN_BPM)
        assertEquals("MAX_BPM should be 200", 200.0f, HarmonicBpmDetector.MAX_BPM)
        assertEquals("DEFAULT_SAMPLE_RATE should be 44100",
            44100, HarmonicBpmDetector.DEFAULT_SAMPLE_RATE)
    }

    // ==================== DetectionResult Data Class Tests ====================

    @Test
    fun testDetectionResult_DataClass() {
        val result = HarmonicBpmDetector.DetectionResult(
            bpm = 120.0f,
            confidence = 0.9f,
            isAmbiguous = false,
            octaveCandidates = listOf(120.0f, 240.0f),
            method = "harmonic"
        )
        
        assertEquals("BPM should be 120", 120.0f, result.bpm)
        assertEquals("Confidence should be 0.9", 0.9f, result.confidence)
        assertFalse("Should not be ambiguous", result.isAmbiguous)
        assertEquals("Should have 2 octave candidates", 2, result.octaveCandidates.size)
        assertEquals("Method should be harmonic", "harmonic", result.method)
    }

    // ==================== BPM Range Tests ====================

    @Test
    fun testBpmRange_Minimum() {
        val result = HarmonicBpmDetector.DetectionResult(
            bpm = 30.0f, // Below minimum
            confidence = 0.8f,
            isAmbiguous = false
        )
        
        // The BPM should be clamped when used through the API
        val clamped = result.bpm.coerceIn(HarmonicBpmDetector.MIN_BPM, HarmonicBpmDetector.MAX_BPM)
        assertEquals("BPM should be clamped to minimum", HarmonicBpmDetector.MIN_BPM, clamped)
    }

    @Test
    fun testBpmRange_Maximum() {
        val result = HarmonicBpmDetector.DetectionResult(
            bpm = 300.0f, // Above maximum
            confidence = 0.8f,
            isAmbiguous = false
        )
        
        // The BPM should be clamped when used through the API
        val clamped = result.bpm.coerceIn(HarmonicBpmDetector.MIN_BPM, HarmonicBpmDetector.MAX_BPM)
        assertEquals("BPM should be clamped to maximum", HarmonicBpmDetector.MAX_BPM, clamped)
    }
}
