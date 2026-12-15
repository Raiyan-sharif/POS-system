package com.supperpos.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.common.PinHasher
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.auth.OnboardingSetupRequest
import com.supperpos.core.data.auth.PhoneValidator
import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.data.auth.VerifyManagerOverrideUseCase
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
import com.supperpos.core.model.Permission
import com.supperpos.core.model.Role
import com.supperpos.core.model.RolePresets
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.UserRole
import com.supperpos.core.network.OfflineCapableAuthRemoteDataSource
import java.io.File
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private class FakeBusinessRepo : BusinessRepository {
    val businessFlow = MutableStateFlow<Business?>(null)
    val branches = linkedMapOf<String, Branch>()
    override fun observePrimaryBusiness(): Flow<Business?> = businessFlow
    override fun observeBranches(businessId: String): Flow<List<Branch>> =
        businessFlow.map { branches.values.filter { b -> b.businessId == businessId } }

    override suspend fun getBranch(branchId: String): Branch? = branches[branchId]
    override suspend fun saveBusiness(business: Business, deviceId: String, userId: String) {
        businessFlow.value = business
    }

    override suspend fun saveBranch(branch: Branch, deviceId: String, userId: String) {
        branches[branch.id] = branch
    }

    override suspend fun saveDevice(device: Device, userId: String) = Unit
}

private class FakeStaffRepo : StaffRepository {
    val roles = linkedMapOf<String, Role>()
    val users = linkedMapOf<String, StaffUser>()
    override fun observeRoles(businessId: String): Flow<List<Role>> = MutableStateFlow(roles.values.toList())
    override fun observeUsers(branchId: String): Flow<List<StaffUser>> = MutableStateFlow(users.values.toList())
    override suspend fun getRole(roleId: String): Role? = roles[roleId]
    override suspend fun getUser(userId: String): StaffUser? = users[userId]
    override suspend fun getActiveUsers(branchId: String): List<StaffUser> =
        users.values.filter { it.branchId == branchId && it.isActive }

    override suspend fun saveRole(role: Role, branchId: String, deviceId: String, userId: String) {
        roles[role.id] = role
    }

    override suspend fun saveUser(staffUser: StaffUser, deviceId: String, actorUserId: String) {
        users[staffUser.id] = staffUser
    }
}

private class FakeInMemoryPreferencesDataSource : AppPreferencesDataSource(mockk(relaxed = true)) {
    private val state = MutableStateFlow(com.supperpos.core.datastore.AppPreferences())
    override val preferences: Flow<com.supperpos.core.datastore.AppPreferences> = state

    override suspend fun completeOnboardingSetup(
        businessId: String,
        branchId: String,
        deviceId: String,
        deviceCode: String,
        currentUserId: String,
        languageCode: String,
        useBanglaDigits: Boolean,
        currencySymbol: String,
        grouping: CurrencyGrouping
    ) {
        state.value = state.value.copy(
            businessId = businessId,
            branchId = branchId,
            deviceId = deviceId,
            deviceCode = deviceCode,
            currentUserId = currentUserId,
            languageCode = languageCode,
            useBanglaDigits = useBanglaDigits,
            currencySymbol = currencySymbol,
            currencyGrouping = grouping,
            onboardingCompleted = true
        )
    }

    override suspend fun setSessionContext(
        businessId: String,
        branchId: String,
        deviceId: String,
        deviceCode: String
    ) {
        state.value = state.value.copy(
            businessId = businessId,
            branchId = branchId,
            deviceId = deviceId,
            deviceCode = deviceCode
        )
    }

    override suspend fun setCurrentUser(userId: String) {
        state.value = state.value.copy(currentUserId = userId)
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        state.value = state.value.copy(onboardingCompleted = completed)
    }
}

private class MutableTimeProvider(var now: Long) : TimeProvider {
    override fun nowMillis(): Long = now
}

class SessionManagerAndOverrideTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    @Test
    fun `validates Bangladesh phone format`() {
        assertTrue(PhoneValidator.isValidBangladeshPhone("01712345678"))
        assertTrue(PhoneValidator.isValidBangladeshPhone("01987654321"))
        assertFalse(PhoneValidator.isValidBangladeshPhone("01234567890"))
        assertFalse(PhoneValidator.isValidBangladeshPhone("01712345"))
    }

    @Test
    fun `onboarding creates owner and roles then locks and unlocks with cashier pin offline`() = runTest {
        val prefs = FakeInMemoryPreferencesDataSource()
        val businessRepo = FakeBusinessRepo()
        val staffRepo = FakeStaffRepo()
        val auditRepo: AuditLogRepository = mockk(relaxed = true)
        val seeder: SampleDataSeeder = mockk(relaxed = true)
        val clock = MutableTimeProvider(1_750_000_000_000L)

        val sessionManager = SessionManager(
            preferencesDataSource = prefs,
            businessRepository = businessRepo,
            staffRepository = staffRepo,
            auditLogRepository = auditRepo,
            sampleDataSeeder = seeder,
            authRemoteDataSource = OfflineCapableAuthRemoteDataSource(),
            timeProvider = clock
        )

        val result = sessionManager.completeOnboarding(
            OnboardingSetupRequest(
                businessName = "Bismillah Store",
                ownerName = "Rahim",
                phone = "01712345678",
                email = "rahim@example.com",
                password = "password123",
                branchName = "Dhaka Main",
                branchCode = "DHK1",
                businessType = BusinessType.GROCERY,
                currencySymbol = "৳",
                languageCode = "en",
                useBanglaDigits = false,
                taxMode = TaxMode.EXCLUSIVE,
                receiptHeader = "Bismillah Store",
                receiptFooter = "Thank you",
                ownerPin = "1234",
                loadSampleProducts = true
            )
        )
        assertTrue(result is AppResult.Success)
        assertTrue(sessionManager.sessionState.value is SessionState.Unlocked)
        coVerify(exactly = 1) { seeder.seedForBusinessType(any(), any(), BusinessType.GROCERY, any(), any()) }

        // Create a cashier
        val unlocked = sessionManager.sessionState.value as SessionState.Unlocked
        val cashierRole = staffRepo.roles.values.first { it.baseRole == UserRole.CASHIER }
        val cashierPin = PinHasher.hashPin("5678")
        val cashier = StaffUser(
            id = "cashier-1",
            businessId = unlocked.business.id,
            branchId = unlocked.branch.id,
            name = "Karim",
            roleId = cashierRole.id,
            roleType = UserRole.CASHIER,
            pinHash = cashierPin.hash,
            pinSalt = cashierPin.salt,
            createdAt = clock.now,
            updatedAt = clock.now
        )
        staffRepo.saveUser(cashier, unlocked.deviceId, unlocked.user.id)

        // Lock and unlock with wrong vs right cashier PIN
        sessionManager.lockNow()
        assertTrue(sessionManager.sessionState.value is SessionState.Locked)
        assertTrue(sessionManager.unlockWithPin("cashier-1", "9999") is AppResult.Error)
        assertTrue(sessionManager.unlockWithPin("cashier-1", "5678") is AppResult.Success)
        val afterUnlock = sessionManager.sessionState.value as SessionState.Unlocked
        assertEquals("Karim", afterUnlock.user.name)

        // Auto-lock after idle timeout
        clock.now += 6 * 60_000L
        sessionManager.checkAutoLockIfIdle()
        assertTrue(sessionManager.sessionState.value is SessionState.Locked)
    }

    @Test
    fun `manager override approves with manager pin and logs approver`() = runTest {
        val staffRepo = FakeStaffRepo()
        val auditLogs = mutableListOf<AuditLog>()
        val auditRepo = object : AuditLogRepository {
            override fun observeByBranch(branchId: String, limit: Int): Flow<List<AuditLog>> =
                MutableStateFlow(auditLogs)

            override suspend fun record(log: AuditLog) {
                auditLogs += log
            }
        }
        seedManagerAndCashier(staffRepo)
        val useCase = VerifyManagerOverrideUseCase(staffRepo, auditRepo, MutableTimeProvider(5000L))

        val denied = useCase(
            businessId = "biz-1",
            branchId = "br-1",
            deviceId = "dev-1",
            actorUserId = "csh-1",
            requiredPermission = Permission.DISCOUNT_OVER_LIMIT,
            requestedDiscountPercent = 50,
            approverPin = "1122",
            entityType = "sales",
            entityId = "cart-1",
            reason = "50% VIP discount"
        )
        assertTrue(denied is AppResult.Error)

        val approved = useCase(
            businessId = "biz-1",
            branchId = "br-1",
            deviceId = "dev-1",
            actorUserId = "csh-1",
            requiredPermission = Permission.DISCOUNT_OVER_LIMIT,
            requestedDiscountPercent = 50,
            approverPin = "9988",
            entityType = "sales",
            entityId = "cart-1",
            reason = "50% VIP discount"
        )
        assertTrue(approved is AppResult.Success)
        assertEquals("mgr-1", (approved as AppResult.Success).data.id)
        assertEquals(1, auditLogs.size)
        assertEquals("mgr-1", auditLogs.first().approvedByUserId)
    }

    private fun seedManagerAndCashier(staffRepo: FakeStaffRepo) {
        val managerRole = Role(
            id = "role-mgr",
            businessId = "biz-1",
            name = "Manager",
            baseRole = UserRole.MANAGER,
            permissions = RolePresets.permissionsFor(UserRole.MANAGER),
            maxDiscountPercent = 100,
            createdAt = 1L,
            updatedAt = 1L
        )
        val cashierRole = Role(
            id = "role-csh",
            businessId = "biz-1",
            name = "Cashier",
            baseRole = UserRole.CASHIER,
            permissions = RolePresets.permissionsFor(UserRole.CASHIER),
            maxDiscountPercent = 10,
            createdAt = 1L,
            updatedAt = 1L
        )
        staffRepo.roles[managerRole.id] = managerRole
        staffRepo.roles[cashierRole.id] = cashierRole

        val mgrPin = PinHasher.hashPin("9988")
        val cshPin = PinHasher.hashPin("1122")
        staffRepo.users["mgr-1"] = StaffUser(
            id = "mgr-1",
            businessId = "biz-1",
            branchId = "br-1",
            name = "Manager Hasan",
            roleId = managerRole.id,
            roleType = UserRole.MANAGER,
            pinHash = mgrPin.hash,
            pinSalt = mgrPin.salt,
            createdAt = 1L,
            updatedAt = 1L
        )
        staffRepo.users["csh-1"] = StaffUser(
            id = "csh-1",
            businessId = "biz-1",
            branchId = "br-1",
            name = "Cashier Tariq",
            roleId = cashierRole.id,
            roleType = UserRole.CASHIER,
            pinHash = cshPin.hash,
            pinSalt = cshPin.salt,
            createdAt = 1L,
            updatedAt = 1L
        )
    }
}
