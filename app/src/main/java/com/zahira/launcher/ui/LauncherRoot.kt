package com.zahira.launcher.ui

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zahira.launcher.BoostState
import com.zahira.launcher.LauncherViewModel
import com.zahira.launcher.zahira
import com.zahira.launcher.Screen
import com.zahira.launcher.StorageState
import com.zahira.launcher.WeatherState
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.AppStorage
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.system.HomeRedirectService
import com.zahira.launcher.system.SystemIntents
import kotlinx.coroutines.delay

private sealed interface LauncherDialog {
    data class AppMenu(val app: AppEntry) : LauncherDialog
    data class PinVerify(val title: String, val onSuccess: () -> Unit) : LauncherDialog
    data class PinSetup(val then: (() -> Unit)?) : LauncherDialog
    data object SleepTimer : LauncherDialog
    data class CleanApp(val app: AppStorage) : LauncherDialog
    data object NameEntry : LauncherDialog
    data object CityPicker : LauncherDialog
    data object HiddenApps : LauncherDialog
    data object LockedApps : LauncherDialog
    data class Info(val title: String, val message: String) : LauncherDialog
}

private const val REDIRECT_HELP = "Aktiviere die Bedienungshilfe Zahira Startknopf in den Geräteeinstellungen, wenn dein Gerät sie anbietet. Sie kann jederzeit dort deaktiviert werden. Falls Fire OS den Dienst nicht anbietet, nutze Zahira als normale App. Es werden keine Einstellungen automatisch geändert."

private const val STATS_INTERVAL_MS = 5_000L
private const val GLOW_FADE_MS = 450

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val redirect by vm.redirect.collectAsStateWithLifecycle()
    val boost by vm.boost.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val homeSignal by vm.homeSignal.collectAsStateWithLifecycle()

    val theme = remember(settings?.themeId) { ZThemes.byId(settings?.themeId) }
    SideEffect {
        HomeRedirectService.coverBackground = theme.backgroundTop.toArgb()
        HomeRedirectService.coverAccent = theme.accent.toArgb()
    }

    // Die Startseite leuchtet sanft in der Farbe der App, die gerade im Fokus ist.
    val lowRam = LocalContext.current.zahira.performanceProfile.constrained
    var focusTint by remember { mutableStateOf<Int?>(null) }
    val glow by animateColorAsState(
        targetValue = if (!lowRam && screen == Screen.Home) focusTint?.let { Color(it) } ?: Color.Transparent else Color.Transparent,
        animationSpec = tween(GLOW_FADE_MS),
        label = "focusGlow",
    )
    val focusSink = remember(lowRam) { { tint: Int? -> if (!lowRam) focusTint = tint } }

    ZahiraTheme(theme) {
        Box(
            Modifier
                .fillMaxSize()
                .launcherBackground(theme, constrained = lowRam)
                .drawBehind {
                    if (glow.alpha > 0f) {
                        val center = Offset(size.width * 0.5f, size.height * 0.15f)
                        val radius = size.width * 0.6f
                        drawCircle(
                            brush = Brush.radialGradient(listOf(glow.copy(alpha = glow.alpha * 0.30f), Color.Transparent), center, radius),
                            radius = radius,
                            center = center,
                        )
                    }
                },
        ) {
            val current = settings
            if (current != null) {
                CompositionLocalProvider(LocalAppFocusSink provides focusSink) {
                    LauncherContent(vm, current, apps, weather, stats, redirect, boost, storage, screen, homeSignal)
                }
            }
        }
    }
}

@Composable
private fun LauncherContent(
    vm: LauncherViewModel,
    settings: LauncherSettings,
    apps: List<AppEntry>?,
    weather: WeatherState,
    stats: com.zahira.launcher.data.SystemStats?,
    redirect: com.zahira.launcher.system.RedirectStatus,
    boost: BoostState,
    storage: StorageState,
    screen: Screen,
    homeSignal: Int,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var dialog by remember { mutableStateOf<LauncherDialog?>(null) }
    var movingPackage by remember { mutableStateOf<String?>(null) }
    val homeFocus = remember { FocusRequester() }

    LaunchedEffect(homeSignal) {
        dialog = null
        movingPackage = null
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshStatus() }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                vm.refreshStats()
                delay(context.zahira.performanceProfile.statsIntervalMs)
            }
        }
    }

    BackHandler {
        when {
            settings.kidsMode -> Unit
            movingPackage != null -> movingPackage = null
            screen != Screen.Home -> vm.open(Screen.Home)
            // Auf der Startseite bleibt Zurück wirkungslos, damit Zahira nie verschwindet.
        }
    }

    fun requestLaunch(app: AppEntry) {
        if (app.packageName in settings.locked && settings.hasPin) {
            dialog = LauncherDialog.PinVerify("${app.label} ist gesperrt") { vm.launchApp(app) }
        } else {
            vm.launchApp(app)
        }
    }

    fun openSettings() {
        if (settings.protectSettings && settings.hasPin) {
            dialog = LauncherDialog.PinVerify("Einstellungen sind geschützt") { vm.open(Screen.Settings) }
        } else {
            vm.open(Screen.Settings)
        }
    }

    val available = remember {
        mapOf(
            "wifi" to SystemIntents.isAvailable(context, SystemIntents.wifi()),
            "bluetooth" to SystemIntents.isAvailable(context, SystemIntents.bluetooth()),
            "display" to SystemIntents.isAvailable(context, SystemIntents.display()),
            "developer" to SystemIntents.isAvailable(context, SystemIntents.developer()),
            "system" to SystemIntents.isAvailable(context, SystemIntents.systemSettings()),
            "amazon" to SystemIntents.isAvailable(context, SystemIntents.amazonHome()),
            "accessibility" to SystemIntents.isAvailable(context, SystemIntents.accessibility()),
        )
    }
    val sleepActive = settings.sleepTimerEnd > System.currentTimeMillis()
    val visibleCount = apps.orEmpty().count(settings::isVisible)

    val quickActions = buildList {
        add(QuickAction("apps", "Alle Apps", "$visibleCount Apps", Icons.Rounded.Apps) { vm.open(Screen.AllApps) })
        add(QuickAction("clean", "Clean & Boost", "RAM und Cache", Icons.Rounded.RocketLaunch) { vm.open(Screen.Clean) })
        if (redirect.serviceRunning) {
            add(QuickAction("power", "Ausschalten", "Stick + Fernseher", Icons.Rounded.PowerSettingsNew) { vm.powerOff() })
            add(QuickAction("volume", "Kontrollzentrum", "Ton, Power · ☰ halten", Icons.Rounded.GraphicEq) { vm.openPowerMenu() })
        }
        add(
            QuickAction("sleep", "Sleep-Timer", if (sleepActive) "Läuft" else "Aus", Icons.Rounded.Bedtime, highlighted = sleepActive) {
                dialog = LauncherDialog.SleepTimer
            },
        )
        if (available.getValue("wifi")) {
            add(QuickAction("wifi", "WLAN", "Netzwerke", Icons.Rounded.Wifi) { vm.openIntent(SystemIntents.wifi(), "WLAN-Einstellungen nicht verfügbar") })
        }
        if (available.getValue("bluetooth")) {
            add(QuickAction("bt", "Bluetooth", "Geräte koppeln", Icons.Rounded.Bluetooth) { vm.openIntent(SystemIntents.bluetooth(), "Bluetooth-Einstellungen nicht verfügbar") })
        }
        if (available.getValue("display")) {
            add(QuickAction("display", "Bild & Ton", "Anzeige", Icons.Rounded.Brightness6) { vm.openIntent(SystemIntents.display(), "Anzeige-Einstellungen nicht verfügbar") })
        }
        if (available.getValue("developer")) {
            add(QuickAction("dev", "Entwickler", "Optionen", Icons.Rounded.DeveloperMode) { vm.openIntent(SystemIntents.developer(), "Entwickleroptionen sind nicht freigeschaltet") })
        }
        if (available.getValue("system")) {
            add(QuickAction("system", "Fire TV", "Einstellungen", Icons.Rounded.Tv) { vm.openIntent(SystemIntents.systemSettings(), "Einstellungen nicht verfügbar") })
        }
        if (available.getValue("amazon")) {
            add(QuickAction("amazon", "Amazon", "Original-Startseite", Icons.Rounded.Home) { vm.openAmazonHome() })
        }
        add(QuickAction("zahira", "Zahira", "Einstellungen", Icons.Rounded.Tune) { openSettings() })
    }

    if (settings.kidsMode) {
        val byPackage = remember(apps) { apps.orEmpty().associateBy { it.packageName } }
        KidsScreen(
            apps = settings.kidsApps.mapNotNull { byPackage[it] },
            onAppClick = vm::launchApp,
            onExit = { dialog = LauncherDialog.PinVerify("Kindermodus beenden") { vm.setKidsMode(false) } },
        )
    } else when (screen) {
        Screen.Home -> HomeScreen(
            settings = settings,
            apps = apps,
            weather = weather,
            stats = stats,
            quickActions = quickActions,
            initialFocus = homeFocus,
            onAppClick = ::requestLaunch,
            onAppLongClick = { dialog = LauncherDialog.AppMenu(it) },
            onWeatherClick = {
                when (weather) {
                    WeatherState.NoLocation -> dialog = LauncherDialog.CityPicker
                    else -> vm.refreshWeather()
                }
            },
            onAddFavorites = { vm.open(Screen.PickFavorites) },
            movingPackage = movingPackage,
            onMoveFavorite = vm::moveFavorite,
            onMoveDone = { movingPackage = null },
        )
        Screen.AllApps, Screen.PickFavorites -> {
            val pickMode = screen == Screen.PickFavorites
            AllAppsScreen(
                settings = settings,
                apps = apps.orEmpty(),
                onAppClick = { app -> if (pickMode) vm.toggleFavorite(app.packageName) else requestLaunch(app) },
                onAppLongClick = { dialog = LauncherDialog.AppMenu(it) },
                onSortChange = vm::setSortMode,
                pickMode = pickMode,
                onDone = { vm.open(Screen.Home) },
            )
        }
        Screen.PickKids -> AllAppsScreen(
            settings = settings,
            apps = apps.orEmpty(),
            onAppClick = { app -> vm.toggleKidsApp(app.packageName) },
            onAppLongClick = { app -> vm.toggleKidsApp(app.packageName) },
            onSortChange = vm::setSortMode,
            pickMode = true,
            onDone = { vm.open(Screen.Settings) },
            pickTitle = "Kinder-Apps auswählen",
            pickSelection = settings.kidsApps,
        )
        Screen.Clean -> CleanScreen(
            stats = stats,
            storage = storage,
            boost = boost,
            onBoost = vm::startBoost,
            onAppClick = { dialog = LauncherDialog.CleanApp(it) },
        )
        Screen.Settings -> SettingsScreen(
            settings = settings,
            redirect = redirect,
            hiddenCount = settings.hidden.count { pkg -> apps.orEmpty().any { it.packageName == pkg } },
            lockedCount = settings.locked.count { pkg -> apps.orEmpty().any { it.packageName == pkg } },
            callbacks = SettingsCallbacks(
                onEditName = { dialog = LauncherDialog.NameEntry },
                onTheme = vm::setTheme,
                onPickCity = { dialog = LauncherDialog.CityPicker },
                onToggleWeather = { vm.setShowWeather(!settings.showWeather) },
                onToggleSeconds = { vm.setShowSeconds(!settings.showSeconds) },
                onPin = {
                    dialog = if (settings.hasPin) {
                        LauncherDialog.PinVerify("Aktuelle PIN eingeben") { dialog = LauncherDialog.PinSetup(null) }
                    } else {
                        LauncherDialog.PinSetup(null)
                    }
                },
                onRemovePin = { dialog = LauncherDialog.PinVerify("PIN entfernen") { vm.clearPin() } },
                onToggleProtect = {
                    if (settings.protectSettings) {
                        dialog = LauncherDialog.PinVerify("Schutz aufheben") { vm.setProtectSettings(false) }
                    } else {
                        vm.setProtectSettings(true)
                    }
                },
                onHiddenApps = { dialog = LauncherDialog.HiddenApps },
                onToggleHideSystem = { vm.setHideSystemApps(!settings.hideSystemApps) },
                onPickKidsApps = { vm.open(Screen.PickKids) },
                onStartKidsMode = {
                    dialog = when {
                        settings.kidsApps.isEmpty() -> LauncherDialog.Info(
                            "Erst Kinder-Apps auswählen",
                            "Wähle unter „Kinder-Apps auswählen“ die Apps aus, die im Kindermodus erlaubt sind.",
                        )
                        !settings.hasPin -> LauncherDialog.PinSetup(then = { vm.setKidsMode(true) })
                        else -> {
                            vm.setKidsMode(true)
                            null
                        }
                    }
                },
                onLockedApps = { dialog = LauncherDialog.LockedApps },
                onRedirect = {
                    when {
                        redirect.serviceRunning -> dialog = LauncherDialog.Info(
                            "Umleitung ist aktiv",
                            "Der Home-Knopf öffnet Zahira. Zum Abschalten die Bedienungshilfe „Zahira Startknopf“ in den Fire-TV-Einstellungen deaktivieren.",
                        )
                        available.getValue("accessibility") -> vm.openIntent(SystemIntents.accessibility(), "Bedienungshilfen nicht verfügbar")
                        else -> dialog = LauncherDialog.Info("Umleitung einrichten", REDIRECT_HELP)
                    }
                },
                onRedirectHelp = { dialog = LauncherDialog.Info("Startknopf-Umleitung", REDIRECT_HELP) },
            ),
        )
    }

    when (val d = dialog) {
        null -> Unit
        is LauncherDialog.AppMenu -> AppMenuDialog(
            app = d.app,
            settings = settings,
            onDismiss = { dialog = null },
            onOpen = {
                dialog = null
                requestLaunch(d.app)
            },
            onToggleFavorite = {
                vm.toggleFavorite(d.app.packageName)
                dialog = null
            },
            onMove = {
                dialog = null
                vm.open(Screen.Home)
                movingPackage = d.app.packageName
            },
            onToggleLock = {
                val pkg = d.app.packageName
                dialog = when {
                    pkg in settings.locked -> LauncherDialog.PinVerify("Sperre aufheben") { vm.setLocked(pkg, false) }
                    !settings.hasPin -> LauncherDialog.PinSetup(then = { vm.setLocked(pkg, true) })
                    else -> {
                        vm.setLocked(pkg, true)
                        null
                    }
                }
            },
            onHide = {
                vm.setHidden(d.app.packageName, true)
                dialog = null
            },
            onInfo = {
                dialog = null
                vm.openAppInfo(d.app.packageName)
            },
            onUninstall = {
                dialog = null
                vm.uninstall(d.app.packageName)
            },
        )
        is LauncherDialog.PinVerify -> PinDialog(
            title = d.title,
            subtitle = "Bitte PIN eingeben",
            onSubmit = { pin ->
                val ok = vm.verifyPin(pin)
                if (ok) {
                    dialog = null
                    d.onSuccess()
                }
                ok
            },
            onDismiss = { dialog = null },
        )
        is LauncherDialog.PinSetup -> PinSetupDialog(
            onDone = { pin ->
                dialog = null
                vm.setPin(pin, d.then)
            },
            onDismiss = { dialog = null },
        )
        LauncherDialog.SleepTimer -> SleepTimerDialog(
            active = sleepActive,
            serviceRunning = redirect.serviceRunning,
            onSelect = { minutes ->
                vm.setSleepTimer(minutes)
                dialog = null
            },
            onSetup = {
                dialog = null
                vm.open(Screen.Settings)
            },
            onDismiss = { dialog = null },
        )
        is LauncherDialog.CleanApp -> ActionListDialog(
            title = d.app.label,
            subtitle = "Cache und Daten leerst du in der App-Info. Fire OS erlaubt das nur dort.",
            items = buildList {
                add(
                    ActionItem("Cache leeren (App-Info)", Icons.Rounded.CleaningServices) {
                        dialog = null
                        vm.openAppInfo(d.app.packageName)
                    },
                )
                add(
                    ActionItem("App beenden", Icons.Rounded.StopCircle) {
                        dialog = null
                        vm.stopApp(d.app.packageName, d.app.label)
                    },
                )
                if (!d.app.isSystem) {
                    add(
                        ActionItem("Deinstallieren", Icons.Rounded.Delete) {
                            dialog = null
                            vm.uninstall(d.app.packageName)
                        },
                    )
                }
            },
            onDismiss = { dialog = null },
        )
        LauncherDialog.NameEntry -> TextEntryDialog(
            title = "Wie soll Zahira dich nennen?",
            initial = settings.userName,
            onConfirm = {
                vm.setUserName(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        LauncherDialog.CityPicker -> CityPickerDialog(
            search = vm::searchCity,
            onSelect = {
                vm.setCity(it)
                if (!settings.showWeather) vm.setShowWeather(true)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        LauncherDialog.HiddenApps -> {
            val hidden = apps.orEmpty().filter { it.packageName in settings.hidden }
            ActionListDialog(
                title = "Ausgeblendete Apps",
                subtitle = if (hidden.isEmpty()) "Keine App ist ausgeblendet" else "OK blendet die App wieder ein",
                items = if (hidden.isEmpty()) {
                    listOf(ActionItem("Schließen") { dialog = null })
                } else {
                    hidden.map { app -> ActionItem(app.label, Icons.Rounded.Visibility) { vm.setHidden(app.packageName, false) } }
                },
                onDismiss = { dialog = null },
            )
        }
        LauncherDialog.LockedApps -> {
            val locked = apps.orEmpty().filter { it.packageName in settings.locked }
            ActionListDialog(
                title = "Gesperrte Apps",
                subtitle = if (locked.isEmpty()) "Keine App ist gesperrt" else "OK hebt die Sperre auf (PIN nötig)",
                items = if (locked.isEmpty()) {
                    listOf(ActionItem("Schließen") { dialog = null })
                } else {
                    locked.map { app ->
                        ActionItem(app.label, Icons.Rounded.LockOpen) {
                            dialog = LauncherDialog.PinVerify("${app.label} entsperren") { vm.setLocked(app.packageName, false) }
                        }
                    }
                },
                onDismiss = { dialog = null },
            )
        }
        is LauncherDialog.Info -> ActionListDialog(
            title = d.title,
            subtitle = d.message,
            items = listOf(ActionItem("OK") { dialog = null }),
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun AppMenuDialog(
    app: AppEntry,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMove: () -> Unit,
    onToggleLock: () -> Unit,
    onHide: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val favorite = app.packageName in settings.favorites
    val locked = app.packageName in settings.locked
    val items = buildList {
        add(ActionItem("Öffnen", Icons.Rounded.PlayArrow, onClick = onOpen))
        add(
            if (favorite) {
                ActionItem("Aus Favoriten entfernen", Icons.Rounded.StarBorder, onClick = onToggleFavorite)
            } else {
                ActionItem("Zu Favoriten hinzufügen", Icons.Rounded.Star, onClick = onToggleFavorite)
            },
        )
        if (favorite && settings.favorites.size > 1) {
            add(ActionItem("Verschieben", Icons.Rounded.OpenWith, detail = "mit ◀ ▶", onClick = onMove))
        }
        add(
            if (locked) {
                ActionItem("Sperre aufheben", Icons.Rounded.LockOpen, onClick = onToggleLock)
            } else {
                ActionItem("Mit PIN sperren", Icons.Rounded.Lock, onClick = onToggleLock)
            },
        )
        add(ActionItem("Ausblenden", Icons.Rounded.VisibilityOff, onClick = onHide))
        add(ActionItem("App-Info & Cache", Icons.Rounded.Info, onClick = onInfo))
        if (!app.isSystem) add(ActionItem("Deinstallieren", Icons.Rounded.Delete, onClick = onUninstall))
    }
    ActionListDialog(title = app.label, subtitle = app.packageName, items = items, onDismiss = onDismiss)
}

@Composable
private fun SleepTimerDialog(
    active: Boolean,
    serviceRunning: Boolean,
    onSelect: (Int?) -> Unit,
    onSetup: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!serviceRunning) {
        ActionListDialog(
            title = "Sleep-Timer",
            subtitle = "Damit Zahira den Stick schlafen legen darf, muss die Startknopf-Umleitung aktiv sein.",
            items = listOf(ActionItem("Jetzt einrichten", Icons.Rounded.Tune, onClick = onSetup)),
            onDismiss = onDismiss,
        )
        return
    }
    val items = buildList {
        if (active) add(ActionItem("Timer beenden", Icons.Rounded.TimerOff) { onSelect(null) })
        listOf(15, 30, 45, 60, 90, 120).forEach { minutes ->
            add(ActionItem("In $minutes Minuten ausschalten", Icons.Rounded.Timer) { onSelect(minutes) })
        }
    }
    ActionListDialog(
        title = "Sleep-Timer",
        subtitle = "Der Stick geht danach in den Ruhemodus. Mit HDMI-CEC schaltet sich auch der Fernseher aus.",
        items = items,
        onDismiss = onDismiss,
    )
}

