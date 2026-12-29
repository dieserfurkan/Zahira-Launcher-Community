package com.zahira.launcher

import android.content.Intent
import android.os.Bundle
import android.text.format.Formatter
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.zahira.launcher.data.SystemMonitor
import com.zahira.launcher.system.HomeRedirect
import com.zahira.launcher.system.SleepTimer
import com.zahira.launcher.system.TvControl
import com.zahira.launcher.ui.FocusCard
import com.zahira.launcher.ui.LocalZTheme
import com.zahira.launcher.ui.ZThemes
import com.zahira.launcher.ui.ZahiraTheme
import com.zahira.launcher.ui.requestFocusWhenReady
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Kontrollzentrum über jeder App: Menü-Taste ☰ gedrückt halten öffnet es.
 * Für Fernbedienungen ohne Power- und Lautstärketasten, dazu Booster, Sleep-Timer und Startseite.
 */
class PowerMenuActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = zahira.prefs
        setContent {
            val settings by prefs.settings.collectAsState(initial = null)
            ZahiraTheme(ZThemes.byId(settings?.themeId)) {
                PowerMenu(
                    onPowerOff = ::powerOff,
                    onVolumeUp = { TvControl.volumeUp(this) },
                    onVolumeDown = { TvControl.volumeDown(this) },
                    onMute = { TvControl.toggleMute(this) },
                    onHome = ::goHome,
                    onBoost = ::boost,
                    sleepActive = (settings?.sleepTimerEnd ?: 0L) > System.currentTimeMillis(),
                    onSleep = ::toggleSleep,
                    onRestart = ::restart,
                    onClose = ::finish,
                    cecHint = cecHint(),
                )
            }
        }
    }

    private fun cecHint(): String {
        val cec = TvControl.cecStatus(this)
        return when {
            cec.enabled && cec.turnsTvOff -> "Der Fernseher geht per HDMI-CEC mit aus."
            else -> "Damit der Fernseher mit ausgeht: Fire-TV-Einstellungen › Display & Sounds › HDMI-CEC-Gerätesteuerung an."
        }
    }

    private fun powerOff() {
        if (TvControl.powerOff(this)) {
            finish()
        } else {
            Toast.makeText(this, "Die Zahira-Bedienungshilfe ist nicht aktiv", Toast.LENGTH_LONG).show()
        }
    }

    private fun goHome() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun boost() {
        lifecycleScope.launch {
            val result = SystemMonitor.boost(this@PowerMenuActivity)
            Toast.makeText(
                this@PowerMenuActivity,
                "${Formatter.formatShortFileSize(this@PowerMenuActivity, result.freedBytes)} freigeräumt · " +
                    "${Formatter.formatShortFileSize(this@PowerMenuActivity, result.ramFreeAfter)} RAM frei",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    /** Schaltet einen 30-Minuten-Sleep-Timer ein oder einen laufenden wieder aus. */
    private fun toggleSleep() {
        lifecycleScope.launch {
            val prefs = zahira.prefs
            if (prefs.settings.first().sleepTimerEnd > System.currentTimeMillis()) {
                SleepTimer.cancel(this@PowerMenuActivity)
                prefs.setSleepTimerEnd(0L)
                Toast.makeText(this@PowerMenuActivity, "Sleep-Timer aus", Toast.LENGTH_SHORT).show()
            } else {
                val end = System.currentTimeMillis() + SLEEP_MINUTES * 60_000L
                SleepTimer.schedule(this@PowerMenuActivity, end)
                prefs.setSleepTimerEnd(end)
                Toast.makeText(this@PowerMenuActivity, "Ruhemodus in $SLEEP_MINUTES Minuten", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun restart() {
        finish()
        if (!TvControl.systemPowerDialog()) {
            Toast.makeText(this, "Das System-Power-Menü ist nicht verfügbar", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val SLEEP_MINUTES = 30
    }
}

@Composable
private fun PowerMenu(
    onPowerOff: () -> Unit,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onMute: () -> Unit,
    onHome: () -> Unit,
    onBoost: () -> Unit,
    sleepActive: Boolean,
    onSleep: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    cecHint: String,
) {
    val theme = LocalZTheme.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }

    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .padding(end = 48.dp)
                .width(380.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(theme.backgroundBottom)
                .border(1.dp, theme.surfaceFocused, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Kontrollzentrum", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(cecHint, fontSize = 13.sp, color = theme.textMuted)
            Spacer(Modifier.height(4.dp))
            PowerRow(Icons.Rounded.PowerSettingsNew, "Ausschalten", "Stick und Fernseher", onPowerOff, first, accent = true)
            VolumeRow(onVolumeUp, onVolumeDown, onMute)
            @Suppress("DEPRECATION")
            PowerRow(Icons.Rounded.VolumeOff, "Stumm an/aus", null, onMute)
            PowerRow(Icons.Rounded.Home, "Zahira-Startseite", null, onHome)
            PowerRow(Icons.Rounded.RocketLaunch, "Booster", "Hintergrund-Apps beenden", onBoost)
            PowerRow(Icons.Rounded.Bedtime, if (sleepActive) "Sleep-Timer aus" else "Sleep-Timer 30 Min", if (sleepActive) "Läuft gerade" else null, onSleep)
            PowerRow(Icons.Rounded.RestartAlt, "Neu starten", "System-Power-Menü", onRestart)
            PowerRow(Icons.Rounded.Close, "Schließen", null, onClose)
        }
    }
}

@Composable
private fun PowerRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    accent: Boolean = false,
) {
    val theme = LocalZTheme.current
    FocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(60.dp),
        focusedScale = 1.03f,
        focusRequester = focusRequester,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (focused || accent) theme.accent else theme.text,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = theme.textMuted)
            }
        }
    }
}

/** ◀ ▶ ändern die Lautstärke (gedrückt halten wiederholt), OK schaltet stumm. */
@Composable
private fun VolumeRow(onVolumeUp: () -> Unit, onVolumeDown: () -> Unit, onMute: () -> Unit) {
    val theme = LocalZTheme.current
    var steps by remember { mutableIntStateOf(0) }
    FocusCard(
        onClick = onMute,
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onVolumeDown()
                        steps -= 1
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onVolumeUp()
                        steps += 1
                        true
                    }
                    else -> false
                }
            },
        focusedScale = 1.03f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            @Suppress("DEPRECATION")
            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = if (focused) theme.accent else theme.text, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Lautstärke", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = when {
                        steps > 0 -> "◀ leiser · lauter ▶   (+$steps)"
                        steps < 0 -> "◀ leiser · lauter ▶   ($steps)"
                        else -> "◀ leiser · lauter ▶"
                    },
                    fontSize = 12.sp,
                    color = theme.textMuted,
                )
            }
        }
    }
}
