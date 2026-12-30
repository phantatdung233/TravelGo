package com.travelgo.app.feature.dataupdate.data

import android.util.Log
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.model.BaselineNotSyncedException
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.RemoteDatasetMetadata
import com.travelgo.app.core.model.SemVer
import com.travelgo.app.core.model.bytesToHex
import com.travelgo.app.core.model.isNewerSemVer
import com.travelgo.app.core.model.shouldRunAutoCheck
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class BaselineDataUpdater(
    private val repository: BaselineDataRepository,
    private val remoteSource: DataUpdateRemoteSource,
    private val stateStore: DataUpdateStateStore,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val metadataTimeoutMillis: Long = DEFAULT_METADATA_TIMEOUT_MILLIS,
    private val downloadTimeoutMillis: Long = DEFAULT_DOWNLOAD_TIMEOUT_MILLIS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logger: (String, Throwable?) -> Unit = { message, error ->
        Log.w(TAG, message, error)
    }
) : DataUpdater {
    private val updateMutex = Mutex()

    override suspend fun checkAndApply(manual: Boolean): DataUpdateResult =
        updateMutex.withLock {
            withContext(ioDispatcher) {
                val now = clockMillis()
                val persisted = stateStore.read()
                val hasLocal = repository.hasLocalRelease()
                if (!manual && hasLocal && !shouldRunAutoCheck(persisted.lastCheckedAtEpochMillis, now)) {
                    return@withContext DataUpdateResult.Throttled
                }

                val currentVersion = if (hasLocal) {
                    try {
                        repository.loadBaseline().manifest.version
                    } catch (_: BaselineNotSyncedException) {
                        null
                    }
                } else {
                    null
                }
                val metadata = when (val fetched = fetchMetadata(hasCurrentData = currentVersion != null)) {
                    is FetchOutcome.Success -> fetched.metadata
                    is FetchOutcome.Failure -> return@withContext fetched.result
                }

                if (SemVer.parseOrNull(metadata.version) == null) {
                    stateStore.recordLastChecked(clockMillis())
                    logger("Bỏ qua phiên bản không đúng định dạng semver: ${metadata.version}", null)
                    return@withContext if (currentVersion != null) {
                        DataUpdateResult.UpToDate(currentVersion)
                    } else {
                        fail(
                            DataUpdateFailureReason.INVALID_METADATA,
                            "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ."
                        )
                    }
                }

                if (!isValidMetadata(metadata)) {
                    stateStore.recordLastChecked(clockMillis())
                    return@withContext fail(
                        DataUpdateFailureReason.INVALID_METADATA,
                        "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ."
                    )
                }

                if (currentVersion != null && !isNewerSemVer(metadata.version, currentVersion)) {
                    stateStore.recordLastChecked(clockMillis())
                    return@withContext DataUpdateResult.UpToDate(currentVersion)
                }

                downloadVerifyAndActivate(metadata)
            }
        }

    private suspend fun fetchMetadata(hasCurrentData: Boolean): FetchOutcome {
        val networkMessage = if (hasCurrentData) {
            "Không thể kết nối máy chủ cập nhật. Đang giữ nguyên bản dữ liệu hiện tại."
        } else {
            "Không thể kết nối máy chủ dữ liệu. Kiểm tra kết nối mạng và thử lại."
        }
        return try {
            val metadata = withTimeout(metadataTimeoutMillis) {
                remoteSource.fetchLatestMetadata()
            }
            FetchOutcome.Success(metadata)
        } catch (timeout: TimeoutCancellationException) {
            FetchOutcome.Failure(
                fail(
                    DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
                    networkMessage,
                    timeout
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: HttpStatusException) {
            FetchOutcome.Failure(
                fail(
                    DataUpdateFailureReason.SERVER_ERROR,
                    "Máy chủ chưa có bản phát hành hoặc đang gặp lỗi (HTTP ${error.code})",
                    error
                )
            )
        } catch (error: IllegalStateException) {
            stateStore.recordLastChecked(clockMillis())
            FetchOutcome.Failure(
                fail(
                    DataUpdateFailureReason.INVALID_METADATA,
                    "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ.",
                    error
                )
            )
        } catch (error: IllegalArgumentException) {
            FetchOutcome.Failure(
                fail(
                    DataUpdateFailureReason.INVALID_METADATA,
                    "Địa chỉ máy chủ hoặc đường dẫn dữ liệu không hợp lệ.",
                    error
                )
            )
        } catch (error: Exception) {
            FetchOutcome.Failure(
                fail(
                    DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
                    networkMessage,
                    error
                )
            )
        }
    }

    private suspend fun downloadVerifyAndActivate(metadata: RemoteDatasetMetadata): DataUpdateResult {
        val layout = repository.storageLayout
        val pendingDir = layout.pendingDir
        val extractDir = File(pendingDir, "extracted")
        val zipFile = File(pendingDir, "baseline.zip")
        val expectedSha256 = metadata.sha256.trim().lowercase()

        return layout.withPendingLock {
            try {
                if (pendingDir.exists()) pendingDir.deleteRecursively()
                if (!extractDir.mkdirs()) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.DOWNLOAD_FAILED,
                        "Không đủ dung lượng hoặc không tạo được thư mục tạm để tải dữ liệu."
                    )
                }

                try {
                    withTimeout(downloadTimeoutMillis) {
                        remoteSource.downloadPackage(metadata.url, zipFile)
                    }
                } catch (timeout: TimeoutCancellationException) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.DOWNLOAD_FAILED,
                        "Tải gói dữ liệu quá thời gian chờ. Đang giữ nguyên bản dữ liệu hiện tại.",
                        timeout
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.DOWNLOAD_FAILED,
                        "Không tải được gói dữ liệu mới. Đang giữ nguyên bản dữ liệu hiện tại.",
                        error
                    )
                }

                if (!zipFile.isFile || zipFile.length() != metadata.sizeBytes) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.CHECKSUM_MISMATCH,
                        "Kích thước gói dữ liệu không khớp. Đã huỷ cập nhật và giữ bản hiện tại."
                    )
                }

                val actualSha256 = computeFileSha256(zipFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.CHECKSUM_MISMATCH,
                        "Mã kiểm tra SHA-256 không khớp. Đã huỷ cập nhật và giữ bản hiện tại."
                    )
                }

                val extractedNames = try {
                    extractZipSafely(zipFile, extractDir)
                } catch (error: Exception) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.EXTRACT_FAILED,
                        "Không thể giải nén gói dữ liệu mới. Đã giữ nguyên bản hiện tại.",
                        error
                    )
                }
                if (extractedNames.isEmpty()) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.EXTRACT_FAILED,
                        "Gói nén dữ liệu rỗng hoặc bị hỏng. Đã giữ nguyên bản hiện tại."
                    )
                }

                val validatedData = try {
                    repository.loadFrom(extractDir).also { loaded ->
                        require(loaded.manifest.version == metadata.version) {
                            "Version mismatch: manifest=${loaded.manifest.version}, latest=${metadata.version}"
                        }
                    }
                } catch (error: Exception) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.VALIDATION_FAILED,
                        "Gói dữ liệu mới không hợp lệ hoặc thiếu tệp. Đã giữ nguyên bản hiện tại.",
                        error
                    )
                }

                val appliedAt = clockMillis()
                val newSource = try {
                    repository.activateRemote(
                        version = metadata.version,
                        validatedDir = extractDir,
                        validatedData = validatedData,
                        appliedAtEpochMillis = appliedAt,
                        packageSha256 = expectedSha256
                    )
                } catch (error: Exception) {
                    return@withPendingLock fail(
                        DataUpdateFailureReason.ACTIVATION_FAILED,
                        "Không kích hoạt được bản dữ liệu mới. Đã giữ nguyên bản hiện tại.",
                        error
                    )
                }

                stateStore.recordLastChecked(appliedAt)
                DataUpdateResult.Updated(validatedData.manifest, newSource)
            } finally {
                pendingDir.deleteRecursively()
            }
        }
    }

    private fun fail(
        reason: DataUpdateFailureReason,
        message: String,
        error: Throwable? = null
    ): DataUpdateResult.Failed {
        logger(message, error)
        return DataUpdateResult.Failed(reason, message)
    }

    private fun isValidMetadata(metadata: RemoteDatasetMetadata): Boolean {
        return SemVer.parseOrNull(metadata.version) != null &&
            SHA256_REGEX.matches(metadata.sha256.trim()) &&
            metadata.sizeBytes > 0L &&
            metadata.url.isNotBlank()
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return bytesToHex(digest.digest())
    }

    private fun extractZipSafely(zipFile: File, targetDir: File): Set<String> {
        val targetCanonical = targetDir.canonicalPath
        val extracted = mutableSetOf<String>()
        var totalExtractedBytes = 0L
        val buffer = ByteArray(8 * 1024)

        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val outputFile = File(targetDir, entry.name)
                val outputCanonical = outputFile.canonicalPath
                if (!outputCanonical.startsWith(targetCanonical + File.separator)) {
                    throw IOException("Phát hiện đường dẫn không an toàn trong gói nén: ${entry.name}")
                }
                if (entry.isDirectory) {
                    if (!outputFile.exists() && !outputFile.mkdirs()) {
                        throw IOException("Không tạo được thư mục khi giải nén: ${entry.name}")
                    }
                } else {
                    outputFile.parentFile?.let { parent ->
                        if (!parent.exists() && !parent.mkdirs()) {
                            throw IOException("Không tạo được thư mục cha: ${entry.name}")
                        }
                    }
                    outputFile.outputStream().use { output ->
                        while (true) {
                            val read = zip.read(buffer)
                            if (read <= 0) break
                            totalExtractedBytes += read
                            if (totalExtractedBytes > MAX_EXTRACTED_BYTES) {
                                throw IOException("Gói dữ liệu giải nén vượt giới hạn an toàn")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    extracted += entry.name
                }
                zip.closeEntry()
            }
        }
        return extracted
    }

    private sealed interface FetchOutcome {
        data class Success(val metadata: RemoteDatasetMetadata) : FetchOutcome
        data class Failure(val result: DataUpdateResult.Failed) : FetchOutcome
    }

    companion object {
        const val TAG = "DataUpdater"
        const val DEFAULT_METADATA_TIMEOUT_MILLIS = 5_000L
        const val DEFAULT_DOWNLOAD_TIMEOUT_MILLIS = 60_000L
        const val MAX_EXTRACTED_BYTES = 50L * 1024L * 1024L
        private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}
