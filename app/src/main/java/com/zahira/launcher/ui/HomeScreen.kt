package com.zahira.launcher.ui

import android.text.format.Formatter
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zahira.launcher.WeatherState
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.data.SystemStats
import com.zahira.launcher.data.describeWeather
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class QuickAction(
    val id: String,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val highlighted: Boolean = false,
    val onClick: () -> Unit,
)

private val ScreenPadding = 48.dp
private const val RECENT_LIMIT = 12

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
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
    val byPackage = remember(apps) { apps.orEmpty().associateBy { it.packageName } }
    val visible = remember(apps, settings) { apps.orEmpty().filter(settings::isVisible) }
    val favorites = remember(byPackage, settings) {
        settings.favorites.mapNotNull { byPackage[it] }.filter(settings::isVisible)
    }
    val recents = remember(byPackage, settings) {
        settings.usage.entries
            .sortedByDescending { it.value.lastUsed }
            .mapNotNull { byPackage[it.key] }
            .filter(settings::isVisible)
            .take(RECENT_LIMIT)
    }

    LaunchedEffect(Unit) { initialFocus.requestFocusWhenReady() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 28.dp),
    ) {
        Header(settings, weather, stats, onWeatherClick)
        Spacer(Modifier.height(22.dp))

        SectionTitle("SCHNELLZUGRIFF", Modifier.padding(horizontal = ScreenPadding))
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(quickActions, key = { _, action -> action.id }) { index, action ->
                QuickTile(
                    title = action.title,
                    subtitle = action.subtitle,
                    icon = action.icon,
                    onClick = action.onClick,
                    highlighted = action.highlighted,
                    focusRequester = if (index == 0) initialFocus else null,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        SectionTitle("FAVORITEN", Modifier.padding(horizontal = ScreenPadding))
        if (favorites.isEmpty()) {
            Box(Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp)) {
                FocusCard(
                    onClick = onAddFavorites,
                    modifier = Modifier.width(460.dp).height(76.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = LocalZTheme.current.accent)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Lieblings-Apps auswählen", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "OK drücken und beliebig viele Apps mit einem Stern markieren",
                                fontSize = 12.sp,
                                color = LocalZTheme.current.textMuted,
                            )
                        }
                    }
                }
            }
        } else {
            FavoritesRow(
                favorites = favorites,
                settings = settings,
                movingPackage = movingPackage,
                onAppClick = onAppClick,
                onAppLongClick = onAppLongClick,
                onMove = onMoveFavorite,
                onMoveDone = onMoveDone,
                onAddFavorites = onAddFavorites,
            )
        }

        if (recents.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionTitle("ZULETZT GENUTZT", Modifier.padding(horizontal = ScreenPadding))
            AppRow(recents, settings, onAppClick, onAppLongClick)
        }

        if (visible.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionTitle("ALLE APPS · ${visible.size}", Modifier.padding(horizontal = ScreenPadding))
            AppRow(visible, settings, onAppClick, onAppLongClick)
        } else if (apps == null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Apps werden geladen …",
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp),
                color = LocalZTheme.current.textMuted,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FavoritesRow(
    favorites: List<AppEntry>,
    settings: LauncherSettings,
    movingPackage: String?,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onMove: (String, Int) -> Unit,
    onMoveDone: () -> Unit,
    onAddFavorites: () -> Unit,
) {
    val listState = rememberLazyListState()
    val movingFocus = remember { FocusRequester() }
    val movingIndex = favorites.indexOfFirst { it.packageName == movingPackage }

    LaunchedEffect(movingPackage) {
        if (movingPackage != null) movingFocus.requestFocusWhenReady()
    }
    // Die verschobene Kachel immer vollständig im Bild halten.
    LaunchedEffect(movingIndex) {
        if (movingIndex < 0) return@LaunchedEffect
        val layout = listState.layoutInfo
        val fullyVisible = layout.visibleItemsInfo.any {
            it.index == movingIndex && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
        }
        if (!fullyVisible) listState.animateScrollToItem((movingIndex - 1).coerceAtLeast(0))
    }

    LazyRow(
        state = listState,
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(favorites, key = { it.packageName }) { app ->
            val moving = app.packageName == movingPackage
            val moveKeys = if (moving) {
                Modifier.onPreviewKeyEvent { event ->
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (event.type == KeyEventType.KeyDown) onMove(app.packageName, -1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (event.type == KeyEventType.KeyDown) onMove(app.packageName, 1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> true
                        else -> false
                    }
                }
            } else {
                Modifier
            }
            AppCard(
                app = app,
                locked = app.packageName in settings.locked,
                onClick = { if (moving) onMoveDone() else onAppClick(app) },
                onLongClick = { if (moving) onMoveDone() else onAppLongClick(app) },
                modifier = Modifier.width(224.dp).then(moveKeys),
                focusRequester = if (moving) movingFocus else null,
                moving = moving,
            )
        }
        item(key = "add_favorites") {
            Column(Modifier.width(224.dp)) {
                FocusCard(
                    onClick = onAddFavorites,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                ) { focused ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (focused) LocalZTheme.current.accent else LocalZTheme.current.text,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Favoriten bearbeiten", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AppRow(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
) {
    LazyRow(
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(apps, key = { it.packageName }) { app ->
            AppCard(
                app = app,
                locked = app.packageName in settings.locked,
                onClick = { onAppClick(app) },
                onLongClick = { onAppLongClick(app) },
                modifier = Modifier.width(176.dp),
            )
        }
    }
}

@Composable
private fun Header(
    settings: LauncherSettings,
    weather: WeatherState,
    stats: SystemStats?,
    onWeatherClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding), verticalAlignment = Alignment.Top) {
        ClockBlock(settings, Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            if (weather !is WeatherState.Hidden) {
                WeatherCard(weather, onWeatherClick)
                Spacer(Modifier.height(12.dp))
            }
            if (stats != null) StatsRow(stats)
        }
    }
}

@Composable
private fun ClockBlock(settings: LauncherSettings, modifier: Modifier) {
    val theme = LocalZTheme.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.showSeconds) {
        val step = if (settings.showSeconds) 1_000L else 60_000L
        while (true) {
            now = System.currentTimeMillis()
            delay(step - now % step + 5)
        }
    }
    val timeFormat = remember(settings.showSeconds) {
        SimpleDateFormat(if (settings.showSeconds) "HH:mm:ss" else "HH:mm", Locale.GERMANY)
    }
    val dateFormat = remember { SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY) }
    val date = Date(now)
    Column(modifier) {
        Text(greeting(now, settings.userName), fontSize = 18.sp, color = theme.textMuted)
        Text(timeFormat.format(date), fontSize = 64.sp, fontWeight = FontWeight.Bold, lineHeight = 70.sp)
        Text(dateFormat.format(date), fontSize = 18.sp, color = theme.textMuted)
        if (settings.sleepTimerEnd > now) {
            Spacer(Modifier.height(10.dp))
            val minutes = ((settings.sleepTimerEnd - now + 59_999) / 60_000).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = theme.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sleep-Timer: noch $minutes min", fontSize = 14.sp, color = theme.accent)
            }
        }
    }
}

private fun greeting(now: Long, name: String): String {
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val base = when (hour) {
        in 5..10 -> "Guten Morgen"
        in 11..16 -> "Guten Tag"
        in 17..21 -> "Guten Abend"
        else -> "Gute Nacht"
    }
    return if (name.isBlank()) base else "$base, $name"
}

@Composable
private fun WeatherCard(weather: WeatherState, onClick: () -> Unit) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = Modifier.width(290.dp).height(88.dp),
        focusedScale = 1.04f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            when (weather) {
                is WeatherState.Ready -> {
                    val report = weather.report
                    val description = describeWeather(report.code, report.isDay)
                    Text(description.symbol, fontSize = 36.sp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${report.temperature.roundToInt()}°", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                description.text,
                                fontSize = 13.sp,
                                color = theme.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                        Text(
                            "${report.location.name} · ↑${report.max.roundToInt()}° ↓${report.min.roundToInt()}°",
                            fontSize = 13.sp,
                            color = theme.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                WeatherState.Loading -> WeatherMessage("⏳", "Wetter wird geladen …", null)
                WeatherState.NoLocation -> WeatherMessage("📍", "Wetter einrichten", "OK drücken und Stadt wählen")
                is WeatherState.Failed -> WeatherMessage("⚠️", weather.message, "OK drücken zum Wiederholen")
                WeatherState.Hidden -> Unit
            }
        }
    }
}

@Composable
private fun WeatherMessage(symbol: String, title: String, hint: String?) {
    Text(symbol, fontSize = 28.sp)
    Spacer(Modifier.width(14.dp))
    Column {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (hint != null) Text(hint, fontSize = 12.sp, color = LocalZTheme.current.textMuted, maxLines = 1)
    }
}

@Composable
private fun StatsRow(stats: SystemStats) {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        StatPill(
            icon = Icons.Rounded.Memory,
            label = "RAM frei",
            value = Formatter.formatShortFileSize(context, stats.ramFree),
            fraction = if (stats.ramTotal > 0) 1f - stats.ramFree.toFloat() / stats.ramTotal else 0f,
        )
        StatPill(
            icon = Icons.Rounded.Storage,
            label = "Speicher frei",
            value = Formatter.formatShortFileSize(context, stats.storageFree),
            fraction = if (stats.storageTotal > 0) 1f - stats.storageFree.toFloat() / stats.storageTotal else 0f,
        )
    }
}

@Composable
private fun StatPill(icon: ImageVector, label: String, value: String, fraction: Float) {
    val theme = LocalZTheme.current
    Column(Modifier.width(138.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = theme.textMuted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp, color = theme.textMuted)
            Spacer(Modifier.weight(1f))
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(5.dp))
        MeterBar(fraction, Modifier.fillMaxWidth())
    }
}
