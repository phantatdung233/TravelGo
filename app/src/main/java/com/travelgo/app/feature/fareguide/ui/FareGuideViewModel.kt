package com.travelgo.app.feature.fareguide.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.feature.fareguide.domain.FareGuideSummary
import com.travelgo.app.feature.fareguide.domain.summarizeFareGuide
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface FareGuideUiState {
    data object Loading : FareGuideUiState
    data object Empty : FareGuideUiState
    data object Error : FareGuideUiState
    data class Success(val summary: FareGuideSummary) : FareGuideUiState
}

@HiltViewModel
class FareGuideViewModel @Inject constructor(
    private val dataRepository: DataRepository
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
                val data = dataRepository.loadBaseline()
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
