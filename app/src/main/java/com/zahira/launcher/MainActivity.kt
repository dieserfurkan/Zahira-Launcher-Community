package com.zahira.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.zahira.launcher.system.HomeRedirectService
import com.zahira.launcher.ui.LauncherRoot

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LauncherRoot(viewModel) }
    }

    /** Sobald Zahira gezeichnet ist, verschwindet die Abdeckung über der Amazon-Startseite. */
    override fun onResume() {
        super.onResume()
        HomeRedirectService.zahiraVisible = true
        window.decorView.postDelayed({ HomeRedirectService.instance?.hideCover() }, COVER_HANDOFF_MS)
    }

    override fun onPause() {
        HomeRedirectService.zahiraVisible = false
        super.onPause()
    }

    /** Jeder Druck auf Home (auch über die Umleitung) führt zurück auf die Startseite. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.goHome()
    }

    private companion object {
        const val COVER_HANDOFF_MS = 120L
    }
}
