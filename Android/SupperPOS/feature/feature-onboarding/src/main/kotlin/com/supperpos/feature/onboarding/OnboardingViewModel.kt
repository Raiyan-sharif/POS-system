package com.supperpos.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.PinHasher
import com.supperpos.core.data.auth.OnboardingSetupRequest
import com.supperpos.core.data.auth.PhoneValidator
import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.TaxMode
import com.supperpos.core.network.AuthRemoteDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val step: Int = 0,
    val businessName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val email: String = "",
    val password: String = "",
    val branchName: String = "Main Branch",
    val branchCode: String = "DHK1",
    val otpVerificationId: String? = null,
    val otpCode: String = "",
    val otpVerified: Boolean = false,
    val businessType: BusinessType = BusinessType.GROCERY,
    val currencySymbol: String = "৳",
    val languageCode: String = "en",
    val useBanglaDigits: Boolean = false,
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping with us!",
    val ownerPin: String = "",
    val confirmPin: String = "",
    val loadSampleProducts: Boolean = true,
    val isSubmitting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val authRemoteDataSource: AuthRemoteDataSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun updateBusinessInfo(
        businessName: String? = null,
        ownerName: String? = null,
        phone: String? = null,
        email: String? = null,
        password: String? = null,
        branchName: String? = null,
        branchCode: String? = null
    ) {
        _uiState.update { s ->
            s.copy(
                businessName = businessName ?: s.businessName,
                ownerName = ownerName ?: s.ownerName,
                phone = phone ?: s.phone,
                email = email ?: s.email,
                password = password ?: s.password,
                branchName = branchName ?: s.branchName,
                branchCode = branchCode ?: s.branchCode,
                errorMessage = null
            )
        }
    }

    fun updateOtpCode(code: String) {
        _uiState.update { it.copy(otpCode = code.filter(Char::isDigit).take(6), errorMessage = null) }
    }

    fun sendOtp() {
        val phone = _uiState.value.phone.trim()
        if (!PhoneValidator.isValidBangladeshPhone(phone)) {
            _uiState.update { it.copy(errorMessage = "Enter a valid BD phone number (01XXXXXXXXX)") }
            return
        }
        viewModelScope.launch {
            when (val res = authRemoteDataSource.sendPhoneOtp(phone)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        otpVerificationId = res.data,
                        statusMessage = "OTP dispatched (enter any 4–6 digit code in offline mode)",
                        errorMessage = null
                    )
                }
                is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun verifyOtp() {
        val verificationId = _uiState.value.otpVerificationId ?: return
        val code = _uiState.value.otpCode
        viewModelScope.launch {
            when (val res = authRemoteDataSource.verifyPhoneOtp(verificationId, code)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(otpVerified = true, statusMessage = "Phone verified", errorMessage = null)
                }
                is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun updateStoreProfile(
        businessType: BusinessType? = null,
        currencySymbol: String? = null,
        languageCode: String? = null,
        useBanglaDigits: Boolean? = null,
        taxMode: TaxMode? = null,
        receiptHeader: String? = null,
        receiptFooter: String? = null
    ) {
        _uiState.update { s ->
            s.copy(
                businessType = businessType ?: s.businessType,
                currencySymbol = currencySymbol ?: s.currencySymbol,
                languageCode = languageCode ?: s.languageCode,
                useBanglaDigits = useBanglaDigits ?: s.useBanglaDigits,
                taxMode = taxMode ?: s.taxMode,
                receiptHeader = receiptHeader ?: s.receiptHeader,
                receiptFooter = receiptFooter ?: s.receiptFooter,
                errorMessage = null
            )
        }
    }

    fun updateSecurityAndSeed(
        ownerPin: String? = null,
        confirmPin: String? = null,
        loadSampleProducts: Boolean? = null
    ) {
        _uiState.update { s ->
            s.copy(
                ownerPin = ownerPin?.filter(Char::isDigit)?.take(6) ?: s.ownerPin,
                confirmPin = confirmPin?.filter(Char::isDigit)?.take(6) ?: s.confirmPin,
                loadSampleProducts = loadSampleProducts ?: s.loadSampleProducts,
                errorMessage = null
            )
        }
    }

    fun nextStep() {
        val s = _uiState.value
        if (s.step == 0) {
            val validationError = validateStepZero(s)
            if (validationError != null) {
                _uiState.update { it.copy(errorMessage = validationError) }
                return
            }
        }
        _uiState.update { it.copy(step = (it.step + 1).coerceAtMost(2), errorMessage = null) }
    }

    fun previousStep() {
        _uiState.update { it.copy(step = (it.step - 1).coerceAtLeast(0), errorMessage = null) }
    }

    fun submitSetup() {
        val s = _uiState.value
        val validationError = validateSetupSubmission(s)
        if (validationError != null) {
            _uiState.update { it.copy(step = validationError.first, errorMessage = validationError.second) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val result = sessionManager.completeOnboarding(
                OnboardingSetupRequest(
                    businessName = s.businessName,
                    ownerName = s.ownerName,
                    phone = s.phone,
                    email = s.email,
                    password = s.password,
                    branchName = s.branchName,
                    branchCode = s.branchCode,
                    businessType = s.businessType,
                    currencySymbol = s.currencySymbol,
                    languageCode = s.languageCode,
                    useBanglaDigits = s.useBanglaDigits,
                    taxMode = s.taxMode,
                    receiptHeader = s.receiptHeader.ifBlank { s.businessName },
                    receiptFooter = s.receiptFooter,
                    ownerPin = s.ownerPin,
                    loadSampleProducts = s.loadSampleProducts
                )
            )
            when (result) {
                is AppResult.Success -> _uiState.update { it.copy(isSubmitting = false) }
                is AppResult.Error -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = result.message)
                }
            }
        }
    }

    private fun validateSetupSubmission(s: OnboardingUiState): Pair<Int, String>? {
        val stepZeroError = validateStepZero(s)
        return when {
            stepZeroError != null -> 0 to stepZeroError
            !PinHasher.isValidPinFormat(s.ownerPin) -> s.step to "Owner PIN must be 4 to 6 numeric digits"
            s.ownerPin != s.confirmPin -> s.step to "PINs do not match"
            else -> null
        }
    }

    private fun validateStepZero(s: OnboardingUiState): String? = when {
        s.businessName.isBlank() -> "Business name is required"
        s.ownerName.isBlank() -> "Owner name is required"
        !PhoneValidator.isValidBangladeshPhone(s.phone) -> "Phone must be BD format 01XXXXXXXXX"
        s.branchCode.isBlank() -> "Branch code is required"
        else -> null
    }
}
