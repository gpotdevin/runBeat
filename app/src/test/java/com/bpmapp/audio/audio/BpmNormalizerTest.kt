package com.bpmapp.audio.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BpmNormalizerTest {

    @Test
    fun validValuesArePreserved() {
        assertEquals(60.0f, BpmNormalizer.normalize(60.0f)!!, 0.001f)
        assertEquals(120.0f, BpmNormalizer.normalize(120.0f)!!, 0.001f)
        assertEquals(190.0f, BpmNormalizer.normalize(190.0f)!!, 0.001f)
    }

    @Test
    fun highValuesUseSmallestIntegerDivisor() {
        assertEquals(100.0f, BpmNormalizer.normalize(200.0f)!!, 0.001f)
        assertEquals(132.28f, BpmNormalizer.normalize(264.56f)!!, 0.01f)
        assertEquals(140.561f, BpmNormalizer.normalize(281.122f)!!, 0.01f)
        assertEquals(175.6095f, BpmNormalizer.normalize(351.219f)!!, 0.01f)
        assertEquals(138.4717f, BpmNormalizer.normalize(415.415f)!!, 0.01f)
        assertEquals(155.3587f, BpmNormalizer.normalize(466.076f)!!, 0.01f)
    }

    @Test
    fun valuesBelowMinimumAreRejected() {
        assertNull(BpmNormalizer.normalize(59.0f))
        assertNull(BpmNormalizer.normalize(40.0f))
        assertNull(BpmNormalizer.normalize(0.0f))
        assertNull(BpmNormalizer.normalize(-120.0f))
    }

    @Test
    fun nonFiniteValuesAreRejected() {
        assertNull(BpmNormalizer.normalize(Float.NaN))
        assertNull(BpmNormalizer.normalize(Float.POSITIVE_INFINITY))
        assertNull(BpmNormalizer.normalize(Float.NEGATIVE_INFINITY))
    }

    @Test
    fun normalizedValuesRemainCadenceAdjustable() {
        val matcher = CadenceMatcher()
        val rawValues = listOf(200.0f, 264.56f, 281.122f, 351.219f, 415.415f, 466.076f)
        for (raw in rawValues) {
            val normalized = BpmNormalizer.normalize(raw)!!
            for (target in listOf(160.0f, 172.0f, 185.0f)) {
                assertTrue(
                    "Expected $normalized BPM at target $target to be adjustable",
                    matcher.findOptimalMatch(normalized, target).isAdjustable
                )
            }
        }
    }
}
