package com.travelgo.app.core.database.di

import android.content.Context
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.database.dao.FavoritePlaceDao
import com.travelgo.app.core.database.dao.FavoriteRouteDao
import com.travelgo.app.core.database.dao.FavoriteStopDao
import com.travelgo.app.core.database.dao.GeocodeCacheDao
import com.travelgo.app.core.database.dao.SearchHistoryDao
import com.travelgo.app.core.database.dao.WalkRouteCacheDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TravelGoDatabase =
        TravelGoDatabase.create(context)

    @Provides
    fun provideFavoritePlaceDao(database: TravelGoDatabase): FavoritePlaceDao =
        database.favoritePlaceDao()

    @Provides
    fun provideWalkRouteCacheDao(database: TravelGoDatabase): WalkRouteCacheDao =
        database.walkRouteCacheDao()

    @Provides
    fun provideGeocodeCacheDao(database: TravelGoDatabase): GeocodeCacheDao =
        database.geocodeCacheDao()

    @Provides
    fun provideFavoriteRouteDao(database: TravelGoDatabase): FavoriteRouteDao =
        database.favoriteRouteDao()

    @Provides
    fun provideFavoriteStopDao(database: TravelGoDatabase): FavoriteStopDao =
        database.favoriteStopDao()

    @Provides
    fun provideSearchHistoryDao(database: TravelGoDatabase): SearchHistoryDao =
        database.searchHistoryDao()
}
