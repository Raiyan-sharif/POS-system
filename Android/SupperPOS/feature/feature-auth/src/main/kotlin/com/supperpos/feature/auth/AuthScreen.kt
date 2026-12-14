package com.supperpos.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.designsystem.theme.SupperPosDimens
import com.supperpos.core.ui.component.NumericPinPad
import com.supperpos.core.ui.component.PinDotsIndicator
import com.supperpos.core.ui.component.PosActionButton

const val AUTH_ROUTE = "auth"

@Composable
fun AuthScreen(modifier: Modifier = Modifier, viewModel: AuthViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PinLockContent(
        state = state,
        onSelectStaff = viewModel::selectStaff,
        onDigit = viewModel::appendDigit,
        onBackspace = viewModel::backspace,
        onClear = viewModel::clearPin,
        onUnlock = viewModel::unlock,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinLockContent(
    state: PinLockUiState,
    onSelectStaff: (String) -> Unit,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SupperPosDimens.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = stringResource(R.string.feature_auth_title),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = state.businessName.ifBlank { stringResource(R.string.feature_auth_title) },
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                if (state.branchName.isNotBlank()) {
                    Text(
                        text = state.branchName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.staffList.isNotEmpty()) {
                    StaffSelectorChips(
                        staffList = state.staffList,
                        selectedUserId = state.selectedUserId,
                        onSelectStaff = onSelectStaff
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                PinDotsIndicator(pinLength = state.enteredPin.length)

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                NumericPinPad(
                    onDigit = onDigit,
                    onBackspace = onBackspace,
                    onClear = onClear
                )

                PosActionButton(
                    text = stringResource(R.string.auth_unlock_button),
                    onClick = onUnlock,
                    enabled = !state.isUnlocking && state.selectedUserId != null && state.enteredPin.length in 4..6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffSelectorChips(
    staffList: List<com.supperpos.core.model.StaffUser>,
    selectedUserId: String?,
    onSelectStaff: (String) -> Unit
) {
    Text(
        text = stringResource(R.string.auth_select_staff),
        style = MaterialTheme.typography.labelLarge
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        staffList.forEach { member ->
            FilterChip(
                selected = member.id == selectedUserId,
                onClick = { onSelectStaff(member.id) },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Person, contentDescription = null)
                },
                label = { Text("${member.name} (${member.roleType.name})") }
            )
        }
    }
}
