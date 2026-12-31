package com.zahira.launcher.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zahira.launcher.BoostState
import com.zahira.launcher.StorageState
import com.zahira.launcher.data.AppStorage
import com.zahira.launcher.data.SystemStats

/** Überblick über RAM und Speicher, Booster und die Apps mit dem meisten Cache. */
@Composable
fun CleanScreen(
    stats: SystemStats?,
    storage: StorageState,
    boost: BoostState,
    onBoost: () -> Unit,
    onAppClick: (AppStorage) -> Unit,
) {
    val theme = LocalZTheme.current
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Clean-Center", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Speicher, Arbeitsspeicher und Cache auf einen Blick", fontSize = 14.sp, color = theme.textMuted)
            Spacer(Modifier.height(8.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (stats != null) {
                    StatCard(
                        icon = Icons.Rounded.Memory,
                        title = "Arbeitsspeicher",
                        value = "${size(stats.ramFree)} frei von ${size(stats.ramTotal)}",
                        fraction = 1f - stats.ramFree.toFloat() / stats.ramTotal.coerceAtLeast(1L),
                    )
                    StatCard(
                        icon = Icons.Rounded.SdStorage,
                        title = "Speicher",
                        value = "${size(stats.storageFree)} frei von ${size(stats.storageTotal)}",
                        fraction = 1f - stats.storageFree.toFloat() / stats.storageTotal.coerceAtLeast(1L),
                    )
                }
                FocusCard(
                    onClick = onBoost,
                    modifier = Modifier.width(250.dp).height(96.dp),
                    focusedScale = 1.04f,
                    focusRequester = first,
                    contentAlignment = Alignment.CenterStart,
                ) { focused ->
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.RocketLaunch, null, tint = if (focused) theme.accent else theme.text, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Booster", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = when (boost) {
                                    BoostState.Idle -> "Launcher-Bildcache leeren"
                                    BoostState.Running -> "Bildcache wird geleert …"
                                    is BoostState.Done -> "Bildcache geleert • ${size(boost.result.ramFreeAfter)} RAM verfügbar"
                                },
                                fontSize = 13.sp,
                                color = theme.textMuted,
                            )
                        }
                    }
                }
            }
        }

        when (storage) {
            StorageState.Loading -> item {
                Text("Lese die Speicherbelegung der Apps …", color = theme.textMuted, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
            }
            StorageState.NoAccess -> item {
                Column(
                    Modifier
                        .padding(top = 12.dp)
                        .width(760.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.surface)
                        .padding(20.dp),
                ) {
                    Text("Speicher pro App freischalten", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Fire OS zeigt den Schalter für den Nutzungszugriff nicht an. Zahira braucht ihn, um Cache und Größe jeder App zu lesen. " +
                            "Erteile den Zugriff nur bei Bedarf in den Nutzungszugriff-Einstellungen des Systems.",
                        fontSize = 13.sp,
                        color = theme.textMuted,
                    )
                }
            }
            is StorageState.Ready -> {
                val totalCache = storage.apps.sumOf { it.cacheBytes }
                item {
                    SectionTitle(
                        "APPS NACH CACHE · ${size(totalCache)} INSGESAMT · OK = CACHE LEEREN, BEENDEN, DEINSTALLIEREN",
                        Modifier.padding(top = 14.dp, bottom = 2.dp),
                    )
                }
                itemsIndexed(storage.apps, key = { _, app -> app.packageName }) { _, app ->
                    StorageRow(app, ::size) { onAppClick(app) }
                }
            }
        }
    }
}

@Composable
private fun StatCard(icon: ImageVector, title: String, value: String, fraction: Float) {
    val theme = LocalZTheme.current
    Column(
        Modifier
            .width(280.dp)
            .height(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(theme.surface)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = theme.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, fontSize = 13.sp, color = theme.textMuted, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        MeterBar(fraction, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StorageRow(app: AppStorage, size: (Long) -> String, onClick: () -> Unit) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = Modifier.width(860.dp).height(60.dp),
        focusedScale = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CleaningServices, null, tint = if (focused) theme.accent else theme.textMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "App ${size(app.appBytes)} · Daten ${size(app.dataBytes)}",
                    fontSize = 12.sp,
                    color = theme.textMuted,
                    maxLines = 1,
                )
            }
            Text(
                "Cache ${size(app.cacheBytes)}",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) theme.accent else theme.text,
            )
        }
    }
}
