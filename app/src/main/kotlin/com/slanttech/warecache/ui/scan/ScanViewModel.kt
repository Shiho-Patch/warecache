// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.PartSearchResult
import com.slanttech.warecache.data.model.QrScanResult
import com.slanttech.warecache.data.model.WcPart
import com.slanttech.warecache.scanner.BarcodeAnalyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScanUiState(
    val isCameraActive: Boolean = true,
    val lastScanResult: QrScanResult? = null,
    val distributorName: String = "",
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchResults: List<PartSearchResult> = emptyList(),
    val selectedPartType: String? = null,
    val availablePartTypes: List<String> = emptyList(),
    val errorMessage: String? = null,
    val showResults: Boolean = false
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repository: WcRepository,
    val barcodeAnalyzer: BarcodeAnalyzer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    init {
        loadPartTypes()
    }

    private fun loadPartTypes() {
        viewModelScope.launch {
            try {
                val types = repository.getPartTypeNames()
                _uiState.update { it.copy(availablePartTypes = types) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = "Failed to load part types: ${e.message}")
                }
            }
        }
    }

    fun onBarcodeScanned(rawValue: String) {
        val result = QrCodeParser.parse(rawValue)
        val distName = QrCodeParser.getDistributorDisplayName(result)
        val query = QrCodeParser.getSearchQuery(result)

        _uiState.update {
            it.copy(
                isCameraActive = false,
                lastScanResult = result,
                distributorName = distName,
                searchQuery = query,
                showResults = false,
                searchResults = emptyList(),
                errorMessage = null
            )
        }
    }

    fun updateSelectedPartType(partType: String) {
        _uiState.update { it.copy(selectedPartType = partType.ifBlank { null }) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun search() {
        val state = _uiState.value
        if (state.searchQuery.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a search query") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }

            try {
                // Sync latest data from server before searching
                repository.syncIfNeeded()

                val results = repository.searchPartsByMpnWithSensors(
                    partType = state.selectedPartType,
                    query = state.searchQuery
                )
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = results,
                        showResults = true,
                        errorMessage = if (results.isEmpty()) "No parts found" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = "Search failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun resumeCamera() {
        _uiState.update {
            it.copy(
                isCameraActive = true,
                lastScanResult = null,
                searchQuery = "",
                distributorName = "",
                showResults = false,
                searchResults = emptyList(),
                errorMessage = null
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
