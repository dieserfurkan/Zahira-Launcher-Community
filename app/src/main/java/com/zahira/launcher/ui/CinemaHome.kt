package com.zahira.launcher.ui

import android.text.format.Formatter
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zahira.launcher.WeatherState
import com.zahira.launcher.data.AppArtwork
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.data.SystemStats
import com.zahira.launcher.zahira
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Remember only the selected app identity across a stopped/disposed launcher composition.
 * Nothing is stored on disk or shipped as a default. Process death falls back to the first real app. */
private object CinemaSession {
    var selectedPackage: String? = null
}

/** Full-screen ten-foot layout. The selected app drives only the hero; artwork comes from the
 * existing bounded repository, not a network feed, full-screen decoder or per-frame blur. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CinemaHome(
    settings: LauncherSettings,
    apps: List<AppEntry>?,
    weather: WeatherState,
    stats: SystemStats?,
    quickActions: List<QuickAction>,
    initialFocus: FocusRequester,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onWeatherClick: () -> Unit,
    onAddFavorites: () -> Unit,
    movingPackage: String?,
    onMoveFavorite: (String, Int) -> Unit,
    onMoveDone: () -> Unit,
) {
    val theme = LocalZTheme.current
    val visible = remember(apps, settings) { apps.orEmpty().filter(settings::isVisible) }
    val byPackage = remember(visible) { visible.associateBy { it.packageName } }
    val favorites = remember(byPackage, settings.favorites) { settings.favorites.mapNotNull(byPackage::get) }
    // An empty favorite list is not populated behind the user's back. Show installed apps instead.
    val shelf = if (favorites.isNotEmpty()) favorites else visible
    val recent = remember(byPackage, settings.usage) {
        settings.usage.entries.sortedByDescending { it.value.lastUsed }.mapNotNull { byPackage[it.key] }.take(12)
    }
    var selectedPackage by rememberSaveable { mutableStateOf(CinemaSession.selectedPackage) }
    val selected = selectedPackage?.let(byPackage::get) ?: shelf.firstOrNull()
    val shelfState = rememberLazyListState()
    val moveFocus = remember { FocusRequester() }
    val lowRam = LocalContext.current.zahira.performanceProfile.constrained
    val selectedIndex = shelf.indexOfFirst { it.packageName == selected?.packageName }
    val movingIndex = shelf.indexOfFirst { it.packageName == movingPackage }
    val allApps = quickActions.firstOrNull { it.id == "apps" }
    val preferences = quickActions.firstOrNull { it.id == "zahira" }
    val tools = remember(quickActions) {
        val rank = listOf("wifi", "network", "clean", "power", "sleep", "volume")
        quickActions.filterNot { it.id == "apps" || it.id == "zahira" }
            .sortedBy { rank.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    }
    LaunchedEffect(apps != null) {
        if (apps != null) {
            if (selectedIndex > 0) shelfState.scrollToItem(selectedIndex)
            initialFocus.requestFocusWhenReady()
        }
    }
    LaunchedEffect(movingIndex) {
        if (movingIndex >= 0) {
            val info = shelfState.layoutInfo
            if (info.visibleItemsInfo.none { it.index == movingIndex && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }) {
                if (lowRam) shelfState.scrollToItem(movingIndex) else shelfState.animateScrollToItem(movingIndex)
            }
            moveFocus.requestFocusWhenReady()
        }
    }


    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = min(maxWidth.value / 960f, maxHeight.value / 540f).coerceIn(0.65f, 1.5f)
        val pad = (42f * scale).dp
        val heroHeight = (185f * scale).dp
        val tileWidth = (134f * scale).dp
        val shelfSpace = (11f * scale).dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = (25f * scale).dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = pad).height((44f * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ZAHIRA", fontSize = (17f * scale).sp, fontWeight = FontWeight.Bold, letterSpacing = (4f * scale).sp, color = theme.text)
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy((16f * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Start", color = theme.accent, fontSize = (15f * scale).sp, fontWeight = FontWeight.SemiBold)
                    allApps?.let { CinemaNav("Apps", scale, it.onClick) }
                    allApps?.let { CinemaNav("Suche", scale, it.onClick) }
                    preferences?.let { CinemaNav("Einstellungen", scale, it.onClick) }
                }
                Spacer(Modifier.weight(1f))
                CinemaClock(settings.showSeconds, settings.sleepTimerEnd, scale)
            }
            Spacer(Modifier.height((21f * scale).dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = pad).height(heroHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((27f * scale).dp)) {
                Box(Modifier.width((260f * scale).dp).height((165f * scale).dp).clip(RoundedCornerShape((16f * scale).dp)).background(theme.backgroundBottom)) {
                    if (selected != null) CinemaArtwork(selected, hero = true, scale = scale)
                    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Apps, contentDescription = "Apps", tint = theme.accent, modifier = Modifier.size((68f * scale).dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(if (selected != null) "DEINE BIBLIOTHEK  /  AUSGEWÄHLT" else "DEINE BIBLIOTHEK", fontSize = (11f * scale).sp, color = theme.textMuted, letterSpacing = (1.0f * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height((8f * scale).dp))
                    Text(selected?.label ?: "Deine Apps", fontSize = (45f * scale).sp, fontWeight = FontWeight.Medium, lineHeight = (49f * scale).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (selected == null) "Wähle deine Lieblings-Apps aus." else "Deine Apps. Ohne Umwege.", fontSize = (16f * scale).sp, color = theme.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height((12f * scale).dp))
                    CompositionLocalProvider(LocalZTheme provides theme.copy(surface = theme.accent, surfaceFocused = theme.text, accent = theme.backgroundTop, text = theme.onAccent)) {
                    FocusCard(
                        onClick = { selected?.let(onAppClick) ?: onAddFavorites() },
                        modifier = Modifier.height((34f * scale).dp),
                        shape = RoundedCornerShape(50), focusedScale = 1f, selected = true,
                        focusContent = false,
                    ) {
                        Row(Modifier.padding(horizontal = (16f * scale).dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size((18f * scale).dp), tint = theme.onAccent)
                            Spacer(Modifier.width((7f * scale).dp))
                            Text(if (selected != null) "App öffnen" else "Favoriten auswählen", fontWeight = FontWeight.SemiBold, fontSize = (14f * scale).sp, color = theme.onAccent)
                            if (selected != null && selected.packageName in settings.locked) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Rounded.Lock, "Gesperrt", tint = theme.onAccent, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    }
                }
            }
            Spacer(Modifier.height((10f * scale).dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
                Text(if (favorites.isEmpty()) "Alle Apps" else "Favoriten", fontSize = (22f * scale).sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                CinemaNav("Bearbeiten", scale, onAddFavorites)
            }
            LazyRow(state = shelfState, modifier = Modifier.focusRestorer(), contentPadding = PaddingValues(horizontal = pad, vertical = (9f * scale).dp), horizontalArrangement = Arrangement.spacedBy(shelfSpace)) {
                itemsIndexed(shelf, key = { _, app -> app.packageName }) { index, app ->
                    val isMoving = app.packageName == movingPackage
                    val moveKeys = if (isMoving) Modifier.onPreviewKeyEvent { event ->
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> { if (event.type == KeyEventType.KeyDown) onMoveFavorite(app.packageName, -1); true }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (event.type == KeyEventType.KeyDown) onMoveFavorite(app.packageName, 1); true }
                            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> true
                            else -> false
                        }
                    } else Modifier
                    val first = if (selectedIndex >= 0) selectedIndex else 0
                    CinemaTile(app, tileWidth, scale, app.packageName == selected?.packageName, app.packageName in settings.locked, isMoving,
                        modifier = moveKeys, requester = if (isMoving) moveFocus else if (index == first) initialFocus else null,
                        onFocus = { selectedPackage = app.packageName; CinemaSession.selectedPackage = app.packageName },
                        onClick = { if (isMoving) onMoveDone() else onAppClick(app) },
                        onLongClick = { if (isMoving) onMoveDone() else onAppLongClick(app) })
                }
                item(key = "cinema_add") {
                    FocusCard(onClick = onAddFavorites, modifier = Modifier.width(tileWidth).height((85f * scale).dp),
                        focusRequester = if (shelf.isEmpty()) initialFocus else null, focusedScale = 1f, focusContent = false) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Add, null, tint = theme.accent, modifier = Modifier.size((27f * scale).dp))
                            Text("Bearbeiten", fontSize = (12f * scale).sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height((9f * scale).dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = pad).height(1.dp).background(theme.textMuted.copy(alpha = 0.19f)))
            LazyRow(modifier = Modifier.focusRestorer(), contentPadding = PaddingValues(horizontal = pad, vertical = (9f * scale).dp), horizontalArrangement = Arrangement.spacedBy((16f * scale).dp)) {
                itemsIndexed(tools, key = { _, a -> a.id }) { _, action ->
                    CinemaTool(action.title, action.icon, action.highlighted, scale, action.onClick)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
                val context = LocalContext.current
                if (stats != null) Text("RAM verfügbar: ${Formatter.formatShortFileSize(context, stats.ramFree)}", fontSize = (11f * scale).sp, color = theme.textMuted)
                Spacer(Modifier.weight(1f))
                Text("DPAD  Navigieren    OK  Öffnen    Zurück", fontSize = (11f * scale).sp, color = theme.textMuted)
            }
            // Secondary content remains reachable without filling the first viewport with widgets.
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height((4f * scale).dp))
                Text("Zuletzt genutzt", modifier = Modifier.padding(horizontal = pad), fontSize = (18f * scale).sp, fontWeight = FontWeight.SemiBold)
                LazyRow(modifier = Modifier.focusRestorer(), contentPadding = PaddingValues(horizontal = pad, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(shelfSpace)) {
                    itemsIndexed(recent, key = { _, app -> app.packageName }) { _, app ->
                        CinemaTile(app, tileWidth, scale, false, app.packageName in settings.locked, false, onFocus = { selectedPackage = app.packageName; CinemaSession.selectedPackage = app.packageName }, onClick = { onAppClick(app) }, onLongClick = { onAppLongClick(app) })
                    }
                }
            }
            if (settings.showWeather && weather !is WeatherState.Hidden) {
                val weatherLabel = when (weather) {
                    is WeatherState.Ready -> "Wetter · ${weather.report.location.name} · ${weather.report.temperature.roundToInt()}°"
                    is WeatherState.NoLocation -> "Wetter einrichten"
                    is WeatherState.Loading -> "Wetter wird geladen"
                    is WeatherState.Failed -> "Wetter aktualisieren"
                    else -> "Wetter"
                }
                CinemaNav(weatherLabel, scale, onWeatherClick, Modifier.padding(horizontal = pad))
            }
        }
    }
}

@Composable
private fun CinemaNav(label: String, scale: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalZTheme.current
    CompositionLocalProvider(LocalZTheme provides theme.copy(surface = Color.Transparent)) {
        FocusCard(onClick, modifier.height((32f * scale).dp), shape = RoundedCornerShape(6.dp), focusedScale = 1f, focusContent = false) {
            Text(label, fontSize = (13f * scale).sp, color = theme.text, maxLines = 1, modifier = Modifier.padding(horizontal = (8f * scale).dp))
        }
    }
}

@Composable
private fun CinemaClock(seconds: Boolean, sleepEnd: Long, scale: Float) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val time = remember(seconds) { SimpleDateFormat(if (seconds) "HH:mm:ss" else "HH:mm", Locale.GERMANY) }
    val date = remember { SimpleDateFormat("EEE, d. MMM", Locale.GERMANY) }
    LaunchedEffect(lifecycle, seconds, sleepEnd) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val step = if (seconds) 1_000L else 60_000L
            while (true) { now = System.currentTimeMillis(); delay(step - now % step + 5L) }
        }
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(time.format(Date(now)), fontSize = (23f * scale).sp, lineHeight = (26f * scale).sp)
        Text(if (sleepEnd > now) "Sleep · ${(sleepEnd - now + 59_999L) / 60_000L} min" else date.format(Date(now)), fontSize = (11f * scale).sp, color = LocalZTheme.current.textMuted)
    }
}

@Composable
private fun CinemaTool(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, active: Boolean, scale: Float, onClick: () -> Unit) {
    FocusCard(onClick, Modifier.height((34f * scale).dp), shape = RoundedCornerShape(8.dp), focusedScale = 1f, selected = active, focusContent = false) {
        Row(Modifier.padding(horizontal = (10f * scale).dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size((17f * scale).dp), tint = LocalZTheme.current.accent)
            Spacer(Modifier.width((8f * scale).dp))
            Text(label, fontSize = (13f * scale).sp, maxLines = 1)
        }
    }
}

@Composable
private fun CinemaTile(app: AppEntry, width: Dp, scale: Float, active: Boolean, locked: Boolean, moving: Boolean,
    modifier: Modifier = Modifier, requester: FocusRequester? = null, onFocus: () -> Unit, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = LocalZTheme.current
    FocusCard(onClick, modifier.width(width).height((85f * scale).dp).onFocusChanged { if (it.isFocused) onFocus() },
        onLongClick = onLongClick, shape = RoundedCornerShape((9f * scale).dp), focusedScale = 1f,
        focusRequester = requester, selected = active, focusContent = false) {
        CinemaArtwork(app, hero = false, scale = scale)
        if (locked) Icon(Icons.Rounded.Lock, "Gesperrt", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp))
        if (moving) Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
            Text("Verschieben", color = theme.text, fontSize = (14f * scale).sp)
        }
    }
}

@Composable
private fun CinemaArtwork(app: AppEntry, hero: Boolean, scale: Float) {
    val theme = LocalZTheme.current
    val repository = LocalContext.current.zahira.appRepository
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var artwork by remember(app.artworkKey) { mutableStateOf<AppArtwork?>(null) }
    LaunchedEffect(app.artworkKey, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                if (hero) delay(90)  // Rapid D-pad repeats must not enqueue competing decodes.
                artwork = repository.loadArtwork(app)
                awaitCancellation()
            } finally { artwork = null }
        }
    }
    val picture = artwork?.banner
    val icon = artwork?.icon
    val tint = artwork?.tint?.let { Color(it) } ?: theme.backgroundBottom
    Box(Modifier.fillMaxSize().background(if (hero) theme.backgroundBottom else tint.copy(alpha = 0.20f))
        .semantics { contentDescription = app.label }, contentAlignment = Alignment.Center) {
        if (picture != null) {
            Image(picture, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Column(Modifier.padding((10f * scale).dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (icon != null) {
                    Image(icon, null, modifier = Modifier.size(((if (hero) 76f else 34f) * scale).dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.height((7f * scale).dp))
                }
                Text(app.label, fontSize = ((if (hero) 23f else 14f) * scale).sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = theme.text)
            }
        }
    }
}
