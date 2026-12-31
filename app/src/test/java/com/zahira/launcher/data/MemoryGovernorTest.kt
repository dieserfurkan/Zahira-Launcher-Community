package com.zahira.launcher.data
import org.junit.Assert.*
import org.junit.Test

class MemoryGovernorTest {
    private val mib = 1024L * 1024
    private val ram = 900 * mib
    @Test fun escalatesImmediatelyAndRecoversOnlyAfterTwoHealthySamples() {
        val g = MemoryGovernor()
        assertEquals(MemoryPressure.NORMAL, g.observe(ram, 300*mib, false, 64*mib))
        assertEquals(MemoryPressure.PRESSURE, g.observe(ram, 170*mib, false, 64*mib))
        assertEquals(MemoryPressure.CRITICAL, g.observe(ram, 72*mib, false, 64*mib))
        assertEquals(MemoryPressure.CRITICAL, g.observe(ram, 230*mib, false, 64*mib))
        assertEquals(MemoryPressure.CRITICAL, g.observe(ram, 320*mib, false, 64*mib))
        assertEquals(MemoryPressure.NORMAL, g.observe(ram, 320*mib, false, 64*mib))
    }
    @Test fun operatingSystemPressureOverridesAvailableBytes() {
        val g = MemoryGovernor()
        assertEquals(MemoryPressure.CRITICAL, g.observe(ram, 400*mib, true, 64*mib))
    }
    @Test fun unknownMemoryDoesNotFalselyEscalate() {
        assertEquals(MemoryPressure.NORMAL, MemoryGovernor().observe(0L, 0L, false, 0L))
    }
    @Test fun boundsArtworkCacheInPressureAndCriticalModes() {
        val p = PerformanceProfile.fromMemory(ram, false)
        assertEquals(2 * PerformanceProfile.MIB, p.cacheBudgetAt(MemoryPressure.NORMAL))
        assertEquals(PerformanceProfile.MIB, p.cacheBudgetAt(MemoryPressure.PRESSURE))
        assertEquals(PerformanceProfile.MIB / 2, p.cacheBudgetAt(MemoryPressure.CRITICAL))
        assertTrue(p.artworkScaleAt(MemoryPressure.CRITICAL) < p.artworkScaleAt(MemoryPressure.PRESSURE))
    }
}
