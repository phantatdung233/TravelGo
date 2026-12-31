package com.travelgo.app.core.domain

import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng

interface GeocodingProvider {
    suspend fun search(query: String, near: LatLng?): GeocodeResult
}
