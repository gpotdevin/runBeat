// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

/**
 * Unit tests for OctaveHandler.
 * Includes behavioral tests with synthetic click tracks.
 */
class OctaveHandlerTest {

    private lateinit var handler: OctaveHandler

    @Before
    fun setUp() {
        handler = OctaveHandler()
    }

    // ==================== Harmonic Equivalence Tests ====================

    @Test
    fun testHarmonicEquivalence_SameBpm() {
        val result = handler.areHarmonicallyEquivalent(120.0f, 120.0f)
        assertTrue("Same BPM should be harmonically equivalent", result)
    }

    @Test
    fun testHarmonicEquivalence_CloseBpm() {
        val result = handler.areHarmonicallyEquivalent(120.0f, 120.5f)
        assertTrue("Close BPMs should be harmonically equivalent", result)
    }

    @Test
    fun testHarmonicEquivalence_Double() {
        val result = handler.areHarmonicallyEquivalent(120.0f, 240.0f)
        assertTrue("120 and 240 should be harmonically equivalent (2x)", result)
    }

    @Test
    fun testHarmonicEquivalence_Half() {
        val result = handler.areHarmonicallyEquivalent(240.0f, 120.0f)
        assertTrue("240 and 120 should be harmonically equivalent", result)
    }

    @Test
    fun testHarmonicEquivalence_Triple() {
        val result = handler.areHarmonicallyEquivalent(60.0f, 180.0f)
        assertTrue("60 and 180 should be harmonically equivalent (3x)", result)
    }

    @Test
    fun testHarmonicEquivalence_FiveTimes() {
        val result = handler.areHarmonicallyEquivalent(40.0f, 200.0f)
        assertTrue("40 and 200 should be harmonically equivalent (5x)", result)
    }

    @Test
    fun testHarmonicEquivalence_NotHarmonic() {
        val result = handler.areHarmonicallyEquivalent(120.0f, 180.0f)
        assertFalse("120 and 180 should NOT be harmonically equivalent", result)
    }

    @Test
    fun testHarmonicEquivalence_ZeroBpm() {
        val result = handler.areHarmonicallyEquivalent(0.0f, 120.0f)
        assertFalse("Zero BPM should not be harmonically equivalent", result)
    }

    @Test
    fun testHarmonicEquivalence_NegativeBpm() {
        val result = handler.areHarmonicallyEquivalent(-120.0f, 120.0f)
        assertFalse("Negative BPM should not be harmonically equivalent", result)
    }

    // ==================== Behavioral Tests: Onset Autocorrelation ====================

    @Test
    fun testOnsetAutocorrelation_EmptySamples() {
        val result = handler.onsetAutocorrelationBpm(FloatArray(0))
        assertTrue("Empty samples should return empty lists",
            result.first.isEmpty() && result.second.isEmpty())
    }

    @Test
    fun testOnsetAutocorrelation_NegativeWindowDuration() {
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val result = handler.onsetAutocorrelationBpm(samples, -5.0f)
        assertTrue("Negative window duration should return empty lists",
            result.first.isEmpty() && result.second.isEmpty())
    }

    @Test
    fun testOnsetAutocorrelation_SilentAudio() {
        val samples = FloatArray(44100 * 10) { 0.0f } // 10 seconds of silence
        val result = handler.onsetAutocorrelationBpm(samples)
        assertTrue("Silent audio should return empty lists",
            result.first.isEmpty() && result.second.isEmpty())
    }

    @Test
    fun testOnsetAutocorrelation_120BpmClickTrack() {
        // Generate a 120 BPM click track
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val (bpms, confidences) = handler.onsetAutocorrelationBpm(samples, 10.0f)

        assertTrue("Should detect BPM peaks", bpms.isNotEmpty())
        assertEquals("Should have matching confidences", bpms.size, confidences.size)

        // At least one detected BPM should be close to 120 (within 5 BPM)
        val has120 = bpms.any { abs(it - 120.0f) <= 5.0f }
        assertTrue("Should detect ~120 BPM, got: $bpms", has120)
    }

    @Test
    fun testOnsetAutocorrelation_60BpmClickTrack() {
        val samples = generateClickTrack(60.0f, 10.0f, 44100)
        val (bpms, _) = handler.onsetAutocorrelationBpm(samples, 10.0f)

        assertTrue("Should detect BPM peaks", bpms.isNotEmpty())
        val has60 = bpms.any { abs(it - 60.0f) <= 5.0f }
        assertTrue("Should detect ~60 BPM, got: $bpms", has60)
    }

    @Test
    fun testOnsetAutocorrelation_180BpmClickTrack() {
        val samples = generateClickTrack(180.0f, 10.0f, 44100)
        val (bpms, _) = handler.onsetAutocorrelationBpm(samples, 10.0f)

        assertTrue("Should detect BPM peaks", bpms.isNotEmpty())
        val has180 = bpms.any { abs(it - 180.0f) <= 5.0f }
        assertTrue("Should detect ~180 BPM, got: $bpms", has180)
    }

    // ==================== Behavioral Tests: Resolve ====================

    @Test
    fun testResolve_EmptySamples() {
        val result = handler.resolve(FloatArray(0))
        assertTrue("Empty samples should return ambiguous result", result.isAmbiguous)
        assertEquals("BPM should be 0 for empty samples", 0.0f, result.bpm)
    }

    @Test
    fun testResolve_120BpmWithAubioCandidate() {
        // 120 BPM click track with aubio candidate at 120
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val result = handler.resolve(samples, listOf(120.0f), 10.0f)

        assertFalse("Should not be ambiguous with clear 120 BPM", result.isAmbiguous)
        assertTrue("Should detect ~120 BPM, got ${result.bpm}",
            abs(result.bpm - 120.0f) <= 5.0f)
        assertTrue("Confidence should be reasonable", result.confidence > 0.3f)
    }

    @Test
    fun testResolve_120BpmWithHalfTimeAubioCandidate() {
        // 120 BPM click track but aubio detects 60 (half-time)
        // The algorithm should prefer 120 because ACF supports it
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val result = handler.resolve(samples, listOf(60.0f), 10.0f)

        // 60 and 120 are harmonically equivalent (2x), so they should be in the same group
        // The result should be one of them, not ambiguous
        assertTrue("Should detect ~60 or ~120 BPM, got ${result.bpm}",
            abs(result.bpm - 60.0f) <= 5.0f || abs(result.bpm - 120.0f) <= 5.0f)
    }

    @Test
    fun testResolve_240BpmWithHalfTimeAubioCandidate() {
        // 240 BPM click track but aubio detects 120 (half-time)
        // This is the critical regression case from the Python reference
        val samples = generateClickTrack(240.0f, 10.0f, 44100)
        val result = handler.resolve(samples, listOf(120.0f), 10.0f)

        // 120 and 240 are harmonically equivalent
        // The result should be one of them
        assertTrue("Should detect ~120 or ~240 BPM, got ${result.bpm}",
            abs(result.bpm - 120.0f) <= 5.0f || abs(result.bpm - 240.0f) <= 5.0f)
    }

    @Test
    fun testResolve_MultipleAubioCandidatesAgree() {
        // 120 BPM click track with multiple aubio configs agreeing on 120
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val result = handler.resolve(samples, listOf(120.0f, 120.0f, 121.0f), 10.0f)

        assertFalse("Should not be ambiguous when multiple configs agree", result.isAmbiguous)
        assertTrue("Should detect ~120 BPM, got ${result.bpm}",
            abs(result.bpm - 120.0f) <= 5.0f)
    }

    @Test
    fun testResolve_ConflictingAubioCandidates() {
        // 120 BPM click track with conflicting aubio candidates (100 and 140)
        // These are not harmonically equivalent
        val samples = generateClickTrack(120.0f, 10.0f, 44100)
        val result = handler.resolve(samples, listOf(100.0f, 140.0f), 10.0f)

        // Should still produce a result (may be ambiguous)
        assertNotNull("Should produce a result", result)
        assertTrue("BPM should be positive", result.bpm > 0)
    }

    // ==================== Constants Tests ====================

    @Test
    fun testConstants_AreDefined() {
        assertEquals("MIN_BPM should be 40", 40.0f, OctaveHandler.MIN_BPM)
        assertEquals("MAX_BPM should be 200", 200.0f, OctaveHandler.MAX_BPM)
        assertEquals("WIDE_MIN_BPM should be 20", 20.0f, OctaveHandler.WIDE_MIN_BPM)
        assertEquals("WIDE_MAX_BPM should be 500", 500.0f, OctaveHandler.WIDE_MAX_BPM)
    }

    // ==================== Data Class Tests ====================

    @Test
    fun testOctaveCandidate_DataClass() {
        val candidate = OctaveHandler.OctaveCandidate(
            bpm = 120.0f,
            confidence = 0.8f,
            method = "aubio_0"
        )
        assertEquals("BPM should be 120", 120.0f, candidate.bpm)
        assertEquals("Confidence should be 0.8", 0.8f, candidate.confidence)
        assertEquals("Method should be aubio_0", "aubio_0", candidate.method)
    }

    @Test
    fun testOctaveResolution_DataClass() {
        val resolution = OctaveHandler.OctaveResolution(
            bpm = 120.0f,
            confidence = 0.9f,
            isAmbiguous = false,
            candidates = listOf(
                OctaveHandler.OctaveCandidate(120.0f, 0.9f, "aubio_0"),
                OctaveHandler.OctaveCandidate(240.0f, 0.8f, "octave_120_x2")
            )
        )
        assertEquals("BPM should be 120", 120.0f, resolution.bpm)
        assertEquals("Confidence should be 0.9", 0.9f, resolution.confidence)
        assertFalse("Should not be ambiguous", resolution.isAmbiguous)
        assertEquals("Should have 2 candidates", 2, resolution.candidates.size)
    }

    // ==================== Constructor Tests ====================

    @Test
    fun testConstructor_WithCustomSampleRate() {
        val customHandler = OctaveHandler(48000)
        assertNotNull("Handler with custom sample rate should be created", customHandler)
        assertEquals("Sample rate should be 48000", 48000, customHandler.sampleRate)
    }

    @Test
    fun testConstructor_WithDefaultSampleRate() {
        assertEquals("Default sample rate should be 44100",
            OctaveHandler.DEFAULT_SAMPLE_RATE, handler.sampleRate)
    }

    // ==================== Helper Methods ====================

    /**
     * Generate a synthetic click track at the given BPM.
     * Creates regular clicks (short noise bursts) at the specified tempo.
     */
    private fun generateClickTrack(bpm: Float, durationSeconds: Float, sampleRate: Int): FloatArray {
        val nSamples = (durationSeconds * sampleRate).toInt()
        val samples = FloatArray(nSamples)

        val intervalSamples = (sampleRate * 60.0f / bpm).toInt()
        val clickLength = (0.002 * sampleRate).toInt() // 2ms clicks

        var clickPos = 0
        while (clickPos < nSamples) {
            val endPos = minOf(clickPos + clickLength, nSamples)
            for (i in clickPos until endPos) {
                // Simple triangular pulse
                val distance = (i - clickPos).toFloat() / clickLength
                samples[i] = (1.0f - distance) * 0.5f
            }
            clickPos += intervalSamples
        }

        return samples
    }
}
