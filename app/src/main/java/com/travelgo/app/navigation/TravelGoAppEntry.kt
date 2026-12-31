package com.travelgo.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.travelgo.app.core.model.ThemeMode
import com.travelgo.app.feature.dataupdate.ui.InitialSyncScreen
import com.travelgo.app.feature.dataupdate.ui.InitialSyncStatus
import com.travelgo.app.feature.dataupdate.ui.InitialSyncViewModel

@Composable
fun TravelGoAppEntry(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onReady: () -> Unit = {},
    initialSyncViewModel: InitialSyncViewModel = hiltViewModel()
) {
    val syncState by initialSyncViewModel.state.collectAsState()
    when (syncState.status) {
        InitialSyncStatus.Ready -> {
            LaunchedEffect(Unit) {
                onReady()
            }
            MainScaffold(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange
            )
        }
        else -> {
            InitialSyncScreen(
                state = syncState,
                onRetry = initialSyncViewModel::retry,
                onUpdateServerUrl = initialSyncViewModel::updateServerUrl,
                onResetServerUrl = initialSyncViewModel::resetServerUrl
            )
        }
    }
}
