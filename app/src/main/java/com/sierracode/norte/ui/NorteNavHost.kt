package com.sierracode.norte.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sierracode.norte.R
import com.sierracode.norte.feature.dashboard.DashboardScreen
import com.sierracode.norte.feature.debts.DebtsScreen
import com.sierracode.norte.feature.documents.DocumentDetailScreen
import com.sierracode.norte.feature.documents.DocumentsListScreen
import com.sierracode.norte.feature.documents.DocumentFormScreen
import com.sierracode.norte.feature.documents.ScannerDocumentScreen
import com.sierracode.norte.feature.expenses.AddEditExpenseScreen
import com.sierracode.norte.feature.expenses.ExpensesScreen
import com.sierracode.norte.feature.goals.AddEditGoalScreen
import com.sierracode.norte.feature.goals.GoalDetailScreen
import com.sierracode.norte.feature.goals.GoalsScreen
import com.sierracode.norte.feature.incomes.AddEditIncomeScreen
import com.sierracode.norte.feature.incomes.IncomesScreen
import com.sierracode.norte.feature.salaries.AddEditSalaryScreen
import com.sierracode.norte.feature.salaries.SalariesScreen
import com.sierracode.norte.feature.settings.SettingsScreen
import com.sierracode.norte.feature.statistics.StatisticsScreen

sealed class Route(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    data object Dashboard : Route("dashboard", R.string.nav_dashboard, Icons.Filled.Home)
    data object Documents : Route("documents", R.string.nav_documents, Icons.Filled.Description)
    data object Expenses : Route("expenses", R.string.nav_expenses, Icons.Filled.Payments)
    data object Goals : Route("goals", R.string.nav_goals, Icons.Filled.Flag)
    data object Debts : Route("debts", R.string.nav_debts, Icons.Filled.AccountBalance)
    data object Settings : Route("settings", R.string.nav_settings, Icons.Filled.Settings)
    data object Statistics : Route("statistics", R.string.nav_statistics, Icons.Filled.BarChart)
}

private val bottomItems = listOf(
    Route.Dashboard, Route.Documents, Route.Expenses, Route.Goals, Route.Debts
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NorteNavHost(
    pendingDocumentIds: List<String>? = null,
    onDeepLinkHandled: () -> Unit = {},
    pendingSalaryId: String? = null,
    onSalaryDeepLinkHandled: () -> Unit = {}
) {
    val nav = rememberNavController()
    LaunchedEffect(pendingDocumentIds) {
        val ids = pendingDocumentIds ?: return@LaunchedEffect
        if (ids.size == 1) {
            nav.navigate("document/${ids.first()}")
        } else {
            nav.navigate(Route.Documents.route) { launchSingleTop = true }
        }
        onDeepLinkHandled()
    }
    LaunchedEffect(pendingSalaryId) {
        val salaryId = pendingSalaryId ?: return@LaunchedEffect
        nav.navigate("incomes/add?salaryId=$salaryId") { launchSingleTop = true }
        onSalaryDeepLinkHandled()
    }
    val backstack by nav.currentBackStackEntryAsState()
    val current = backstack?.destination?.route?.substringBefore('?')
    val selectedRoute = when {
        current == Route.Documents.route || current == "scanner" || current?.startsWith("document_form") == true || current?.startsWith("document/") == true -> Route.Documents.route
        current?.startsWith("expenses/") == true -> Route.Expenses.route
        current?.startsWith("goals/") == true -> Route.Goals.route
        else -> current
    }
    val showBottomBar = bottomItems.any { it.route == current }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomItems.forEach { item ->
                        val labelText = stringResource(item.labelRes)
                        NavigationBarItem(
                            selected = selectedRoute == item.route,
                            onClick = {
                                nav.navigate(item.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(labelText) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Route.Dashboard.route,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            composable(Route.Dashboard.route) { DashboardScreen(nav) }
            composable(Route.Documents.route) { DocumentsListScreen(nav) }
            composable(Route.Expenses.route) { ExpensesScreen(nav) }
            composable("expenses/add") { AddEditExpenseScreen(nav) }
            composable(
                route = "expenses/add/{type}",
                arguments = listOf(navArgument("type") { type = NavType.StringType })
            ) { AddEditExpenseScreen(nav) }
            composable(
                route = "expenses/edit/{expenseId}",
                arguments = listOf(navArgument("expenseId") { type = NavType.StringType })
            ) { AddEditExpenseScreen(nav) }
            composable("incomes") { IncomesScreen(nav) }
            composable(
                route = "incomes/add?salaryId={salaryId}",
                arguments = listOf(
                    navArgument("salaryId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { AddEditIncomeScreen(nav) }
            composable(
                route = "incomes/edit/{incomeId}",
                arguments = listOf(navArgument("incomeId") { type = NavType.StringType })
            ) { AddEditIncomeScreen(nav) }
            composable("salaries") { SalariesScreen(nav) }
            composable("salaries/add") { AddEditSalaryScreen(nav) }
            composable(
                route = "salaries/edit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { AddEditSalaryScreen(nav) }
            composable(Route.Goals.route) { GoalsScreen(nav) }
            composable(
                route = "debts?add={add}",
                arguments = listOf(navArgument("add") {
                    type = NavType.BoolType
                    defaultValue = false
                })
            ) { entry ->
                DebtsScreen(nav, openAddDialog = entry.arguments?.getBoolean("add") == true)
            }
            composable(Route.Settings.route) { SettingsScreen(nav) }
            composable(Route.Statistics.route) { StatisticsScreen(nav) }

            composable(
                route = "document/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                DocumentDetailScreen(nav, entry.arguments?.getString("id").orEmpty())
            }
            composable("scanner") { ScannerDocumentScreen(nav) }
            composable("document_form") { DocumentFormScreen(nav) }
            composable(
                route = "document_form/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                DocumentFormScreen(nav, documentId = id)
            }

            // Metas de ahorro
            composable(
                route = "goals/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val goalId = entry.arguments?.getString("id").orEmpty()
                GoalDetailScreen(nav = nav, goalId = goalId)
            }
            composable("goals/create") {
                AddEditGoalScreen(nav = nav, goalId = null)
            }
            composable(
                route = "goals/edit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val goalId = entry.arguments?.getString("id").orEmpty()
                AddEditGoalScreen(nav = nav, goalId = goalId)
            }
        }
    }
}
