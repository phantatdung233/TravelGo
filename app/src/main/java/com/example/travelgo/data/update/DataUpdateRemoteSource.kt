package com.example.travelgo.data.update

import com.example.travelgo.domain.RemoteDatasetMetadata
import java.io.File

interface DataUpdateRemoteSource {
    suspend fun fetchLatestMetadata(): RemoteDatasetMetadata
    suspend fun downloadPackage(url: String, destinationFile: File)
}
