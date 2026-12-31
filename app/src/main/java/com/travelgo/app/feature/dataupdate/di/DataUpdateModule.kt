package com.travelgo.app.feature.dataupdate.di

import android.content.Context
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.feature.dataupdate.data.BaselineDataUpdater
import com.travelgo.app.feature.dataupdate.data.HttpDataUpdateRemoteSource
import com.travelgo.app.feature.dataupdate.data.PreferencesDataUpdateStateStore
import com.travelgo.app.feature.dataupdate.data.PreferencesServerEndpointStore
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataUpdateModule {
    @Provides
    @Singleton
    fun provideDataUpdateStateStore(
        @ApplicationContext context: Context
    ): DataUpdateStateStore = PreferencesDataUpdateStateStore(context)

    @Provides
    @Singleton
    fun provideServerEndpointStore(
        @ApplicationContext context: Context
    ): ServerEndpointStore = PreferencesServerEndpointStore(context)

    @Provides
    @Singleton
    fun provideDataUpdateRemoteSource(
        endpointStore: ServerEndpointStore
    ): DataUpdateRemoteSource = HttpDataUpdateRemoteSource(endpointStore = endpointStore)

    @Provides
    @Singleton
    fun provideDataUpdater(
        repository: BaselineDataRepository,
        remoteSource: DataUpdateRemoteSource,
        stateStore: DataUpdateStateStore
    ): DataUpdater = BaselineDataUpdater(
        repository = repository,
        remoteSource = remoteSource,
        stateStore = stateStore
    )
}
