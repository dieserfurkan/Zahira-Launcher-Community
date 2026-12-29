package com.zahira.launcher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zahira_settings")

data class AppUsage(val lastUsed: Long, val count: Int)

data class WeatherLocation(val name: String, val latitude: Double, val longitude: Double)

object SortMode {
    const val AZ = "az"
    const val NEWEST = "newest"
    const val MOST_USED = "most_used"
}

data class LauncherSettings(
    val favorites: List<String>,
    val hidden: Set<String>,
    val locked: Set<String>,
    val usage: Map<String, AppUsage>,
    val pinHash: String?,
    val pinSalt: String?,
    val protectSettings: Boolean,
    val themeId: String,
    val userName: String,
    val showSeconds: Boolean,
    val showWeather: Boolean,
    val city: WeatherLocation?,
    val weatherCache: String?,
    val sleepTimerEnd: Long,
    val sortMode: String,
    val hideSystemApps: Boolean,
    val kidsMode: Boolean,
    val kidsApps: List<String>,
) {
    val hasPin: Boolean get() = pinHash != null && pinSalt != null

    /** Ausgeblendete Apps nie zeigen, System-Apps nur, wenn gewünscht oder als Favorit gewählt. */
    fun isVisible(app: AppEntry): Boolean =
        app.packageName !in hidden && !(hideSystemApps && app.isCoreSystem && app.packageName !in favorites)
}

class PrefsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val FAVORITES = stringPreferencesKey("favorites")
        val HIDDEN = stringSetPreferencesKey("hidden")
        val LOCKED = stringSetPreferencesKey("locked")
        val USAGE = stringPreferencesKey("usage")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PROTECT_SETTINGS = booleanPreferencesKey("protect_settings")
        val THEME = stringPreferencesKey("theme")
        val USER_NAME = stringPreferencesKey("user_name")
        val SHOW_SECONDS = booleanPreferencesKey("show_seconds")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val CITY_NAME = stringPreferencesKey("city_name")
        val CITY_LAT = doublePreferencesKey("city_lat")
        val CITY_LON = doublePreferencesKey("city_lon")
        val WEATHER_CACHE = stringPreferencesKey("weather_cache")
        val SLEEP_END = longPreferencesKey("sleep_end")
        val SORT = stringPreferencesKey("sort_mode")
        val HIDE_SYSTEM = booleanPreferencesKey("hide_system_apps")
        val KIDS_MODE = booleanPreferencesKey("kids_mode")
        val KIDS_APPS = stringPreferencesKey("kids_apps")
    }

    val settings: Flow<LauncherSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map(::toSettings)

    private fun toSettings(p: Preferences): LauncherSettings {
        val cityName = p[Keys.CITY_NAME]
        val lat = p[Keys.CITY_LAT]
        val lon = p[Keys.CITY_LON]
        return LauncherSettings(
            favorites = decodeList(p[Keys.FAVORITES]),
            hidden = p[Keys.HIDDEN] ?: emptySet(),
            locked = p[Keys.LOCKED] ?: emptySet(),
            usage = decodeUsage(p[Keys.USAGE]),
            pinHash = p[Keys.PIN_HASH],
            pinSalt = p[Keys.PIN_SALT],
            protectSettings = p[Keys.PROTECT_SETTINGS] ?: false,
            themeId = p[Keys.THEME] ?: "midnight",
            userName = p[Keys.USER_NAME] ?: "",
            showSeconds = p[Keys.SHOW_SECONDS] ?: false,
            showWeather = p[Keys.SHOW_WEATHER] ?: false,
            city = if (cityName != null && lat != null && lon != null) WeatherLocation(cityName, lat, lon) else null,
            weatherCache = p[Keys.WEATHER_CACHE],
            sleepTimerEnd = p[Keys.SLEEP_END] ?: 0L,
            sortMode = p[Keys.SORT] ?: SortMode.AZ,
            hideSystemApps = p[Keys.HIDE_SYSTEM] ?: false,
            kidsMode = p[Keys.KIDS_MODE] ?: false,
            kidsApps = decodeList(p[Keys.KIDS_APPS]),
        )
    }

    suspend fun toggleFavorite(pkg: String) = store.edit { p ->
        val list = decodeList(p[Keys.FAVORITES]).toMutableList()
        if (!list.remove(pkg)) list.add(pkg)
        p[Keys.FAVORITES] = encodeList(list)
    }

    suspend fun moveFavorite(pkg: String, delta: Int) = store.edit { p ->
        val list = decodeList(p[Keys.FAVORITES]).toMutableList()
        val from = list.indexOf(pkg)
        if (from < 0) return@edit
        val to = (from + delta).coerceIn(0, list.lastIndex)
        if (to == from) return@edit
        list.removeAt(from)
        list.add(to, pkg)
        p[Keys.FAVORITES] = encodeList(list)
    }

    suspend fun setHidden(pkg: String, hidden: Boolean) = store.edit { p ->
        p[Keys.HIDDEN] = (p[Keys.HIDDEN] ?: emptySet()).let { if (hidden) it + pkg else it - pkg }
        if (hidden) p[Keys.FAVORITES] = encodeList(decodeList(p[Keys.FAVORITES]) - pkg)
    }

    suspend fun setLocked(pkg: String, locked: Boolean) = store.edit { p ->
        p[Keys.LOCKED] = (p[Keys.LOCKED] ?: emptySet()).let { if (locked) it + pkg else it - pkg }
    }

    suspend fun recordLaunch(pkg: String) = store.edit { p ->
        val usage = decodeUsage(p[Keys.USAGE]).toMutableMap()
        val previous = usage[pkg]
        usage[pkg] = AppUsage(System.currentTimeMillis(), (previous?.count ?: 0) + 1)
        p[Keys.USAGE] = encodeUsage(usage)
    }

    suspend fun setPin(hash: String, salt: String) = store.edit { p ->
        p[Keys.PIN_HASH] = hash
        p[Keys.PIN_SALT] = salt
    }

    /** Ohne PIN ergeben Sperren keinen Sinn, deshalb werden sie zusammen mit der PIN entfernt. */
    suspend fun clearPin() = store.edit { p ->
        p.remove(Keys.PIN_HASH)
        p.remove(Keys.PIN_SALT)
        p.remove(Keys.LOCKED)
        p[Keys.PROTECT_SETTINGS] = false
        p[Keys.KIDS_MODE] = false
    }

    suspend fun setProtectSettings(value: Boolean) = store.edit { it[Keys.PROTECT_SETTINGS] = value }
    suspend fun setTheme(id: String) = store.edit { it[Keys.THEME] = id }
    suspend fun setUserName(name: String) = store.edit { it[Keys.USER_NAME] = name.trim() }
    suspend fun setShowSeconds(value: Boolean) = store.edit { it[Keys.SHOW_SECONDS] = value }
    suspend fun setShowWeather(value: Boolean) = store.edit { it[Keys.SHOW_WEATHER] = value }
    suspend fun setSortMode(mode: String) = store.edit { it[Keys.SORT] = mode }
    suspend fun setHideSystemApps(value: Boolean) = store.edit { it[Keys.HIDE_SYSTEM] = value }
    suspend fun setKidsMode(value: Boolean) = store.edit { it[Keys.KIDS_MODE] = value }

    suspend fun toggleKidsApp(pkg: String) = store.edit { p ->
        val list = decodeList(p[Keys.KIDS_APPS]).toMutableList()
        if (!list.remove(pkg)) list.add(pkg)
        p[Keys.KIDS_APPS] = encodeList(list)
    }
    suspend fun setSleepTimerEnd(endAt: Long) = store.edit { it[Keys.SLEEP_END] = endAt }
    suspend fun setWeatherCache(json: String) = store.edit { it[Keys.WEATHER_CACHE] = json }

    suspend fun setCity(location: WeatherLocation) = store.edit { p ->
        p[Keys.CITY_NAME] = location.name
        p[Keys.CITY_LAT] = location.latitude
        p[Keys.CITY_LON] = location.longitude
        p.remove(Keys.WEATHER_CACHE)
    }

    private companion object {
        const val MAX_USAGE_ENTRIES = 80

        fun decodeList(raw: String?): List<String> =
            raw?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

        fun encodeList(list: List<String>): String = list.distinct().joinToString("\n")

        fun decodeUsage(raw: String?): Map<String, AppUsage> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = HashMap<String, AppUsage>()
            for (line in raw.split('\n')) {
                val parts = line.split('\t')
                if (parts.size != 3) continue
                val last = parts[1].toLongOrNull() ?: continue
                val count = parts[2].toIntOrNull() ?: continue
                result[parts[0]] = AppUsage(last, count)
            }
            return result
        }

        fun encodeUsage(usage: Map<String, AppUsage>): String =
            usage.entries
                .sortedByDescending { it.value.lastUsed }
                .take(MAX_USAGE_ENTRIES)
                .joinToString("\n") { "${it.key}\t${it.value.lastUsed}\t${it.value.count}" }
    }
}
