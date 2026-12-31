package com.travelgo.app.core.baseline.di

import android.content.Context
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BaselineModule {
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
            context = context,
            stateStore = stateStore
        )
    }
}
