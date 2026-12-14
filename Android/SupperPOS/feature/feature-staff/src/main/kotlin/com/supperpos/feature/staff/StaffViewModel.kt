package com.supperpos.feature.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.PinHasher
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.data.auth.VerifyManagerOverrideUseCase
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Permission
import com.supperpos.core.model.PermissionCheckResult
import com.supperpos.core.model.PermissionChecker
import com.supperpos.core.model.Role
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingOverrideRequest(
    val actionTitle: String,
    val reason: String,
    val permission: Permission,
    val errorMessage: String? = null,
    val onApproved: suspend (approverId: String) -> Unit
)

data class StaffUiState(
    val currentUser: StaffUser? = null,
    val currentRole: Role? = null,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val staffList: List<StaffUser> = emptyList(),
    val roles: List<Role> = emptyList(),
    val showAddStaffDialog: Boolean = false,
    val editingStaff: StaffUser? = null,
    val showCreateRoleDialog: Boolean = false,
    val pendingOverride: PendingOverrideRequest? = null,
    val message: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class StaffViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val staffRepository: StaffRepository,
    private val auditLogRepository: AuditLogRepository,
    private val verifyManagerOverrideUseCase: VerifyManagerOverrideUseCase,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffUiState())
    val uiState: StateFlow<StaffUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.sessionState.collect { session ->
                if (session is SessionState.Unlocked) {
                    _uiState.update {
                        it.copy(
                            currentUser = session.user,
                            currentRole = session.role,
                            businessId = session.business.id,
                            branchId = session.branch.id,
                            deviceId = session.deviceId
                        )
                    }
                    observeBranchStaff(session.business.id, session.branch.id)
                }
            }
        }
    }

    private fun observeBranchStaff(businessId: String, branchId: String) {
        viewModelScope.launch {
            combine(
                staffRepository.observeUsers(branchId),
                staffRepository.observeRoles(businessId)
            ) { users, roles -> users to roles }.collect { (users, roles) ->
                _uiState.update { it.copy(staffList = users, roles = roles) }
            }
        }
    }

    fun openAddStaff() {
        _uiState.update { it.copy(showAddStaffDialog = true, editingStaff = null, errorMessage = null) }
    }

    fun openEditStaff(staff: StaffUser) {
        _uiState.update { it.copy(showAddStaffDialog = true, editingStaff = staff, errorMessage = null) }
    }

    fun closeStaffDialog() {
        _uiState.update { it.copy(showAddStaffDialog = false, editingStaff = null) }
    }

    fun openCreateRole() {
        _uiState.update { it.copy(showCreateRoleDialog = true, errorMessage = null) }
    }

    fun closeCreateRole() {
        _uiState.update { it.copy(showCreateRoleDialog = false) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(message = null, errorMessage = null) }
    }

    fun saveStaffMember(name: String, phone: String, roleId: String, pin: String, isActive: Boolean) {
        val state = _uiState.value
        val existing = state.editingStaff
        val selectedRole = state.roles.firstOrNull { it.id == roleId }
        val validationError = validateStaffInput(state, existing, selectedRole, name, pin, isActive)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        val role = selectedRole ?: return

        executeWithPermission(
            permission = Permission.STAFF_MANAGE,
            actionTitle = if (existing == null) "Add staff member" else "Update staff member",
            reason = "Staff management requires manager approval"
        ) { approverId ->
            val now = timeProvider.nowMillis()
            val hashed = when {
                pin.isNotBlank() -> PinHasher.hashPin(pin)
                existing != null -> com.supperpos.core.common.HashedPin(existing.pinHash, existing.pinSalt)
                else -> PinHasher.hashPin(pin)
            }
            val staff = StaffUser(
                id = existing?.id ?: UuidV7.generate(now),
                businessId = state.businessId,
                branchId = state.branchId,
                name = name.trim(),
                phone = phone.trim(),
                roleId = role.id,
                roleType = role.baseRole,
                pinHash = hashed.hash,
                pinSalt = hashed.salt,
                isActive = isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            staffRepository.saveUser(staff, state.deviceId, state.currentUser?.id.orEmpty())
            auditLogRepository.record(
                AuditLog(
                    id = UuidV7.generate(now + 1),
                    businessId = state.businessId,
                    branchId = state.branchId,
                    userId = state.currentUser?.id.orEmpty(),
                    deviceId = state.deviceId,
                    action = if (existing == null) "STAFF_CREATED" else "STAFF_UPDATED",
                    entityType = "users",
                    entityId = staff.id,
                    approvedByUserId = approverId,
                    createdAt = now
                )
            )
            _uiState.update {
                it.copy(
                    showAddStaffDialog = false,
                    editingStaff = null,
                    message = "Saved ${staff.name}",
                    errorMessage = null
                )
            }
            sessionManager.refreshSession()
        }
    }

    private fun validateStaffInput(
        state: StaffUiState,
        existing: StaffUser?,
        selectedRole: Role?,
        name: String,
        pin: String,
        isActive: Boolean
    ): String? = when {
        name.isBlank() -> "Staff name is required"
        selectedRole == null -> "Select a role"
        existing == null && !PinHasher.isValidPinFormat(pin) -> "PIN must be 4 to 6 numeric digits"
        existing != null && pin.isNotBlank() && !PinHasher.isValidPinFormat(pin) ->
            "New PIN must be 4 to 6 numeric digits"
        existing?.id == state.currentUser?.id && !isActive -> "Cannot deactivate currently signed-in user"
        else -> null
    }

    fun saveCustomRole(name: String, maxDiscountPercent: Int, permissions: Set<Permission>) {
        val state = _uiState.value
        if (name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Role name is required") }
            return
        }
        executeWithPermission(
            permission = Permission.STAFF_MANAGE,
            actionTitle = "Create custom role",
            reason = "Creating roles requires manager approval"
        ) { approverId ->
            val now = timeProvider.nowMillis()
            val role = Role(
                id = UuidV7.generate(now),
                businessId = state.businessId,
                name = name.trim(),
                baseRole = UserRole.CUSTOM,
                permissions = permissions,
                maxDiscountPercent = maxDiscountPercent.coerceIn(0, 100),
                isSystem = false,
                createdAt = now,
                updatedAt = now
            )
            staffRepository.saveRole(role, state.branchId, state.deviceId, state.currentUser?.id.orEmpty())
            auditLogRepository.record(
                AuditLog(
                    id = UuidV7.generate(now + 1),
                    businessId = state.businessId,
                    branchId = state.branchId,
                    userId = state.currentUser?.id.orEmpty(),
                    deviceId = state.deviceId,
                    action = "ROLE_CREATED",
                    entityType = "roles",
                    entityId = role.id,
                    approvedByUserId = approverId,
                    createdAt = now
                )
            )
            _uiState.update {
                it.copy(
                    showCreateRoleDialog = false,
                    message = "Created role ${role.name}",
                    errorMessage = null
                )
            }
        }
    }

    fun submitManagerOverridePin(pin: String) {
        val state = _uiState.value
        val pending = state.pendingOverride ?: return
        viewModelScope.launch {
            val res = verifyManagerOverrideUseCase(
                businessId = state.businessId,
                branchId = state.branchId,
                deviceId = state.deviceId,
                actorUserId = state.currentUser?.id.orEmpty(),
                requiredPermission = pending.permission,
                approverPin = pin,
                entityType = "staff",
                entityId = state.editingStaff?.id ?: "new",
                reason = pending.reason
            )
            when (res) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(pendingOverride = null) }
                    pending.onApproved(res.data.id)
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(pendingOverride = pending.copy(errorMessage = res.message))
                }
            }
        }
    }

    fun dismissManagerOverride() {
        _uiState.update { it.copy(pendingOverride = null) }
    }

    fun lockScreenNow() {
        viewModelScope.launch { sessionManager.lockNow() }
    }

    private fun executeWithPermission(
        permission: Permission,
        actionTitle: String,
        reason: String,
        block: suspend (approverId: String?) -> Unit
    ) {
        val role = _uiState.value.currentRole ?: return
        when (PermissionChecker.checkAction(role, permission)) {
            is PermissionCheckResult.Granted -> {
                viewModelScope.launch { block(null) }
            }
            is PermissionCheckResult.RequiresManagerOverride -> {
                _uiState.update {
                    it.copy(
                        pendingOverride = PendingOverrideRequest(
                            actionTitle = actionTitle,
                            reason = reason,
                            permission = permission,
                            onApproved = { approverId -> block(approverId) }
                        )
                    )
                }
            }
        }
    }
}
