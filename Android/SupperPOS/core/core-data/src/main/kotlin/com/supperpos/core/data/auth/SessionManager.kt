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

object PhoneValidator {
    fun isValidBangladeshPhone(phone: String): Boolean {
        val clean = phone.filter { it.isDigit() }
        val number = if (clean.startsWith("880")) clean.substring(2) else clean
        return number.length == 11 && number.matches(Regex("^01[3-9]\\d{8}$"))
    }
}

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
    val currencySymbol: String = "৳",
    val languageCode: String = "en",
    val useBanglaDigits: Boolean = false,
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping with us!",
    val ownerPin: String,
    val loadSampleProducts: Boolean = true
)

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

    private var lastInteractionMillis: Long = timeProvider.nowMillis()
    private val failedPinAttempts = mutableMapOf<String, Int>()
    private val lockoutUntilMillis = mutableMapOf<String, Long>()

    init {
        scope.launch {
            observeSessionContext()
        }
    }

    suspend fun refreshSession() {
        val prefs = preferencesDataSource.preferences.first()
        if (prefs.onboardingCompleted) {
            val business = businessRepository.observePrimaryBusiness().first()
            val branch = businessRepository.getBranch(prefs.branchId)
            if (business != null && branch != null) {
                val activeUsers = staffRepository.getActiveUsers(branch.id)
                resolveActiveOrLockedState(
                    business = business,
                    branch = branch,
                    activeUsers = activeUsers,
                    currentUserId = prefs.currentUserId,
                    deviceId = prefs.deviceId,
                    deviceCode = prefs.deviceCode
                )
            }
        }
    }

    private suspend fun observeSessionContext() {
        preferencesDataSource.preferences.collect { prefs ->
            if (!prefs.onboardingCompleted) {
                _sessionState.value = SessionState.NeedsOnboarding
                return@collect
            }

            val business = businessRepository.observePrimaryBusiness().first()
            val branch = businessRepository.getBranch(prefs.branchId)

            if (business == null || branch == null) {
                _sessionState.value = SessionState.NeedsOnboarding
                return@collect
            }

            val activeUsers = staffRepository.getActiveUsers(branch.id)
            resolveActiveOrLockedState(
                business = business,
                branch = branch,
                activeUsers = activeUsers,
                currentUserId = prefs.currentUserId,
                deviceId = prefs.deviceId,
                deviceCode = prefs.deviceCode
            )
        }
    }

    private suspend fun resolveActiveOrLockedState(
        business: Business,
        branch: Branch,
        activeUsers: List<StaffUser>,
        currentUserId: String,
        deviceId: String,
        deviceCode: String
    ) {
        val unlockedUser = activeUsers.firstOrNull { it.id == currentUserId }
        val unlockedRole = unlockedUser?.let { staffRepository.getRole(it.roleId) }

        if (unlockedUser != null && unlockedRole != null) {
            _sessionState.value = SessionState.Unlocked(
                business = business,
                branch = branch,
                deviceId = deviceId,
                deviceCode = deviceCode,
                user = unlockedUser,
                role = unlockedRole
            )
        } else {
            _sessionState.value = SessionState.Locked(
                business = business,
                branch = branch,
                staffList = activeUsers,
                selectedUserId = activeUsers.firstOrNull()?.id
            )
        }
    }

    suspend fun completeOnboarding(request: OnboardingSetupRequest): AppResult<SessionState.Unlocked> {
        val now = timeProvider.nowMillis()
        val regResult = authRemoteDataSource.registerBusinessAccount(
            BusinessRegistrationRequest(
                email = request.email,
                password = request.password,
                businessName = request.businessName,
                ownerName = request.ownerName,
                phone = request.phone
            )
        )

        return when (regResult) {
            is AppResult.Error -> regResult
            is AppResult.Success -> {
                provisionAndUnlock(request, regResult.data.businessId, regResult.data.deviceCode, now)
            }
        }
    }

    private suspend fun provisionAndUnlock(
        request: OnboardingSetupRequest,
        remoteBusinessId: String,
        remoteDeviceCode: String,
        now: Long
    ): AppResult<SessionState.Unlocked> {
        val businessId = remoteBusinessId.ifBlank { UuidV7.generate(now) }
        val branchId = UuidV7.generate(now + 1)
        val deviceId = UuidV7.generate(now + 2)
        val ownerUserId = UuidV7.generate(now + 3)

        val business = Business(
            id = businessId,
            name = request.businessName,
            ownerName = request.ownerName,
            phone = request.phone,
            email = request.email,
            businessType = request.businessType,
            currencySymbol = request.currencySymbol,
            taxMode = request.taxMode,
            createdAt = now,
            updatedAt = now
        )

        val branch = Branch(
            id = branchId,
            businessId = businessId,
            name = request.branchName,
            code = request.branchCode.ifBlank { "BR1" },
            phone = request.phone,
            receiptHeader = request.receiptHeader.ifBlank { request.businessName },
            receiptFooter = request.receiptFooter,
            createdAt = now,
            updatedAt = now
        )

        val device = Device(
            id = deviceId,
            businessId = businessId,
            branchId = branchId,
            name = "Primary Terminal",
            deviceCode = remoteDeviceCode.ifBlank { "D01" },
            registeredAt = now,
            lastSeenAt = now
        )

        val roles = createPresetRoles(businessId, now)
        val ownerRole = roles.first { it.baseRole == UserRole.OWNER }
        val ownerPin = PinHasher.hashPin(request.ownerPin.ifBlank { "1234" })

        val ownerUser = StaffUser(
            id = ownerUserId,
            businessId = businessId,
            branchId = branchId,
            name = request.ownerName,
            roleId = ownerRole.id,
            roleType = UserRole.OWNER,
            pinHash = ownerPin.hash,
            pinSalt = ownerPin.salt,
            createdAt = now,
            updatedAt = now
        )

        if (request.loadSampleProducts) {
            sampleDataSeeder.seedForBusinessType(
                businessId = businessId,
                branchId = branchId,
                businessType = request.businessType,
                deviceId = deviceId,
                userId = ownerUserId
            )
        }

        businessRepository.saveBusiness(business, device.id, ownerUser.id)
        businessRepository.saveBranch(branch, device.id, ownerUser.id)
        businessRepository.saveDevice(device, ownerUser.id)
        roles.forEach { role -> staffRepository.saveRole(role, branch.id, device.id, ownerUser.id) }
        staffRepository.saveUser(ownerUser, device.id, ownerUser.id)

        persistOnboardingPrefs(request, business, branch, device, ownerUserId, now)

        val unlocked = SessionState.Unlocked(
            business = business,
            branch = branch,
            deviceId = device.id,
            deviceCode = device.deviceCode,
            user = ownerUser,
            role = ownerRole
        )
        _sessionState.value = unlocked
        return AppResult.Success(unlocked)
    }

    private fun createPresetRoles(businessId: String, now: Long): List<Role> =
        UserRole.entries.map { userRole: UserRole ->
            Role(
                id = UuidV7.generate(now),
                businessId = businessId,
                name = userRole.name.lowercase().replaceFirstChar { it.uppercase() },
                baseRole = userRole,
                permissions = RolePresets.permissionsFor(userRole),
                maxDiscountPercent = RolePresets.defaultDiscountLimit(userRole),
                isSystem = true,
                createdAt = now,
                updatedAt = now
            )
        }

    private suspend fun persistOnboardingPrefs(
        request: OnboardingSetupRequest,
        business: Business,
        branch: Branch,
        device: Device,
        ownerUserId: String,
        now: Long
    ) {
        preferencesDataSource.completeOnboardingSetup(
            businessId = business.id,
            branchId = branch.id,
            deviceId = device.id,
            deviceCode = device.deviceCode,
            currentUserId = ownerUserId,
            languageCode = request.languageCode,
            useBanglaDigits = request.useBanglaDigits,
            currencySymbol = business.currencySymbol,
            grouping = CurrencyGrouping.SOUTH_ASIAN
        )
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
                createdAt = now + 50
            )
        )
    }

    suspend fun unlockWithPin(userId: String, pin: String): AppResult<StaffUser> {
        val prefs = preferencesDataSource.preferences.first()
        val user = staffRepository.getUser(userId)
        val role = user?.let { staffRepository.getRole(it.roleId) }
        val business = businessRepository.observePrimaryBusiness().first()
        val branch = user?.let { businessRepository.getBranch(it.branchId) }

        val lockErr = checkLockoutStatus(user)
        val validationErr = lockErr ?: validateUnlockPrerequisites(user, pin, role, business, branch)
        if (validationErr != null) {
            if (user != null && !PinHasher.verifyPin(pin, user.pinHash, user.pinSalt)) {
                recordFailedPinAttempt(userId, user, prefs.deviceId)
            }
            return AppResult.Error(validationErr)
        }

        failedPinAttempts.remove(userId)
        lockoutUntilMillis.remove(userId)
        completePinUnlock(
            user = requireNotNull(user),
            role = requireNotNull(role),
            business = requireNotNull(business),
            branch = requireNotNull(branch),
            deviceId = prefs.deviceId,
            deviceCode = prefs.deviceCode
        )
        return AppResult.Success(user)
    }

    private fun checkLockoutStatus(user: StaffUser?): String? {
        if (user == null) return null
        val now = timeProvider.nowMillis()
        val lockoutUntil = lockoutUntilMillis[user.id] ?: 0L
        return if (now < lockoutUntil) {
            val remainingSec = maxOf(1L, (lockoutUntil - now) / 1000L)
            "Account locked due to failed PIN attempts. Try again in ${remainingSec}s"
        } else null
    }

    private fun validateUnlockPrerequisites(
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

    private suspend fun recordFailedPinAttempt(userId: String, user: StaffUser, deviceId: String) {
        val now = timeProvider.nowMillis()
        val count = (failedPinAttempts[userId] ?: 0) + 1
        failedPinAttempts[userId] = count

        if (count >= 8) {
            lockoutUntilMillis[userId] = now + 300_000L
        } else if (count >= 5) {
            lockoutUntilMillis[userId] = now + 30_000L
        }

        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now),
                businessId = user.businessId,
                branchId = user.branchId,
                userId = user.id,
                deviceId = deviceId,
                action = "PIN_AUTH_FAILED",
                entityType = "users",
                entityId = user.id,
                afterJson = """{"failedAttempts":$count}""",
                createdAt = now
            )
        )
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
        val currentPrefs = preferencesDataSource.preferences.first()
        if (currentPrefs.currentUserId != user.id) {
            preferencesDataSource.setCurrentUser(user.id)
        }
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

    fun registerUserActivity(now: Long = timeProvider.nowMillis()) {
        lastInteractionMillis = now
    }

    fun recordUserInteraction(now: Long = timeProvider.nowMillis()) {
        registerUserActivity(now)
    }

    suspend fun checkAutoLockIfIdle(now: Long = timeProvider.nowMillis()) {
        val current = _sessionState.value as? SessionState.Unlocked ?: return
        val prefs = preferencesDataSource.preferences.first()
        val idleTimeoutMillis = prefs.autoLockMinutes * 60_000L

        if (idleTimeoutMillis > 0 && (now - lastInteractionMillis) >= idleTimeoutMillis) {
            lockNow()
        }
    }
}
