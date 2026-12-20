package com.example.travelgo.domain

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
