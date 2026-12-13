package com.supperpos.feature.restaurant

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val RESTAURANT_ROUTE = "restaurant"

@Composable
fun RestaurantScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_restaurant_title),
        subtitle = stringResource(R.string.feature_restaurant_subtitle),
        icon = Icons.Default.Restaurant,
        modifier = modifier
    )
}
