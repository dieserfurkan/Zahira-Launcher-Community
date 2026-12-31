package com.zahira.launcher.data

import android.app.ActivityManager
import android.content.Context

/** Runtime choice on measured physical memory, not model-name guesses. */
data class PerformanceProfile(
    val constrained: Boolean,
    val artworkBudgetBytes: Int,
    val bannerWidth: Int,
    val bannerHeight: Int,
    val iconSize: Int,
    val statsIntervalMs: Long,
) {
    companion object {
        const val MIB = 1024 * 1024
        fun fromMemory(totalBytes: Long, osLowRam: Boolean): PerformanceProfile {
            val constrained = osLowRam || totalBytes in 1..(1280L * MIB)
            return if (constrained) {
                PerformanceProfile(true, 2 * MIB, 256, 144, 64, 30_000)
            } else {
                PerformanceProfile(false, 8 * MIB, 320, 180, 96, 15_000)
            }
        }
        fun detect(context: Context): PerformanceProfile {
            val manager = context.getSystemService(ActivityManager::class.java)
            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            return fromMemory(memory.totalMem, manager.isLowRamDevice)
        }
    }
}
