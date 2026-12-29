package com.example

import android.content.ComponentCallbacks2
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.core.diagnostics.StartupMetrics
import com.example.ui.navigation.AllInOneAppShell
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    private var hasCompletedFirstStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupMetrics.markProcessCreateStart()
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls
        val appCheckStart = StartupMetrics.nowElapsedMs()
        try {
            configureAppCheck(this, intent)
        } catch (t: Throwable) {
            StartupMetrics.recordStartupError("app_check_init", t.message ?: t.javaClass.simpleName)
        } finally {
            StartupMetrics.recordAppCheckInit(StartupMetrics.nowElapsedMs() - appCheckStart)
        }

        // STEP 2: Enable edge-to-edge rendering
        enableEdgeToEdge()

        // STEP 3: Measure first rendered frame honestly (removed immediately after first pre-draw)
        val decorView = window.decorView
        val preDrawListener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                StartupMetrics.recordFirstFrameRendered()
                if (decorView.viewTreeObserver.isAlive) {
                    decorView.viewTreeObserver.removeOnPreDrawListener(this)
                }
                return true
            }
        }
        decorView.viewTreeObserver.addOnPreDrawListener(preDrawListener)

        // STEP 4: Render Compose UI supporting Black & Champagne Gold and Clean White & Gold themes
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val view = LocalView.current
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                AppThemeMode.DARK_GOLD -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }
            SideEffect {
                if (!view.isInEditMode) {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }
            LaunchedEffect(Unit) {
                StartupMetrics.recordColdStartComposeMounted()
            }
            AllInOneRemoteTheme(
                themeMode = settings.themeMode,
                highContrast = settings.highContrast
            ) {
                AllInOneAppShell(viewModel = vm, showSplashOnStart = true)
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (hasCompletedFirstStart) {
            StartupMetrics.markWarmResumeStart()
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCompletedFirstStart) {
            StartupMetrics.recordWarmResumeComplete()
        } else {
            hasCompletedFirstStart = true
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        StartupMetrics.recordTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            StartupMetrics.recordPhaseTiming("trim_memory_background_lvl_$level", StartupMetrics.nowElapsedMs())
        }
    }
}

