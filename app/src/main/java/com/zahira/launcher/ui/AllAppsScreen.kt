package com.zahira.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.data.SortMode
import java.text.Normalizer
import java.util.Locale

private fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.GERMANY), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace("ß", "ss")

@Composable
fun AllAppsScreen(
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onSortChange: (String) -> Unit,
    pickMode: Boolean,
    onDone: () -> Unit,
    pickTitle: String = "Favoriten auswählen",
    pickSelection: List<String> = settings.favorites,
) {
    val theme = LocalZTheme.current
    var query by rememberSaveable { mutableStateOf("") }
    val gridFocus = remember { FocusRequester() }
    val keyboardFocus = remember { FocusRequester() }

    val visible = remember(apps, settings) { apps.filter(settings::isVisible) }
    val filtered = remember(visible, query, settings.sortMode, settings.usage) {
        val needle = normalize(query.trim())
        val matches = if (needle.isEmpty()) visible else visible.filter { normalize(it.label).contains(needle) }
        when (settings.sortMode) {
            SortMode.NEWEST -> matches.sortedByDescending { it.installedAt }
            SortMode.MOST_USED -> matches.sortedByDescending { settings.usage[it.packageName]?.count ?: 0 }
            else -> matches
        }
    }

    LaunchedEffect(Unit) {
        if (filtered.isNotEmpty()) gridFocus.requestFocusWhenReady() else keyboardFocus.requestFocusWhenReady()
    }

    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 32.dp, top = 28.dp, bottom = 0.dp)) {
        Column(Modifier.width(300.dp)) {
            if (pickMode) {
                val selected = pickSelection.count { pkg -> visible.any { it.packageName == pkg } }
                Text(pickTitle, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("$selected ausgewählt · OK setzt oder entfernt den Stern", fontSize = 14.sp, color = theme.textMuted)
            } else {
                Text("Alle Apps", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("${visible.size} Apps installiert", fontSize = 14.sp, color = theme.textMuted)
            }
            Spacer(Modifier.height(16.dp))
            InputDisplay(text = query, hint = "Suchen …")
            Spacer(Modifier.height(12.dp))
            TvKeyboard(
                uppercase = true,
                onChar = { if (query.length < 30) query += it },
                onSpace = { if (query.isNotEmpty() && !query.endsWith(' ')) query += ' ' },
                onBackspace = { query = query.dropLast(1) },
                onClear = { query = "" },
                firstKeyFocus = keyboardFocus,
            )
            Spacer(Modifier.height(16.dp))
            SectionTitle("SORTIERUNG")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipButton("A–Z", settings.sortMode == SortMode.AZ, { onSortChange(SortMode.AZ) })
                ChipButton("Neueste", settings.sortMode == SortMode.NEWEST, { onSortChange(SortMode.NEWEST) })
                ChipButton("Meistgenutzt", settings.sortMode == SortMode.MOST_USED, { onSortChange(SortMode.MOST_USED) })
            }
            if (pickMode) {
                Spacer(Modifier.height(14.dp))
                ChipButton("Fertig", selected = true, onClick = onDone)
            }
        }
        Spacer(Modifier.width(28.dp))
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (filtered.isEmpty()) {
                Text(
                    text = if (query.isBlank()) "Keine Apps vorhanden" else "Keine App für „${query.trim()}“ gefunden",
                    color = theme.textMuted,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(filtered, key = { _, app -> app.packageName }) { index, app ->
                        AppCard(
                            app = app,
                            locked = app.packageName in settings.locked,
                            onClick = { onAppClick(app) },
                            onLongClick = { onAppLongClick(app) },
                            focusRequester = if (index == 0) gridFocus else null,
                            favoriteBadge = app.packageName in (if (pickMode) pickSelection else settings.favorites),
                        )
                    }
                }
            }
        }
    }
}
