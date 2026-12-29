package com.example.travelgo.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.SearchHistoryEntry
import com.example.travelgo.domain.SearchHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SearchHistoryUiState {
    data object Loading : SearchHistoryUiState
    data object Empty : SearchHistoryUiState
    data class Error(val message: String) : SearchHistoryUiState
    data class Success(val entries: List<SearchHistoryEntry>) : SearchHistoryUiState
}

class SearchHistoryViewModel(
    private val repository: SearchHistoryRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow<SearchHistoryUiState>(SearchHistoryUiState.Loading)
    val state = mutableState.asStateFlow()
    private var observeJob: Job? = null

    init {
        observe()
    }

    fun retry() {
        observe()
    }

    private fun observe() {
        observeJob?.cancel()
        mutableState.value = SearchHistoryUiState.Loading
        observeJob = viewModelScope.launch {
            try {
                repository.observeRecent().collect { entries ->
                    mutableState.value = if (entries.isEmpty()) {
                        SearchHistoryUiState.Empty
                    } else {
                        SearchHistoryUiState.Success(entries)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = SearchHistoryUiState.Error("Không đọc được lịch sử tìm đường.")
            }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            try {
                repository.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ trạng thái hiện tại nếu xoá mục thất bại.
            }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            try {
                repository.clearAll()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ trạng thái hiện tại nếu xoá lịch sử thất bại.
            }
        }
    }
}
