package com.example.savepass.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.savepass.ui.detail.EntryDetailScreen
import com.example.savepass.ui.edit.EntryEditScreen
import com.example.savepass.ui.home.HomeScreen
import com.example.savepass.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val DETAIL_ARG_ID = "entryId"
    const val EDIT_ARG_ID = "entryId"
    const val ENTRY_DETAIL = "entry/{entryId}"
    const val ENTRY_EDIT = "edit?entryId={entryId}"
    const val SETTINGS = "settings"

    fun entryDetail(id: String) = "entry/$id"
    fun entryEdit(id: String?) = if (id == null) "edit" else "edit?entryId=$id"
}

@Composable
fun SavePassNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenEntry = { id -> navController.navigate(Routes.entryDetail(id)) },
                onAddEntry = { navController.navigate(Routes.entryEdit(null)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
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
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
