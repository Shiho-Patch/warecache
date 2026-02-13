// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.ContainerWithSensors
import com.slanttech.warecache.data.model.PartSearchResult
import com.slanttech.warecache.data.model.QrScanResult
import com.slanttech.warecache.data.model.WcPart
import com.slanttech.warecache.data.model.WcSensor
import com.slanttech.warecache.scanner.BarcodeAnalyzer
import com.slanttech.warecache.ui.scan.QrCodeParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AssignMode { SEARCH, BROWSE }

data class InventoryUiState(
    val isLoading: Boolean = true,
    val containers: List<ContainerWithSensors> = emptyList(),
    val expandedContainerIpn: Long? = null,
    val assignDialogSensor: WcSensor? = null,
    val assignMode: AssignMode = AssignMode.SEARCH,
    val assignSearchQuery: String = "",
    val assignSearchResults: List<PartSearchResult> = emptyList(),
    val assignBrowsePartType: String? = null,
    val assignBrowseParts: List<WcPart> = emptyList(),
    val availablePartTypes: List<String> = emptyList(),
    val selectedPart: WcPart? = null,
    val assignQuantity: String = "1",
    val isAssigning: Boolean = false,
    val isSearchingParts: Boolean = false,
    val isLoadingBrowse: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val isRefreshing: Boolean = false
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val repository: WcRepository,
    val barcodeAnalyzer: BarcodeAnalyzer
) : ViewModel() {

    private val _uiState = MutableStateFlow(InventoryUiState())
    val uiState: StateFlow<InventoryUiState> = _uiState.asStateFlow()

    init {
        loadInventory()
    }

    fun loadInventory() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val containers = repository.getContainersWithSensors()
                val partTypes = repository.getPartTypeNames()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        containers = containers,
                        availablePartTypes = partTypes
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Failed to load inventory: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleContainer(ipn: Long) {
        _uiState.update {
            it.copy(
                expandedContainerIpn = if (it.expandedContainerIpn == ipn) null else ipn
            )
        }
    }

    fun openAssignDialog(sensor: WcSensor) {
        _uiState.update {
            it.copy(
                assignDialogSensor = sensor,
                assignMode = AssignMode.SEARCH,
                assignSearchQuery = "",
                assignSearchResults = emptyList(),
                assignBrowsePartType = null,
                assignBrowseParts = emptyList(),
                selectedPart = null,
                assignQuantity = "1"
            )
        }
    }

    fun dismissAssignDialog() {
        _uiState.update {
            it.copy(
                assignDialogSensor = null,
                assignSearchQuery = "",
                assignSearchResults = emptyList(),
                assignBrowsePartType = null,
                assignBrowseParts = emptyList(),
                selectedPart = null,
                assignQuantity = "1"
            )
        }
    }

    fun setAssignMode(mode: AssignMode) {
        _uiState.update {
            it.copy(
                assignMode = mode,
                selectedPart = null
            )
        }
    }

    fun updateAssignSearch(query: String) {
        _uiState.update { it.copy(assignSearchQuery = query) }
    }

    fun searchPartsForAssign() {
        val query = _uiState.value.assignSearchQuery
        if (query.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingParts = true) }
            try {
                val results = repository.searchPartsByMpnWithSensors(
                    partType = null,
                    query = query
                )
                _uiState.update {
                    it.copy(
                        isSearchingParts = false,
                        assignSearchResults = results
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearchingParts = false,
                        errorMessage = "Search failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun onBarcodeScanResult(rawValue: String) {
        val parsed = QrCodeParser.parse(rawValue)
        val searchQuery = QrCodeParser.getSearchQuery(parsed)

        // Extract quantity from structured 2D barcodes if available
        val scannedQuantity = (parsed as? QrScanResult.Structured)
            ?.fields?.quantity?.toString()

        _uiState.update {
            it.copy(
                assignMode = AssignMode.SEARCH,
                assignSearchQuery = searchQuery,
                assignQuantity = scannedQuantity ?: it.assignQuantity,
                selectedPart = null,
                assignSearchResults = emptyList()
            )
        }

        // Auto-trigger search with the scanned query
        searchPartsForAssign()
    }

    fun selectBrowsePartType(type: String) {
        _uiState.update {
            it.copy(
                assignBrowsePartType = type,
                isLoadingBrowse = true,
                selectedPart = null
            )
        }
        viewModelScope.launch {
            try {
                val parts = repository.getAllPartsForType(type)
                _uiState.update {
                    it.copy(
                        isLoadingBrowse = false,
                        assignBrowseParts = parts
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingBrowse = false,
                        errorMessage = "Failed to load parts: ${e.message}"
                    )
                }
            }
        }
    }

    fun selectPartForAssign(part: WcPart) {
        _uiState.update { it.copy(selectedPart = part) }
    }

    fun updateAssignQuantity(qty: String) {
        _uiState.update { it.copy(assignQuantity = qty) }
    }

    fun confirmAssignment() {
        val state = _uiState.value
        val sensor = state.assignDialogSensor ?: return
        val part = state.selectedPart ?: return
        val quantity = state.assignQuantity.toLongOrNull() ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isAssigning = true) }
            try {
                val success = repository.registerPartToSensor(
                    serial = sensor.serial,
                    partType = part.partType,
                    partIpn = part.ipn,
                    quantity = quantity
                )
                if (success) {
                    _uiState.update {
                        it.copy(
                            isAssigning = false,
                            assignDialogSensor = null,
                            successMessage = "Part assigned to sensor ${sensor.serial}"
                        )
                    }
                    refresh()
                } else {
                    _uiState.update {
                        it.copy(
                            isAssigning = false,
                            errorMessage = "Failed to assign part"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAssigning = false,
                        errorMessage = "Assignment failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun resetSensor(serial: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAssigning = true) }
            try {
                val success = repository.resetSensor(serial)
                if (success) {
                    _uiState.update {
                        it.copy(
                            isAssigning = false,
                            successMessage = "Sensor $serial reset"
                        )
                    }
                    refresh()
                } else {
                    _uiState.update {
                        it.copy(
                            isAssigning = false,
                            errorMessage = "Failed to reset sensor"
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAssigning = false,
                        errorMessage = "Reset failed: ${e.message}"
                    )
                }
            }
        }
    }

    /** Sync from server if needed, then reload local data.
     *  @param showIndicator true for user-initiated pull-to-refresh (shows spinner),
     *                       false for silent background sync (tab switch, etc.) */
    fun syncAndReload(showIndicator: Boolean = true) {
        viewModelScope.launch {
            if (showIndicator) _uiState.update { it.copy(isRefreshing = true) }
            try {
                repository.syncIfNeeded()
                val containers = repository.getContainersWithSensors()
                val partTypes = repository.getPartTypeNames()
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        containers = containers,
                        availablePartTypes = partTypes
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        errorMessage = if (showIndicator) "Refresh failed: ${e.message}" else null
                    )
                }
            }
        }
    }

    fun refresh() {
        loadInventory()
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearSuccess() {
        _uiState.update { it.copy(successMessage = null) }
    }
}
