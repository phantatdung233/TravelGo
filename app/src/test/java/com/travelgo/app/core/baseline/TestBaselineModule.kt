package com.travelgo.app.core.baseline

import android.content.Context
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.di.BaselineModule
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [BaselineModule::class]
)
abstract class TestBaselineModule {
    @Binds
    @Singleton
    abstract fun bindDataRepository(impl: BaselineDataRepository): DataRepository

    companion object {
        @Provides
        @Singleton
        fun provideBaselineDataRepository(
            @ApplicationContext context: Context,
            stateStore: DataUpdateStateStore
        ): BaselineDataRepository = BaselineDataRepository(
            storageLayout = BaselineStorageLayout(
                File(context.applicationContext.filesDir, "baseline_updates")
            ),
            stateStore = stateStore,
            fallbackLoader = {
                BaselineDataParser.parse(::readTestBaselineResource)
            }
        )
    }
}
