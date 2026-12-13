package com.supperpos.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.ui.graphics.vector.ImageVector
import com.supperpos.app.R
import com.supperpos.feature.auth.AUTH_ROUTE
import com.supperpos.feature.customers.CUSTOMERS_ROUTE
import com.supperpos.feature.dashboard.DASHBOARD_ROUTE
import com.supperpos.feature.expenses.EXPENSES_ROUTE
import com.supperpos.feature.inventory.INVENTORY_ROUTE
import com.supperpos.feature.onboarding.ONBOARDING_ROUTE
import com.supperpos.feature.products.PRODUCTS_ROUTE
import com.supperpos.feature.purchases.PURCHASES_ROUTE
import com.supperpos.feature.reports.REPORTS_ROUTE
import com.supperpos.feature.restaurant.RESTAURANT_ROUTE
import com.supperpos.feature.sales.SALES_ROUTE
import com.supperpos.feature.settings.SETTINGS_ROUTE
import com.supperpos.feature.staff.STAFF_ROUTE

const val MORE_ROUTE = "more"

enum class TopLevelDestination(val route: String, @param:StringRes val labelRes: Int, val icon: ImageVector) {
    SELL(SALES_ROUTE, R.string.nav_sell, Icons.Default.PointOfSale),
    PRODUCTS(PRODUCTS_ROUTE, R.string.nav_products, Icons.Default.Inventory2),
    REPORTS(REPORTS_ROUTE, R.string.nav_reports, Icons.Default.Assessment),
    MORE(MORE_ROUTE, R.string.nav_more, Icons.Default.MoreHoriz)
}

enum class SecondaryDestination(val route: String, @param:StringRes val labelRes: Int, val icon: ImageVector) {
    DASHBOARD(DASHBOARD_ROUTE, R.string.nav_dashboard, Icons.Default.Dashboard),
    INVENTORY(INVENTORY_ROUTE, R.string.nav_inventory, Icons.Default.Warehouse),
    PURCHASES(PURCHASES_ROUTE, R.string.nav_purchases, Icons.Default.LocalShipping),
    CUSTOMERS(CUSTOMERS_ROUTE, R.string.nav_customers, Icons.Default.People),
    EXPENSES(EXPENSES_ROUTE, R.string.nav_expenses, Icons.AutoMirrored.Filled.ReceiptLong),
    STAFF(STAFF_ROUTE, R.string.nav_staff, Icons.Default.Badge),
    SETTINGS(SETTINGS_ROUTE, R.string.nav_settings, Icons.Default.Settings),
    RESTAURANT(RESTAURANT_ROUTE, R.string.nav_restaurant, Icons.Default.Restaurant),
    AUTH(AUTH_ROUTE, R.string.nav_auth, Icons.Default.Lock),
    ONBOARDING(ONBOARDING_ROUTE, R.string.nav_onboarding, Icons.Default.Storefront)
}
