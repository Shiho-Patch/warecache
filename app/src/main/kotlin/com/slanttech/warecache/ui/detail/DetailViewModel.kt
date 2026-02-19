// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.PartLocation
import com.slanttech.warecache.data.model.WcPart
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailUiState(
    val isLoading: Boolean = true,
    val part: WcPart? = null,
    val partLocation: PartLocation? = null,
    val errorMessage: String? = null,
    val selectedDistributorIndex: Int = 0
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val repository: WcRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    fun loadPart(partType: String, ipn: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            try {
                val results = repository.getAllPartsForType(partType)
                val part = results.find { it.ipn == ipn }

                if (part == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Part not found (IPN: $ipn)"
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(part = part) }

                val location = repository.getPartWithLocations(partType, ipn, part)

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        part = part,
                        partLocation = location
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Failed to load part: ${e.message}"
                    )
                }
            }
        }
    }

    fun selectDistributor(index: Int) {
        _uiState.update { it.copy(selectedDistributorIndex = index) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
