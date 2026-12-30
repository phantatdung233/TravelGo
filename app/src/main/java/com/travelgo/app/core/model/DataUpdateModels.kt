package com.travelgo.app.core.model

import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val AUTO_CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1_000L

private val SEMVER_REGEX = Regex("""^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$""")
private val REMOTE_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")

sealed interface ActiveDataSource {
    data object Embedded : ActiveDataSource
    data class Remote(
        val version: String,
        val appliedAtEpochMillis: Long,
        val packageSha256: String? = null
    ) : ActiveDataSource
}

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
    INVALID_METADATA,
    DOWNLOAD_FAILED,
    CHECKSUM_MISMATCH,
    EXTRACT_FAILED,
    VALIDATION_FAILED,
    ACTIVATION_FAILED
}

sealed interface DataUpdateResult {
    data class Updated(
        val manifest: DatasetManifest,
        val source: ActiveDataSource.Remote
    ) : DataUpdateResult

    data class UpToDate(val currentVersion: String) : DataUpdateResult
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
    val sourceLabel: String = "Bản nhúng sẵn",
    val checking: Boolean = false,
    val errorMessage: String? = null,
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
    ActiveDataSource.Embedded -> "Bản nhúng sẵn"
    is ActiveDataSource.Remote -> {
        val date = Instant.ofEpochMilli(source.appliedAtEpochMillis)
            .atZone(zoneId)
            .toLocalDate()
        "Cập nhật từ xa (${REMOTE_DATE_FORMATTER.format(date)})"
    }
}
