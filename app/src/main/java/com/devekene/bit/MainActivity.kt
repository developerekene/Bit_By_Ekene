package com.devekene.bit

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.ui.BitViewModel
import com.devekene.bit.ui.screens.BitAppRoot
import com.devekene.bit.ui.theme.BitTheme

class MainActivity : FragmentActivity() {

    private val viewModel: BitViewModel by viewModels()

    private var initialTab by mutableIntStateOf(0)
    private var autoPasteRequested by mutableStateOf(false)
    private var skipSplash by mutableStateOf(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars(isDark = false)

        handleIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = uiState.preferences.themeMode
            val accentPalette = uiState.preferences.accentPalette

            LaunchedEffect(themeMode) {
                applySystemBars(isDark = themeMode != AppThemeMode.LIGHT)
            }

            BitTheme(
                themeMode = themeMode,
                accentPalette = accentPalette
            ) {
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            viewModel.checkClipboardForBanner()
        }
    }

    private fun applySystemBars(isDark: Boolean) {
        val style = if (isDark) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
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

        if (intent.getBooleanExtra(EXTRA_OPEN_RECORDER, false)) {
            initialTab = 0
            skipSplash = true
            viewModel.openVoiceRecorder()
        }

        val playTaskId = intent.getStringExtra(EXTRA_PLAY_TASK_ID)
        if (!playTaskId.isNullOrBlank()) {
            initialTab = 1
            skipSplash = true
            viewModel.playTaskByIdFromWidget(playTaskId)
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
        const val EXTRA_PLAY_TASK_ID = "com.devekene.bit.extra.PLAY_TASK_ID"
        const val EXTRA_OPEN_RECORDER = "com.devekene.bit.extra.OPEN_RECORDER"
    }
}
