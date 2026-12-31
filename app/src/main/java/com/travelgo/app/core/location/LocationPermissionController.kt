package com.travelgo.app.core.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.resolveLocationPermission

class LocationPermissionController internal constructor(
    private val context: Context,
    private val activity: Activity?,
    private val preferences: SharedPreferences,
    private val onLaunchRequest: () -> Unit
) {
    val hasActivity: Boolean
        get() = activity != null

    val hasRequestedBefore: Boolean
        get() = preferences.getBoolean(KEY_LOCATION_PERMISSION_REQUESTED, false)

    fun currentState(): LocationPermissionState = resolveLocationPermission(
        granted = context.hasLocationPermission(),
        hasRequested = hasRequestedBefore,
        shouldShowRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) ||
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
        } ?: false
    )

    fun launchRequest() {
        preferences.edit().putBoolean(KEY_LOCATION_PERMISSION_REQUESTED, true).apply()
        onLaunchRequest()
    }

    fun requestOrOpenSettings() {
        if (currentState() == LocationPermissionState.PermanentlyDenied || activity == null) {
            context.openAppDetailsSettings()
        } else {
            launchRequest()
        }
    }

    fun openSettings() {
        context.openAppDetailsSettings()
    }
}

@Composable
fun rememberLocationPermissionController(
    onResult: (LocationPermissionState) -> Unit,
    observeLifecycleResume: Boolean = false,
    autoRequestOnFirstLaunch: Boolean = false
): LocationPermissionController {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val preferences = remember(context) {
        context.getSharedPreferences(MAP_PERMISSION_PREFS, Context.MODE_PRIVATE)
    }
    val latestOnResult by rememberUpdatedState(onResult)

    lateinit var controller: LocationPermissionController
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            context.hasLocationPermission()
        val state = if (granted) LocationPermissionState.Granted else controller.currentState()
        latestOnResult(state)
    }

    controller = remember(context, activity, preferences, launcher) {
        LocationPermissionController(
            context = context,
            activity = activity,
            preferences = preferences,
            onLaunchRequest = { launcher.launch(LOCATION_PERMISSIONS) }
        )
    }

    if (autoRequestOnFirstLaunch) {
        LaunchedEffect(controller) {
            latestOnResult(controller.currentState())
            if (!context.hasLocationPermission() && !controller.hasRequestedBefore && controller.hasActivity) {
                controller.launchRequest()
            }
        }
    }

    if (observeLifecycleResume) {
        DisposableEffect(lifecycle, controller) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    latestOnResult(controller.currentState())
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
    }

    return controller
}
