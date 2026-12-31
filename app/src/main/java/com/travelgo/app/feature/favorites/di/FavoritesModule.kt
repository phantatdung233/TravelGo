package com.travelgo.app.feature.favorites.di

import com.travelgo.app.core.database.dao.FavoritePlaceDao
import com.travelgo.app.core.database.dao.FavoriteRouteDao
import com.travelgo.app.core.database.dao.FavoriteStopDao
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.feature.favorites.data.RoomFavoriteRoutesRepository
import com.travelgo.app.feature.favorites.data.RoomFavoriteStopsRepository
import com.travelgo.app.feature.favorites.data.RoomFavoritesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FavoritesModule {
    @Provides
    @Singleton
    fun provideFavoritesRepository(dao: FavoritePlaceDao): FavoritesRepository =
        RoomFavoritesRepository(dao)

    @Provides
    @Singleton
    fun provideFavoriteRoutesRepository(dao: FavoriteRouteDao): FavoriteRoutesRepository =
        RoomFavoriteRoutesRepository(dao)

    @Provides
    @Singleton
    fun provideFavoriteStopsRepository(dao: FavoriteStopDao): FavoriteStopsRepository =
        RoomFavoriteStopsRepository(dao)
}
