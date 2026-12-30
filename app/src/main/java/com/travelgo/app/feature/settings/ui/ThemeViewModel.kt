package com.travelgo.app.feature.settings.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.ThemePreferenceRepository
import com.travelgo.app.core.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel(
    private val repository: ThemePreferenceRepository,
    initialMode: ThemeMode
) : ViewModel() {

    @Inject
    constructor(repository: ThemePreferenceRepository) : this(
        repository = repository,
        initialMode = repository.readCachedThemeMode()
    )

    private val mutableThemeMode = MutableStateFlow(initialMode)
    val themeMode = mutableThemeMode.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.observeThemeMode().collect { mode ->
                    mutableThemeMode.value = mode
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableThemeMode.value = ThemeMode.SYSTEM
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        mutableThemeMode.value = mode
        viewModelScope.launch {
            try {
                repository.setThemeMode(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Giữ nguyên giá trị trên UI nếu lưu tạm thất bại.
            }
        }
    }
}
