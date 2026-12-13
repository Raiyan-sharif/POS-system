package com.supperpos.feature.onboarding

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val ONBOARDING_ROUTE = "onboarding"

@Composable
fun OnboardingScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_onboarding_title),
        subtitle = stringResource(R.string.feature_onboarding_subtitle),
        icon = Icons.Default.Storefront,
        modifier = modifier
    )
}
