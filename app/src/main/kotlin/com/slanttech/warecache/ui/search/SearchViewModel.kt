package com.slanttech.warecache.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.PartSearchResult
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val isSearching: Boolean = false,
    val searchResults: List<PartSearchResult> = emptyList(),
    val hasSearched: Boolean = false,
    val errorMessage: String? = null,
    val isLoadingPartTypes: Boolean = false
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: WcRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        loadPartTypes()
    }

    private fun loadPartTypes() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPartTypes = true) }
            try {
                val types = repository.getPartTypeNames()
                _uiState.update {
                    it.copy(
                        availablePartTypes = types,
                        filteredPartTypes = types,
                        isLoadingPartTypes = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingPartTypes = false,
                        errorMessage = "Failed to load part types: ${e.message}"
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
            it.copy(
                selectedPartType = partType,
                partTypeQuery = partType,
                hasSearched = false,
                searchResults = emptyList()
            )
        }
    }

    fun clearPartType() {
        _uiState.update {
            it.copy(
                selectedPartType = null,
                partTypeQuery = "",
                filteredPartTypes = it.availablePartTypes,
                hasSearched = false,
                searchResults = emptyList()
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun search() {
        val state = _uiState.value
        val partType = state.selectedPartType
        if (state.searchQuery.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a search query") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            try {
                val results = repository.searchPartsByMpnWithSensors(
                    partType = partType,
                    query = state.searchQuery
                )
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = results,
                        hasSearched = true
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

    fun clearSearch() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchResults = emptyList(),
                hasSearched = false,
                errorMessage = null
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
