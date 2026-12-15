package com.devekene.bit

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.screens.BitAppRoot
import com.devekene.bit.ui.theme.BitTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BitViewModel by viewModels()

    private var initialTab by mutableIntStateOf(0)
    private var autoPasteRequested by mutableStateOf(false)
    private var skipSplash by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        handleIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            BitTheme {
                BitAppRoot(
                    viewModel = viewModel,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    initialTab = initialTab,
                    autoPasteOnLaunch = autoPasteRequested,
                    skipSplash = skipSplash
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val tab = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
        if (tab in 0..1) {
            initialTab = tab
            skipSplash = true
        }

        if (intent.getBooleanExtra(EXTRA_AUTO_PASTE, false)) {
            autoPasteRequested = true
            skipSplash = true
        }

        val prefill = intent.getStringExtra(EXTRA_PREFILL_TEXT)
        if (!prefill.isNullOrBlank()) {
            viewModel.handleSharedText(prefill)
            skipSplash = true
        }

        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            viewModel.handleSharedText(sharedText)
            skipSplash = true
        }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "com.devekene.bit.extra.OPEN_TAB"
        const val EXTRA_AUTO_PASTE = "com.devekene.bit.extra.AUTO_PASTE"
        const val EXTRA_PREFILL_TEXT = "com.devekene.bit.extra.PREFILL_TEXT"
    }
}
