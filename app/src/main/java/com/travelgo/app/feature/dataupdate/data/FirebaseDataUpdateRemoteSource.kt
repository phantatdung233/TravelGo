package com.travelgo.app.feature.dataupdate.data

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FileDownloadTask
import com.google.firebase.storage.FirebaseStorage
import com.travelgo.app.core.model.RemoteDatasetMetadata
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.IOException
import java.net.URI
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseDataUpdateRemoteSource(
    context: Context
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
        require(isFirebaseStorageUrl(url)) {
            "Đường dẫn gói dữ liệu phải thuộc Firebase Storage"
        }
        destinationFile.parentFile?.mkdirs()
        val app = resolveFirebaseApp()
        val downloadTask: FileDownloadTask = FirebaseStorage.getInstance(app)
            .getReferenceFromUrl(url)
            .getFile(destinationFile)
        downloadTask.awaitDownload()
    }

    private fun isFirebaseStorageUrl(url: String): Boolean {
        if (url.startsWith("gs://")) return url.length > "gs://".length
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("firebasestorage.googleapis.com", ignoreCase = true)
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

    private suspend fun FileDownloadTask.awaitDownload(): FileDownloadTask.TaskSnapshot =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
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
    }
}
