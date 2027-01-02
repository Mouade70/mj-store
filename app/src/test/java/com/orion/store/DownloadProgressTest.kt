package com.orion.store

import com.orion.store.platform.DownloadProgress
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v5.3 regression: download percent must stay in 0..100 no matter what the
 * segment aggregation, Prism, or a changing server reports. The visible bug
 * was a GET pill reading "5000%" (percent multiplied by 100 again) and
 * segment sums overrunning the file size.
 */
class DownloadProgressTest {

    @Test fun percentIsClampedTo100() {
        assertEquals(100, DownloadProgress.percent(150, 100))
        assertEquals(100, DownloadProgress.percent(Long.MAX_VALUE / 2, 1_000))
        assertEquals(50, DownloadProgress.percent(50, 100))
        assertEquals(0, DownloadProgress.percent(0, 100))
    }

    @Test fun percentNeverNegativeOrUnknown() {
        assertEquals(0, DownloadProgress.percent(-5, 100))
        assertEquals(0, DownloadProgress.percent(50, 0))   // unknown total, was -1
        assertEquals(0, DownloadProgress.percent(50, -1))
        assertEquals(0, DownloadProgress.percent(0, 0))
    }

    @Test fun clampPercentHandOff() {
        assertEquals(100, DownloadProgress.clampPercent(5000))
        assertEquals(0, DownloadProgress.clampPercent(-100))
        assertEquals(42, DownloadProgress.clampPercent(42))
        assertEquals(100f, DownloadProgress.clampPercent(5000f))
        assertEquals(0f, DownloadProgress.clampPercent(Float.NaN))
    }

    @Test fun fractionFromPercentNotMultipliedAgain() {
        // Engine percent 50 -> bar half full, label "50%" (not 5000%).
        assertEquals(0.5f, DownloadProgress.fraction(50f))
        assertEquals(1f, DownloadProgress.fraction(5000f))
        assertEquals(0f, DownloadProgress.fraction(-3f))
    }

    @Test fun segmentAggregationCannotDoubleCount() {
        // Normal split: 4 segments, half done each.
        val normal = listOf(
            Triple(0L, 249L, 125L), Triple(250L, 499L, 125L),
            Triple(500L, 749L, 125L), Triple(750L, 999L, 125L),
        )
        assertEquals(500L, DownloadProgress.aggregateSegments(normal, 1000))
        assertEquals(50, DownloadProgress.percent(
            DownloadProgress.aggregateSegments(normal, 1000), 1000))
    }

    @Test fun stolenSegmentGotOutlivingItsRangeIsCapped() {
        // Work-stealing shrank segment 1 after it had already counted bytes;
        // its stale got (400) exceeds its new range length (250).
        val stolen = listOf(
            Triple(0L, 249L, 400L), Triple(250L, 499L, 250L),
            Triple(500L, 999L, 500L),
        )
        assertEquals(1000L, DownloadProgress.aggregateSegments(stolen, 1000))
    }

    @Test fun overlappingSegmentsSumAtMostTotal() {
        val overlapping = listOf(
            Triple(0L, 999L, 1000L), Triple(0L, 999L, 1000L),
        )
        assertEquals(1000L, DownloadProgress.aggregateSegments(overlapping, 1000))
        assertEquals(100, DownloadProgress.percent(
            DownloadProgress.aggregateSegments(overlapping, 1000), 1000))
    }

    @Test fun aggregateRejectsGarbage() {
        assertEquals(0L, DownloadProgress.aggregateSegments(emptyList(), 1000))
        assertEquals(0L, DownloadProgress.aggregateSegments(
            listOf(Triple(0L, 99L, 50L)), 0))
        assertEquals(0L, DownloadProgress.aggregateSegments(
            listOf(Triple(99L, 0L, 50L), Triple(0L, 99L, -10L)), 100))
    }
}
