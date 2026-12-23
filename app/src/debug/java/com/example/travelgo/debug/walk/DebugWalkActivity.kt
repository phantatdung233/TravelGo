package com.example.travelgo.debug.walk

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.travelgo.TravelGoApplication
import com.example.travelgo.ui.theme.TravelGoTheme

class DebugWalkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TravelGoApplication
        setContent {
            TravelGoTheme {
                val model: DebugWalkViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { DebugWalkViewModel(app.walkRouteProvider) }
                    }
                )
                val state by model.state.collectAsState()
                DebugWalkScreen(
                    state = state,
                    onFromLatChange = model::updateFromLat,
                    onFromLngChange = model::updateFromLng,
                    onToLatChange = model::updateToLat,
                    onToLngChange = model::updateToLng,
                    onMeasure = model::measure,
                    onWarm = model::warmTenPairs,
                    onPresetSelect = model::applyPreset,
                    onBack = ::finish
                )
            }
        }
    }
}
