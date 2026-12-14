package com.supperpos.core.data.auth

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.PinHasher
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Permission
import com.supperpos.core.model.PermissionCheckResult
import com.supperpos.core.model.PermissionChecker
import com.supperpos.core.model.StaffUser
import javax.inject.Inject

/**
 * Verifies a manager/owner PIN for sensitive actions (refund, void, high discount, staff edit)
 * completely offline and logs who approved the override.
 */
class VerifyManagerOverrideUseCase @Inject constructor(
    private val staffRepository: StaffRepository,
    private val auditLogRepository: AuditLogRepository,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(
        businessId: String,
        branchId: String,
        deviceId: String,
        actorUserId: String,
        requiredPermission: Permission,
        requestedDiscountPercent: Int? = null,
        approverPin: String,
        entityType: String,
        entityId: String,
        reason: String
    ): AppResult<StaffUser> {
        val matchedApprover = if (PinHasher.isValidPinFormat(approverPin)) {
            findAuthorizedApprover(branchId, approverPin, requiredPermission, requestedDiscountPercent)
        } else {
            null
        }

        return if (matchedApprover == null) {
            AppResult.Error("Invalid manager PIN or insufficient permission")
        } else {
            val now = timeProvider.nowMillis()
            auditLogRepository.record(
                AuditLog(
                    id = UuidV7.generate(now),
                    businessId = businessId,
                    branchId = branchId,
                    userId = actorUserId,
                    deviceId = deviceId,
                    action = "MANAGER_OVERRIDE_${requiredPermission.name}",
                    entityType = entityType,
                    entityId = entityId,
                    afterJson = reason,
                    approvedByUserId = matchedApprover.id,
                    createdAt = now
                )
            )
            AppResult.Success(matchedApprover)
        }
    }

    private suspend fun findAuthorizedApprover(
        branchId: String,
        approverPin: String,
        requiredPermission: Permission,
        requestedDiscountPercent: Int?
    ): StaffUser? {
        val activeStaff = staffRepository.getActiveUsers(branchId)
        return activeStaff.firstOrNull { candidate ->
            isAuthorizedApprover(candidate, approverPin, requiredPermission, requestedDiscountPercent)
        }
    }

    private suspend fun isAuthorizedApprover(
        candidate: StaffUser,
        approverPin: String,
        requiredPermission: Permission,
        requestedDiscountPercent: Int?
    ): Boolean {
        val pinMatches = PinHasher.verifyPin(approverPin, candidate.pinHash, candidate.pinSalt)
        val role = if (pinMatches) staffRepository.getRole(candidate.roleId) else null
        val actionOk = role != null &&
            PermissionChecker.checkAction(role, requiredPermission) == PermissionCheckResult.Granted
        val discountOk = role != null &&
            (
                requestedDiscountPercent == null ||
                    PermissionChecker.checkDiscount(role, requestedDiscountPercent) == PermissionCheckResult.Granted
                )
        return pinMatches && actionOk && discountOk
    }
}
