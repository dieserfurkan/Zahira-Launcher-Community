package com.zahira.launcher.data

/** Launcher-owned resource policy. Android continues to manage system and third-party processes. */
enum class MemoryPressure { NORMAL, PRESSURE, CRITICAL }

/**
 * Escalation is immediate; recovery requires two consecutive samples above a higher threshold.
 * That hysteresis prevents repeated cache reallocations around low-memory boundaries.
 */
class MemoryGovernor {
    var pressure: MemoryPressure = MemoryPressure.NORMAL
        private set
    private var recoverySamples = 0

    fun observe(totalBytes: Long, availableBytes: Long, osLowMemory: Boolean, osThreshold: Long): MemoryPressure {
        if (totalBytes <= 0 || availableBytes < 0) return pressure
        val mib = PerformanceProfile.MIB.toLong()
        val critical = maxOf(96 * mib, totalBytes / 10, osThreshold)
        val warning = maxOf(192 * mib, totalBytes / 5, critical + 48 * mib)
        val recovery = warning + 64 * mib
        val desired = when {
            osLowMemory || availableBytes <= critical -> MemoryPressure.CRITICAL
            availableBytes <= warning -> MemoryPressure.PRESSURE
            else -> MemoryPressure.NORMAL
        }
        when {
            desired.ordinal > pressure.ordinal -> {
                pressure = desired
                recoverySamples = 0
            }
            desired.ordinal < pressure.ordinal && availableBytes >= recovery -> {
                if (++recoverySamples >= 2) {
                    pressure = desired
                    recoverySamples = 0
                }
            }
            else -> recoverySamples = 0
        }
        return pressure
    }
}

fun PerformanceProfile.cacheBudgetAt(pressure: MemoryPressure): Int = when (pressure) {
    MemoryPressure.NORMAL -> artworkBudgetBytes
    MemoryPressure.PRESSURE -> artworkBudgetBytes / 2
    MemoryPressure.CRITICAL -> artworkBudgetBytes / 4
}.coerceAtLeast(128 * 1024)

fun PerformanceProfile.artworkScaleAt(pressure: MemoryPressure): Float = when (pressure) {
    MemoryPressure.NORMAL -> 1f
    MemoryPressure.PRESSURE -> if (constrained) .75f else .85f
    MemoryPressure.CRITICAL -> .60f
}
