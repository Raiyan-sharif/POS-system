package com.supperpos.feature.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.designsystem.theme.SupperPosDimens
import com.supperpos.core.ui.component.ManagerOverrideDialog

const val STAFF_ROUTE = "staff"

@Composable
fun StaffScreen(modifier: Modifier = Modifier, viewModel: StaffViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    StaffScreenContent(
        state = state,
        onAddStaff = viewModel::openAddStaff,
        onEditStaff = viewModel::openEditStaff,
        onAddRole = viewModel::openCreateRole,
        onLockNow = viewModel::lockScreenNow,
        modifier = modifier
    )

    if (state.showAddStaffDialog) {
        StaffEditorDialog(
            editingStaff = state.editingStaff,
            roles = state.roles,
            errorMessage = state.errorMessage,
            onSave = viewModel::saveStaffMember,
            onDismiss = viewModel::closeStaffDialog
        )
    }

    if (state.showCreateRoleDialog) {
        CreateRoleDialog(
            errorMessage = state.errorMessage,
            onSave = viewModel::saveCustomRole,
            onDismiss = viewModel::closeCreateRole
        )
    }

    state.pendingOverride?.let { overrideReq ->
        ManagerOverrideDialog(
            actionTitle = overrideReq.actionTitle,
            reason = overrideReq.reason,
            errorMessage = overrideReq.errorMessage,
            onVerifyPin = viewModel::submitManagerOverridePin,
            onDismiss = viewModel::dismissManagerOverride
        )
    }
}

@Composable
fun StaffScreenContent(
    state: StaffUiState,
    onAddStaff: () -> Unit,
    onEditStaff: (com.supperpos.core.model.StaffUser) -> Unit,
    onAddRole: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(SupperPosDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StaffHeaderRow(
                currentUser = state.currentUser,
                currentRoleName = state.currentRole?.name,
                onLockNow = onLockNow
            )
        }
        item {
            StaffActionButtons(onAddStaff = onAddStaff, onAddRole = onAddRole)
        }
        if (!state.message.isNullOrBlank()) {
            item {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        items(state.staffList, key = { it.id }) { member ->
            val roleName = state.roles.firstOrNull { it.id == member.roleId }?.name ?: member.roleType.name
            StaffMemberCard(member = member, roleName = roleName, onEdit = { onEditStaff(member) })
        }
        item {
            Text(
                text = stringResource(R.string.staff_roles_section),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(state.roles, key = { it.id }) { role ->
            RoleSummaryCard(role = role)
        }
    }
}

@Composable
private fun StaffHeaderRow(
    currentUser: com.supperpos.core.model.StaffUser?,
    currentRoleName: String?,
    onLockNow: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.feature_staff_title),
                style = MaterialTheme.typography.headlineMedium
            )
            currentUser?.let { active ->
                Text(
                    text = stringResource(
                        R.string.staff_signed_in_as,
                        active.name,
                        currentRoleName ?: active.roleType.name
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        OutlinedButton(
            onClick = onLockNow,
            modifier = Modifier.heightIn(min = SupperPosDimens.MinTouchTarget)
        ) {
            Icon(imageVector = Icons.Default.Lock, contentDescription = null)
            Text(
                text = stringResource(R.string.staff_lock_now),
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun StaffActionButtons(onAddStaff: () -> Unit, onAddRole: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onAddStaff,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SupperPosDimens.PosButtonMinHeight)
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = null)
            Text(
                text = stringResource(R.string.staff_add_button),
                modifier = Modifier.padding(start = 6.dp)
            )
        }
        OutlinedButton(
            onClick = onAddRole,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SupperPosDimens.PosButtonMinHeight)
        ) {
            Text(stringResource(R.string.staff_new_role_button))
        }
    }
}

@Composable
private fun StaffMemberCard(member: com.supperpos.core.model.StaffUser, roleName: String, onEdit: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = member.name, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text(roleName) })
                    if (!member.isActive) {
                        AssistChip(
                            onClick = {},
                            label = { Text(stringResource(R.string.staff_inactive_badge)) }
                        )
                    }
                }
                if (member.phone.isNotBlank()) {
                    Text(
                        text = member.phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.staff_edit_title)
                )
            }
        }
    }
}

@Composable
private fun RoleSummaryCard(role: com.supperpos.core.model.Role) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = role.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(
                    R.string.staff_role_summary,
                    role.permissions.size,
                    role.maxDiscountPercent
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
