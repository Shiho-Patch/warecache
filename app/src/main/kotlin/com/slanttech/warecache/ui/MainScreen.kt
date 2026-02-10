package com.slanttech.warecache.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slanttech.warecache.ui.components.BottomNavBar
import com.slanttech.warecache.ui.components.BottomNavTab
import com.slanttech.warecache.ui.inventory.InventoryScreen
import com.slanttech.warecache.ui.scan.ScanScreen
import com.slanttech.warecache.ui.search.SearchScreen
import com.slanttech.warecache.ui.settings.SettingsScreen

@Composable
fun MainScreen(
    onNavigateToDetail: (partType: String, ipn: Long) -> Unit,
    onLogout: () -> Unit,
    viewModel: MainViewModel = hiltViewModel()
) {
    var currentTab by rememberSaveable { mutableStateOf(BottomNavTab.SCAN) }
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            AnimatedVisibility(
                visible = isSyncing,
                enter = expandVertically(expandFrom = Alignment.Top),
                exit = shrinkVertically(shrinkTowards = Alignment.Top)
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        bottomBar = {
            BottomNavBar(
                currentTab = currentTab,
                onTabSelected = { currentTab = it }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                BottomNavTab.SCAN -> ScanScreen(
                    onNavigateToDetail = onNavigateToDetail
                )
                BottomNavTab.SEARCH -> SearchScreen(
                    onNavigateToDetail = onNavigateToDetail
                )
                BottomNavTab.INVENTORY -> InventoryScreen(
                    onNavigateToDetail = onNavigateToDetail
                )
                BottomNavTab.SETTINGS -> SettingsScreen(
                    onLogout = onLogout
                )
            }
        }
    }
}
