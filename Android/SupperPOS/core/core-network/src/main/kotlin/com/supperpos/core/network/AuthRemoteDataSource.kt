package com.supperpos.core.network

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.UuidV7
import javax.inject.Inject
import javax.inject.Singleton

data class BusinessRegistrationRequest(
    val businessName: String,
    val ownerName: String,
    val phone: String,
    val email: String,
    val password: String
)

data class BusinessRegistrationResponse(
    val businessId: String,
    val ownerUid: String,
    val deviceCode: String,
    val isOfflineProvisioned: Boolean
)

data class DeviceRegistrationResponse(val deviceId: String, val deviceCode: String, val isOfflineProvisioned: Boolean)

interface AuthRemoteDataSource {
    suspend fun sendPhoneOtp(phone: String): AppResult<String>
    suspend fun verifyPhoneOtp(verificationId: String, code: String): AppResult<Unit>
    suspend fun registerBusinessAccount(request: BusinessRegistrationRequest): AppResult<BusinessRegistrationResponse>
    suspend fun signInBusinessAccount(email: String, password: String): AppResult<String>
    suspend fun registerDevice(
        businessId: String,
        branchId: String,
        deviceName: String
    ): AppResult<DeviceRegistrationResponse>
}

/**
 * Offline-safe fallback implementation used until Firebase `google-services.json`
 * or a custom REST backend is configured.
 */
@Singleton
class OfflineCapableAuthRemoteDataSource @Inject constructor() : AuthRemoteDataSource {

    override suspend fun sendPhoneOtp(phone: String): AppResult<String> =
        AppResult.Success("offline-otp-${UuidV7.generate()}")

    override suspend fun verifyPhoneOtp(verificationId: String, code: String): AppResult<Unit> =
        if (code.length in 4..6 && code.all { it.isDigit() }) {
            AppResult.Success(Unit)
        } else {
            AppResult.Error("Enter a valid 4-6 digit verification code")
        }

    override suspend fun registerBusinessAccount(
        request: BusinessRegistrationRequest
    ): AppResult<BusinessRegistrationResponse> = AppResult.Success(
        BusinessRegistrationResponse(
            businessId = UuidV7.generate(),
            ownerUid = UuidV7.generate(),
            deviceCode = "D01",
            isOfflineProvisioned = true
        )
    )

    override suspend fun signInBusinessAccount(email: String, password: String): AppResult<String> =
        if (email.isNotBlank() && password.length >= 6) {
            AppResult.Success(UuidV7.generate())
        } else {
            AppResult.Error("Invalid email or password")
        }

    override suspend fun registerDevice(
        businessId: String,
        branchId: String,
        deviceName: String
    ): AppResult<DeviceRegistrationResponse> = AppResult.Success(
        DeviceRegistrationResponse(
            deviceId = UuidV7.generate(),
            deviceCode = "D01",
            isOfflineProvisioned = true
        )
    )
}
