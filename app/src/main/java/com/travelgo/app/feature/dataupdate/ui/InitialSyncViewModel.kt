package com.travelgo.app.feature.dataupdate.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.BuildConfig
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.toUserMessage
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
    serverEndpointStore: ServerEndpointStore,
    isDebugBuild: Boolean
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

    private val endpointController = DebugServerEndpointController(
        store = serverEndpointStore,
        scope = viewModelScope,
        isDebugBuild = isDebugBuild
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
            endpointController.state.collect { endpoint ->
                mutableState.update {
                    it.copy(
                        serverBaseUrl = endpoint.currentBaseUrl,
                        defaultServerBaseUrl = endpoint.defaultBaseUrl,
                        serverUrlError = endpoint.errorMessage
                    )
                }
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
        endpointController.save(url) {
            restartSync()
        }
    }

    fun resetServerUrl() {
        endpointController.reset {
            restartSync()
        }
    }

    private fun restartSync() {
        syncJob?.cancel()
        syncJob = null
        syncNow()
    }

    private fun syncNow() {
        if (syncJob?.isActive == true) return
        endpointController.clearError()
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
                    DataUpdateResult.UpToDate,
                    DataUpdateResult.Throttled -> {
                        val ready = dataRepository.hasLocalRelease()
                        mutableState.update {
                            if (ready) {
                                it.copy(status = InitialSyncStatus.Ready)
                            } else {
                                it.copy(
                                    status = InitialSyncStatus.Failed(
                                        reason = DataUpdateFailureReason.INVALID_METADATA,
                                        message = DataUpdateFailureReason.INVALID_METADATA.toUserMessage()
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
                            result.reason.toUserMessage()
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
                            message = DataUpdateFailureReason.NETWORK_OR_TIMEOUT.toUserMessage()
                        )
                    )
                }
            }
        }
    }
}
