package com.zahira.launcher.data

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

data class SystemStats(
    val ramFree: Long,
    val ramTotal: Long,
    val storageFree: Long,
    val storageTotal: Long,
)

data class BoostResult(val freedBytes: Long, val ramFreeAfter: Long)

object SystemMonitor {

    fun read(context: Context): SystemStats {
        val am = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memory)
        val storage = StatFs(Environment.getDataDirectory().path)
        return SystemStats(memory.availMem, memory.totalMem, storage.availableBytes, storage.totalBytes)
    }

    /** Beendet die Hintergrundprozesse aller Apps (laufende Vordergrund-Apps und Dienste lässt Android in Ruhe). */
    suspend fun boost(context: Context): BoostResult = withContext(Dispatchers.IO) {
        val am = context.getSystemService(ActivityManager::class.java)
        val before = read(context).ramFree
        for (app in context.packageManager.getInstalledApplications(0)) {
            if (app.packageName == context.packageName) continue
            am.killBackgroundProcesses(app.packageName)
        }
        // Android braucht einen Moment, bis der freigegebene Speicher in den Zahlen auftaucht.
        delay(1500)
        val after = read(context).ramFree
        BoostResult((after - before).coerceAtLeast(0L), after)
    }
}

object PinHasher {
    private const val ROUNDS = 20_000

    fun newSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hash(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var value = digest.digest((salt + pin).toByteArray(Charsets.UTF_8))
        repeat(ROUNDS) { value = digest.digest(value) }
        return Base64.getEncoder().encodeToString(value)
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, salt).toByteArray(), expectedHash.toByteArray())
}
