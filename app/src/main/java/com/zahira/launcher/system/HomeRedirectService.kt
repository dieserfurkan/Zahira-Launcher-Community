package com.zahira.launcher.system

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.zahira.launcher.MainActivity
import com.zahira.launcher.PowerMenuActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fire OS 7 erlaubt keinen fremden Standard-Launcher und reicht den Home-Knopf auf dem Stick
 * nicht an Bedienungshilfen weiter. Nach jedem Home-Druck sperrt Android 9 außerdem fremde
 * App-Starts für etwa 5 Sekunden. Dieser Dienst erkennt die Amazon-Startseite deshalb sofort,
 * legt eine Zahira-Abdeckung darüber (Overlays sind von der Sperre ausgenommen) und startet
 * Zahira, sobald Android es erlaubt. Bildschirminhalte werden dabei nicht gelesen.
 */
class HomeRedirectService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastRedirectAt = 0L
    private var cover: View? = null
    private val hideCoverRunnable = Runnable { hideCover() }
    private val retryRedirect = Runnable { if (cover != null) openZahira() }

    private var foregroundPackage: String? = null
    private val menuLongPress = Runnable { openPowerMenu() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val windowClass = event.className?.toString().orEmpty()
        if (pkg !in TRANSIENT_PACKAGES) foregroundPackage = pkg

        when {
            pkg == AMAZON_LAUNCHER -> {
                lastAmazonWindow = windowClass
                // Ein verspätetes Ereignis, während Zahira schon sichtbar ist, darf nichts abdecken.
                if (bypassAmazonHome || zahiraVisible || isOverlayWindow(windowClass)) return
                showCover()
                val now = SystemClock.elapsedRealtime()
                if (now - lastRedirectAt < REDIRECT_DEBOUNCE_MS) return
                lastRedirectAt = now
                openZahira()
                // Greift die 5-Sekunden-Sperre, geht der erste Start verloren. Danach noch einmal versuchen.
                handler.removeCallbacks(retryRedirect)
                handler.postDelayed(retryRedirect, APP_SWITCH_LOCK_MS)
            }
            pkg == packageName -> Unit
            pkg !in TRANSIENT_PACKAGES -> {
                // Sobald der Nutzer die Amazon-Startseite verlässt, gilt die Umleitung wieder.
                bypassAmazonHome = false
                hideCover()
            }
        }
    }

    /**
     * Menü-Taste gedrückt halten = Power & Ton. Die Taste wird nicht verschluckt,
     * damit Apps ihren normalen Menü-Druck behalten.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        lastKeySeen = KeyEvent.keyCodeToString(event.keyCode)
        when (event.keyCode) {
            KeyEvent.KEYCODE_HOME -> {
                // Kommt auf Fire OS meist gar nicht hier an. Wenn doch: sofort Zahira.
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    bypassAmazonHome = false
                    lastRedirectAt = SystemClock.elapsedRealtime()
                    openZahira()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU -> when (event.action) {
                // In Zahira selbst öffnet die Menü-Taste das App-Menü, dort also kein Power-Menü.
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0 && foregroundPackage != packageName) {
                    handler.removeCallbacks(menuLongPress)
                    handler.postDelayed(menuLongPress, LONG_PRESS_MS)
                }
                KeyEvent.ACTION_UP -> handler.removeCallbacks(menuLongPress)
            }
        }
        return false
    }

    private fun openZahira() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
        )
    }

    private fun openPowerMenu() {
        startActivity(Intent(this, PowerMenuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Overlays der Amazon-Startseite (z. B. das Schnellmenü) und ihre eigenen Seiten wie die
     * Fire-TV-Einstellungen (com.amazon.tv.launcher.ui.MainSettingsActivity) nicht umleiten.
     */
    private fun isOverlayWindow(windowClass: String): Boolean =
        OVERLAY_MARKERS.any { windowClass.contains(it, ignoreCase = true) }

    /** Deckt die Amazon-Startseite ab, bis Zahira wirklich im Vordergrund ist. */
    private fun showCover() {
        handler.removeCallbacks(hideCoverRunnable)
        handler.postDelayed(hideCoverRunnable, COVER_TIMEOUT_MS)
        if (cover != null) return
        val view = buildCover()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE,
        )
        try {
            getSystemService(WindowManager::class.java).addView(view, params)
            cover = view
            view.requestFocus()
        } catch (e: RuntimeException) {
            cover = null
        }
    }

    /** Wird von Zahira aufgerufen, sobald die Startseite sichtbar ist. */
    fun hideCover() {
        handler.removeCallbacks(hideCoverRunnable)
        handler.removeCallbacks(retryRedirect)
        val view = cover ?: return
        cover = null
        try {
            getSystemService(WindowManager::class.java).removeView(view)
        } catch (e: RuntimeException) {
            // Fenster war bereits entfernt.
        }
    }

    private fun buildCover(): View {
        val accent = coverAccent
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(coverBackground)
            isFocusable = true
            isFocusableInTouchMode = true
            // Tasten während der kurzen Wartezeit nicht an die verdeckte Amazon-Startseite durchreichen.
            setOnKeyListener { _, _, _ -> true }
            addView(coverText(SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date()), 72f, Color.WHITE))
            addView(coverText("Zahira", 22f, accent))
            addView(
                ProgressBar(context).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(accent)
                },
                LinearLayout.LayoutParams(dp(36), dp(36)).apply { topMargin = dp(24) },
            )
        }
    }

    private fun coverText(value: String, sizeSp: Float, color: Int) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** Schickt laufende Wiedergaben zur Startseite und versetzt den Stick danach in den Ruhemodus. */
    fun sleepNow() {
        handler.post {
            performGlobalAction(GLOBAL_ACTION_HOME)
            handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }, SLEEP_DELAY_MS)
        }
    }

    /** Sofort in den Ruhemodus, z. B. über die Kachel „Ruhemodus“. */
    fun sleepImmediately() {
        handler.post { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
    }

    fun showPowerDialog(): Boolean = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        hideCover()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideCover()
        instance = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val AMAZON_LAUNCHER = "com.amazon.tv.launcher"

        private const val REDIRECT_DEBOUNCE_MS = 700L
        private const val SLEEP_DELAY_MS = 1500L
        private const val LONG_PRESS_MS = 600L
        private const val APP_SWITCH_LOCK_MS = 5200L
        private const val COVER_TIMEOUT_MS = 9000L
        private val OVERLAY_MARKERS = listOf("Quick", "Dialog", "Menu", "Overlay", "Notification", "Toast", "Settings")
        private val TRANSIENT_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.amazon.tv.ime",
            "com.amazon.tv.notificationcenter",
        )

        @Volatile
        var instance: HomeRedirectService? = null
            private set

        /** Erlaubt einen bewussten Besuch der Amazon-Startseite, bis eine andere App geöffnet wird. */
        @Volatile
        var bypassAmazonHome = false

        /** Von MainActivity gesetzt: Zahira ist gerade im Vordergrund. */
        @Volatile
        var zahiraVisible = false

        /** Farben der Abdeckung, von Zahira passend zum gewählten Design gesetzt. */
        @Volatile
        var coverBackground: Int = 0xFF0B1020.toInt()

        @Volatile
        var coverAccent: Int = 0xFF8C9EFF.toInt()

        /** Diagnose für die Einstellungen: zuletzt gesehenes Fenster der Amazon-Startseite. */
        @Volatile
        var lastAmazonWindow: String? = null
            private set

        /** Diagnose: zuletzt vom Tastenfilter gesehene Taste. */
        @Volatile
        var lastKeySeen: String? = null
            private set
    }
}
