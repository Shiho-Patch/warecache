// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.ui.theme.ThemeMode
import com.slanttech.warecache.ui.theme.ThemePreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class SettingsUiState(
    val isTokenExpired: Boolean = false,
    val lastCheckedTime: String = "Never",
    val lastUpdatedTime: String = "Never",
    val syncNeeded: Boolean = false,
    val cacheStatus: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val isLoading: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val isRefreshing: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: WcRepository,
    private val themePreferenceManager: ThemePreferenceManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        refreshStatus()
        viewModelScope.launch {
            repository.lastCheckedEpoch.collect { epoch ->
                if (epoch > 0) {
                    _uiState.update { it.copy(lastCheckedTime = formatTimestamp(epoch)) }
                }
            }
        }
        viewModelScope.launch {
            repository.lastUpdatedEpoch.collect { epoch ->
                if (epoch > 0) {
                    _uiState.update { it.copy(lastUpdatedTime = formatTimestamp(epoch)) }
                }
            }
        }
        viewModelScope.launch {
            themePreferenceManager.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
    }

    fun refreshStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val expired = repository.isTokenExpired()
                val syncNeeded = repository.checkSyncNeeded()
                val status = repository.getCacheStatus()

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isTokenExpired = expired,
                        syncNeeded = syncNeeded,
                        cacheStatus = status
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Failed to load status: ${e.message}"
                    )
                }
            }
        }
    }

    /** Sync from server if needed, then refresh status display. */
    /** @param showIndicator true for user-initiated pull-to-refresh, false for silent auto-sync. */
    fun syncAndRefresh(showIndicator: Boolean = true) {
        viewModelScope.launch {
            if (showIndicator) _uiState.update { it.copy(isRefreshing = true) }
            try {
                repository.syncIfNeeded()
            } catch (_: Exception) {
                // Quiet failure
            }
            // Refresh status regardless of sync outcome
            try {
                val expired = repository.isTokenExpired()
                val syncNeeded = repository.checkSyncNeeded()
                val status = repository.getCacheStatus()
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        isTokenExpired = expired,
                        syncNeeded = syncNeeded,
                        cacheStatus = status
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        themePreferenceManager.setThemeMode(mode)
    }

    fun logout() {
        viewModelScope.launch {
            try {
                repository.destroy()
            } catch (_: Exception) {
                // Best-effort cleanup
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearSuccess() {
        _uiState.update { it.copy(successMessage = null) }
    }

    private fun formatTimestamp(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return "Never"
        val date = Date(epochSeconds * 1000L)
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return formatter.format(date)
    }

    /** Token status text. Server controls JWT expiry — client only knows expired/active. */
    fun formatTokenStatus(): String =
        if (_uiState.value.isTokenExpired) "Expired" else "Active"
}
