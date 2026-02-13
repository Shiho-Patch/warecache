// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.login

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.data.model.ServerConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val serverUrl: String = "",
    val port: String = "443",
    val useHttps: Boolean = true,
    val apiVersion: String = "v1",
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isLoggedIn: Boolean = false,
    val serverReachable: Boolean? = null,
    val checkingServer: Boolean = false,
    val isCheckingSession: Boolean = true
)

private object PrefKeys {
    const val SERVER_URL = "server_url"
    const val PORT = "server_port"
    const val USE_HTTPS = "use_https"
    const val API_VERSION = "api_version"
    const val USERNAME = "username"
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: WcRepository,
    private val prefs: SharedPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        loadSavedCredentials()
        tryRestoreSession()
    }

    private fun loadSavedCredentials() {
        val savedUrl = prefs.getString(PrefKeys.SERVER_URL, "") ?: ""
        val savedPort = prefs.getString(PrefKeys.PORT, "443") ?: "443"
        val savedHttps = prefs.getBoolean(PrefKeys.USE_HTTPS, true)
        val savedVersion = prefs.getString(PrefKeys.API_VERSION, "v1") ?: "v1"
        val savedUsername = prefs.getString(PrefKeys.USERNAME, "") ?: ""

        _uiState.update {
            it.copy(
                serverUrl = savedUrl,
                port = savedPort,
                useHttps = savedHttps,
                apiVersion = savedVersion,
                username = savedUsername
            )
        }
    }

    /**
     * Attempt to restore a previous session from the on-disk cache.
     * Uses cache_get_status (the Rust AtomicBool) to check if the
     * loaded cache already has a valid login — avoids a network round-trip.
     */
    private fun tryRestoreSession() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) {
            _uiState.update { it.copy(isCheckingSession = false) }
            return
        }

        viewModelScope.launch {
            try {
                val config = buildConfig()

                // Create the native cache structure so we can load into it
                if (!repository.isInitialized) {
                    val created = repository.createCache(config)
                    if (!created) {
                        _uiState.update { it.copy(isCheckingSession = false) }
                        return@launch
                    }
                }

                // Load persisted cache from disk
                val loaded = repository.loadCacheFromDisk()
                if (!loaded) {
                    _uiState.update { it.copy(isCheckingSession = false) }
                    return@launch
                }

                // Check the logged_in flag restored from disk
                val loggedIn = repository.getCacheStatus()
                if (!loggedIn) {
                    _uiState.update { it.copy(isCheckingSession = false) }
                    return@launch
                }

                // Token present — check it hasn't expired
                val expired = repository.isTokenExpired()
                if (expired) {
                    _uiState.update { it.copy(isCheckingSession = false) }
                    return@launch
                }

                // Valid session — go straight to main

                _uiState.update {
                    it.copy(isCheckingSession = false, isLoggedIn = true)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isCheckingSession = false) }
            }
        }
    }

    private fun saveCredentials() {
        val state = _uiState.value
        prefs.edit()
            .putString(PrefKeys.SERVER_URL, state.serverUrl)
            .putString(PrefKeys.PORT, state.port)
            .putBoolean(PrefKeys.USE_HTTPS, state.useHttps)
            .putString(PrefKeys.API_VERSION, state.apiVersion)
            .putString(PrefKeys.USERNAME, state.username)
            .apply()
    }

    fun updateServerUrl(url: String) {
        _uiState.update { it.copy(serverUrl = url, serverReachable = null) }
    }

    fun updatePort(port: String) {
        _uiState.update { it.copy(port = port, serverReachable = null) }
    }

    fun updateUseHttps(useHttps: Boolean) {
        _uiState.update { it.copy(useHttps = useHttps, serverReachable = null) }
    }

    fun updateApiVersion(version: String) {
        _uiState.update { it.copy(apiVersion = version, serverReachable = null) }
    }

    fun updateUsername(username: String) {
        _uiState.update { it.copy(username = username) }
    }

    fun updatePassword(password: String) {
        _uiState.update { it.copy(password = password) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun checkServer() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Server URL is required") }
            return
        }

        val portNum = state.port.toIntOrNull()
        if (portNum == null || portNum !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Invalid port number") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(checkingServer = true, errorMessage = null) }

            try {
                val config = buildConfig()
                val reachable = repository.checkServer(config)
                _uiState.update {
                    it.copy(
                        checkingServer = false,
                        serverReachable = reachable,
                        errorMessage = if (!reachable) "Server is not reachable" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        checkingServer = false,
                        serverReachable = false,
                        errorMessage = "Connection error: ${e.message}"
                    )
                }
            }
        }
    }

    fun login() {
        val state = _uiState.value
        if (state.serverUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Server URL is required") }
            return
        }
        if (state.username.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Username is required") }
            return
        }
        if (state.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Password is required") }
            return
        }

        val portNum = state.port.toIntOrNull()
        if (portNum == null || portNum !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Invalid port number") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            try {
                val config = buildConfig()

                // Step 1: create cache structure (no network)
                if (!repository.isInitialized) {
                    val created = repository.createCache(config)
                    if (!created) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Failed to create cache"
                            )
                        }
                        return@launch
                    }
                }

                // Step 2: authenticate (server controls JWT expiry)
                val loginOk = repository.login(state.username, state.password)
                if (!loginOk) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Login failed. Check credentials."
                        )
                    }
                    return@launch
                }

                // Step 3: sync remote data (requires token from login)
                val initOk = repository.initCache()
                if (!initOk) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Failed to sync cache from server"
                        )
                    }
                    return@launch
                }

                saveCredentials()
                repository.updateLocal()
                repository.saveCacheToDisk()

                _uiState.update {
                    it.copy(isLoading = false, isLoggedIn = true)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Login error: ${e.message}"
                    )
                }
            }
        }
    }

    private fun buildConfig(): ServerConfig {
        val state = _uiState.value
        return ServerConfig(
            https = state.useHttps,
            baseUrl = state.serverUrl,
            port = state.port.toIntOrNull() ?: 443,
            version = state.apiVersion
        )
    }
}
