package com.supperpos.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.supperpos.app.R
import com.supperpos.app.navigation.MORE_ROUTE
import com.supperpos.app.navigation.SecondaryDestination
import com.supperpos.app.navigation.TopLevelDestination
import com.supperpos.core.designsystem.component.SyncStatusBadge
import com.supperpos.core.model.SyncConnectionState
import com.supperpos.feature.auth.AUTH_ROUTE
import com.supperpos.feature.auth.AuthScreen
import com.supperpos.feature.customers.CUSTOMERS_ROUTE
import com.supperpos.feature.customers.CustomersScreen
import com.supperpos.feature.dashboard.DASHBOARD_ROUTE
import com.supperpos.feature.dashboard.DashboardScreen
import com.supperpos.feature.expenses.EXPENSES_ROUTE
import com.supperpos.feature.expenses.ExpensesScreen
import com.supperpos.feature.inventory.INVENTORY_ROUTE
import com.supperpos.feature.inventory.InventoryScreen
import com.supperpos.feature.onboarding.ONBOARDING_ROUTE
import com.supperpos.feature.onboarding.OnboardingScreen
import com.supperpos.feature.products.PRODUCTS_ROUTE
import com.supperpos.feature.products.ProductsScreen
import com.supperpos.feature.purchases.PURCHASES_ROUTE
import com.supperpos.feature.purchases.PurchasesScreen
import com.supperpos.feature.reports.REPORTS_ROUTE
import com.supperpos.feature.reports.ReportsScreen
import com.supperpos.feature.restaurant.RESTAURANT_ROUTE
import com.supperpos.feature.restaurant.RestaurantScreen
import com.supperpos.feature.sales.SALES_ROUTE
import com.supperpos.feature.sales.SalesScreen
import com.supperpos.feature.settings.SETTINGS_ROUTE
import com.supperpos.feature.settings.SettingsScreen
import com.supperpos.feature.staff.STAFF_ROUTE
import com.supperpos.feature.staff.StaffScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupperPosAppShell(
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    SyncStatusBadge(
                        state = SyncConnectionState.OFFLINE,
                        pendingCount = 0,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (!useNavRail) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == destination.route
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTopLevel(navController, destination.route) },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = stringResource(destination.labelRes)
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavRail) {
                SupperPosNavRail(
                    currentRoute = currentDestination?.route,
                    onNavigate = { route -> navigateToTopLevel(navController, route) }
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                SupperPosNavHost(navController = navController)
            }
        }
    }
}

@Composable
private fun SupperPosNavRail(currentRoute: String?, onNavigate: (String) -> Unit) {
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
    ) {
        TopLevelDestination.entries
            .filter { it != TopLevelDestination.MORE }
            .forEach { destination ->
                NavigationRailItem(
                    selected = currentRoute == destination.route,
                    onClick = { onNavigate(destination.route) },
                    icon = {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = stringResource(destination.labelRes)
                        )
                    },
                    label = { Text(stringResource(destination.labelRes)) }
                )
            }
        SecondaryDestination.entries.forEach { destination ->
            NavigationRailItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination.route) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = stringResource(destination.labelRes)
                    )
                },
                label = { Text(stringResource(destination.labelRes)) }
            )
        }
    }
}

@Composable
private fun SupperPosNavHost(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = SALES_ROUTE
    ) {
        composable(SALES_ROUTE) { SalesScreen() }
        composable(PRODUCTS_ROUTE) { ProductsScreen() }
        composable(REPORTS_ROUTE) { ReportsScreen() }
        composable(MORE_ROUTE) {
            MoreHubScreen(
                onNavigate = { route -> navigateToTopLevel(navController, route) }
            )
        }
        composable(DASHBOARD_ROUTE) { DashboardScreen() }
        composable(INVENTORY_ROUTE) { InventoryScreen() }
        composable(PURCHASES_ROUTE) { PurchasesScreen() }
        composable(CUSTOMERS_ROUTE) { CustomersScreen() }
        composable(EXPENSES_ROUTE) { ExpensesScreen() }
        composable(STAFF_ROUTE) { StaffScreen() }
        composable(SETTINGS_ROUTE) { SettingsScreen() }
        composable(RESTAURANT_ROUTE) { RestaurantScreen() }
        composable(AUTH_ROUTE) { AuthScreen() }
        composable(ONBOARDING_ROUTE) { OnboardingScreen() }
    }
}

private fun navigateToTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
