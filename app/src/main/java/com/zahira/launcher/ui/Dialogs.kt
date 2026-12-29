package com.zahira.launcher.ui

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zahira.launcher.data.CitySearchResult
import com.zahira.launcher.data.WeatherLocation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ActionItem(
    val label: String,
    val icon: ImageVector? = null,
    val detail: String? = null,
    val onClick: () -> Unit,
)

/** Fokus erst setzen, wenn das Element wirklich angeordnet ist. */
suspend fun FocusRequester.requestFocusWhenReady() {
    repeat(3) {
        withFrameNanos { }
        try {
            requestFocus()
            return
        } catch (e: IllegalStateException) {
            // Noch nicht angeordnet, im nächsten Frame erneut versuchen.
        }
    }
}

@Composable
fun ZDialog(
    onDismiss: () -> Unit,
    width: androidx.compose.ui.unit.Dp = 460.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = LocalZTheme.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .width(width)
                    .clip(RoundedCornerShape(22.dp))
                    .background(theme.backgroundBottom)
                    .border(1.dp, theme.surfaceFocused, RoundedCornerShape(22.dp))
                    .padding(26.dp),
                content = content,
            )
        }
    }
}

@Composable
fun DialogTitle(title: String, subtitle: String? = null) {
    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (subtitle != null) {
        Spacer(Modifier.height(6.dp))
        Text(subtitle, fontSize = 14.sp, color = LocalZTheme.current.textMuted)
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
fun ActionRow(item: ActionItem, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = item.onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        focusedScale = 1.03f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (item.icon != null) {
                Icon(item.icon, contentDescription = null, tint = if (focused) theme.accent else theme.text, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
            }
            Text(item.label, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.detail != null) {
                Text(item.detail, fontSize = 14.sp, color = theme.textMuted, maxLines = 1)
            }
        }
    }
}

@Composable
fun ActionListDialog(
    title: String,
    items: List<ActionItem>,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    ZDialog(onDismiss) {
        DialogTitle(title, subtitle)
        LazyColumn(
            modifier = Modifier.heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(items) { index, item ->
                ActionRow(item, focusRequester = if (index == 0) first else null)
            }
        }
    }
}

private const val PIN_LENGTH = 4
private const val MAX_ATTEMPTS = 5
private const val LOCKOUT_MS = 30_000L

/** PIN-Eingabe mit Ziffernblock. [onSubmit] gibt zurück, ob die PIN angenommen wurde. */
@Composable
fun PinDialog(
    title: String,
    onSubmit: (String) -> Boolean,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    val theme = LocalZTheme.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var failures by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    LaunchedEffect(lockedUntil) {
        while (SystemClock.elapsedRealtime() < lockedUntil) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
        now = SystemClock.elapsedRealtime()
    }
    val lockedOut = now < lockedUntil

    fun enterDigit(digit: Char) {
        if (lockedOut || pin.length >= PIN_LENGTH) return
        pin += digit
        if (pin.length == PIN_LENGTH) {
            if (onSubmit(pin)) return
            failures += 1
            pin = ""
            if (failures >= MAX_ATTEMPTS) {
                failures = 0
                lockedUntil = SystemClock.elapsedRealtime() + LOCKOUT_MS
                now = SystemClock.elapsedRealtime()
                error = "Zu viele Versuche. Bitte 30 Sekunden warten."
            } else {
                error = "Falsche PIN, noch ${MAX_ATTEMPTS - failures} Versuche"
            }
        }
    }

    ZDialog(onDismiss, width = 380.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    if (event.type == KeyEventType.KeyDown && code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                        enterDigit('0' + (code - KeyEvent.KEYCODE_0))
                        true
                    } else {
                        false
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DialogTitle(title, subtitle)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(PIN_LENGTH) { i ->
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (i < pin.length) theme.accent else theme.surfaceFocused),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (lockedOut) "Gesperrt: noch ${((lockedUntil - now) / 1000) + 1} s" else error.orEmpty(),
                color = Color(0xFFFF8A80),
                fontSize = 13.sp,
                modifier = Modifier.height(20.dp),
            )
            Spacer(Modifier.height(12.dp))
            val rows = listOf("123", "456", "789")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { c, digit ->
                            PinKey(onClick = { enterDigit(digit) }, focusRequester = if (r == 0 && c == 0) first else null) {
                                Text(digit.toString(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PinKey(onClick = { if (pin.isNotEmpty()) pin = pin.dropLast(1) }) {
                        @Suppress("DEPRECATION")
                        Icon(Icons.Rounded.Backspace, contentDescription = "Löschen")
                    }
                    PinKey(onClick = { enterDigit('0') }) {
                        Text("0", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                    PinKey(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Abbrechen")
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKey(onClick: () -> Unit, focusRequester: FocusRequester? = null, content: @Composable () -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier.size(width = 72.dp, height = 56.dp),
        shape = RoundedCornerShape(12.dp),
        focusedScale = 1.1f,
        focusRequester = focusRequester,
    ) { content() }
}

/** Neue PIN zweimal eingeben lassen. */
@Composable
fun PinSetupDialog(onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    val pending = firstPin
    // Der key sorgt dafür, dass der Ziffernblock für den zweiten Durchgang frisch startet.
    androidx.compose.runtime.key(pending) {
        PinDialog(
            title = if (pending == null) "Neue PIN festlegen" else "PIN wiederholen",
            subtitle = when {
                mismatch -> "Die PINs waren unterschiedlich. Bitte neu beginnen."
                pending == null -> "4 Ziffern, die du dir gut merken kannst"
                else -> "Zur Sicherheit noch einmal eingeben"
            },
            onSubmit = { pin ->
                if (pending == null) {
                    firstPin = pin
                    mismatch = false
                } else if (pin == pending) {
                    onDone(pin)
                } else {
                    firstPin = null
                    mismatch = true
                }
                true
            },
            onDismiss = onDismiss,
        )
    }
}

/** Texteingabe über die Bildschirmtastatur. */
@Composable
fun TextEntryDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    maxLength: Int = 24,
) {
    val theme = LocalZTheme.current
    var text by remember { mutableStateOf(initial) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    ZDialog(onDismiss, width = 380.dp) {
        DialogTitle(title)
        InputDisplay(text = text, hint = "Mit der Tastatur unten tippen")
        Spacer(Modifier.height(14.dp))
        TvKeyboard(
            uppercase = autoUppercase(text),
            onChar = { if (text.length < maxLength) text += it },
            onSpace = { if (text.isNotEmpty() && !text.endsWith(' ') && text.length < maxLength) text += ' ' },
            onBackspace = { text = text.dropLast(1) },
            onClear = { text = "" },
            firstKeyFocus = first,
        )
        Spacer(Modifier.height(16.dp))
        ActionRow(ActionItem("Fertig", detail = null) { onConfirm(text.trim()) })
        Spacer(Modifier.height(8.dp))
        Text("Zurück-Taste bricht ab", fontSize = 12.sp, color = theme.textMuted)
    }
}

@Composable
fun InputDisplay(text: String, hint: String, modifier: Modifier = Modifier) {
    val theme = LocalZTheme.current
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(theme.surface)
            .border(1.dp, theme.accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (text.isEmpty()) {
            Text(hint, color = theme.textMuted, fontSize = 15.sp, maxLines = 1)
        } else {
            Text("$text▏", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Stadtsuche über Open-Meteo. */
@Composable
fun CityPickerDialog(
    search: suspend (String) -> Result<List<CitySearchResult>>,
    onSelect: (WeatherLocation) -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = LocalZTheme.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CitySearchResult>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }

    fun runSearch() {
        if (query.trim().length < 2 || searching) {
            status = "Bitte mindestens 2 Buchstaben eingeben"
            return
        }
        searching = true
        status = "Suche läuft …"
        scope.launch {
            search(query).fold(
                onSuccess = {
                    results = it
                    status = if (it.isEmpty()) "Kein Ort gefunden" else null
                },
                onFailure = { status = "Keine Verbindung. Bitte Internet prüfen." },
            )
            searching = false
        }
    }

    ZDialog(onDismiss, width = 760.dp) {
        DialogTitle("Wetter-Ort wählen", "Stadt eingeben, dann „Suchen“ drücken")
        Row {
            Column(Modifier.width(300.dp)) {
                InputDisplay(text = query, hint = "z. B. Berlin")
                Spacer(Modifier.height(12.dp))
                TvKeyboard(
                    uppercase = autoUppercase(query),
                    onChar = { if (query.length < 40) query += it },
                    onSpace = { if (query.isNotEmpty() && !query.endsWith(' ')) query += ' ' },
                    onBackspace = { query = query.dropLast(1) },
                    onClear = {
                        query = ""
                        results = emptyList()
                        status = null
                    },
                    firstKeyFocus = first,
                )
                Spacer(Modifier.height(12.dp))
                ActionRow(ActionItem("Suchen") { runSearch() })
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                if (status != null) {
                    Text(status.orEmpty(), color = theme.textMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(results) { _, result ->
                        ActionRow(ActionItem(result.location.name, detail = result.detail) { onSelect(result.location) })
                    }
                }
            }
        }
    }
}
