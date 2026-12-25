package com.example.travelgo.data.remote.update

import android.content.Context
import com.example.travelgo.data.update.DataUpdateRemoteSource
import com.example.travelgo.domain.RemoteDatasetMetadata
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseDataUpdateRemoteSource(
    context: Context,
    private val okHttpClient: OkHttpClient = defaultHttpClient()
) : DataUpdateRemoteSource {
    private val appContext = context.applicationContext

    override suspend fun fetchLatestMetadata(): RemoteDatasetMetadata {
        val app = resolveFirebaseApp()
        val snapshot = FirebaseFirestore.getInstance(app)
            .collection(COLLECTION_DATASETS)
            .document(DOCUMENT_LATEST)
            .get(Source.SERVER)
            .awaitResult()
        if (!snapshot.exists()) {
            throw IllegalStateException("Thiếu tài liệu datasets/latest trên Firestore")
        }
        val version = snapshot.getString("version")
            ?: throw IllegalStateException("Thiếu trường version trong latest")
        val releasedAt = snapshot.getString("releasedAt")
            ?: throw IllegalStateException("Thiếu trường releasedAt trong latest")
        val sizeBytes = snapshot.getLong("sizeBytes")
            ?: throw IllegalStateException("Thiếu trường sizeBytes trong latest")
        val sha256 = snapshot.getString("sha256")
            ?: throw IllegalStateException("Thiếu trường sha256 trong latest")
        val url = snapshot.getString("url")
            ?: throw IllegalStateException("Thiếu trường url trong latest")
        return RemoteDatasetMetadata(
            version = version,
            releasedAt = releasedAt,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            url = url
        )
    }

    override suspend fun downloadPackage(url: String, destinationFile: File) {
        destinationFile.parentFile?.mkdirs()
        if (url.startsWith("gs://") || url.contains("firebasestorage.googleapis.com")) {
            val app = resolveFirebaseApp()
            FirebaseStorage.getInstance(app)
                .getReferenceFromUrl(url)
                .getFile(destinationFile)
                .awaitResult()
        } else {
            val request = Request.Builder().url(url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Tải gói dữ liệu thất bại với mã HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Phản hồi tải gói dữ liệu rỗng")
                body.byteStream().use { input ->
                    destinationFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    private fun resolveFirebaseApp(): FirebaseApp {
        val existing = FirebaseApp.getApps(appContext).firstOrNull()
        if (existing != null) return existing
        return FirebaseApp.initializeApp(appContext)
            ?: throw IOException("Firebase chưa được cấu hình (thiếu google-services.json hợp lệ)")
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) {
                continuation.resume(result)
            }
        }
        addOnFailureListener { error ->
            if (continuation.isActive) {
                continuation.resumeWithException(error)
            }
        }
        addOnCanceledListener {
            if (continuation.isActive) {
                continuation.cancel()
            }
        }
    }

    companion object {
        const val COLLECTION_DATASETS = "datasets"
        const val DOCUMENT_LATEST = "latest"

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
