package com.zahira.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.activity.viewModels
import com.zahira.launcher.system.HomeRedirectService
import com.zahira.launcher.ui.LauncherRoot

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private lateinit var launcherView: ComposeView
    private var compositionReleased = false
    private val constrained get() = (application as ZahiraApp).performanceProfile.constrained

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcherView = ComposeView(this).apply {
            setContent { LauncherRoot(viewModel) }
        }
        setContentView(launcherView)
    }

    override fun onStart() {
        super.onStart()
        if (compositionReleased) {
            compositionReleased = false
            launcherView.setContent { LauncherRoot(viewModel) }
        }
    }

    override fun onStop() {
        super.onStop()
        if (constrained && !compositionReleased) {
            // Foreground streaming must not compete with an invisible launcher composition.
            // Persisted settings and ViewModel navigation survive; transient visuals are rebuilt on return.
            launcherView.disposeComposition()
            compositionReleased = true
        }
    }

    /** Sobald Zahira gezeichnet ist, verschwindet die Abdeckung über der Amazon-Startseite. */
    override fun onResume() {
        super.onResume()
        viewModel.setForeground(true)
        HomeRedirectService.zahiraVisible = true
        window.decorView.postDelayed({ HomeRedirectService.instance?.hideCover() }, COVER_HANDOFF_MS)
    }

    override fun onPause() {
        viewModel.setForeground(false)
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
