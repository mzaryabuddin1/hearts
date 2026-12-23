package com.example.hearts

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.hearts.online.RoomCodes
import com.example.hearts.ui.HeartsApp
import com.example.hearts.ui.theme.HeartsTheme

class MainActivity : ComponentActivity() {

    /** A room code from an invite link, waiting to be shown in the online menu. */
    private var pendingJoinCode by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Keep the splash up briefly so it registers, without slowing down warm starts much.
        val shownAt = SystemClock.elapsedRealtime()
        splash.setKeepOnScreenCondition { SystemClock.elapsedRealtime() - shownAt < SPLASH_MIN_MS }
        var splashFinished by mutableStateOf(false)
        splash.setOnExitAnimationListener {
            it.remove()
            splashFinished = true
        }

        if (savedInstanceState == null) pendingJoinCode = joinCodeFrom(intent)
        enableEdgeToEdge()
        setContent {
            HeartsTheme {
                HeartsApp(splashFinished, joinCode = pendingJoinCode, onJoinCodeHandled = { pendingJoinCode = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        joinCodeFrom(intent)?.let { pendingJoinCode = it }
    }

    /** Accepts hearts://join/CODE and https://<anything>/join/CODE. */
    private fun joinCodeFrom(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        val raw = when {
            uri.scheme == "hearts" && uri.host == "join" -> uri.pathSegments.firstOrNull()
            uri.pathSegments.size >= 2 && uri.pathSegments[0] == "join" -> uri.pathSegments[1]
            else -> null
        }
        return raw?.let(RoomCodes::normalize)?.takeIf { it.length == RoomCodes.LENGTH }
    }

    private companion object {
        const val SPLASH_MIN_MS = 800L
    }
}
