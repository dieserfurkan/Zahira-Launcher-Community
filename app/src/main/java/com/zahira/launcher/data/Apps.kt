package com.zahira.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.zahira.launcher.system.HomeRedirectService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

@Immutable
data class AppEntry(
    val packageName: String,
    val label: String,
    val banner: ImageBitmap?,
    val icon: ImageBitmap?,
    /** Leuchtfarbe der App aus Banner oder Symbol, als ARGB. */
    val tint: Int?,
    val launchIntent: Intent,
    val isSystem: Boolean,
    /** Vorinstalliert und nie über den Appstore aktualisiert, also typischer Amazon-Ballast. */
    val isCoreSystem: Boolean,
    val installedAt: Long,
)

class AppRepository(private val context: Context) {

    suspend fun loadApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val ownPackage = context.packageName
        val entries = LinkedHashMap<String, AppEntry>()

        // TV-Apps (Leanback) zuerst, damit ihr Banner und ihre TV-Startaktivität gewinnen.
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(query, 0)) {
                val activity = info.activityInfo ?: continue
                val pkg = activity.packageName
                if (pkg == ownPackage || pkg == HomeRedirectService.AMAZON_LAUNCHER || entries.containsKey(pkg)) continue
                entries[pkg] = createEntry(pm, info, activity, category)
            }
        }

        val collator = Collator.getInstance(Locale.GERMANY)
        entries.values.sortedWith(compareBy(collator) { it.label })
    }

    private fun createEntry(pm: PackageManager, info: ResolveInfo, activity: ActivityInfo, category: String): AppEntry {
        val appInfo = activity.applicationInfo
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(category)
            .setClassName(activity.packageName, activity.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val installedAt = try {
            pm.getPackageInfo(activity.packageName, 0).firstInstallTime
        } catch (e: PackageManager.NameNotFoundException) {
            0L
        }
        // Das Symbol wird nur gebraucht, wenn eine App kein TV-Banner hat. Spart Ladezeit und RAM.
        val banner = renderBanner(pm, activity)
        val icon = if (banner == null) renderIcon(pm, info) else null
        return AppEntry(
            packageName = activity.packageName,
            label = info.loadLabel(pm).toString().trim(),
            banner = banner?.asImageBitmap(),
            icon = icon?.asImageBitmap(),
            tint = (banner ?: icon)?.let(::dominantColor),
            launchIntent = intent,
            isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            isCoreSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0,
            installedAt = installedAt,
        )
    }

    private fun renderBanner(pm: PackageManager, activity: ActivityInfo): Bitmap? {
        val drawable = activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm) ?: return null
        return try {
            drawable.toBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888).also { it.prepareToDraw() }
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun renderIcon(pm: PackageManager, info: ResolveInfo): Bitmap? = try {
        info.loadIcon(pm).toBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
    } catch (e: RuntimeException) {
        null
    }

    /** Mittelwert der kräftigen, deckenden Pixel. Graue und durchsichtige Pixel zählen nicht. */
    private fun dominantColor(bitmap: Bitmap): Int? {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        val hsv = FloatArray(3)
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                val c = bitmap.getPixel(x, y)
                if (Color.alpha(c) < 200) continue
                Color.colorToHSV(c, hsv)
                if (hsv[1] < 0.25f || hsv[2] < 0.2f) continue
                r += Color.red(c)
                g += Color.green(c)
                b += Color.blue(c)
                n++
            }
        }
        if (n == 0) return null
        return Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    private companion object {
        const val BANNER_WIDTH = 320
        const val BANNER_HEIGHT = 180
        const val ICON_SIZE = 96
    }
}
