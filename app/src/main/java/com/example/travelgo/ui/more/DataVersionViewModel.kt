package com.example.travelgo.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.model.DatasetManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DataVersionUiState {
    data object Loading : DataVersionUiState
    data object Empty : DataVersionUiState
    data object Error : DataVersionUiState
    data class Success(val manifest: DatasetManifest) : DataVersionUiState
}

class DataVersionViewModel(private val repository: DataRepository) : ViewModel() {
    private val mutableState = MutableStateFlow<DataVersionUiState>(DataVersionUiState.Loading)
    val state = mutableState.asStateFlow()
    private var loading: Job? = null

    init {
        retry()
    }

    fun retry() {
        if (loading?.isActive == true) return
        loading = viewModelScope.launch {
            mutableState.value = DataVersionUiState.Loading
            try {
                val data = repository.loadBaseline()
                mutableState.value = if (data.routes.isEmpty()) DataVersionUiState.Empty
                    else DataVersionUiState.Success(data.manifest)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = DataVersionUiState.Error
            }
        }
    }
}
