package com.example.travelgo.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.ThemeMode
import com.example.travelgo.domain.ThemePreferenceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ThemeViewModel(
    private val repository: ThemePreferenceRepository,
    initialMode: ThemeMode = ThemeMode.SYSTEM
) : ViewModel() {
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
