package com.zahira.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zahira.launcher.BuildConfig
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.system.RedirectStatus

class SettingsCallbacks(
    val onEditName: () -> Unit,
    val onTheme: (String) -> Unit,
    val onPickCity: () -> Unit,
    val onToggleWeather: () -> Unit,
    val onToggleSeconds: () -> Unit,
    val onPin: () -> Unit,
    val onRemovePin: () -> Unit,
    val onToggleProtect: () -> Unit,
    val onHiddenApps: () -> Unit,
    val onLockedApps: () -> Unit,
    val onToggleHideSystem: () -> Unit,
    val onPickKidsApps: () -> Unit,
    val onStartKidsMode: () -> Unit,
    val onRedirect: () -> Unit,
    val onRedirectHelp: () -> Unit,
)

@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    redirect: RedirectStatus,
    hiddenCount: Int,
    lockedCount: Int,
    callbacks: SettingsCallbacks,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Einstellungen", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Zahira Launcher ${BuildConfig.VERSION_NAME}", fontSize = 14.sp, color = LocalZTheme.current.textMuted)
        }

        item { SettingsHeader("STARTKNOPF") }
        item {
            SettingRow(
                icon = Icons.Rounded.Home,
                title = "Home-Knopf öffnet Zahira",
                subtitle = when {
                    redirect.serviceRunning -> "Aktiv: Die Amazon-Startseite wird sofort ersetzt"
                    else -> "Aus. OK öffnet die Geräteeinstellungen"
                },
                value = if (redirect.serviceRunning) "Aktiv" else "Aus",
                onClick = callbacks.onRedirect,
                focusRequester = first,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Build,
                title = "Bedienungshilfe",
                subtitle = "Optional und jederzeit in den Geräteeinstellungen deaktivierbar",
                value = null,
                onClick = callbacks.onRedirectHelp,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "Diagnose: zuletzt erkanntes Amazon-Fenster",
                subtitle = redirect.lastAmazonWindow ?: "Noch keins seit dem Start des Dienstes",
                value = null,
                onClick = callbacks.onRedirectHelp,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "Diagnose: zuletzt gesehene Taste",
                subtitle = redirect.lastKeySeen ?: "Noch keine Taste seit dem Start des Dienstes",
                value = null,
                onClick = callbacks.onRedirectHelp,
            )
        }

        item { SettingsHeader("PERSÖNLICH") }
        item {
            SettingRow(
                icon = Icons.Rounded.Person,
                title = "Dein Name",
                subtitle = "Für die Begrüßung auf der Startseite",
                value = settings.userName.ifBlank { "Ohne Namen" },
                onClick = callbacks.onEditName,
            )
        }

        item { SettingsHeader("DESIGN") }
        item {
            LazyRow(
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(ZThemes.all, key = { it.id }) { theme ->
                    ThemeSwatch(theme, selected = theme.id == settings.themeId, onClick = { callbacks.onTheme(theme.id) })
                }
            }
        }

        item { SettingsHeader("STARTSEITE") }
        item {
            SettingRow(
                icon = Icons.Rounded.Cloud,
                title = "Wetter-Ort",
                subtitle = "Daten von Open-Meteo, ohne Konto",
                value = settings.city?.name ?: "Nicht gewählt",
                onClick = callbacks.onPickCity,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Cloud,
                title = "Wetter anzeigen",
                subtitle = null,
                value = if (settings.showWeather) "An" else "Aus",
                onClick = callbacks.onToggleWeather,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Schedule,
                title = "Sekunden in der Uhr",
                subtitle = null,
                value = if (settings.showSeconds) "An" else "Aus",
                onClick = callbacks.onToggleSeconds,
            )
        }

        item { SettingsHeader("SICHERHEIT & APPS") }
        item {
            SettingRow(
                icon = Icons.Rounded.Lock,
                title = if (settings.hasPin) "PIN ändern" else "PIN festlegen",
                subtitle = "Schützt gesperrte Apps und auf Wunsch diese Einstellungen",
                value = if (settings.hasPin) "Gesetzt" else "Keine",
                onClick = callbacks.onPin,
            )
        }
        if (settings.hasPin) {
            item {
                SettingRow(
                    icon = Icons.Rounded.Shield,
                    title = "Einstellungen mit PIN schützen",
                    subtitle = null,
                    value = if (settings.protectSettings) "An" else "Aus",
                    onClick = callbacks.onToggleProtect,
                )
            }
            item {
                SettingRow(
                    icon = Icons.Rounded.Security,
                    title = "PIN entfernen",
                    subtitle = "Hebt dabei alle App-Sperren auf",
                    value = null,
                    onClick = callbacks.onRemovePin,
                )
            }
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Lock,
                title = "Gesperrte Apps",
                subtitle = "Sperren über langes Drücken auf eine App",
                value = lockedCount.toString(),
                onClick = callbacks.onLockedApps,
            )
        }
        item {
            SettingRow(
                icon = if (hiddenCount > 0) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                title = "Ausgeblendete Apps",
                subtitle = "Hier wieder einblenden",
                value = hiddenCount.toString(),
                onClick = callbacks.onHiddenApps,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Vorinstallierte System-Apps ausblenden",
                subtitle = "Amazon-Apps, die nie aktualisiert wurden. Favoriten bleiben sichtbar",
                value = if (settings.hideSystemApps) "An" else "Aus",
                onClick = callbacks.onToggleHideSystem,
            )
        }

        item { SettingsHeader("KINDERMODUS") }
        item {
            SettingRow(
                icon = Icons.Rounded.ChildCare,
                title = "Kinder-Apps auswählen",
                subtitle = "Nur diese Apps erscheinen im Kindermodus",
                value = settings.kidsApps.size.toString(),
                onClick = callbacks.onPickKidsApps,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.ChildCare,
                title = "Kindermodus starten",
                subtitle = "Eigene Kinder-Startseite. Beenden nur mit deiner PIN",
                value = null,
                onClick = callbacks.onStartKidsMode,
            )
        }
    }
}

@Composable
private fun SettingsHeader(text: String) {
    SectionTitle(text, Modifier.padding(top = 14.dp, bottom = 2.dp))
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    value: String?,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = Modifier.width(720.dp).height(if (subtitle != null) 66.dp else 54.dp),
        shape = RoundedCornerShape(14.dp),
        focusedScale = 1.02f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (focused) theme.accent else theme.text, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, fontSize = 12.sp, color = theme.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (focused) theme.accent else theme.surfaceFocused)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        value,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (focused) theme.onAccent else theme.text,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatch(theme: ZTheme, selected: Boolean, onClick: () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier.width(150.dp).height(90.dp),
        selected = selected,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(theme.backgroundTop, theme.backgroundBottom, theme.glow.copy(alpha = 0.6f)))),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Box(
                Modifier
                    .size(width = 28.dp, height = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(theme.accent),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (selected) "${theme.name} ✓" else theme.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.text,
            )
        }
    }
}
