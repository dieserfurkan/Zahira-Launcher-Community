package com.zahira.launcher.system

import android.content.Context
import android.media.AudioManager
import android.provider.Settings

data class CecStatus(val enabled: Boolean, val turnsTvOff: Boolean)

/**
 * Steuert den Fernseher über HDMI-CEC, so weit Fire OS das ohne Root erlaubt:
 * - Ausschalten: Der Stick geht in den Ruhemodus und schickt dabei das CEC-Signal „Standby“ an den Fernseher.
 * - Lautstärke: Android 9 leitet Lautstärke-Änderungen bei HDMI-Ausgabe als CEC-Taste an den Fernseher weiter.
 * Beides funktioniert nur, wenn CEC am Fernseher eingeschaltet ist (Anynet+, SimpLink, Bravia Sync, …).
 */
object TvControl {
    private const val HDMI_CONTROL_ENABLED = "hdmi_control_enabled"
    private const val HDMI_AUTO_DEVICE_OFF = "hdmi_control_auto_device_off_enabled"

    fun cecStatus(context: Context): CecStatus {
        val resolver = context.contentResolver
        return CecStatus(
            enabled = Settings.Global.getInt(resolver, HDMI_CONTROL_ENABLED, 1) == 1,
            turnsTvOff = Settings.Global.getInt(resolver, HDMI_AUTO_DEVICE_OFF, 1) == 1,
        )
    }

    /** Stick und (per CEC) Fernseher ausschalten. Gibt false zurück, wenn die Bedienungshilfe nicht läuft. */
    fun powerOff(context: Context): Boolean {
        val service = HomeRedirectService.instance ?: return false
        service.sleepImmediately()
        return true
    }

    fun volumeUp(context: Context) = adjust(context, AudioManager.ADJUST_RAISE)
    fun volumeDown(context: Context) = adjust(context, AudioManager.ADJUST_LOWER)
    fun toggleMute(context: Context) = adjust(context, AudioManager.ADJUST_TOGGLE_MUTE)

    private fun adjust(context: Context, direction: Int) {
        context.getSystemService(AudioManager::class.java)
            .adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    /** Öffnet das System-Power-Menü (Neustart, Ausschalten), sofern Fire OS es anbietet. */
    fun systemPowerDialog(): Boolean {
        val service = HomeRedirectService.instance ?: return false
        return service.showPowerDialog()
    }
}
