package com.zahira.launcher.data

/** Reuse a fixed digit buffer instead of allocating a formatted string on every tick. */
internal object ClockDigits {
    fun fill(target: CharArray, hour: Int, minute: Int, second: Int, showSeconds: Boolean): Int {
        require(target.size >= if (showSeconds) 8 else 5)
        fun pair(at: Int, value: Int) {
            target[at] = ('0'.code + value / 10).toChar()
            target[at + 1] = ('0'.code + value % 10).toChar()
        }
        pair(0, hour); target[2] = ':'; pair(3, minute)
        if (!showSeconds) return 5
        target[5] = ':'; pair(6, second)
        return 8
    }
}
