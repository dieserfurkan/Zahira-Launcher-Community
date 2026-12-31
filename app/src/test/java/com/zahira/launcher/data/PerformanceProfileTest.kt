package com.zahira.launcher.data

import org.junit.Assert.*
import org.junit.Test

class PerformanceProfileTest {
    @Test fun physicalFireTvMemoryUsesConstrainedPath() {
        val p = PerformanceProfile.fromMemory(922272L * 1024, false)
        assertTrue(p.constrained)
        assertEquals(2 * PerformanceProfile.MIB, p.artworkBudgetBytes)
        assertEquals(256, p.bannerWidth)
        assertEquals(144, p.bannerHeight)
        assertEquals(30_000L, p.statsIntervalMs)
        assertTrue(p.bannerWidth * p.bannerHeight * 4 <= p.artworkBudgetBytes)
    }
    @Test fun platformLowRamFlagOverridesMemorySize() {
        assertTrue(PerformanceProfile.fromMemory(2L * 1024 * PerformanceProfile.MIB, true).constrained)
    }
    @Test fun strongHardwareKeepsExistingImageQuality() {
        val p = PerformanceProfile.fromMemory(3L * 1024 * PerformanceProfile.MIB, false)
        assertFalse(p.constrained)
        assertEquals(320, p.bannerWidth)
        assertEquals(180, p.bannerHeight)
        assertEquals(15_000L, p.statsIntervalMs)
    }
    @Test fun boundaryIsInclusiveAndUnknownMemoryDoesNotTrigger() {
        assertTrue(PerformanceProfile.fromMemory(1280L * PerformanceProfile.MIB, false).constrained)
        assertFalse(PerformanceProfile.fromMemory(1280L * PerformanceProfile.MIB + 1, false).constrained)
        assertFalse(PerformanceProfile.fromMemory(0, false).constrained)
    }
}
