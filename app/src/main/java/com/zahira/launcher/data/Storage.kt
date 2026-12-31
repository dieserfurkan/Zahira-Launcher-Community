package com.zahira.launcher.data

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import java.io.IOException

data class AppStorage(
    val packageName: String,
    val label: String,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val isSystem: Boolean,
) {
    val totalBytes: Long get() = appBytes + dataBytes
}

/**
 * Speicherbelegung pro App für das Clean-Center. Android liefert sie nur mit dem Nutzungszugriff,
 * den Fire OS nicht per Menü anbietet. Er wird einmalig per ADB erteilt:
 * `appops set com.zahira.launcher.community GET_USAGE_STATS allow`
 */
object StorageInsights {

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun load(context: Context, apps: List<AppEntry>): List<AppStorage> = withContext(Dispatchers.IO) {
        val stats = context.getSystemService(StorageStatsManager::class.java)
        val user = Process.myUserHandle()
        apps.mapNotNull { app ->
            coroutineContext.ensureActive()
            try {
                val s = stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, app.packageName, user)
                AppStorage(app.packageName, app.label, s.appBytes, s.dataBytes, s.cacheBytes, app.isSystem)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            } catch (e: IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
        }.sortedByDescending { it.cacheBytes }
    }
}
