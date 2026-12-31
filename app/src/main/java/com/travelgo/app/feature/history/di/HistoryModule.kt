package com.travelgo.app.feature.history.di

import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.feature.history.data.RoomSearchHistoryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class HistoryModule {
    @Binds
    @Singleton
    abstract fun bindSearchHistoryRepository(
        impl: RoomSearchHistoryRepository
    ): SearchHistoryRepository
}
