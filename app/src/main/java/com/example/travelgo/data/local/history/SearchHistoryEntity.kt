package com.example.travelgo.data.local.history

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.travelgo.domain.SearchHistoryEntry

@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["pairKey"]),
        Index(value = ["searchedAtMillis"])
    ]
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val pairKey: String,
    val originName: String,
    val originLat: Double,
    val originLng: Double,
    val destinationName: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val searchedAtMillis: Long
)

fun SearchHistoryEntity.toDomain(): SearchHistoryEntry = SearchHistoryEntry(
    id = id,
    originName = originName,
    originLat = originLat,
    originLng = originLng,
    destinationName = destinationName,
    destinationLat = destinationLat,
    destinationLng = destinationLng,
    searchedAtMillis = searchedAtMillis
)
