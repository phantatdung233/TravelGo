package com.travelgo.app.feature.dataupdate.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.BuildConfig
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface InitialSyncStatus {
    data object Checking : InitialSyncStatus
    data object Syncing : InitialSyncStatus
    data object Ready : InitialSyncStatus
    data class Failed(
        val reason: DataUpdateFailureReason,
        val message: String
    ) : InitialSyncStatus
}

data class InitialSyncUiState(
    val status: InitialSyncStatus = InitialSyncStatus.Checking,
    val serverBaseUrl: String = "",
    val defaultServerBaseUrl: String = "",
    val serverUrlError: String? = null,
    val isDebugBuild: Boolean = BuildConfig.DEBUG
)

@HiltViewModel
class InitialSyncViewModel internal constructor(
    private val dataRepository: DataRepository,
    private val dataUpdater: DataUpdater,
    private val serverEndpointStore: ServerEndpointStore,
    private val isDebugBuild: Boolean
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        dataUpdater: DataUpdater,
        serverEndpointStore: ServerEndpointStore
    ) : this(
        dataRepository = dataRepository,
        dataUpdater = dataUpdater,
        serverEndpointStore = serverEndpointStore,
        isDebugBuild = BuildConfig.DEBUG
    )

    private val mutableState = MutableStateFlow(
        InitialSyncUiState(
            status = InitialSyncStatus.Checking,
            serverBaseUrl = serverEndpointStore.defaultBaseUrl(),
            defaultServerBaseUrl = serverEndpointStore.defaultBaseUrl(),
            isDebugBuild = isDebugBuild
        )
    )
    val state = mutableState.asStateFlow()

    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            serverEndpointStore.observeBaseUrl().collect { baseUrl ->
                mutableState.update { it.copy(serverBaseUrl = baseUrl) }
            }
        }
        viewModelScope.launch {
            val hasLocal = try {
                dataRepository.hasLocalRelease()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (hasLocal) {
                mutableState.update { it.copy(status = InitialSyncStatus.Ready) }
            } else {
                syncNow()
            }
        }
    }

    fun retry() {
        syncNow()
    }

    fun updateServerUrl(url: String) {
        if (!isDebugBuild) return
        viewModelScope.launch {
            try {
                serverEndpointStore.saveOverrideBaseUrl(url.trim().ifBlank { null })
                val updatedBaseUrl = serverEndpointStore.readBaseUrl()
                mutableState.update {
                    it.copy(
                        serverBaseUrl = updatedBaseUrl,
                        serverUrlError = null
                    )
                }
                syncJob?.cancel()
                syncJob = null
                syncNow()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IllegalArgumentException) {
                mutableState.update {
                    it.copy(
                        serverUrlError = error.message
                            ?: "Địa chỉ máy chủ không hợp lệ (cần bắt đầu bằng http:// hoặc https://)"
                    )
                }
            }
        }
    }

    fun resetServerUrl() {
        updateServerUrl("")
    }

    private fun syncNow() {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            mutableState.update {
                it.copy(
                    status = InitialSyncStatus.Syncing,
                    serverUrlError = null
                )
            }
            try {
                when (val result = dataUpdater.checkAndApply(manual = true)) {
                    is DataUpdateResult.Updated -> {
                        mutableState.update { it.copy(status = InitialSyncStatus.Ready) }
                    }
                    is DataUpdateResult.UpToDate,
                    DataUpdateResult.Throttled -> {
                        val ready = dataRepository.hasLocalRelease()
                        mutableState.update {
                            if (ready) {
                                it.copy(status = InitialSyncStatus.Ready)
                            } else {
                                it.copy(
                                    status = InitialSyncStatus.Failed(
                                        reason = DataUpdateFailureReason.INVALID_METADATA,
                                        message = initialSyncFailureMessage(DataUpdateFailureReason.INVALID_METADATA)
                                    )
                                )
                            }
                        }
                    }
                    is DataUpdateResult.Failed -> {
                        val displayMessage = if (
                            result.reason == DataUpdateFailureReason.SERVER_ERROR &&
                            result.message.isNotBlank()
                        ) {
                            result.message
                        } else {
                            initialSyncFailureMessage(result.reason)
                        }
                        mutableState.update {
                            it.copy(
                                status = InitialSyncStatus.Failed(
                                    reason = result.reason,
                                    message = displayMessage
                                )
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(
                        status = InitialSyncStatus.Failed(
                            reason = DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
                            message = initialSyncFailureMessage(DataUpdateFailureReason.NETWORK_OR_TIMEOUT)
                        )
                    )
                }
            }
        }
    }
}

internal fun initialSyncFailureMessage(reason: DataUpdateFailureReason): String = when (reason) {
    DataUpdateFailureReason.NETWORK_OR_TIMEOUT ->
        "Không thể kết nối tới máy chủ dữ liệu. Vui lòng kiểm tra kết nối mạng và thử lại."
    DataUpdateFailureReason.SERVER_ERROR ->
        "Máy chủ chưa có bản phát hành hoặc đang gặp lỗi."
    DataUpdateFailureReason.DOWNLOAD_FAILED ->
        "Không tải được gói dữ liệu xe buýt từ máy chủ. Vui lòng thử lại."
    DataUpdateFailureReason.INVALID_METADATA ->
        "Dữ liệu phiên bản trên máy chủ không hợp lệ hoặc chưa sẵn sàng."
    DataUpdateFailureReason.CHECKSUM_MISMATCH ->
        "Gói dữ liệu tải về không khớp mã kiểm tra SHA-256."
    DataUpdateFailureReason.EXTRACT_FAILED ->
        "Không thể giải nén gói dữ liệu xe buýt tải về."
    DataUpdateFailureReason.VALIDATION_FAILED ->
        "Gói dữ liệu tải về bị thiếu tệp hoặc không hợp lệ."
    DataUpdateFailureReason.ACTIVATION_FAILED ->
        "Không thể lưu bộ dữ liệu xe buýt vào thiết bị."
}
