package com.example.travelgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.travelgo.ui.navigation.MainScaffold
import com.example.travelgo.ui.theme.TravelGoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as? TravelGoApplication)?.triggerBackgroundDataUpdateCheck()
        enableEdgeToEdge()
        setContent {
            TravelGoTheme {
                MainScaffold()
            }
        }
    }
}
