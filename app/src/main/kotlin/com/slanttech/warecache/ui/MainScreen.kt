// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.slanttech.warecache.ui.components.BottomNavBar
import com.slanttech.warecache.ui.components.BottomNavTab
import com.slanttech.warecache.ui.inventory.InventoryScreen
import com.slanttech.warecache.ui.scan.ScanScreen
import com.slanttech.warecache.ui.search.SearchScreen
import com.slanttech.warecache.ui.settings.SettingsScreen

@Composable
fun MainScreen(
    onNavigateToDetail: (partType: String, ipn: Long) -> Unit,
    onLogout: () -> Unit
) {
    var currentTab by rememberSaveable { mutableStateOf(BottomNavTab.SCAN) }

    Scaffold(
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
