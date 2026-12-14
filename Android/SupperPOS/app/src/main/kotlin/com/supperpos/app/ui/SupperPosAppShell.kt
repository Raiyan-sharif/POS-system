package com.supperpos.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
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
import com.supperpos.core.sync.FirstSyncProgress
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

@Composable
fun SupperPosAppShell(
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    branchLabel: String? = null,
    staffLabel: String? = null,
    pendingSyncCount: Int = 0,
    syncConnectionState: SyncConnectionState = SyncConnectionState.OFFLINE,
    firstSyncProgress: FirstSyncProgress? = null,
    onLockClick: (() -> Unit)? = null
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val useNavRail = widthSizeClass != WindowWidthSizeClass.Compact

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SupperPosTopBar(
                branchLabel = branchLabel,
                staffLabel = staffLabel,
                pendingSyncCount = pendingSyncCount,
                syncConnectionState = syncConnectionState,
                onLockClick = onLockClick
            )
        },
        bottomBar = {
            if (!useNavRail) {
                SupperPosBottomBar(
                    isSelected = { route ->
                        currentDestination?.hierarchy?.any { it.route == route } == true
                    },
                    onNavigate = { route -> navigateToTopLevel(navController, route) }
                )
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
                if (firstSyncProgress != null && !firstSyncProgress.masterDataReady) {
                    FirstSyncProgressOverlay(progress = firstSyncProgress)
                }
            }
        }
    }
}

@Composable
private fun FirstSyncProgressOverlay(progress: FirstSyncProgress) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.first_sync_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.first_sync_progress,
                        progress.completedCollections,
                        progress.totalCollections,
                        progress.currentCollection
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                val fraction = if (progress.totalCollections > 0) {
                    progress.completedCollections.toFloat() / progress.totalCollections.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupperPosTopBar(
    branchLabel: String?,
    staffLabel: String?,
    pendingSyncCount: Int,
    syncConnectionState: SyncConnectionState,
    onLockClick: (() -> Unit)?
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge
                )
                if (!branchLabel.isNullOrBlank() || !staffLabel.isNullOrBlank()) {
                    val subtitle = listOfNotNull(branchLabel, staffLabel).joinToString(" · ")
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        actions = {
            SyncStatusBadge(
                state = syncConnectionState,
                pendingCount = pendingSyncCount,
                modifier = Modifier.padding(end = 6.dp)
            )
            if (onLockClick != null) {
                IconButton(onClick = onLockClick) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = stringResource(R.string.action_lock_pos)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
private fun SupperPosBottomBar(isSelected: (String) -> Boolean, onNavigate: (String) -> Unit) {
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = isSelected(destination.route),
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
