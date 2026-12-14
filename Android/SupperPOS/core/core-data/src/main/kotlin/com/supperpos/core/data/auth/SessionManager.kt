package com.supperpos.core.data.auth

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.common.PinHasher
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.SampleDataSeeder
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Business
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.Device
import com.supperpos.core.model.Role
import com.supperpos.core.model.RolePresets
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.UserRole
import com.supperpos.core.network.AuthRemoteDataSource
import com.supperpos.core.network.BusinessRegistrationRequest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Loading : SessionState
    data object NeedsOnboarding : SessionState
    data class Locked(
        val business: Business,
        val branch: Branch,
        val staffList: List<StaffUser>,
        val selectedUserId: String?
    ) : SessionState

    data class Unlocked(
        val business: Business,
        val branch: Branch,
        val deviceId: String,
        val deviceCode: String,
        val user: StaffUser,
        val role: Role
    ) : SessionState
}

data class OnboardingSetupRequest(
    val businessName: String,
    val ownerName: String,
    val phone: String,
    val email: String,
    val password: String,
    val branchName: String,
    val branchCode: String,
    val businessType: BusinessType,
    val currencySymbol: String,
    val languageCode: String,
    val useBanglaDigits: Boolean,
    val taxMode: TaxMode,
    val receiptHeader: String,
    val receiptFooter: String,
    val ownerPin: String,
    val loadSampleProducts: Boolean
)

object PhoneValidator {
    private val BD_PHONE_REGEX = Regex("^01[3-9]\\d{8}$")
    fun isValidBangladeshPhone(phone: String): Boolean = BD_PHONE_REGEX.matches(phone.trim())
}

@Singleton
class SessionManager @Inject constructor(
    private val preferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val staffRepository: StaffRepository,
    private val auditLogRepository: AuditLogRepository,
    private val sampleDataSeeder: SampleDataSeeder,
    private val authRemoteDataSource: AuthRemoteDataSource,
    private val timeProvider: TimeProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Loading)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    @Volatile
    private var lastInteractionMillis: Long = timeProvider.nowMillis()

    init {
        scope.launch { refreshSession() }
    }

    suspend fun refreshSession() {
        val prefs = preferencesDataSource.preferences.first()
        val business = if (prefs.onboardingCompleted && prefs.businessId.isNotBlank()) {
            businessRepository.observePrimaryBusiness().first()
        } else {
            null
        }
        val branch = if (business != null && prefs.branchId.isNotBlank()) {
            businessRepository.getBranch(prefs.branchId)
        } else {
            null
        }
        val activeUsers = branch?.let { staffRepository.getActiveUsers(it.id) }.orEmpty()

        val nextState = if (business == null || branch == null || activeUsers.isEmpty()) {
            SessionState.NeedsOnboarding
        } else {
            resolveActiveOrLockedState(business, branch, activeUsers, prefs.currentUserId)
        }
        _sessionState.value = nextState
    }

    private suspend fun resolveActiveOrLockedState(
        business: Business,
        branch: Branch,
        activeUsers: List<StaffUser>,
        preferredUserId: String
    ): SessionState {
        val currentState = _sessionState.value
        val unlockedUser = (currentState as? SessionState.Unlocked)
            ?.let { unlocked -> activeUsers.firstOrNull { it.id == unlocked.user.id } }
        val unlockedRole = unlockedUser?.let { staffRepository.getRole(it.roleId) }

        return if (currentState is SessionState.Unlocked && unlockedUser != null && unlockedRole != null) {
            currentState.copy(
                business = business,
                branch = branch,
                user = unlockedUser,
                role = unlockedRole
            )
        } else {
            SessionState.Locked(
                business = business,
                branch = branch,
                staffList = activeUsers,
                selectedUserId = preferredUserId.takeIf { id -> activeUsers.any { it.id == id } }
                    ?: activeUsers.first().id
            )
        }
    }

    suspend fun completeOnboarding(request: OnboardingSetupRequest): AppResult<Unit> {
        if (!PinHasher.isValidPinFormat(request.ownerPin)) {
            return AppResult.Error("Owner PIN must be 4 to 6 digits")
        }
        val regResult = authRemoteDataSource.registerBusinessAccount(
            BusinessRegistrationRequest(
                businessName = request.businessName.trim(),
                ownerName = request.ownerName.trim(),
                phone = request.phone.trim(),
                email = request.email.trim(),
                password = request.password
            )
        )
        return when (regResult) {
            is AppResult.Error -> regResult
            is AppResult.Success -> {
                provisionAndUnlock(request, regResult.data.businessId, regResult.data.deviceCode)
                AppResult.Success(Unit)
            }
        }
    }

    private suspend fun provisionAndUnlock(request: OnboardingSetupRequest, businessId: String, deviceCode: String) {
        val now = timeProvider.nowMillis()
        val branchId = UuidV7.generate(now + 1)
        val deviceId = UuidV7.generate(now + 2)
        val ownerUserId = UuidV7.generate(now + 3)

        val business = buildBusiness(request, businessId, now)
        val branch = buildBranch(request, businessId, branchId, now)
        val device = Device(
            id = deviceId,
            businessId = businessId,
            branchId = branchId,
            name = "Primary Terminal",
            deviceCode = deviceCode,
            registeredAt = now,
            lastSeenAt = now
        )
        val roles = buildPresetRoles(businessId, now)
        val ownerRole = roles.first { it.baseRole == UserRole.OWNER }
        val hashedPin = PinHasher.hashPin(request.ownerPin)
        val ownerUser = StaffUser(
            id = ownerUserId,
            businessId = businessId,
            branchId = branchId,
            name = request.ownerName.trim(),
            phone = request.phone.trim(),
            roleId = ownerRole.id,
            roleType = UserRole.OWNER,
            pinHash = hashedPin.hash,
            pinSalt = hashedPin.salt,
            isActive = true,
            createdAt = now,
            updatedAt = now
        )

        persistInitialOrganization(business, branch, device, roles, ownerUser)
        if (request.loadSampleProducts) {
            sampleDataSeeder.seedForBusinessType(
                businessId = businessId,
                branchId = branchId,
                businessType = request.businessType,
                deviceId = deviceId,
                userId = ownerUserId
            )
        }
        persistOnboardingPrefs(request, business, branch, device, ownerUserId, now)

        lastInteractionMillis = now
        _sessionState.value = SessionState.Unlocked(
            business = business,
            branch = branch,
            deviceId = deviceId,
            deviceCode = device.deviceCode,
            user = ownerUser,
            role = ownerRole
        )
    }

    private suspend fun persistInitialOrganization(
        business: Business,
        branch: Branch,
        device: Device,
        roles: List<Role>,
        ownerUser: StaffUser
    ) {
        businessRepository.saveBusiness(business, device.id, ownerUser.id)
        businessRepository.saveBranch(branch, device.id, ownerUser.id)
        businessRepository.saveDevice(device, ownerUser.id)
        roles.forEach { role -> staffRepository.saveRole(role, branch.id, device.id, ownerUser.id) }
        staffRepository.saveUser(ownerUser, device.id, ownerUser.id)
    }

    private suspend fun persistOnboardingPrefs(
        request: OnboardingSetupRequest,
        business: Business,
        branch: Branch,
        device: Device,
        ownerUserId: String,
        now: Long
    ) {
        preferencesDataSource.setSessionContext(
            businessId = business.id,
            branchId = branch.id,
            deviceId = device.id,
            deviceCode = device.deviceCode
        )
        preferencesDataSource.setCurrentUser(ownerUserId)
        preferencesDataSource.setLocalization(
            languageCode = request.languageCode,
            useBanglaDigits = request.useBanglaDigits,
            currencySymbol = business.currencySymbol,
            grouping = CurrencyGrouping.SOUTH_ASIAN
        )
        preferencesDataSource.setOnboardingCompleted(true)
        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now + 50),
                businessId = business.id,
                branchId = branch.id,
                userId = ownerUserId,
                deviceId = device.id,
                action = "ONBOARDING_COMPLETED",
                entityType = "businesses",
                entityId = business.id,
                createdAt = now
            )
        )
    }

    private fun buildBusiness(request: OnboardingSetupRequest, businessId: String, now: Long): Business = Business(
        id = businessId,
        name = request.businessName.trim(),
        ownerName = request.ownerName.trim(),
        phone = request.phone.trim(),
        email = request.email.trim(),
        businessType = request.businessType,
        currencySymbol = request.currencySymbol.ifBlank { "৳" },
        taxMode = request.taxMode,
        createdAt = now,
        updatedAt = now
    )

    private fun buildBranch(request: OnboardingSetupRequest, businessId: String, branchId: String, now: Long): Branch =
        Branch(
            id = branchId,
            businessId = businessId,
            name = request.branchName.trim().ifBlank { "Main Branch" },
            code = request.branchCode.trim().uppercase().ifBlank { "MAIN" },
            phone = request.phone.trim(),
            receiptHeader = request.receiptHeader.trim(),
            receiptFooter = request.receiptFooter.trim().ifBlank { "Thank you for shopping with us!" },
            createdAt = now,
            updatedAt = now
        )

    private fun buildPresetRoles(businessId: String, now: Long): List<Role> = listOf(
        UserRole.OWNER to "Owner",
        UserRole.MANAGER to "Manager",
        UserRole.CASHIER to "Cashier",
        UserRole.STOCK_KEEPER to "Stock Keeper"
    ).mapIndexed { idx, (userRole, label) ->
        Role(
            id = UuidV7.generate(now + 10 + idx),
            businessId = businessId,
            name = label,
            baseRole = userRole,
            permissions = RolePresets.permissionsFor(userRole),
            maxDiscountPercent = RolePresets.defaultDiscountLimit(userRole),
            isSystem = true,
            createdAt = now,
            updatedAt = now
        )
    }

    suspend fun unlockWithPin(userId: String, pin: String): AppResult<StaffUser> {
        val prefs = preferencesDataSource.preferences.first()
        val user = staffRepository.getUser(userId)
        val role = user?.let { staffRepository.getRole(it.roleId) }
        val business = businessRepository.observePrimaryBusiness().first()
        val branch = user?.let { businessRepository.getBranch(it.branchId) }

        val errorReason = validateUnlockAttempt(user, pin, role, business, branch)
        return if (errorReason == null && user != null) {
            completePinUnlock(
                user = user,
                role = requireNotNull(role),
                business = requireNotNull(business),
                branch = requireNotNull(branch),
                deviceId = prefs.deviceId,
                deviceCode = prefs.deviceCode
            )
            AppResult.Success(user)
        } else {
            AppResult.Error(errorReason ?: "Unable to unlock POS")
        }
    }

    private suspend fun completePinUnlock(
        user: StaffUser,
        role: Role,
        business: Business,
        branch: Branch,
        deviceId: String,
        deviceCode: String
    ) {
        val now = timeProvider.nowMillis()
        lastInteractionMillis = now
        preferencesDataSource.setCurrentUser(user.id)
        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now),
                businessId = business.id,
                branchId = branch.id,
                userId = user.id,
                deviceId = deviceId,
                action = "LOGIN_PIN",
                entityType = "users",
                entityId = user.id,
                createdAt = now
            )
        )
        _sessionState.value = SessionState.Unlocked(
            business = business,
            branch = branch,
            deviceId = deviceId,
            deviceCode = deviceCode,
            user = user,
            role = role
        )
    }

    private fun validateUnlockAttempt(
        user: StaffUser?,
        pin: String,
        role: Role?,
        business: Business?,
        branch: Branch?
    ): String? = when {
        user == null -> "Staff member not found"
        !user.isActive -> "This staff account is inactive"
        !PinHasher.verifyPin(pin, user.pinHash, user.pinSalt) -> "Incorrect PIN"
        role == null -> "Assigned role not found"
        business == null -> "Business profile not found"
        branch == null -> "Branch profile not found"
        else -> null
    }

    suspend fun lockNow() {
        val current = _sessionState.value as? SessionState.Unlocked ?: return
        val now = timeProvider.nowMillis()
        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now),
                businessId = current.business.id,
                branchId = current.branch.id,
                userId = current.user.id,
                deviceId = current.deviceId,
                action = "LOCK_SCREEN",
                entityType = "users",
                entityId = current.user.id,
                createdAt = now
            )
        )
        val activeUsers = staffRepository.getActiveUsers(current.branch.id)
        _sessionState.value = SessionState.Locked(
            business = current.business,
            branch = current.branch,
            staffList = activeUsers,
            selectedUserId = current.user.id
        )
    }

    fun recordUserInteraction() {
        lastInteractionMillis = timeProvider.nowMillis()
    }

    suspend fun checkAutoLockIfIdle() {
        if (_sessionState.value !is SessionState.Unlocked) return
        val prefs = preferencesDataSource.preferences.first()
        if (prefs.autoLockMinutes <= 0) return
        val idleMillis = timeProvider.nowMillis() - lastInteractionMillis
        if (idleMillis >= prefs.autoLockMinutes * 60_000L) {
            lockNow()
        }
    }
}
