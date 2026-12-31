package com.zahira.launcher.data

import org.junit.Assert.*
import org.junit.Test

class ArtworkDiskPolicyTest {
    private val profile = PerformanceProfile.fromMemory(922272L * 1024, false)
    @Test fun stableVersionedKey() {
        val key = ArtworkKey("com.example.tv", "Main", 5)
        val file = ArtworkDiskPolicy.name(key, profile)
        assertTrue(file.matches(Regex("[0-9a-f]{64}\\.zar")))
        assertEquals(file, ArtworkDiskPolicy.name(key.copy(), profile))
        assertNotEquals(file, ArtworkDiskPolicy.name(key.copy(updatedAt = 6), profile))
        assertNotEquals(file, ArtworkDiskPolicy.name(key.copy(activityName = "Other"), profile))
    }
    @Test fun validatesOnlyExactBoundedImages() {
        assertTrue(ArtworkDiskPolicy.valid(256,144,1,20+256L*144*4,profile))
        assertTrue(ArtworkDiskPolicy.valid(64,64,2,20+64L*64*4,profile))
        assertFalse(ArtworkDiskPolicy.valid(100000,100000,1,40000000020L,profile))
        assertFalse(ArtworkDiskPolicy.valid(256,144,1,20,profile))
        assertFalse(ArtworkDiskPolicy.valid(256,144,3,20+256L*144*4,profile))
        assertFalse(ArtworkDiskPolicy.valid(-1,144,1,20,profile))
    }
}