// SPDX-License-Identifier: GPL-3.0-or-later

package com.bpmapp.audio.audio.garmin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [CadenceAverager].
 *
 * The clock is injected so staleness and wraparound are tested deterministically.
 */
class CadenceAveragerTest {

    private var now = 1_000_000L
    private lateinit var averager: CadenceAverager

    @Before
    fun setUp() {
        now = 1_000_000L
        averager = CadenceAverager(clock = { now })
    }

    @Test
    fun meanLast20s_emptyBuffer_returnsNull() {
        assertNull(averager.meanLast20s())
    }

    @Test
    fun meanLast20s_allZeroSamples_returnsNull() {
        repeat(10) { averager.add(0f) }
        assertNull(averager.meanLast20s())
    }

    @Test
    fun meanLast20s_ignoresZeroAndNegativeSamples() {
        averager.add(0f)
        averager.add(-5f)
        averager.add(180f)
        assertEquals(180f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_fractionalMean() {
        averager.add(170f)
        averager.add(171f)
        assertEquals(170.5f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_singleSample() {
        averager.add(165f)
        assertEquals(165f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_excludesSamplesOlderThan20s() {
        averager.add(100f)
        now += 21_000 // sample is now stale
        averager.add(180f)
        assertEquals(180f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_allSamplesStale_returnsNull() {
        averager.add(100f)
        now += 21_000
        assertNull(averager.meanLast20s())
    }

    @Test
    fun meanLast20s_sampleExactly20sOld_isIncluded() {
        averager.add(160f)
        now += 20_000 // boundary: not older than 20 s
        assertEquals(160f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_wraparound_keepsOnlyLast20Samples() {
        // Fill the buffer past capacity: the 5 oldest samples are evicted.
        repeat(5) { averager.add(100f) }
        repeat(20) { averager.add(200f) }
        assertEquals(200f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_wraparound_mixesEvictedAndKeptSamples() {
        // 3 old samples evicted once 20 newer ones are added.
        repeat(3) { averager.add(0f) } // also ignored as not-running
        repeat(20) { averager.add(150f) }
        assertEquals(150f, averager.meanLast20s())
    }

    @Test
    fun meanLast20s_smallCapacity_wrapsAtCapacity() {
        val small = CadenceAverager(capacity = 3, clock = { now })
        small.add(100f)
        small.add(200f)
        small.add(300f)
        small.add(400f) // evicts the 100
        assertEquals(300f, small.meanLast20s())
    }

    @Test
    fun meanLast20s_staleSamplesEvictedByWraparound_stayExcluded() {
        // Samples that aged out are excluded even before being overwritten.
        repeat(10) { averager.add(120f) }
        now += 10_000 // first 10 samples are 10 s old, still fresh
        repeat(10) { averager.add(180f) }
        assertEquals(150f, averager.meanLast20s())
        now += 11_000 // the 120 spm samples are now 21 s old
        assertEquals(180f, averager.meanLast20s())
    }
}
