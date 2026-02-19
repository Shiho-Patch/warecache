// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.ui.MainScreen
import com.slanttech.warecache.ui.detail.PartDetailScreen
import com.slanttech.warecache.ui.login.LoginScreen

object Routes {
    const val LOGIN = "login"
    const val MAIN = "main"
    const val PART_DETAIL = "part_detail/{partType}/{ipn}"

    fun partDetail(partType: String, ipn: Long): String =
        "part_detail/$partType/$ipn"
}

@Composable
fun NavGraph(
    repository: WcRepository,
    navController: NavHostController = rememberNavController()
) {
    val sessionExpired by repository.sessionExpired.collectAsStateWithLifecycle()

    LaunchedEffect(sessionExpired) {
        if (sessionExpired) {
            repository.clearSessionExpired()
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.LOGIN
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Routes.MAIN) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.MAIN) {
            MainScreen(
                onNavigateToDetail = { partType, ipn ->
                    navController.navigate(Routes.partDetail(partType, ipn))
                },
                onLogout = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.MAIN) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Routes.PART_DETAIL,
            arguments = listOf(
                navArgument("partType") { type = NavType.StringType },
                navArgument("ipn") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val partType = backStackEntry.arguments?.getString("partType") ?: ""
            val ipn = backStackEntry.arguments?.getLong("ipn") ?: 0L

            PartDetailScreen(
                partType = partType,
                ipn = ipn,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
