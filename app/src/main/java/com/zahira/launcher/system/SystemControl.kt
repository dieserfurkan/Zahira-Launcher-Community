package com.zahira.launcher.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.zahira.launcher.zahira
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class RedirectStatus(
    val enabledInSettings: Boolean,
    val serviceRunning: Boolean,
    val lastAmazonWindow: String?,
    val lastKeySeen: String?,
)

object HomeRedirect {

    private fun component(context: Context) = ComponentName(context, HomeRedirectService::class.java)

    fun status(context: Context) = RedirectStatus(
        enabledInSettings = isEnabled(context),
        serviceRunning = HomeRedirectService.instance != null,
        lastAmazonWindow = HomeRedirectService.lastAmazonWindow,
        lastKeySeen = HomeRedirectService.lastKeySeen,
    )

    fun isEnabled(context: Context): Boolean {
        val raw = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = component(context)
        return raw.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

}

object SystemIntents {
    fun wifi() = Intent(Settings.ACTION_WIFI_SETTINGS)
    fun bluetooth() = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    fun display() = Intent(Settings.ACTION_DISPLAY_SETTINGS)
    fun developer() = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    /** Opens the operating system accessibility settings when available. */
    fun accessibility() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    /**
     * ACTION_SETTINGS holt auf Fire OS 7 nur die Amazon-Startseite nach vorn. Die echten Haupteinstellungen
     * sind diese Aktivität im Launcher-Paket.
     */
    fun systemSettings() = Intent(Intent.ACTION_MAIN)
        .setClassName(HomeRedirectService.AMAZON_LAUNCHER, "${HomeRedirectService.AMAZON_LAUNCHER}.ui.MainSettingsActivity")

    fun amazonHome() = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .setPackage(HomeRedirectService.AMAZON_LAUNCHER)

    fun appInfo(pkg: String) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))

    fun uninstall(pkg: String) = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))

    fun isAvailable(context: Context, intent: Intent): Boolean =
        intent.resolveActivity(context.packageManager) != null

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

object SleepTimer {
    private const val REQUEST_CODE = 4711

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, SleepTimerReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context, endAt: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pending)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pending)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }
}

class SleepTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = HomeRedirectService.instance
        if (service != null) {
            service.sleepNow()
        } else {
            Toast.makeText(context, "Sleep-Timer: Die Zahira-Bedienungshilfe ist nicht aktiv.", Toast.LENGTH_LONG).show()
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.zahira.prefs.setSleepTimerEnd(0L)
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = context.zahira.prefs
                val end = prefs.settings.first().sleepTimerEnd
                when {
                    end > System.currentTimeMillis() -> SleepTimer.schedule(context, end)
                    end != 0L -> prefs.setSleepTimerEnd(0L)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
