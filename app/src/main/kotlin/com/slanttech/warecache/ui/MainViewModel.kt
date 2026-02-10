package com.slanttech.warecache.ui

import androidx.lifecycle.ViewModel
import com.slanttech.warecache.data.WcRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    repository: WcRepository
) : ViewModel() {
    val isSyncing: StateFlow<Boolean> = repository.isSyncing
}
