// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio

/**
 * Handles octave ambiguity in BPM detection using multiple strategies.
 *
 * This implements a conservative, evidence-based approach to resolving harmonic ambiguity
 * in tempo detection. It uses multiple analysis methods and cross-validates results to
 * avoid half/double-time and other integer-ratio errors.
 *
 * Strategy:
 * 1. Collect BPM candidates from multiple sources (aubio, onset autocorrelation)
 * 2. Use onset autocorrelation to identify periodic intervals
 * 3. Generate every integer harmonic with ACF support
 * 4. Group candidates by arbitrary integer-harmonic equivalence
 * 5. Prefer candidates supported by multiple independent configurations
 * 6. When genuinely ambiguous, return low confidence or fail explicitly
 */
class OctaveHandler(internal val sampleRate: Int = DEFAULT_SAMPLE_RATE) {

    data class OctaveCandidate(
        val bpm: Float,
        val confidence: Float,  // 0.0 to 1.0, higher is better
        val method: String  // source method name
    )

    data class OctaveResolution(
        val bpm: Float,
        val confidence: Float,
        val isAmbiguous: Boolean,
        val candidates: List<OctaveCandidate>
    )

    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100
        const val MIN_BPM = 40.0f
        const val MAX_BPM = 200.0f
        const val WIDE_MIN_BPM = 20.0f
        const val WIDE_MAX_BPM = 500.0f
    }

    // ==================== Harmonic Equivalence ====================

    /**
     * Check if two tempos are equal or integer harmonics of each other.
     */
    internal fun areHarmonicallyEquivalent(bpm1: Float, bpm2: Float): Boolean {
        val (low, high) = listOf(bpm1, bpm2).sorted()
        if (low <= 0) return false

        val tolerance = Math.max(3.0f, 0.03f * high)
        if (high - low <= tolerance) {
            return true
        }

        val maxMultiplier = (high / low).toInt() + 2
        for (multiplier in 2..maxMultiplier) {
            if (Math.abs(high - low * multiplier) <= tolerance) {
                return true
            }
        }
        return false
    }

    /**
     * Count independent candidates supporting a tempo or its harmonics.
     */
    private fun harmonicSupport(bpm: Float, candidates: List<Float>): Int {
        var support = 0
        for (other in candidates) {
            if (other < WIDE_MIN_BPM || other > WIDE_MAX_BPM) {
                continue
            }
            val (low, high) = listOf(bpm, other).sorted()
            if (low <= 0) continue

            if (high - low <= Math.max(3.0f, 0.03f * high)) {
                support++
                continue
            }

            val tolerance = Math.max(1.0f, 0.005f * high)
            val maxMultiplier = (high / low).toInt() + 2
            for (multiplier in 2..maxMultiplier) {
                if (Math.abs(high - low * multiplier) <= tolerance) {
                    support++
                    break
                }
            }
        }
        return support
    }

    // ==================== Onset Autocorrelation ====================

    /**
     * Detect BPM using onset autocorrelation (energy-based).
     * 
     * Returns: Tuple of (bpm_list, confidence_list) sorted by confidence.
     */
    fun onsetAutocorrelationBpm(
        samples: FloatArray,
        windowDuration: Float = 10.0f
    ): Pair<List<Float>, List<Float>> {
        if (samples.isEmpty()) {
            return Pair(emptyList(), emptyList())
        }

        val hopSize = 512
        val useLength = (windowDuration * sampleRate).toInt()
        if (useLength <= 0) {
            return Pair(emptyList(), emptyList())
        }
        val useSamples = if (useLength > samples.size) samples else samples.copyOfRange(0, useLength)

        if (useSamples.size < hopSize * 10) {
            return Pair(emptyList(), emptyList())
        }

        val nFrames = useSamples.size / hopSize

        // Compute energy for each frame
        val energy = FloatArray(nFrames) { i ->
            val start = i * hopSize
            var sum = 0.0f
            for (j in 0 until hopSize) {
                val s = useSamples[start + j]
                sum += s * s
            }
            sum / hopSize
        }

        // Compute onset envelope (positive differences)
        val onsetEnv = FloatArray(nFrames - 1) { i ->
            Math.max(energy[i + 1] - energy[i], 0.0f)
        }

        // Smooth the onset envelope (zero-pad at edges, divide by kernel size)
        // Matches numpy.convolve(mode='same') behavior
        val kernelSize = 3
        val smoothed = FloatArray(onsetEnv.size) { i ->
            var sum = 0.0f
            for (j in -kernelSize/2..kernelSize/2) {
                val idx = i + j
                if (idx >= 0 && idx < onsetEnv.size) {
                    sum += onsetEnv[idx]
                }
                // Out-of-bounds indices contribute 0 (zero-padding)
            }
            sum / kernelSize
        }

        // Normalize onset envelope
        val maxVal = smoothed.maxOrNull() ?: 0.0f
        if (maxVal > 0) {
            for (i in smoothed.indices) {
                smoothed[i] /= maxVal
            }
        }

        if (smoothed.isEmpty()) {
            return Pair(emptyList(), emptyList())
        }

        // Compute autocorrelation of the onset envelope
        val maxLag = smoothed.size / 2
        if (maxLag < 1) {
            return Pair(emptyList(), emptyList())
        }

        val acf = FloatArray(maxLag + 1)
        var acf0 = 0.0f
        for (i in smoothed.indices) {
            acf0 += smoothed[i] * smoothed[i]
        }
        acf0 /= smoothed.size
        acf[0] = acf0

        if (acf0 <= 0) {
            return Pair(emptyList(), emptyList())
        }

        // Normalize ACF
        for (lag in 1..maxLag) {
            var sum = 0.0f
            val n = smoothed.size - lag
            for (i in 0 until n) {
                sum += smoothed[i] * smoothed[i + lag]
            }
            acf[lag] = sum / smoothed.size / acf0
        }

        val lagToSeconds = hopSize.toFloat() / sampleRate

        val minLag = Math.max(1, (60.0 * sampleRate / (WIDE_MAX_BPM * hopSize)).toInt())
        val maxLagForBpm = Math.min(maxLag, (60.0 * sampleRate / (WIDE_MIN_BPM * hopSize)).toInt())

        // Find peaks in the ACF
        val peaks = mutableListOf<Pair<Int, Float>>()
        
        // First pass: strict peak detection
        for (lag in minLag until maxLagForBpm) {
            var isPeak = true
            if (lag + 1 <= maxLag && acf[lag + 1] >= acf[lag]) {
                isPeak = false
            } else if (lag - 1 >= 1 && acf[lag - 1] >= acf[lag]) {
                isPeak = false
            }
            if (isPeak && acf[lag] > 0.05f) {
                peaks.add(Pair(lag, acf[lag]))
            }
        }

        // Fallback: wider peak detection
        if (peaks.isEmpty()) {
            for (lag in minLag until maxLagForBpm) {
                var isPeak = true
                if (lag + 1 <= maxLag && acf[lag + 1] >= acf[lag]) {
                    isPeak = false
                } else if (lag - 1 >= 1 && acf[lag - 1] >= acf[lag]) {
                    isPeak = false
                }
                if (isPeak && acf[lag] > 0.02f) {
                    peaks.add(Pair(lag, acf[lag]))
                }
            }
        }

        if (peaks.isEmpty()) {
            return Pair(emptyList(), emptyList())
        }

        peaks.sortByDescending { it.second }

        val bpms = mutableListOf<Float>()
        val confidences = mutableListOf<Float>()

        for ((lag, acfValue) in peaks.take(20)) {
            val periodSeconds = lag * lagToSeconds
            if (periodSeconds <= 0) continue
            val bpm = 60.0f / periodSeconds
            if (bpm >= WIDE_MIN_BPM && bpm <= WIDE_MAX_BPM) {
                bpms.add(bpm)
                confidences.add(acfValue)
            }
        }

        return Pair(bpms, confidences)
    }

    // ==================== Main Resolution ====================

    /**
     * Resolve octave ambiguity from multiple BPM candidates.
     *
     * @param samples Audio samples (mono, float32)
     * @param aubioCandidates Optional list of BPM values from aubio tempo detection
     * @param windowDuration Duration in seconds for onset analysis window
     * @return OctaveResolution with the best BPM and confidence
     */
    fun resolve(
        samples: FloatArray,
        aubioCandidates: List<Float>? = null,
        windowDuration: Float = 10.0f
    ): OctaveResolution {
        // Collect candidates from various sources
        val candidates = mutableListOf<OctaveCandidate>()
        val allAcfPeaks = mutableListOf<Pair<Float, Float>>()

        // Get onset autocorrelation peaks
        val (acfBpms, acfConfidences) = onsetAutocorrelationBpm(samples, windowDuration)

        // Compute median aubio BPM for reference
        var medianAubio = 0.0f
        if (!aubioCandidates.isNullOrEmpty()) {
            val filtered = aubioCandidates.filter {
                it >= WIDE_MIN_BPM && it <= WIDE_MAX_BPM
            }
            if (filtered.isNotEmpty()) {
                val sorted = filtered.sorted()
                val mid = sorted.size / 2
                medianAubio = if (sorted.size % 2 == 0) {
                    (sorted[mid - 1] + sorted[mid]) / 2.0f
                } else {
                    sorted[mid]
                }
            }
        }

        // Store all ACF peaks
        if (acfBpms.isNotEmpty() && acfConfidences.isNotEmpty()) {
            for (i in acfBpms.indices) {
                allAcfPeaks.add(Pair(acfBpms[i], acfConfidences[i]))
            }
        }

        // Sort by confidence
        allAcfPeaks.sortByDescending { it.second }

        // Collect candidates from aubio
        val aubioList = mutableListOf<Float>()
        if (!aubioCandidates.isNullOrEmpty()) {
            for ((i, bpm) in aubioCandidates.withIndex()) {
                if (bpm >= WIDE_MIN_BPM && bpm <= WIDE_MAX_BPM) {
                    aubioList.add(bpm)

                    // Boost confidence based on direct or harmonic ACF support
                    var acfBoost = 0.0f
                    for ((acfBpm, acfConf) in allAcfPeaks) {
                        if (areHarmonicallyEquivalent(bpm, acfBpm)) {
                            acfBoost = Math.max(acfBoost, acfConf * 0.2f)
                        }
                        if (medianAubio > 0 && areHarmonicallyEquivalent(acfBpm, medianAubio)) {
                            acfBoost = Math.max(acfBoost, acfConf * 0.25f)
                        }
                    }

                    candidates.add(OctaveCandidate(
                        bpm = bpm,
                        confidence = Math.min(0.90f, 0.75f + acfBoost),
                        method = "aubio_$i"
                    ))
                }
            }
        }

        // Add ACF candidates
        for (i in acfBpms.indices) {
            val bpm = acfBpms[i]
            if (bpm >= WIDE_MIN_BPM && bpm <= WIDE_MAX_BPM) {
                candidates.add(OctaveCandidate(
                    bpm = bpm,
                    confidence = acfConfidences[i] * 0.7f,
                    method = "onset_acf_$i"
                ))
            }
        }

        // If no candidates, return failure
        if (candidates.isEmpty()) {
            return OctaveResolution(
                bpm = 0.0f,
                confidence = 0.0f,
                isAmbiguous = true,
                candidates = emptyList()
            )
        }

        // Add harmonic candidates only when ACF supports them
        if (aubioList.isNotEmpty() && acfBpms.isNotEmpty()) {
            for (aubioBpm in aubioList) {
                val maxMultiplier = (WIDE_MAX_BPM / aubioBpm).toInt()
                for (multiplier in 2..maxMultiplier) {
                    val harmonicBpm = aubioBpm * multiplier
                    if (harmonicBpm < WIDE_MIN_BPM || harmonicBpm > WIDE_MAX_BPM) continue

                    val tolerance = Math.max(3.0f, 0.03f * harmonicBpm)
                    val aubioHasHarmonic = aubioList.any { existing ->
                        Math.abs(existing - harmonicBpm) <= tolerance
                    }
                    if (aubioHasHarmonic) continue

                    val acfMatches = mutableListOf<Float>()
                    for (i in acfBpms.indices) {
                        if (Math.abs(acfBpms[i] - harmonicBpm) <= tolerance) {
                            acfMatches.add(acfConfidences[i])
                        }
                    }

                    if (acfMatches.isEmpty()) continue

                    val acfConf = acfMatches.maxOrNull() ?: 0.0f
                    candidates.add(OctaveCandidate(
                        bpm = harmonicBpm,
                        confidence = Math.min(0.90f, 0.80f + acfConf * 0.15f),
                        method = "octave_${aubioBpm.toInt()}_x$multiplier"
                    ))
                }
            }
        }

        // Filter to wide BPM range
        val validCandidates = candidates.filter {
            it.bpm >= WIDE_MIN_BPM && it.bpm <= WIDE_MAX_BPM
        }

        if (validCandidates.isEmpty()) {
            return OctaveResolution(
                bpm = 0.0f,
                confidence = 0.0f,
                isAmbiguous = true,
                candidates = candidates
            )
        }

        // Group by arbitrary integer-harmonic equivalence
        val octaveGroups = mutableListOf<MutableList<OctaveCandidate>>()

        for (c in validCandidates) {
            val mergedGroup = mutableListOf(c)
            val remainingGroups = mutableListOf<MutableList<OctaveCandidate>>()

            for (group in octaveGroups) {
                if (group.any { areHarmonicallyEquivalent(c.bpm, it.bpm) }) {
                    // A candidate can bridge several groups - merge all of them
                    mergedGroup.addAll(group)
                } else {
                    remainingGroups.add(group)
                }
            }

            remainingGroups.add(mergedGroup)
            octaveGroups.clear()
            octaveGroups.addAll(remainingGroups)
        }

        // Get best from each group
        val groupBests = mutableListOf<OctaveCandidate>()
        for (group in octaveGroups) {
            val aubioDerived = group.filter {
                it.method.startsWith("aubio_") || it.method.startsWith("octave_")
            }
            val supported = aubioDerived.filter {
                harmonicSupport(it.bpm, aubioList) >= 2
            }

            val best = if (supported.isNotEmpty()) {
                // Prefer fastest candidate supported by multiple independent aubio configs
                supported.maxWith(compareBy<OctaveCandidate> { it.bpm }.thenBy { it.confidence })
            } else {
                group.maxWith(compareBy<OctaveCandidate> { it.confidence }
                    .thenBy { it.bpm }
                    .thenBy { -Math.abs(it.bpm - 125.0f) })
            }
            groupBests.add(best)
        }

        // If only one group, return it
        if (groupBests.size == 1) {
            return OctaveResolution(
                bpm = groupBests[0].bpm,
                confidence = groupBests[0].confidence,
                isAmbiguous = false,
                candidates = candidates
            )
        }

        // Multiple groups - resolve ambiguity
        return resolveAmbiguity(groupBests, validCandidates, candidates)
    }

    // ==================== Ambiguity Resolution ====================

    /**
     * Resolve groups using independent aubio support and confidence.
     */
    private fun resolveAmbiguity(
        groupBests: List<OctaveCandidate>,
        validCandidates: List<OctaveCandidate>,
        allCandidates: List<OctaveCandidate>
    ): OctaveResolution {
        val aubioList = validCandidates
            .filter { it.method.startsWith("aubio_") }
            .map { it.bpm }

        fun groupKey(c: OctaveCandidate): Triple<Int, Float, Float> {
            return Triple(
                harmonicSupport(c.bpm, aubioList),
                c.confidence,
                c.bpm
            )
        }

        val groupBestsSorted = groupBests.sortedWith(
            compareByDescending<OctaveCandidate> { groupKey(it).first }
                .thenByDescending { groupKey(it).second }
                .thenByDescending { groupKey(it).third }
        )
        val best = groupBestsSorted[0]

        if (groupBestsSorted.size == 1) {
            return OctaveResolution(
                bpm = best.bpm,
                confidence = best.confidence,
                isAmbiguous = false,
                candidates = allCandidates
            )
        }

        val secondBest = groupBestsSorted[1]
        val bestSupport = groupKey(best).first
        val secondSupport = groupKey(secondBest).first
        val confidenceRatio = if (secondBest.confidence > 0) {
            best.confidence / secondBest.confidence
        } else {
            Float.POSITIVE_INFINITY
        }

        // Independent aubio configurations are stronger evidence than one ACF peak
        if (bestSupport > secondSupport || 
            (bestSupport == secondSupport && confidenceRatio >= 1.15f)) {
            return OctaveResolution(
                bpm = best.bpm,
                confidence = best.confidence,
                isAmbiguous = false,
                candidates = allCandidates
            )
        }

        return OctaveResolution(
            bpm = best.bpm,
            confidence = best.confidence * 0.7f,
            isAmbiguous = true,
            candidates = allCandidates
        )
    }
}
