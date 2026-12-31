package com.travelgo.app.feature.dataupdate.ui

import com.travelgo.app.core.domain.ServerEndpointStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

internal class DebugServerEndpointController(
    private val store: ServerEndpointStore,
    private val scope: CoroutineScope,
    private val isDebugBuild: Boolean
) {
    private val mutableState = MutableStateFlow(
        DebugServerEndpointUiState(
            currentBaseUrl = store.defaultBaseUrl(),
            defaultBaseUrl = store.defaultBaseUrl()
        )
    )
    val state: StateFlow<DebugServerEndpointUiState> = mutableState.asStateFlow()

    init {
        scope.launch {
            store.observeBaseUrl().collect { baseUrl ->
                mutableState.update { it.copy(currentBaseUrl = baseUrl) }
            }
        }
    }

    fun save(
        rawUrl: String,
        onSaved: ((updatedBaseUrl: String) -> Unit)? = null
    ) {
        if (!isDebugBuild) return
        scope.launch {
            try {
                store.saveOverrideBaseUrl(rawUrl.trim().ifBlank { null })
                val updated = store.readBaseUrl()
                mutableState.update {
                    it.copy(
                        currentBaseUrl = updated,
                        errorMessage = null,
                        savedMessage = "Đã lưu địa chỉ máy chủ"
                    )
                }
                onSaved?.invoke(updated)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IllegalArgumentException) {
                mutableState.update {
                    it.copy(
                        errorMessage = error.message
                            ?: "Địa chỉ máy chủ không hợp lệ (cần bắt đầu bằng http:// hoặc https://)",
                        savedMessage = null
                    )
                }
            } catch (_: IOException) {
                mutableState.update {
                    it.copy(
                        errorMessage = "Không thể lưu địa chỉ máy chủ vào bộ nhớ thiết bị",
                        savedMessage = null
                    )
                }
            }
        }
    }

    fun reset(
        onReset: ((updatedBaseUrl: String) -> Unit)? = null
    ) {
        if (!isDebugBuild) return
        scope.launch {
            try {
                store.saveOverrideBaseUrl(null)
                val updated = store.readBaseUrl()
                mutableState.update {
                    it.copy(
                        currentBaseUrl = updated,
                        errorMessage = null,
                        savedMessage = "Đã đặt lại địa chỉ mặc định"
                    )
                }
                onReset?.invoke(updated)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                mutableState.update {
                    it.copy(
                        errorMessage = "Không thể đặt lại địa chỉ máy chủ mặc định",
                        savedMessage = null
                    )
                }
            }
        }
    }

    fun clearError() {
        mutableState.update { it.copy(errorMessage = null) }
    }
}
