package com.zahira.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.zahira.launcher.system.HomeRedirectService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

@Immutable
data class AppEntry(
    val packageName: String,
    val label: String,
    val activityName: String,
    val updatedAt: Long,
    val launchIntent: Intent,
    val isSystem: Boolean,
    /** Vorinstalliert und nie über den Appstore aktualisiert, also typischer Amazon-Ballast. */
    val isCoreSystem: Boolean,
    val installedAt: Long,
) {
    val artworkKey: ArtworkKey get() = ArtworkKey(packageName, activityName, updatedAt)
}

/** Bitmap-free index; only cards that are actually displayed ask for artwork. */
data class ArtworkKey(val packageName: String, val activityName: String, val updatedAt: Long)

@Immutable
data class AppArtwork(val banner: ImageBitmap?, val icon: ImageBitmap?, val tint: Int?, val byteCount: Int)

class AppRepository(private val context: Context, private val profile: PerformanceProfile) {
    // One decoding lane on the 1 GB stick; no concurrent allocation storm while scrolling.
    private val decodeMutex = Mutex()
    private val diskArtwork = ArtworkDiskStore(context.cacheDir, profile)
    private val cacheLock = Any()
    private var generation = 0L
    @Volatile private var pressure = MemoryPressure.NORMAL
    private val artworkCache = object : LruCache<ArtworkKey, AppArtwork>(profile.artworkBudgetBytes) {
        override fun sizeOf(key: ArtworkKey, value: AppArtwork): Int = value.byteCount.coerceAtLeast(64)
    }

    /** Rebudget only on transitions; no periodic blanket evictions or forced garbage collection. */
    fun applyPressure(next: MemoryPressure) {
        synchronized(cacheLock) {
            if (next == pressure) return
            pressure = next
            generation++
            artworkCache.resize(profile.cacheBudgetAt(next))
            // Drop old size variants only on the most severe pressure transition.
            if (next == MemoryPressure.CRITICAL) artworkCache.evictAll()
        }
    }

    /** Do not recycle live bitmaps: Compose may still be displaying one after eviction. */
    fun trimArtwork() {
        synchronized(cacheLock) {
            generation++
            artworkCache.evictAll()
        }
    }

    fun invalidatePackage(packageName: String?) {
        synchronized(cacheLock) {
            generation++
            if (packageName == null) artworkCache.evictAll()
            else artworkCache.snapshot().keys.filter { it.packageName == packageName }.forEach { artworkCache.remove(it) }
        }
    }

    suspend fun loadArtwork(app: AppEntry): AppArtwork = withContext(Dispatchers.IO) {
        val key = app.artworkKey
        decodeMutex.withLock {
            synchronized(cacheLock) { artworkCache.get(key) }?.let { return@withLock it }
            val startGeneration = synchronized(cacheLock) { generation }
            val startPressure = pressure
            coroutineContext.ensureActive()
            val artwork = try {
                val stored = if (profile.constrained && startPressure == MemoryPressure.NORMAL) diskArtwork.read(key) else null
                if (stored != null) {
                    AppArtwork(
                        stored.bitmap.asImageBitmap().takeIf { stored.isBanner },
                        stored.bitmap.asImageBitmap().takeUnless { stored.isBanner },
                        stored.tint,
                        stored.bitmap.allocationByteCount
                    )
                } else {
                    val pm = context.packageManager
                    val activity = pm.getActivityInfo(ComponentName(app.packageName, app.activityName), 0)
                    val banner = renderBanner(pm, activity)
                    val icon = if (banner == null) renderIcon(pm, activity) else null
                    val bitmap = banner ?: icon
                    val tint = bitmap?.let(::dominantColor)
                    if (bitmap != null && profile.constrained && startPressure == MemoryPressure.NORMAL && pressure == MemoryPressure.NORMAL) {
                        diskArtwork.write(key, bitmap, banner != null, tint)
                    }
                    AppArtwork(banner?.asImageBitmap(), icon?.asImageBitmap(), tint, bitmap?.allocationByteCount ?: 64)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                AppArtwork(null, null, null, 64)
            } catch (_: RuntimeException) {
                AppArtwork(null, null, null, 64)
            }
            coroutineContext.ensureActive()
            synchronized(cacheLock) {
                if (generation == startGeneration) artworkCache.put(key, artwork)
            }
            artwork
        }
    }


    suspend fun loadApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val ownPackage = context.packageName
        val entries = LinkedHashMap<String, AppEntry>()

        // TV-Apps (Leanback) zuerst, damit ihr Banner und ihre TV-Startaktivität gewinnen.
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(query, 0)) {
                coroutineContext.ensureActive()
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
        val packageInfo = try {
            pm.getPackageInfo(activity.packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        return AppEntry(
            packageName = activity.packageName,
            label = info.loadLabel(pm).toString().trim(),
            activityName = activity.name,
            updatedAt = packageInfo?.lastUpdateTime ?: 0L,
            launchIntent = intent,
            isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            isCoreSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0,
            installedAt = packageInfo?.firstInstallTime ?: 0L,
        )
    }

    private fun renderBanner(pm: PackageManager, activity: ActivityInfo): Bitmap? {
        val drawable = activity.loadBanner(pm) ?: activity.applicationInfo.loadBanner(pm) ?: return null
        return try {
            val factor = profile.artworkScaleAt(pressure)
            drawable.toBitmap((profile.bannerWidth * factor).toInt().coerceAtLeast(96), (profile.bannerHeight * factor).toInt().coerceAtLeast(54), Bitmap.Config.ARGB_8888)
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun renderIcon(pm: PackageManager, activity: ActivityInfo): Bitmap? = try {
        val size = (profile.iconSize * profile.artworkScaleAt(pressure)).toInt().coerceAtLeast(40)
        activity.loadIcon(pm).toBitmap(size, size, Bitmap.Config.ARGB_8888)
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

}
