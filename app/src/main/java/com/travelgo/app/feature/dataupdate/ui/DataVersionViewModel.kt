package com.travelgo.app.feature.dataupdate.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.DataUpdateSummary
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.computeManifestSummarySha256
import com.travelgo.app.core.model.formatActiveDataSourceLabel
import com.travelgo.app.core.model.formatShortSha256
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject

sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data object UpToDate : UpdateCheckStatus
    data class Updated(val version: String) : UpdateCheckStatus
    data class Error(val reason: DataUpdateFailureReason) : UpdateCheckStatus
}

data class DebugServerEndpointUiState(
    val currentBaseUrl: String = "",
    val defaultBaseUrl: String = "",
    val errorMessage: String? = null,
    val savedMessage: String? = null
)

sealed interface DataVersionUiState {
    data object Loading : DataVersionUiState
    data object Empty : DataVersionUiState
    data object Error : DataVersionUiState
    data class Success(
        val manifest: DatasetManifest,
        val source: ActiveDataSource = ActiveDataSource.NotSynced,
        val shortSha256: String? = null,
        val updateStatus: UpdateCheckStatus = UpdateCheckStatus.Idle,
        val lastCheckedAtEpochMillis: Long? = null
    ) : DataVersionUiState
}

fun DataVersionUiState.toSummary(): DataUpdateSummary = when (this) {
    DataVersionUiState.Loading -> DataUpdateSummary(
        version = null,
        sourceLabel = "Chưa đồng bộ",
        checking = false,
        errorMessage = null,
        datasetSummary = "Đang tải dữ liệu nền..."
    )
    DataVersionUiState.Empty -> DataUpdateSummary(
        version = null,
        sourceLabel = "Chưa đồng bộ",
        checking = false,
        errorMessage = null,
        datasetSummary = "Chưa có dữ liệu nền"
    )
    DataVersionUiState.Error -> DataUpdateSummary(
        version = null,
        sourceLabel = "Chưa đồng bộ",
        checking = false,
        errorMessage = "Không đọc được bộ dữ liệu nền",
        datasetSummary = "Không đọc được bộ dữ liệu nền"
    )
    is DataVersionUiState.Success -> {
        val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
        DataUpdateSummary(
            version = manifest.version,
            sourceLabel = formatActiveDataSourceLabel(source),
            checking = updateStatus is UpdateCheckStatus.Checking,
            errorMessage = (updateStatus as? UpdateCheckStatus.Error)?.let {
                updateFailureMessage(it.reason)
            },
            datasetSummary = "${numbers.format(manifest.counts.routes)} tuyến, ${numbers.format(manifest.counts.stops)} trạm"
        )
    }
}

@HiltViewModel
class DataVersionViewModel @Inject constructor(
    private val dataRepository: DataRepository,
    private val dataUpdater: DataUpdater,
    private val stateStore: DataUpdateStateStore,
    private val serverEndpointStore: ServerEndpointStore
) : ViewModel() {

    private val mutableState = MutableStateFlow<DataVersionUiState>(DataVersionUiState.Loading)
    val state = mutableState.asStateFlow()

    private val mutableServerEndpointState = MutableStateFlow(
        DebugServerEndpointUiState(
            currentBaseUrl = serverEndpointStore.defaultBaseUrl(),
            defaultBaseUrl = serverEndpointStore.defaultBaseUrl()
        )
    )
    val serverEndpointState = mutableServerEndpointState.asStateFlow()

    private var loading: Job? = null
    private var updateJob: Job? = null

    init {
        viewModelScope.launch {
            serverEndpointStore.observeBaseUrl().collect { baseUrl ->
                mutableServerEndpointState.update { it.copy(currentBaseUrl = baseUrl) }
            }
        }
        retry()
    }

    fun retry() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            mutableState.value = DataVersionUiState.Loading
            try {
                val data = dataRepository.loadBaseline()
                if (data.routes.isEmpty()) {
                    mutableState.value = DataVersionUiState.Empty
                } else {
                    val source = dataRepository.activeSource()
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
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            mutableState.value = current.copy(updateStatus = UpdateCheckStatus.Checking)
            try {
                when (val result = dataUpdater.checkAndApply(manual = true)) {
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

    fun updateServerUrl(rawUrl: String) {
        viewModelScope.launch {
            try {
                serverEndpointStore.saveOverrideBaseUrl(rawUrl.trim().ifBlank { null })
                val updated = serverEndpointStore.readBaseUrl()
                mutableServerEndpointState.update {
                    it.copy(
                        currentBaseUrl = updated,
                        errorMessage = null,
                        savedMessage = "Đã lưu địa chỉ máy chủ"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IllegalArgumentException) {
                mutableServerEndpointState.update {
                    it.copy(
                        errorMessage = error.message
                            ?: "Địa chỉ máy chủ không hợp lệ (cần bắt đầu bằng http:// hoặc https://)",
                        savedMessage = null
                    )
                }
            }
        }
    }

    fun resetServerUrl() {
        viewModelScope.launch {
            serverEndpointStore.saveOverrideBaseUrl(null)
            val updated = serverEndpointStore.readBaseUrl()
            mutableServerEndpointState.update {
                it.copy(
                    currentBaseUrl = updated,
                    errorMessage = null,
                    savedMessage = "Đã đặt lại địa chỉ mặc định"
                )
            }
        }
    }

    private suspend fun readLastChecked(): Long? = try {
        stateStore.read().lastCheckedAtEpochMillis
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
