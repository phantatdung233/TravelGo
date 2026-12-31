package com.travelgo.app.feature.dataupdate.data

import com.travelgo.app.BuildConfig
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.RemoteDatasetMetadata
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class HttpStatusException(
    val code: Int,
    message: String
) : IOException(message)

@Serializable
private data class LatestReleaseDto(
    val version: String? = null,
    val releasedAt: String? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val url: String? = null
)

class HttpDataUpdateRemoteSource(
    private val endpointStore: ServerEndpointStore,
    private val allowCleartext: Boolean = BuildConfig.DEBUG,
    private val client: OkHttpClient = defaultClient(allowCleartext),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val maxPackageBytes: Long = MAX_PACKAGE_BYTES
) : DataUpdateRemoteSource {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    override suspend fun fetchLatestMetadata(): RemoteDatasetMetadata = withContext(ioDispatcher) {
        val baseUrl = endpointStore.readBaseUrl()
        val requestUrl = resolveRequestUrl(baseUrl, LATEST_RELEASE_PATH, allowCleartext)
        val request = Request.Builder()
            .url(requestUrl)
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .get()
            .build()

        executeCancellable(request) { response ->
            val rawBody = response.body.string()
            if (!response.isSuccessful) {
                throw HttpStatusException(
                    code = response.code,
                    message = "Máy chủ trả về mã lỗi HTTP ${response.code} khi lấy thông tin phiên bản"
                )
            }
            val dto = try {
                json.decodeFromString<LatestReleaseDto>(rawBody)
            } catch (error: SerializationException) {
                throw IllegalStateException("Phản hồi phiên bản dữ liệu không đúng định dạng JSON", error)
            }
            val version = dto.version?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Thiếu trường version trong phản hồi latest")
            val releasedAt = dto.releasedAt?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Thiếu trường releasedAt trong phản hồi latest")
            val sizeBytes = dto.sizeBytes
                ?: throw IllegalStateException("Thiếu trường sizeBytes trong phản hồi latest")
            val sha256 = dto.sha256?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Thiếu trường sha256 trong phản hồi latest")
            val url = dto.url?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Thiếu trường url trong phản hồi latest")

            RemoteDatasetMetadata(
                version = version,
                releasedAt = releasedAt,
                sizeBytes = sizeBytes,
                sha256 = sha256,
                url = url
            )
        }
    }

    override suspend fun downloadPackage(url: String, destinationFile: File) {
        withContext(ioDispatcher) {
            val baseUrl = endpointStore.readBaseUrl()
            val requestUrl = resolveRequestUrl(baseUrl, url, allowCleartext)
            val request = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/zip, application/octet-stream")
                .header("User-Agent", userAgent)
                .get()
                .build()

            destinationFile.parentFile?.mkdirs()
            executeCancellable(request) { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(
                        code = response.code,
                        message = "Tải gói dữ liệu thất bại với mã lỗi HTTP ${response.code}"
                    )
                }
                val contentLength = response.body.contentLength()
                if (contentLength > maxPackageBytes) {
                    destinationFile.delete()
                    throw IOException(
                        "Gói dữ liệu vượt quá giới hạn dung lượng cho phép ($contentLength > $maxPackageBytes byte)"
                    )
                }
                val buffer = ByteArray(8 * 1024)
                var totalRead = 0L
                try {
                    response.body.byteStream().use { input ->
                        destinationFile.outputStream().use { output ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                totalRead += read
                                if (totalRead > maxPackageBytes) {
                                    throw IOException(
                                        "Gói dữ liệu vượt quá giới hạn dung lượng cho phép ($maxPackageBytes byte)"
                                    )
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                } catch (error: Throwable) {
                    destinationFile.delete()
                    throw error
                }
            }
        }
    }

    private suspend inline fun <T> executeCancellable(
        request: Request,
        crossinline block: (okhttp3.Response) -> T
    ): T {
        val call = client.newCall(request)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                call.cancel()
            }
        }
        return try {
            call.execute().use { response ->
                block(response)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            cancelHandle?.dispose()
        }
    }

    companion object {
        const val LATEST_RELEASE_PATH = "/api/releases/latest"
        const val DEFAULT_USER_AGENT = "TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)"
        const val MAX_PACKAGE_BYTES = 25L * 1024L * 1024L

        fun defaultClient(allowCleartext: Boolean = BuildConfig.DEBUG): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(allowCleartext)
                .build()

        internal fun resolveRequestUrl(
            baseUrl: String,
            rawPathOrUrl: String,
            allowCleartext: Boolean
        ): String {
            val candidate = rawPathOrUrl.trim()
            require(candidate.isNotEmpty()) { "Đường dẫn gói dữ liệu không được để trống" }

            val resolved = when {
                candidate.startsWith("/") -> "${baseUrl.trim().trimEnd('/')}$candidate"
                candidate.contains("://") -> candidate
                else -> "${baseUrl.trim().trimEnd('/')}/$candidate"
            }

            val httpUrl = resolved.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Đường dẫn HTTP không hợp lệ: $resolved")
            if (!allowCleartext && !httpUrl.isHttps) {
                throw IllegalArgumentException(
                    "Chỉ cho phép kết nối HTTPS trong bản phát hành: $resolved"
                )
            }
            return httpUrl.toString()
        }
    }
}
