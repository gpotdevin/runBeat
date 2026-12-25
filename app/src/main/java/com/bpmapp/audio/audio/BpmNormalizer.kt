package com.bpmapp.audio.audio

import kotlin.math.ceil

/**
 * Normalizes detected tempo values to the range used for cadence adaptation.
 *
 * Values already in range are preserved. Higher values are divided by the
 * smallest integer divisor that brings them into range; they are never
 * clamped to a boundary. Lower or non-finite values are rejected.
 */
object BpmNormalizer {
    const val MIN_BPM = 60.0f
    const val MAX_BPM = 190.0f

    fun normalize(bpm: Float): Float? {
        if (!bpm.isFinite() || bpm <= 0.0f) return null
        if (bpm in MIN_BPM..MAX_BPM) return bpm
        if (bpm < MIN_BPM) return null

        val divisor = maxOf(2, ceil(bpm / MAX_BPM).toInt())
        val normalized = bpm / divisor
        return normalized.takeIf { it in MIN_BPM..MAX_BPM }
    }

    fun isValidStoredBpm(bpm: Float): Boolean =
        bpm.isFinite() && bpm in MIN_BPM..MAX_BPM
}
