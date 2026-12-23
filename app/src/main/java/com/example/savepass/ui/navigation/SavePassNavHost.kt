package com.example.savepass.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.savepass.R
import com.example.savepass.ui.detail.EntryDetailScreen
import com.example.savepass.ui.edit.EntryEditScreen
import com.example.savepass.ui.generator.GeneratorScreen
import com.example.savepass.ui.home.HomeScreen
import com.example.savepass.ui.security.SecurityScreen
import com.example.savepass.ui.settings.SettingsScreen

object Routes {
    const val VAULT = "vault"
    const val GENERATOR = "generator"
    const val SECURITY = "security"
    const val SETTINGS = "settings"
    const val ENTRY_DETAIL = "entry/{entryId}"
    const val ENTRY_EDIT = "edit?entryId={entryId}"
    const val DETAIL_ARG_ID = "entryId"
    const val EDIT_ARG_ID = "entryId"

    fun entryDetail(id: String) = "entry/$id"
    fun entryEdit(id: String?) = if (id == null) "edit" else "edit?entryId=$id"

    val topLevelRoutes = setOf(VAULT, GENERATOR, SECURITY, SETTINGS)
}

private data class TopLevelDestination(
    val route: String,
    val icon: ImageVector,
    val labelRes: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(Routes.VAULT, Icons.Default.Lock, R.string.vault_title),
    TopLevelDestination(Routes.GENERATOR, Icons.Default.AutoFixHigh, R.string.tab_generator),
    TopLevelDestination(Routes.SECURITY, Icons.Default.Shield, R.string.tab_security),
    TopLevelDestination(Routes.SETTINGS, Icons.Default.Settings, R.string.settings_title),
)

/**
 * App graph with the concept-style bottom navigation (Vault / Generator /
 * Security / Settings). Detail and editor screens are pushed on top without
 * the bottom bar.
 */
@Composable
fun SavePassNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in Routes.topLevelRoutes

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.VAULT) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = { navigateToTab(destination.route) },
                            icon = { Icon(imageVector = destination.icon, contentDescription = null) },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.VAULT,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.VAULT) {
                HomeScreen(
                    onOpenEntry = { id -> navController.navigate(Routes.entryDetail(id)) },
                    onAddEntry = { navController.navigate(Routes.entryEdit(null)) },
                    onOpenSettings = { navigateToTab(Routes.SETTINGS) },
                )
            }
            composable(Routes.GENERATOR) {
                GeneratorScreen()
            }
            composable(Routes.SECURITY) {
                SecurityScreen()
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(Routes.ENTRY_DETAIL) { backStackEntry ->
                val id = backStackEntry.arguments?.getString("entryId") ?: return@composable
                EntryDetailScreen(
                    entryId = id,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.entryEdit(id)) },
                )
            }
            composable(
                route = Routes.ENTRY_EDIT,
                arguments = listOf(
                    navArgument("entryId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { backStackEntry ->
                EntryEditScreen(
                    entryId = backStackEntry.arguments?.getString("entryId"),
                    onDone = { navController.popBackStack() },
                )
            }
        }
    }
}
