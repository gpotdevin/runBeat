// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

import android.content.Context
import android.util.Log

/**
 * BPM detector with harmonic/octave ambiguity resolution.
 *
 * This detector uses multiple aubio configurations and the OctaveHandler
 * to resolve harmonic ambiguity (e.g., detecting 240 BPM instead of 120 BPM).
 *
 * Key features:
 * - Collects candidates from multiple aubio tempo configurations
 * - Uses onset autocorrelation to find periodic intervals
 * - Generates every integer harmonic with ACF support
 * - Groups candidates by arbitrary integer-harmonic equivalence
 * - Validates candidates against expected range and signal evidence
 * - When genuinely ambiguous, returns low confidence
 */
class HarmonicBpmDetector(private val sampleRate: Int = DEFAULT_SAMPLE_RATE) {

    private var audioSampleExtractor: AudioSampleExtractor? = null

    companion object {
        private const val TAG = "HarmonicBpmDetector"
        
        const val DEFAULT_SAMPLE_RATE = 44100
        
        // BPM range
        const val MIN_BPM = 40.0f
        const val MAX_BPM = 200.0f
        
        // Default analysis parameters
        const val DEFAULT_SKIP_MS = AudioSampleExtractor.DEFAULT_SKIP_MS
        const val DEFAULT_DURATION_MS = AudioSampleExtractor.DEFAULT_DURATION_MS
        
        // Confidence threshold for accepting octave resolution
        const val DEFAULT_CONFIDENCE_THRESHOLD = 0.3f
    }

    /**
     * Initialize with Context for sample extraction.
     * Must be called before using detectBpmFromFileSegment.
     */
    fun initializeWithContext(context: Context) {
        if (audioSampleExtractor == null) {
            audioSampleExtractor = AudioSampleExtractor(context)
        }
    }

    /**
     * Detect BPM from audio samples using harmonic ambiguity resolution.
     *
     * @param samples Array of audio samples (normalized float values, mono)
     * @param actualSampleRate The actual sample rate of the samples
     * @param confidenceThreshold Minimum confidence to accept result
     * @return Pair of (detected BPM, isAmbiguous) or null if detection failed
     */
    fun detectBpmFromSamples(
        samples: FloatArray,
        actualSampleRate: Int = sampleRate,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
    ): Pair<Float, Boolean>? {
        val result = detectResult(samples, actualSampleRate, confidenceThreshold) ?: return null
        return Pair(result.bpm, result.isAmbiguous)
    }

    /**
     * Collect BPM candidates from multiple aubio configurations.
     * Uses the native aubio JNI interface.
     * Duplicates are kept: multiple configs agreeing on same BPM counts as support.
     */
    private fun collectAubioCandidates(
        samples: FloatArray,
        actualSampleRate: Int
    ): List<Float> {
        val candidates = mutableListOf<Float>()
        val detector = AubioBpmDetector()

        // Configuration 1: Default parameters (hop=512, buf=1024)
        val bpm1 = detector.nativeDetectBpmFromSamples(
            samples, samples.size, actualSampleRate, 512, 1024
        )
        if (bpm1 > 0) {
            candidates.add(bpm1)
        }

        // Configuration 2: Larger buffer (hop=512, buf=2048)
        val bpm2 = detector.nativeDetectBpmFromSamples(
            samples, samples.size, actualSampleRate, 512, 2048
        )
        if (bpm2 > 0) {
            candidates.add(bpm2)
        }

        // Configuration 3: Larger hop (hop=1024, buf=2048)
        val bpm3 = detector.nativeDetectBpmFromSamples(
            samples, samples.size, actualSampleRate, 1024, 2048
        )
        if (bpm3 > 0) {
            candidates.add(bpm3)
        }

        Log.d(TAG, "Collected ${candidates.size} aubio candidates: ${candidates.joinToString(", ")}")

        return candidates
    }

    /**
     * Simple BPM detection without harmonic resolution.
     * Falls back to the original AubioBpmDetector behavior.
     */
    fun detectBpmSimple(samples: FloatArray, actualSampleRate: Int = sampleRate): Float? {
        val detector = AubioBpmDetector()
        val bpm = detector.detectBpmFromSamples(samples, actualSampleRate)
        return if (bpm > 0) bpm.coerceIn(MIN_BPM, MAX_BPM) else null
    }

    /**
     * Result class for detailed BPM detection information.
     */
    data class DetectionResult(
        val bpm: Float,
        val confidence: Float,
        val isAmbiguous: Boolean,
        val octaveCandidates: List<Float> = emptyList(),
        val method: String = "harmonic"
    )

    /**
     * Detect BPM and return detailed result with confidence info.
     *
     * @param samples Audio samples
     * @param actualSampleRate Sample rate
     * @param confidenceThreshold Minimum confidence threshold. If resolution is ambiguous
     *        and confidence is below this, returns null (explicit failure).
     * @return DetectionResult with BPM, confidence, ambiguity flag, etc.
     */
    fun detectResult(
        samples: FloatArray,
        actualSampleRate: Int = sampleRate,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
    ): DetectionResult? {
        if (samples.isEmpty()) {
            Log.w(TAG, "Empty samples array")
            return null
        }

        val handler = OctaveHandler(actualSampleRate)
        val aubioCandidates = collectAubioCandidates(samples, actualSampleRate)

        if (aubioCandidates.isEmpty()) {
            // Fallback to simple detection
            val simpleBpm = detectBpmSimple(samples, actualSampleRate)
            if (simpleBpm != null) {
                return DetectionResult(
                    bpm = simpleBpm,
                    confidence = 0.7f,
                    isAmbiguous = false,
                    octaveCandidates = listOf(simpleBpm),
                    method = "fallback"
                )
            }
            return null
        }

        val windowDuration = samples.size.toFloat() / actualSampleRate
        val resolution = handler.resolve(samples, aubioCandidates, windowDuration)

        if (resolution.bpm <= 0 || !resolution.bpm.isFinite()) {
            Log.w(TAG, "Invalid BPM from octave resolution: ${resolution.bpm}")
            return null
        }

        val clampedBpm = resolution.bpm.coerceIn(MIN_BPM, MAX_BPM)
        // Only mark as ambiguous if the resolution itself is ambiguous.
        // Out-of-range values are clamped, not treated as ambiguous.
        // This matches Python's detect() which clamps and returns.
        val isAmbiguous = resolution.isAmbiguous
        val octaveBpms = resolution.candidates.map { it.bpm }

        // If ambiguous and confidence is low, return ambiguous result (not null).
        // BpmResolver will check isAmbiguous and NOT fall back to plain aubio.
        // This matches Python's "explicit failure over wrong answer" design.
        if (resolution.isAmbiguous && resolution.confidence < confidenceThreshold) {
            Log.w(TAG, "Octave ambiguity unresolved, confidence=${resolution.confidence} < threshold=$confidenceThreshold")
            return DetectionResult(
                bpm = clampedBpm,
                confidence = resolution.confidence,
                isAmbiguous = true,
                octaveCandidates = octaveBpms,
                method = "harmonic_ambiguous"
            )
        }

        Log.d(TAG, "Detected BPM: $clampedBpm (original: ${resolution.bpm}), " +
            "confidence: ${resolution.confidence}, ambiguous: $isAmbiguous")

        return DetectionResult(
            bpm = clampedBpm,
            confidence = resolution.confidence,
            isAmbiguous = isAmbiguous,
            octaveCandidates = octaveBpms,
            method = "harmonic"
        )
    }

    /**
     * Detect BPM from file and return detailed result.
     */
    suspend fun detectResultFromFile(
        context: Context,
        audioPath: String,
        skipMs: Long = DEFAULT_SKIP_MS,
        durationMs: Long = DEFAULT_DURATION_MS,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
    ): DetectionResult? {
        if (audioSampleExtractor == null) {
            audioSampleExtractor = AudioSampleExtractor(context)
        }

        return try {
            val extractor = audioSampleExtractor ?: return null

            var decoded = extractor.extractSamples(audioPath, skipMs, durationMs)
            
            if (decoded == null || decoded.samples.isEmpty()) {
                Log.i(TAG, "Retrying segment from start for $audioPath (skip=0)")
                decoded = extractor.extractSamples(audioPath, 0L, durationMs)
            }

            if (decoded == null || decoded.samples.isEmpty()) {
                Log.w(TAG, "No samples extracted from file segment for $audioPath")
                return null
            }

            detectResult(decoded.samples, decoded.sampleRate, confidenceThreshold)

        } catch (e: Exception) {
            Log.e(TAG, "Error detecting BPM from file", e)
            null
        }
    }
}
