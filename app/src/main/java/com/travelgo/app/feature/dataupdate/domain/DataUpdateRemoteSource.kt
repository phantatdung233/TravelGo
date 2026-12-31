package com.travelgo.app.feature.dataupdate.domain

import com.travelgo.app.core.model.RemoteDatasetMetadata
import java.io.File

interface DataUpdateRemoteSource {
    suspend fun fetchLatestMetadata(): RemoteDatasetMetadata
    suspend fun downloadPackage(url: String, destinationFile: File)
}
