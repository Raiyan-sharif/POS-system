package com.supperpos.feature.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.supperpos.core.model.Permission
import com.supperpos.core.model.Role
import com.supperpos.core.model.StaffUser

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffEditorDialog(
    editingStaff: StaffUser?,
    roles: List<Role>,
    errorMessage: String?,
    onSave: (name: String, phone: String, roleId: String, pin: String, isActive: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(editingStaff) { mutableStateOf(editingStaff?.name.orEmpty()) }
    var phone by remember(editingStaff) { mutableStateOf(editingStaff?.phone.orEmpty()) }
    var selectedRoleId by remember(editingStaff, roles) {
        mutableStateOf(editingStaff?.roleId ?: roles.firstOrNull()?.id.orEmpty())
    }
    var pin by remember(editingStaff) { mutableStateOf("") }
    var isActive by remember(editingStaff) { mutableStateOf(editingStaff?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingStaff == null) {
                    stringResource(R.string.staff_add_title)
                } else {
                    stringResource(R.string.staff_edit_title)
                }
            )
        },
        text = {
            StaffEditorFormFields(
                name = name,
                phone = phone,
                roles = roles,
                selectedRoleId = selectedRoleId,
                pin = pin,
                isEditing = editingStaff != null,
                isActive = isActive,
                errorMessage = errorMessage,
                onNameChange = { name = it },
                onPhoneChange = { phone = it },
                onSelectRole = { selectedRoleId = it },
                onPinChange = { pin = it },
                onActiveChange = { isActive = it }
            )
        },
        confirmButton = {
            Button(onClick = { onSave(name, phone, selectedRoleId, pin, isActive) }) {
                Text(stringResource(R.string.staff_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.staff_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffEditorFormFields(
    name: String,
    phone: String,
    roles: List<Role>,
    selectedRoleId: String,
    pin: String,
    isEditing: Boolean,
    isActive: Boolean,
    errorMessage: String?,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSelectRole: (String) -> Unit,
    onPinChange: (String) -> Unit,
    onActiveChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.staff_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = onPhoneChange,
            label = { Text(stringResource(R.string.staff_phone_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.staff_role_label),
            style = MaterialTheme.typography.labelLarge
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            roles.forEach { role ->
                FilterChip(
                    selected = role.id == selectedRoleId,
                    onClick = { onSelectRole(role.id) },
                    label = { Text(role.name) }
                )
            }
        }
        OutlinedTextField(
            value = pin,
            onValueChange = { next ->
                if (next.length <= 6 && next.all { it.isDigit() }) onPinChange(next)
            },
            label = {
                Text(
                    if (isEditing) {
                        stringResource(R.string.staff_pin_optional)
                    } else {
                        stringResource(R.string.staff_pin_required)
                    }
                )
            },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.staff_active_label))
            Switch(checked = isActive, onCheckedChange = onActiveChange)
        }
        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun CreateRoleDialog(
    errorMessage: String?,
    onSave: (name: String, maxDiscountPercent: Int, permissions: Set<Permission>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var maxDiscount by remember { mutableStateOf("15") }
    var selectedPermissions by remember {
        mutableStateOf(setOf(Permission.SALE_CREATE, Permission.PRODUCT_VIEW))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.staff_new_role_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.staff_role_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxDiscount,
                    onValueChange = { next ->
                        if (next.length <= 3 && next.all { it.isDigit() }) maxDiscount = next
                    },
                    label = { Text(stringResource(R.string.staff_max_discount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Permission.entries.forEach { permission ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = permission in selectedPermissions,
                            onCheckedChange = { checked ->
                                selectedPermissions = if (checked) {
                                    selectedPermissions + permission
                                } else {
                                    selectedPermissions - permission
                                }
                            }
                        )
                        Text(
                            text = permission.name,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val discount = maxDiscount.toIntOrNull() ?: 0
                    onSave(name, discount, selectedPermissions)
                }
            ) {
                Text(stringResource(R.string.staff_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.staff_cancel))
            }
        }
    )
}
