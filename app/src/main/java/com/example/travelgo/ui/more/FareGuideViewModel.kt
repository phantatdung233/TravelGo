package com.example.travelgo.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FareGuideSummary
import com.example.travelgo.domain.summarizeFareGuide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface FareGuideUiState {
    data object Loading : FareGuideUiState
    data object Empty : FareGuideUiState
    data object Error : FareGuideUiState
    data class Success(val summary: FareGuideSummary) : FareGuideUiState
}

class FareGuideViewModel(
    private val repository: DataRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow<FareGuideUiState>(FareGuideUiState.Loading)
    val state = mutableState.asStateFlow()

    init {
        retry()
    }

    fun retry() {
        mutableState.value = FareGuideUiState.Loading
        viewModelScope.launch {
            try {
                val data = repository.loadBaseline()
                mutableState.value = if (data.routes.isEmpty()) {
                    FareGuideUiState.Empty
                } else {
                    FareGuideUiState.Success(summarizeFareGuide(data.routes))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.value = FareGuideUiState.Error
            }
        }
    }
}
