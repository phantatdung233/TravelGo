package com.example.travelgo.domain

import kotlinx.coroutines.flow.Flow
import java.util.Locale

const val MAX_SEARCH_HISTORY_ENTRIES: Int = 20

data class SearchHistoryEntry(
    val id: Long,
    val originName: String,
    val originLat: Double,
    val originLng: Double,
    val destinationName: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val searchedAtMillis: Long
) {
    fun toOriginPoint(): PlacePoint = PlacePoint(
        name = originName,
        lat = originLat,
        lng = originLng,
        source = PlaceSource.Address
    )

    fun toDestinationPoint(): PlacePoint = PlacePoint(
        name = destinationName,
        lat = destinationLat,
        lng = destinationLng,
        source = PlaceSource.Address
    )
}

fun buildSearchHistoryPairKey(origin: PlacePoint, destination: PlacePoint): String {
    val oName = normalizeQuery(origin.name)
    val dName = normalizeQuery(destination.name)
    return String.format(
        Locale.US,
        "%s|%.4f,%.4f->%s|%.4f,%.4f",
        oName,
        origin.lat,
        origin.lng,
        dName,
        destination.lat,
        destination.lng
    )
}

interface SearchHistoryRepository {
    fun observeRecent(): Flow<List<SearchHistoryEntry>>
    suspend fun record(origin: PlacePoint, destination: PlacePoint)
    suspend fun delete(id: Long)
    suspend fun clearAll()
}
