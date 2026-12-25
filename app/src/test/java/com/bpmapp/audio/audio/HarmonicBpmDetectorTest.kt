// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals("MIN_BPM should be 60", 60.0f, HarmonicBpmDetector.MIN_BPM)
        assertEquals("MAX_BPM should be 190", 190.0f, HarmonicBpmDetector.MAX_BPM)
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
        assertEquals(60.0f, BpmNormalizer.normalize(60.0f)!!, 0.001f)
        assertNull(BpmNormalizer.normalize(30.0f))
    }

    @Test
    fun testBpmRange_Maximum() {
        assertEquals(100.0f, BpmNormalizer.normalize(200.0f)!!, 0.001f)
        assertEquals(150.0f, BpmNormalizer.normalize(300.0f)!!, 0.001f)
    }
}
