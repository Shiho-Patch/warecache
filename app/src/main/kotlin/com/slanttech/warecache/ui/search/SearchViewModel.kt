// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.PartSearchResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val selectedPartType: String? = null,
    val availablePartTypes: List<String> = emptyList(),
    val filteredPartTypes: List<String> = emptyList(),
    val partTypeQuery: String = "",
    val searchQuery: String = "",
    val allParts: List<PartSearchResult> = emptyList(),
    val displayedParts: List<PartSearchResult> = emptyList(),
    val isLoadingParts: Boolean = false,
    val errorMessage: String? = null,
    val isLoadingPartTypes: Boolean = false,
    val isRefreshing: Boolean = false
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: WcRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    init {
        // Load local data immediately; LaunchedEffect will sync on screen entry
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPartTypes = true, isLoadingParts = true) }
            try {
                val types = repository.getPartTypeNames()
                val allParts = repository.getAllPartsWithSensors()
                _uiState.update {
                    it.copy(
                        availablePartTypes = types,
                        filteredPartTypes = types,
                        allParts = allParts,
                        displayedParts = allParts,
                        isLoadingPartTypes = false,
                        isLoadingParts = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingPartTypes = false,
                        isLoadingParts = false,
                        errorMessage = "Failed to load parts: ${e.message}"
                    )
                }
            }
        }
    }

    fun updatePartTypeQuery(query: String) {
        _uiState.update { state ->
            val filtered = if (query.isBlank()) {
                state.availablePartTypes
            } else {
                state.availablePartTypes.filter {
                    it.contains(query, ignoreCase = true)
                }
            }
            state.copy(partTypeQuery = query, filteredPartTypes = filtered)
        }
    }

    fun selectPartType(partType: String) {
        _uiState.update {
            it.copy(selectedPartType = partType, partTypeQuery = partType)
        }
        filterParts()
    }

    fun clearPartType() {
        _uiState.update {
            it.copy(
                selectedPartType = null,
                partTypeQuery = "",
                filteredPartTypes = it.availablePartTypes
            )
        }
        filterParts()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        filterParts()
    }

    fun clearSearch() {
        _uiState.update { it.copy(searchQuery = "", errorMessage = null) }
        filterParts()
    }

    private fun filterParts() {
        _uiState.update { state ->
            val filtered = state.allParts.filter { result ->
                val matchesType = state.selectedPartType == null ||
                    result.part.partType == state.selectedPartType
                val matchesQuery = state.searchQuery.isBlank() ||
                    result.part.mpn.contains(state.searchQuery, ignoreCase = true) ||
                    result.part.manufacturer.contains(state.searchQuery, ignoreCase = true)
                matchesType && matchesQuery
            }
            state.copy(displayedParts = filtered)
        }
    }

    /** Sync from server if needed, then reload all parts and part types, re-filter.
     *  Waits for any in-progress load to finish first to avoid concurrent native access.
     *  @param showIndicator true for user-initiated pull-to-refresh, false for silent auto-sync. */
    fun syncAndRefresh(showIndicator: Boolean = true) {
        val previousJob = refreshJob
        refreshJob = viewModelScope.launch {
            // Wait for any prior load/refresh to complete before starting another
            previousJob?.join()

            if (showIndicator) _uiState.update { it.copy(isRefreshing = true) }
            try {
                repository.syncIfNeeded()
                val types = repository.getPartTypeNames()
                val allParts = repository.getAllPartsWithSensors()
                _uiState.update {
                    it.copy(
                        availablePartTypes = types,
                        filteredPartTypes = if (it.partTypeQuery.isBlank()) types
                            else types.filter { t -> t.contains(it.partTypeQuery, ignoreCase = true) },
                        allParts = allParts
                    )
                }
                filterParts()
            } catch (_: Exception) {
                // Quiet failure — background refresh
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
