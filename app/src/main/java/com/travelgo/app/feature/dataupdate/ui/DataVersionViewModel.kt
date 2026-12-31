package com.travelgo.app.feature.dataupdate.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.BuildConfig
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
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject

sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus
    data object Checking : UpdateCheckStatus
    data object UpToDate : UpdateCheckStatus
    data class Updated(val version: String) : UpdateCheckStatus
    data class Error(
        val reason: DataUpdateFailureReason,
        val detailMessage: String? = null
    ) : UpdateCheckStatus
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
                it.detailMessage ?: updateFailureMessage(it.reason)
            },
            datasetSummary = "${numbers.format(manifest.counts.routes)} tuyến, ${numbers.format(manifest.counts.stops)} trạm"
        )
    }
}

@HiltViewModel
class DataVersionViewModel internal constructor(
    private val dataRepository: DataRepository,
    private val dataUpdater: DataUpdater,
    private val stateStore: DataUpdateStateStore,
    private val serverEndpointStore: ServerEndpointStore,
    private val isDebugBuild: Boolean
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        dataUpdater: DataUpdater,
        stateStore: DataUpdateStateStore,
        serverEndpointStore: ServerEndpointStore
    ) : this(
        dataRepository = dataRepository,
        dataUpdater = dataUpdater,
        stateStore = stateStore,
        serverEndpointStore = serverEndpointStore,
        isDebugBuild = BuildConfig.DEBUG
    )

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
            loadCurrentSnapshot(fallbackToError = true)
        }
    }

    fun refresh() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            val previous = mutableState.value
            loadCurrentSnapshot(fallbackToError = previous !is DataVersionUiState.Success)
        }
    }

    private suspend fun loadCurrentSnapshot(
        fallbackToError: Boolean,
        overrideUpdateStatus: UpdateCheckStatus? = null
    ) {
        try {
            val data = dataRepository.loadBaseline()
            if (data.routes.isEmpty()) {
                mutableState.value = DataVersionUiState.Empty
            } else {
                val source = dataRepository.activeSource()
                val lastChecked = readLastChecked()
                val existing = mutableState.value as? DataVersionUiState.Success
                val status = overrideUpdateStatus ?: existing?.updateStatus ?: UpdateCheckStatus.Idle
                mutableState.value = DataVersionUiState.Success(
                    manifest = data.manifest,
                    source = source,
                    shortSha256 = resolveShortSha256(data.manifest, source),
                    updateStatus = status,
                    lastCheckedAtEpochMillis = lastChecked ?: existing?.lastCheckedAtEpochMillis
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (fallbackToError) {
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
                        val loaded = runCatching {
                            val data = dataRepository.loadBaseline()
                            val source = dataRepository.activeSource()
                            data to source
                        }.getOrNull()
                        val lastChecked = readLastChecked()
                        val latest = mutableState.value as? DataVersionUiState.Success ?: current
                        if (loaded != null && loaded.first.routes.isNotEmpty()) {
                            val (data, source) = loaded
                            mutableState.value = DataVersionUiState.Success(
                                manifest = data.manifest,
                                source = source,
                                shortSha256 = resolveShortSha256(data.manifest, source),
                                updateStatus = UpdateCheckStatus.UpToDate,
                                lastCheckedAtEpochMillis = lastChecked ?: latest.lastCheckedAtEpochMillis
                            )
                        } else {
                            mutableState.value = latest.copy(
                                updateStatus = UpdateCheckStatus.UpToDate,
                                lastCheckedAtEpochMillis = lastChecked ?: latest.lastCheckedAtEpochMillis
                            )
                        }
                    }
                    is DataUpdateResult.Failed -> {
                        val lastChecked = readLastChecked()
                        val latest = mutableState.value as? DataVersionUiState.Success ?: current
                        val detailMessage = result.message.takeIf {
                            result.reason == DataUpdateFailureReason.SERVER_ERROR && it.isNotBlank()
                        }
                        mutableState.value = latest.copy(
                            updateStatus = UpdateCheckStatus.Error(result.reason, detailMessage),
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
        if (!isDebugBuild) return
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
            } catch (_: IOException) {
                mutableServerEndpointState.update {
                    it.copy(
                        errorMessage = "Không thể lưu địa chỉ máy chủ vào bộ nhớ thiết bị",
                        savedMessage = null
                    )
                }
            }
        }
    }

    fun resetServerUrl() {
        if (!isDebugBuild) return
        viewModelScope.launch {
            try {
                serverEndpointStore.saveOverrideBaseUrl(null)
                val updated = serverEndpointStore.readBaseUrl()
                mutableServerEndpointState.update {
                    it.copy(
                        currentBaseUrl = updated,
                        errorMessage = null,
                        savedMessage = "Đã đặt lại địa chỉ mặc định"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                mutableServerEndpointState.update {
                    it.copy(
                        errorMessage = "Không thể đặt lại địa chỉ máy chủ mặc định",
                        savedMessage = null
                    )
                }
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
