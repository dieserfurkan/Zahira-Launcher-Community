package com.zahira.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zahira.launcher.data.AppEntry
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Startseite im Kindermodus: nur freigegebene Apps, keine Einstellungen, Beenden nur mit PIN. */
@Composable
fun KidsScreen(
    apps: List<AppEntry>,
    onAppClick: (AppEntry) -> Unit,
    onExit: () -> Unit,
) {
    val theme = LocalZTheme.current
    val gridFocus = remember { FocusRequester() }
    val exitFocus = remember { FocusRequester() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.GERMANY) }

    LaunchedEffect(Unit) {
        if (apps.isNotEmpty()) gridFocus.requestFocusWhenReady() else exitFocus.requestFocusWhenReady()
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 5)
        }
    }

    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kinderwelt", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = theme.accent)
                Text("Such dir etwas Schönes aus", fontSize = 15.sp, color = theme.textMuted)
            }
            Text(timeFormat.format(Date(now)), fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(24.dp))
            ChipButton("Beenden (PIN)", selected = false, onClick = onExit, focusRequester = exitFocus)
        }
        if (apps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Noch keine Kinder-Apps freigegeben", color = theme.textMuted, fontSize = 18.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(top = 24.dp, bottom = 32.dp, start = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
                    AppCard(
                        app = app,
                        locked = false,
                        onClick = { onAppClick(app) },
                        onLongClick = { onAppClick(app) },
                        focusRequester = if (index == 0) gridFocus else null,
                    )
                }
            }
        }
    }
}
