package com.example.travelgo.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.data.update.DataUpdateStateStore
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.DataUpdateFailureReason
import com.example.travelgo.domain.DataUpdateResult
import com.example.travelgo.domain.DataUpdater
import com.example.travelgo.domain.computeManifestSummarySha256
import com.example.travelgo.domain.formatShortSha256
import com.example.travelgo.domain.model.DatasetManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data object UpToDate : UpdateCheckStatus
    data class Updated(val version: String) : UpdateCheckStatus
    data class Error(val reason: DataUpdateFailureReason) : UpdateCheckStatus
}

sealed interface DataVersionUiState {
    data object Loading : DataVersionUiState
    data object Empty : DataVersionUiState
    data object Error : DataVersionUiState
    data class Success(
        val manifest: DatasetManifest,
        val source: ActiveDataSource = ActiveDataSource.Embedded,
        val shortSha256: String? = null,
        val updateStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
        val lastCheckedAtEpochMillis: Long? = null
    ) : DataVersionUiState
}

class DataVersionViewModel(
    private val repository: DataRepository,
    private val updater: DataUpdater? = null,
    private val stateStore: DataUpdateStateStore? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow<DataVersionUiState>(DataVersionUiState.Loading)
    val state = mutableState.asStateFlow()
    private var loading: Job? = null
    private var updateJob: Job? = null

    init {
        retry()
    }

    fun retry() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            mutableState.value = DataVersionUiState.Loading
            try {
                val data = repository.loadBaseline()
                if (data.routes.isEmpty()) {
                    mutableState.value = DataVersionUiState.Empty
                } else {
                    val source = repository.activeSource()
                    val lastChecked = readLastChecked()
                    mutableState.value = DataVersionUiState.Success(
                        manifest = data.manifest,
                        source = source,
                        shortSha256 = resolveShortSha256(data.manifest, source),
                        lastCheckedAtEpochMillis = lastChecked
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = DataVersionUiState.Error
            }
        }
    }

    fun checkForUpdates() {
        val current = mutableState.value as? DataVersionUiState.Success ?: return
        if (updater == null || updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            mutableState.value = current.copy(updateStatus = UpdateCheckStatus.Checking)
            try {
                when (val result = updater.checkAndApply(manual = true)) {
                    is DataUpdateResult.Updated -> {
                        val lastChecked = readLastChecked()
                        mutableState.value = DataVersionUiState.Success(
                            manifest = result.manifest,
                            source = result.source,
                            shortSha256 = resolveShortSha256(result.manifest, result.source),
                            updateStatus = UpdateCheckStatus.Updated(result.manifest.version),
                            lastCheckedAtEpochMillis = lastChecked
                        )
                    }
                    is DataUpdateResult.UpToDate,
                    DataUpdateResult.Throttled -> {
                        val lastChecked = readLastChecked()
                        val latest = mutableState.value as? DataVersionUiState.Success ?: current
                        mutableState.value = latest.copy(
                            updateStatus = UpdateCheckStatus.UpToDate,
                            lastCheckedAtEpochMillis = lastChecked ?: latest.lastCheckedAtEpochMillis
                        )
                    }
                    is DataUpdateResult.Failed -> {
                        val lastChecked = readLastChecked()
                        val latest = mutableState.value as? DataVersionUiState.Success ?: current
                        mutableState.value = latest.copy(
                            updateStatus = UpdateCheckStatus.Error(result.reason),
                            lastCheckedAtEpochMillis = lastChecked ?: latest.lastCheckedAtEpochMillis
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                val latest = mutableState.value as? DataVersionUiState.Success
                if (latest != null && latest.updateStatus is UpdateCheckStatus.Checking) {
                    mutableState.value = latest.copy(updateStatus = UpdateCheckStatus.Idle)
                }
                throw cancelled
            }
        }
    }

    fun cancelUpdateCheck() {
        updateJob?.cancel()
        updateJob = null
        val current = mutableState.value as? DataVersionUiState.Success ?: return
        if (current.updateStatus is UpdateCheckStatus.Checking) {
            mutableState.value = current.copy(updateStatus = UpdateCheckStatus.Idle)
        }
    }

    fun dismissUpdateFeedback() {
        val current = mutableState.value as? DataVersionUiState.Success ?: return
        if (current.updateStatus is UpdateCheckStatus.UpToDate ||
            current.updateStatus is UpdateCheckStatus.Updated
        ) {
            mutableState.value = current.copy(updateStatus = UpdateCheckStatus.Idle)
        }
    }

    private suspend fun readLastChecked(): Long? = try {
        stateStore?.read()?.lastCheckedAtEpochMillis
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun resolveShortSha256(
        manifest: DatasetManifest,
        source: ActiveDataSource
    ): String? {
        if (source is ActiveDataSource.Remote && !source.packageSha256.isNullOrBlank()) {
            return formatShortSha256(source.packageSha256)
        }
        return computeManifestSummarySha256(manifest.files)?.let(::formatShortSha256)
    }
}
