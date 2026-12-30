package com.travelgo.app.core.baseline

import android.content.Context
import android.util.Log
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.BaselineNotSyncedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class BaselineStorageLayout(val rootDir: File) {
    val pendingDir: File = File(rootDir, "pending")
    val releasesDir: File = File(rootDir, "releases")

    private val pendingMutex = Mutex()

    fun releaseDir(dirName: String): File = File(releasesDir, dirName)

    suspend fun <T> withPendingLock(block: suspend () -> T): T = pendingMutex.withLock {
        block()
    }

    fun cleanupOrphanedPendingIfIdle(): Boolean {
        if (!pendingMutex.tryLock()) return false
        return try {
            if (pendingDir.exists()) {
                pendingDir.deleteRecursively()
            } else {
                true
            }
        } finally {
            pendingMutex.unlock()
        }
    }
}

class BaselineDataRepository(
    val storageLayout: BaselineStorageLayout,
    private val stateStore: DataUpdateStateStore,
    private val fallbackLoader: (() -> BaselineData)? = null,
    private val logger: (String, Throwable?) -> Unit = { message, error ->
        Log.w(TAG, message, error)
    }
) : DataRepository {
    constructor(
        context: Context,
        stateStore: DataUpdateStateStore
    ) : this(
        storageLayout = BaselineStorageLayout(
            File(context.applicationContext.filesDir, "baseline_updates")
        ),
        stateStore = stateStore,
        fallbackLoader = null
    )

    private val mutex = Mutex()
    private var cached: BaselineData? = null
    private var cachedSource: ActiveDataSource = ActiveDataSource.NotSynced

    fun loadFrom(dir: File): BaselineData = BaselineDataParser.loadFromDirectory(dir)

    override suspend fun hasLocalRelease(): Boolean = mutex.withLock {
        if (cached != null) return@withLock true
        withContext(Dispatchers.IO) {
            val resolved = resolveRemoteBaseline()
            if (resolved != null) {
                cached = resolved.first
                cachedSource = resolved.second
                true
            } else {
                fallbackLoader != null
            }
        }
    }

    override suspend fun loadBaseline(): BaselineData = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            val resolved = resolveRemoteBaseline()
            if (resolved != null) {
                cached = resolved.first
                cachedSource = resolved.second
                resolved.first
            } else if (fallbackLoader != null) {
                val data = fallbackLoader.invoke()
                cached = data
                cachedSource = ActiveDataSource.NotSynced
                data
            } else {
                cachedSource = ActiveDataSource.NotSynced
                throw BaselineNotSyncedException()
            }
        }
    }

    override suspend fun activeSource(): ActiveDataSource = mutex.withLock {
        if (cached != null) return@withLock cachedSource
        withContext(Dispatchers.IO) {
            val resolved = resolveRemoteBaseline()
            if (resolved != null) {
                cached = resolved.first
                cachedSource = resolved.second
                resolved.second
            } else if (fallbackLoader != null) {
                val data = fallbackLoader.invoke()
                cached = data
                cachedSource = ActiveDataSource.NotSynced
                ActiveDataSource.NotSynced
            } else {
                cachedSource = ActiveDataSource.NotSynced
                ActiveDataSource.NotSynced
            }
        }
    }

    suspend fun activateRemote(
        version: String,
        validatedDir: File,
        validatedData: BaselineData,
        appliedAtEpochMillis: Long,
        packageSha256: String
    ): ActiveDataSource.Remote = withContext(Dispatchers.IO) {
        val dirName = "$version-$appliedAtEpochMillis"
        val targetDir = storageLayout.releaseDir(dirName)
        try {
            if (targetDir.exists()) targetDir.deleteRecursively()
            check(targetDir.mkdirs()) { "Không tạo được thư mục release: ${targetDir.path}" }
            for (name in REQUIRED_BASELINE_FILES) {
                val src = File(validatedDir, name)
                val dst = File(targetDir, name)
                src.copyTo(dst, overwrite = true)
                check(dst.isFile && dst.length() == src.length()) {
                    "Sao chép không đầy đủ tệp $name"
                }
            }
            stateStore.saveActiveRemote(version, dirName, appliedAtEpochMillis, packageSha256)
            val newSource = ActiveDataSource.Remote(version, appliedAtEpochMillis, packageSha256)
            mutex.withLock {
                cached = validatedData
                cachedSource = newSource
            }
            cleanupInactiveReleases(keepDirName = dirName)
            newSource
        } catch (error: Exception) {
            targetDir.deleteRecursively()
            throw error
        }
    }

    private suspend fun resolveRemoteBaseline(): Pair<BaselineData, ActiveDataSource.Remote>? {
        storageLayout.cleanupOrphanedPendingIfIdle()
        val persisted = stateStore.read()
        val activeVersion = persisted.activeVersion
        val activeDirName = persisted.activeDirName
        if (!activeVersion.isNullOrBlank() && !activeDirName.isNullOrBlank()) {
            val activeDir = storageLayout.releaseDir(activeDirName)
            if (activeDir.isDirectory) {
                try {
                    val data = loadFrom(activeDir)
                    require(data.manifest.version == activeVersion) {
                        "Version mismatch: expected $activeVersion, got ${data.manifest.version}"
                    }
                    cleanupInactiveReleases(keepDirName = activeDirName)
                    val source = ActiveDataSource.Remote(
                        version = activeVersion,
                        appliedAtEpochMillis = persisted.appliedAtEpochMillis ?: 0L,
                        packageSha256 = persisted.packageSha256
                    )
                    return data to source
                } catch (error: Exception) {
                    logger("Không đọc được bộ dữ liệu đã đồng bộ $activeVersion, cần đồng bộ lại", error)
                    stateStore.clearActiveRemote()
                }
            } else {
                logger("Thiếu thư mục bộ dữ liệu $activeDirName, cần đồng bộ lại", null)
                stateStore.clearActiveRemote()
            }
        }
        return null
    }

    private fun cleanupInactiveReleases(keepDirName: String) {
        val releases = storageLayout.releasesDir
        if (!releases.isDirectory) return
        releases.listFiles()?.forEach { child ->
            if (child.name != keepDirName) {
                runCatching { child.deleteRecursively() }
            }
        }
    }

    companion object {
        const val TAG = "DataUpdater"
    }
}
