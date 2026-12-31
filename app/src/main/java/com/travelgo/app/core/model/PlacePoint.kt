package com.travelgo.app.core.model

enum class PlaceSource {
    Station,
    Favorite,
    CurrentLocation,
    MapPin,
    Address
}

data class PlacePoint(
    val name: String,
    val lat: Double,
    val lng: Double,
    val source: PlaceSource
)
