package com.zahira.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.AppStorage
import com.zahira.launcher.data.BoostResult
import com.zahira.launcher.data.CitySearchResult
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.data.PinHasher
import com.zahira.launcher.data.StorageInsights
import com.zahira.launcher.data.SystemMonitor
import com.zahira.launcher.data.SystemStats
import com.zahira.launcher.data.MemoryGovernor
import com.zahira.launcher.data.MemoryPressure
import com.zahira.launcher.data.WeatherLocation
import com.zahira.launcher.data.WeatherReport
import com.zahira.launcher.system.HomeRedirect
import com.zahira.launcher.system.HomeRedirectService
import com.zahira.launcher.system.RedirectStatus
import com.zahira.launcher.system.SleepTimer
import com.zahira.launcher.system.SystemIntents
import com.zahira.launcher.system.TvControl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class Screen { Home, AllApps, PickFavorites, PickKids, Settings, Clean }

sealed interface WeatherState {
    data object Hidden : WeatherState
    data object NoLocation : WeatherState
    data object Loading : WeatherState
    data class Ready(val report: WeatherReport) : WeatherState
    data class Failed(val message: String) : WeatherState
}

sealed interface StorageState {
    data object Loading : StorageState
    data object NoAccess : StorageState
    data class Ready(val apps: List<AppStorage>) : StorageState
}

sealed interface BoostState {
    data object Idle : BoostState
    data object Running : BoostState
    data class Done(val result: BoostResult) : BoostState
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication<Application>()
    private val prefs = (application as ZahiraApp).prefs
    private val appRepository = (application as ZahiraApp).appRepository
    private val weatherRepository = (application as ZahiraApp).weatherRepository

    val settings: StateFlow<LauncherSettings?> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val _weather = MutableStateFlow<WeatherState>(WeatherState.Loading)
    val weather: StateFlow<WeatherState> = _weather.asStateFlow()

    private val _stats = MutableStateFlow<SystemStats?>(null)
    val stats: StateFlow<SystemStats?> = _stats.asStateFlow()

    private val _redirect = MutableStateFlow(HomeRedirect.status(application))
    val redirect: StateFlow<RedirectStatus> = _redirect.asStateFlow()

    private val _boost = MutableStateFlow<BoostState>(BoostState.Idle)
    val boost: StateFlow<BoostState> = _boost.asStateFlow()

    private val _storage = MutableStateFlow<StorageState>(StorageState.Loading)
    val storage: StateFlow<StorageState> = _storage.asStateFlow()

    private val _screen = MutableStateFlow(Screen.Home)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    /** Zählt jeden Druck auf den Home-Knopf, damit die Oberfläche offene Dialoge schließen kann. */
    private val _homeSignal = MutableStateFlow(0)
    val homeSignal: StateFlow<Int> = _homeSignal.asStateFlow()

    private val weatherRefresh = MutableStateFlow(0)
    private var appsJob: Job? = null
    private var statsJob: Job? = null
    private var storageJob: Job? = null
    private var statusJob: Job? = null
    private val foreground = MutableStateFlow(false)
    private val governor = MemoryGovernor()
    private val memoryPressure = MutableStateFlow(MemoryPressure.NORMAL)
    private var lastWeatherTrigger = 0

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            appRepository.invalidatePackage(intent.data?.schemeSpecificPart)
            reloadApps(debounce = true)
        }
    }

    init {
        reloadApps()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)

        viewModelScope.launch {
            val location = prefs.settings.map { it.city to it.showWeather }.distinctUntilChanged()
            val permitted = combine(foreground, memoryPressure) { visible, pressure ->
                visible && pressure != MemoryPressure.CRITICAL
            }.distinctUntilChanged()
            combine(location, weatherRefresh, permitted) { loc, trigger, visible ->
                Pair(Triple(loc.first, loc.second, trigger), visible)
            }.collectLatest { (request, visible) ->
                if (visible) runWeather(request.first, request.second, forced = request.third != lastWeatherTrigger)
            }
        }
    }

    fun setForeground(visible: Boolean) {
        foreground.value = visible
        if (!visible) {
            statsJob?.cancel()
            storageJob?.cancel()
            if ((getApplication<Application>() as ZahiraApp).performanceProfile.constrained) appRepository.trimArtwork()
        } else if (_screen.value == Screen.Clean && _storage.value is StorageState.Loading) {
            loadStorage()
        }
    }

    private fun reloadApps(debounce: Boolean = false) {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            if (debounce) delay(350)
            _apps.value = appRepository.loadApps()
        }
    }

    private suspend fun runWeather(city: WeatherLocation?, show: Boolean, forced: Boolean) {
        lastWeatherTrigger = weatherRefresh.value
        if (!show) {
            _weather.value = WeatherState.Hidden
            return
        }
        if (city == null) {
            _weather.value = WeatherState.NoLocation
            return
        }
        val cached = prefs.settings.first().weatherCache
            ?.let { WeatherReport.fromJson(it) }
            ?.takeIf { it.belongsTo(city) }
        _weather.value = if (cached != null) WeatherState.Ready(cached) else WeatherState.Loading
        var wait = if (cached == null || forced) 0L else (REFRESH_MS - (System.currentTimeMillis() - cached.fetchedAt)).coerceAtLeast(0L)
        while (true) {
            delay(wait)
            wait = try {
                val report = weatherRepository.fetch(city)
                prefs.setWeatherCache(report.toJson())
                _weather.value = WeatherState.Ready(report)
                REFRESH_MS
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_weather.value !is WeatherState.Ready) {
                    _weather.value = WeatherState.Failed("Wetter gerade nicht erreichbar")
                }
                RETRY_MS
            }
        }
    }

    fun refreshWeather() {
        weatherRefresh.value += 1
    }

    fun refreshStats() {
        if (statsJob?.isActive == true) return
        statsJob = viewModelScope.launch {
            try {
                val sample = withContext(Dispatchers.IO) { SystemMonitor.read(context) }
                val next = governor.observe(sample.ramTotal, sample.ramFree, sample.lowMemory, sample.lowMemoryThreshold)
                appRepository.applyPressure(next)
                memoryPressure.value = next
                _stats.value = sample.copy(pressure = next)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _stats.value = null
            }
        }
    }

    fun refreshStatus() {
        refreshStats()
        if (statusJob?.isActive == true) return
        statusJob = viewModelScope.launch {
            _redirect.value = withContext(Dispatchers.IO) { HomeRedirect.status(context) }
        }
    }

    fun open(screen: Screen) {
        _screen.value = screen
        if (screen == Screen.Clean) loadStorage() else {
            storageJob?.cancel()
            resetBoost()
        }
    }

    fun loadStorage() {
        if (!StorageInsights.hasAccess(context)) {
            _storage.value = StorageState.NoAccess
            return
        }
        if (storageJob?.isActive == true) return
        if (_storage.value !is StorageState.Ready) _storage.value = StorageState.Loading
        storageJob = viewModelScope.launch {
            val apps = _apps.value ?: appRepository.loadApps()
            _storage.value = StorageState.Ready(StorageInsights.load(context, apps))
        }
    }

    /** Beendet eine App im Hintergrund. Läuft sie gerade sichtbar, lässt Android sie in Ruhe. */
    fun stopApp(pkg: String, label: String) {
        context.getSystemService(android.app.ActivityManager::class.java).killBackgroundProcesses(pkg)
        toast("Android wurde gebeten, $label im Hintergrund zu beenden")
        refreshStats()
    }

    fun goHome() {
        storageJob?.cancel()
        _screen.value = Screen.Home
        _homeSignal.value += 1
    }

    fun launchApp(app: AppEntry) {
        if (SystemIntents.start(context, app.launchIntent)) {
            viewModelScope.launch { prefs.recordLaunch(app.packageName) }
        } else {
            toast("${app.label} konnte nicht gestartet werden")
        }
    }

    fun openIntent(intent: Intent, failMessage: String) {
        if (!SystemIntents.start(context, intent)) toast(failMessage)
    }

    fun openAmazonHome() {
        HomeRedirectService.bypassAmazonHome = true
        if (!SystemIntents.start(context, SystemIntents.amazonHome())) {
            HomeRedirectService.bypassAmazonHome = false
            toast("Die Amazon-Startseite ist auf diesem Gerät nicht verfügbar")
        }
    }

    fun powerOff() {
        if (!TvControl.powerOff(context)) toast("Die Zahira-Bedienungshilfe ist nicht aktiv")
    }

    fun openPowerMenu() {
        openIntent(Intent(context, PowerMenuActivity::class.java), "Das Power-Menü lässt sich nicht öffnen")
    }

    fun openAppInfo(pkg: String) = openIntent(SystemIntents.appInfo(pkg), "App-Info lässt sich nicht öffnen")
    fun uninstall(pkg: String) = openIntent(SystemIntents.uninstall(pkg), "Deinstallation lässt sich nicht starten")

    fun toggleFavorite(pkg: String) = launchPrefs { prefs.toggleFavorite(pkg) }
    fun moveFavorite(pkg: String, delta: Int) = launchPrefs { prefs.moveFavorite(pkg, delta) }
    fun setHidden(pkg: String, hidden: Boolean) = launchPrefs { prefs.setHidden(pkg, hidden) }
    fun setLocked(pkg: String, locked: Boolean) = launchPrefs { prefs.setLocked(pkg, locked) }
    fun setTheme(id: String) = launchPrefs { prefs.setTheme(id) }
    fun setUserName(name: String) = launchPrefs { prefs.setUserName(name) }
    fun setShowSeconds(value: Boolean) = launchPrefs { prefs.setShowSeconds(value) }
    fun setShowWeather(value: Boolean) = launchPrefs { prefs.setShowWeather(value) }
    fun setSortMode(mode: String) = launchPrefs { prefs.setSortMode(mode) }
    fun setHideSystemApps(value: Boolean) = launchPrefs { prefs.setHideSystemApps(value) }
    fun toggleKidsApp(pkg: String) = launchPrefs { prefs.toggleKidsApp(pkg) }

    fun setKidsMode(value: Boolean) {
        _screen.value = Screen.Home
        _homeSignal.value += 1
        launchPrefs { prefs.setKidsMode(value) }
    }
    fun setProtectSettings(value: Boolean) = launchPrefs { prefs.setProtectSettings(value) }
    fun setCity(location: WeatherLocation) = launchPrefs { prefs.setCity(location) }
    fun clearPin() = launchPrefs { prefs.clearPin() }

    fun setPin(pin: String, then: (() -> Unit)? = null) {
        viewModelScope.launch {
            val salt = PinHasher.newSalt()
            val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
            prefs.setPin(hash, salt)
            then?.invoke()
        }
    }

    fun verifyPin(pin: String): Boolean {
        val current = settings.value ?: return false
        val hash = current.pinHash ?: return false
        val salt = current.pinSalt ?: return false
        return PinHasher.verify(pin, salt, hash)
    }

    suspend fun searchCity(query: String): Result<List<CitySearchResult>> = try {
        Result.success(weatherRepository.searchCity(query))
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: org.json.JSONException) {
        Result.failure(e)
    }

    fun startBoost() {
        if (_boost.value is BoostState.Running) return
        _boost.value = BoostState.Running
        viewModelScope.launch {
            val result = SystemMonitor.boost(context)
            _boost.value = BoostState.Done(result)
            refreshStats()
            if (_screen.value == Screen.Clean) loadStorage()
        }
    }

    fun resetBoost() {
        if (_boost.value is BoostState.Done) _boost.value = BoostState.Idle
    }

    fun setSleepTimer(minutes: Int?) {
        viewModelScope.launch {
            if (minutes == null) {
                SleepTimer.cancel(context)
                prefs.setSleepTimerEnd(0L)
            } else {
                val end = System.currentTimeMillis() + minutes * 60_000L
                SleepTimer.schedule(context, end)
                prefs.setSleepTimerEnd(end)
            }
        }
    }

    private fun launchPrefs(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    override fun onCleared() {
        context.unregisterReceiver(packageReceiver)
        super.onCleared()
    }

    private companion object {
        const val REFRESH_MS = 30 * 60_000L
        const val RETRY_MS = 2 * 60_000L
    }
}
