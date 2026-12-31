package com.travelgo.app.core.model

import java.net.URI
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val AUTO_CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1_000L

private val SEMVER_REGEX = Regex("""^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$""")
private val REMOTE_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")

sealed interface ActiveDataSource {
    data object NotSynced : ActiveDataSource
    data class Remote(
        val version: String,
        val appliedAtEpochMillis: Long,
        val packageSha256: String? = null
    ) : ActiveDataSource
}

class BaselineNotSyncedException(
    message: String = "Chưa có bộ dữ liệu xe buýt trên máy"
) : IllegalStateException(message)

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        val majorDiff = major.compareTo(other.major)
        if (majorDiff != 0) return majorDiff
        val minorDiff = minor.compareTo(other.minor)
        if (minorDiff != 0) return minorDiff
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parseOrNull(raw: String): SemVer? {
            val match = SEMVER_REGEX.matchEntire(raw.trim()) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            return SemVer(major, minor, patch)
        }
    }
}

fun isNewerSemVer(candidate: String, current: String): Boolean {
    val parsedCandidate = SemVer.parseOrNull(candidate) ?: return false
    val parsedCurrent = SemVer.parseOrNull(current) ?: return false
    return parsedCandidate > parsedCurrent
}

data class RemoteDatasetMetadata(
    val version: String,
    val releasedAt: String,
    val sizeBytes: Long,
    val sha256: String,
    val url: String
)

enum class DataUpdateFailureReason {
    NETWORK_OR_TIMEOUT,
    SERVER_ERROR,
    INVALID_METADATA,
    DOWNLOAD_FAILED,
    CHECKSUM_MISMATCH,
    EXTRACT_FAILED,
    VALIDATION_FAILED,
    ACTIVATION_FAILED
}

fun DataUpdateFailureReason.toUserMessage(): String = when (this) {
    DataUpdateFailureReason.NETWORK_OR_TIMEOUT ->
        "Không thể kết nối tới máy chủ dữ liệu. Vui lòng kiểm tra kết nối mạng và thử lại."
    DataUpdateFailureReason.SERVER_ERROR ->
        "Máy chủ chưa có bản phát hành hoặc đang gặp lỗi."
    DataUpdateFailureReason.INVALID_METADATA ->
        "Thông tin phiên bản dữ liệu trên máy chủ không hợp lệ hoặc chưa sẵn sàng."
    DataUpdateFailureReason.DOWNLOAD_FAILED ->
        "Không tải được gói dữ liệu xe buýt từ máy chủ. Vui lòng thử lại."
    DataUpdateFailureReason.CHECKSUM_MISMATCH ->
        "Mã kiểm tra SHA-256 không khớp. Đã từ chối gói mới."
    DataUpdateFailureReason.EXTRACT_FAILED ->
        "Không thể giải nén gói dữ liệu xe buýt tải về."
    DataUpdateFailureReason.VALIDATION_FAILED ->
        "Gói dữ liệu mới thiếu tệp hoặc không hợp lệ."
    DataUpdateFailureReason.ACTIVATION_FAILED ->
        "Không thể chuyển sang bản dữ liệu mới."
}

sealed interface DataUpdateResult {
    data class Updated(
        val manifest: DatasetManifest,
        val source: ActiveDataSource.Remote
    ) : DataUpdateResult

    data object UpToDate : DataUpdateResult
    data object Throttled : DataUpdateResult
    data class Failed(
        val reason: DataUpdateFailureReason,
        val message: String
    ) : DataUpdateResult
}

data class DataUpdatePersistedState(
    val activeVersion: String? = null,
    val activeDirName: String? = null,
    val appliedAtEpochMillis: Long? = null,
    val packageSha256: String? = null,
    val lastCheckedAtEpochMillis: Long? = null
)

data class DataUpdateSummary(
    val version: String? = null,
    val datasetSummary: String? = null
)

fun shouldRunAutoCheck(
    lastCheckedAtMillis: Long?,
    nowMillis: Long,
    intervalMillis: Long = AUTO_CHECK_INTERVAL_MILLIS
): Boolean {
    if (lastCheckedAtMillis == null) return true
    if (nowMillis < lastCheckedAtMillis) return true
    return nowMillis - lastCheckedAtMillis >= intervalMillis
}

fun bytesToHex(bytes: ByteArray): String =
    bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

fun formatShortSha256(sha256: String): String =
    sha256.trim().lowercase().take(12)

fun computeManifestSummarySha256(files: Map<String, DatasetFile>): String? {
    if (files.isEmpty()) return null
    val digest = MessageDigest.getInstance("SHA-256")
    files.keys.sorted().forEach { name ->
        val file = files.getValue(name)
        digest.update("$name:${file.sha256}\n".toByteArray(Charsets.UTF_8))
    }
    return bytesToHex(digest.digest())
}

fun formatActiveDataSourceLabel(
    source: ActiveDataSource,
    zoneId: ZoneId = ZoneId.systemDefault()
): String = when (source) {
    ActiveDataSource.NotSynced -> "Chưa đồng bộ dữ liệu"
    is ActiveDataSource.Remote -> {
        val date = Instant.ofEpochMilli(source.appliedAtEpochMillis)
            .atZone(zoneId)
            .toLocalDate()
        "Đã đồng bộ (${REMOTE_DATE_FORMATTER.format(date)})"
    }
}

fun normalizeServerBaseUrl(
    raw: String,
    allowCleartext: Boolean = true
): String? {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
    val schemeAllowed = when (scheme) {
        "https" -> true
        "http" -> allowCleartext
        else -> false
    }
    if (!schemeAllowed) return null
    if (uri.host.isNullOrBlank()) return null
    if (!uri.rawQuery.isNullOrEmpty() || !uri.rawFragment.isNullOrEmpty()) return null
    return trimmed
}
