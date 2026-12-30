package com.travelgo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.feature.settings.ui.ThemeViewModel
import com.travelgo.app.navigation.TravelGoAppEntry
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeModel: ThemeViewModel = hiltViewModel()
            val themeMode by themeModel.themeMode.collectAsState()
            TravelGoTheme(themeMode = themeMode) {
                TravelGoAppEntry(
                    themeMode = themeMode,
                    onThemeModeChange = themeModel::setThemeMode,
                    onReady = {
                        (application as? TravelGoApplication)?.triggerBackgroundDataUpdateCheck()
                    }
                )
            }
        }
    }
}
