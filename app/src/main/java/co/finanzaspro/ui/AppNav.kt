package co.finanzaspro.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import co.finanzaspro.AppViewModel

private data class Tab(val route: String, val emoji: String, val label: String)

private val tabs = listOf(
    Tab("home", "🏠", "Inicio"),
    Tab("tx", "📒", "Movimientos"),
    Tab("budgets", "🎚️", "Presupuestos"),
    Tab("goals", "🎯", "Metas"),
    Tab("more", "⋯", "Más"),
)

@Composable
fun AppRoot(vm: AppViewModel, biometricAvailable: Boolean) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Text(tab.emoji) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (route == "home" || route == "tx") {
                FloatingActionButton(onClick = { nav.navigate("form/0") }) {
                    Icon(Icons.Default.Add, contentDescription = "Registrar movimiento")
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm, onSeeBudgets = { nav.navigate("budgets") }, onEdit = { nav.navigate("form/$it") }) }
            composable("tx") { TransactionsScreen(vm, snackbar, onEdit = { nav.navigate("form/$it") }) }
            composable("budgets") { BudgetsScreen(vm) }
            composable("goals") { GoalsScreen(vm) }
            composable("more") { MoreScreen(onNavigate = { nav.navigate(it) }) }
            composable("form/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                TxFormScreen(vm, e.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
            }
            composable("reports") { ReportsScreen(vm) { nav.popBackStack() } }
            composable("assistant") { AssistantScreen(vm) { nav.popBackStack() } }
            composable("accounts") { AccountsScreen(vm) { nav.popBackStack() } }
            composable("categories") { CategoriesScreen(vm) { nav.popBackStack() } }
            composable("recurring") { RecurringScreen(vm) { nav.popBackStack() } }
            composable("security") { SecurityScreen(vm.settings, biometricAvailable) { nav.popBackStack() } }
            composable("backup") { BackupScreen(vm) { nav.popBackStack() } }
        }
    }
}
