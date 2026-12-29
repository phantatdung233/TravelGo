package com.example.travelgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.data.preferences.PreferencesThemeRepository
import com.example.travelgo.ui.more.ThemeViewModel
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.theme.TravelGoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as? TravelGoApplication
        app?.triggerBackgroundDataUpdateCheck()
        enableEdgeToEdge()
        setContent {
            val themeModel: ThemeViewModel? = app?.let {
                viewModel(factory = viewModelFactory {
                    initializer {
                        val repo = it.themePreferenceRepository
                        val cached = (repo as? PreferencesThemeRepository)?.readCachedThemeMode()
                            ?: com.example.travelgo.domain.ThemeMode.SYSTEM
                        ThemeViewModel(repo, initialMode = cached)
                    }
                })
            }
            val themeMode = if (themeModel != null) {
                val collected by themeModel.themeMode.collectAsState()
                collected
            } else {
                com.example.travelgo.domain.ThemeMode.SYSTEM
            }
            TravelGoTheme(themeMode = themeMode) {
                MainScaffold(
                    themeMode = themeMode,
                    onThemeModeChange = { mode -> themeModel?.setThemeMode(mode) }
                )
            }
        }
    }
}
