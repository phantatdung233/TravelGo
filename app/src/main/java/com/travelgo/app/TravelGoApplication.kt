package com.travelgo.app

import android.app.Application
import com.travelgo.app.core.di.ApplicationScope
import com.travelgo.app.core.designsystem.map.ensureOsmdroidConfigured
import com.travelgo.app.core.domain.DataUpdater
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltAndroidApp
class TravelGoApplication : Application() {

    @Inject
    lateinit var dataUpdater: DataUpdater

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    private val autoUpdateStarted = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        ensureOsmdroidConfigured(this)
    }

    fun triggerBackgroundDataUpdateCheck() {
        if (autoUpdateStarted.compareAndSet(false, true)) {
            appScope.launch {
                dataUpdater.checkAndApply(manual = false)
            }
        }
    }
}
