package com.supperpos.core.model

sealed interface PermissionCheckResult {
    data object Granted : PermissionCheckResult
    data class RequiresManagerOverride(val requiredPermission: Permission, val reason: String) : PermissionCheckResult
}

/**
 * Pure Kotlin authorization check for staff roles and discount limits.
 */
object PermissionChecker {
    fun hasPermission(role: Role, permission: Permission): Boolean = permission in role.permissions

    fun checkAction(role: Role, permission: Permission): PermissionCheckResult = if (hasPermission(role, permission)) {
        PermissionCheckResult.Granted
    } else {
        PermissionCheckResult.RequiresManagerOverride(
            requiredPermission = permission,
            reason = "Role '${role.name}' lacks permission ${permission.name}"
        )
    }

    fun checkDiscount(role: Role, requestedDiscountPercent: Int): PermissionCheckResult {
        if (requestedDiscountPercent <= role.maxDiscountPercent) {
            return PermissionCheckResult.Granted
        }
        return if (hasPermission(role, Permission.DISCOUNT_OVER_LIMIT)) {
            PermissionCheckResult.Granted
        } else {
            PermissionCheckResult.RequiresManagerOverride(
                requiredPermission = Permission.DISCOUNT_OVER_LIMIT,
                reason = "Discount $requestedDiscountPercent% exceeds role limit ${role.maxDiscountPercent}%"
            )
        }
    }
}
