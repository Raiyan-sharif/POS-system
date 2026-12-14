package com.supperpos.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.designsystem.theme.SupperPosDimens
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.TaxMode

const val ONBOARDING_ROUTE = "onboarding"

@Composable
fun OnboardingScreen(modifier: Modifier = Modifier, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    OnboardingWizardContent(
        state = state,
        onUpdateBusiness = { biz, owner, phone, email, pass, brName, brCode ->
            viewModel.updateBusinessInfo(biz, owner, phone, email, pass, brName, brCode)
        },
        onOtpCodeChange = viewModel::updateOtpCode,
        onSendOtp = viewModel::sendOtp,
        onVerifyOtp = viewModel::verifyOtp,
        onUpdateProfile = { type, curr, lang, bnDigits, tax, header, footer ->
            viewModel.updateStoreProfile(type, curr, lang, bnDigits, tax, header, footer)
        },
        onUpdateSecurity = { pin, confirm, seed ->
            viewModel.updateSecurityAndSeed(pin, confirm, seed)
        },
        onNext = viewModel::nextStep,
        onBack = viewModel::previousStep,
        onSubmit = viewModel::submitSetup,
        modifier = modifier
    )
}

@Composable
fun OnboardingWizardContent(
    state: OnboardingUiState,
    onUpdateBusiness: (String?, String?, String?, String?, String?, String?, String?) -> Unit,
    onOtpCodeChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onUpdateProfile: (BusinessType?, String?, String?, Boolean?, TaxMode?, String?, String?) -> Unit,
    onUpdateSecurity: (String?, String?, Boolean?) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SupperPosDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.feature_onboarding_title),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = stringResource(R.string.onboarding_step_label, state.step + 1, 3),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LinearProgressIndicator(
            progress = { (state.step + 1) / 3f },
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (state.step) {
                    0 -> BusinessRegistrationStep(
                        state = state,
                        onUpdateBusiness = onUpdateBusiness,
                        onOtpCodeChange = onOtpCodeChange,
                        onSendOtp = onSendOtp,
                        onVerifyOtp = onVerifyOtp
                    )
                    1 -> StoreProfileStep(state = state, onUpdateProfile = onUpdateProfile)
                    else -> SecurityAndSampleStep(state = state, onUpdateSecurity = onUpdateSecurity)
                }

                if (!state.statusMessage.isNullOrBlank()) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        OnboardingStepButtons(
            step = state.step,
            isSubmitting = state.isSubmitting,
            onBack = onBack,
            onNext = onNext,
            onSubmit = onSubmit
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun OnboardingStepButtons(
    step: Int,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSubmit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (step > 0) {
            OutlinedButton(
                onClick = onBack,
                enabled = !isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SupperPosDimens.PosButtonMinHeight)
            ) {
                Text(stringResource(R.string.onboarding_back))
            }
        }
        if (step < 2) {
            Button(
                onClick = onNext,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SupperPosDimens.PosButtonMinHeight)
            ) {
                Text(stringResource(R.string.onboarding_next))
            }
        } else {
            Button(
                onClick = onSubmit,
                enabled = !isSubmitting,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SupperPosDimens.PosButtonMinHeight)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(stringResource(R.string.onboarding_finish))
                }
            }
        }
    }
}

@Composable
private fun BusinessRegistrationStep(
    state: OnboardingUiState,
    onUpdateBusiness: (String?, String?, String?, String?, String?, String?, String?) -> Unit,
    onOtpCodeChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onVerifyOtp: () -> Unit
) {
    OutlinedTextField(
        value = state.businessName,
        onValueChange = { onUpdateBusiness(it, null, null, null, null, null, null) },
        label = { Text(stringResource(R.string.onboarding_business_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = state.ownerName,
        onValueChange = { onUpdateBusiness(null, it, null, null, null, null, null) },
        label = { Text(stringResource(R.string.onboarding_owner_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = state.phone,
        onValueChange = { onUpdateBusiness(null, null, it, null, null, null, null) },
        label = { Text(stringResource(R.string.onboarding_phone)) },
        placeholder = { Text("01XXXXXXXXX") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    PhoneOtpRow(
        otpVerificationId = state.otpVerificationId,
        otpVerified = state.otpVerified,
        otpCode = state.otpCode,
        onOtpCodeChange = onOtpCodeChange,
        onSendOtp = onSendOtp,
        onVerifyOtp = onVerifyOtp
    )
    BranchFieldsRow(
        branchName = state.branchName,
        branchCode = state.branchCode,
        onBranchNameChange = { onUpdateBusiness(null, null, null, null, null, it, null) },
        onBranchCodeChange = { onUpdateBusiness(null, null, null, null, null, null, it) }
    )
    OutlinedTextField(
        value = state.email,
        onValueChange = { onUpdateBusiness(null, null, null, it, null, null, null) },
        label = { Text(stringResource(R.string.onboarding_email_optional)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = state.password,
        onValueChange = { onUpdateBusiness(null, null, null, null, it, null, null) },
        label = { Text(stringResource(R.string.onboarding_password_optional)) },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PhoneOtpRow(
    otpVerificationId: String?,
    otpVerified: Boolean,
    otpCode: String,
    onOtpCodeChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onVerifyOtp: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(onClick = onSendOtp) {
            Text(stringResource(R.string.onboarding_send_otp))
        }
        if (otpVerificationId != null && !otpVerified) {
            OutlinedTextField(
                value = otpCode,
                onValueChange = onOtpCodeChange,
                label = { Text(stringResource(R.string.onboarding_otp_code)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onVerifyOtp) {
                Text(stringResource(R.string.onboarding_verify_otp))
            }
        }
    }
}

@Composable
private fun BranchFieldsRow(
    branchName: String,
    branchCode: String,
    onBranchNameChange: (String) -> Unit,
    onBranchCodeChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = branchName,
            onValueChange = onBranchNameChange,
            label = { Text(stringResource(R.string.onboarding_branch_name)) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = branchCode,
            onValueChange = onBranchCodeChange,
            label = { Text(stringResource(R.string.onboarding_branch_code)) },
            singleLine = true,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoreProfileStep(
    state: OnboardingUiState,
    onUpdateProfile: (BusinessType?, String?, String?, Boolean?, TaxMode?, String?, String?) -> Unit
) {
    Text(
        text = stringResource(R.string.onboarding_business_type),
        style = MaterialTheme.typography.titleMedium
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BusinessType.entries.forEach { type ->
            FilterChip(
                selected = state.businessType == type,
                onClick = { onUpdateProfile(type, null, null, null, null, null, null) },
                label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) }
            )
        }
    }

    CurrencyAndLanguageRow(
        currencySymbol = state.currencySymbol,
        languageCode = state.languageCode,
        onCurrencyChange = { onUpdateProfile(null, it, null, null, null, null, null) },
        onLanguageChange = { onUpdateProfile(null, null, it, null, null, null, null) }
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.onboarding_bangla_digits))
        Switch(
            checked = state.useBanglaDigits,
            onCheckedChange = { onUpdateProfile(null, null, null, it, null, null, null) }
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TaxMode.entries.forEach { mode ->
            FilterChip(
                selected = state.taxMode == mode,
                onClick = { onUpdateProfile(null, null, null, null, mode, null, null) },
                label = { Text("VAT ${mode.name.lowercase().replaceFirstChar { it.uppercase() }}") }
            )
        }
    }

    OutlinedTextField(
        value = state.receiptHeader,
        onValueChange = { onUpdateProfile(null, null, null, null, null, it, null) },
        label = { Text(stringResource(R.string.onboarding_receipt_header)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = state.receiptFooter,
        onValueChange = { onUpdateProfile(null, null, null, null, null, null, it) },
        label = { Text(stringResource(R.string.onboarding_receipt_footer)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CurrencyAndLanguageRow(
    currencySymbol: String,
    languageCode: String,
    onCurrencyChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = currencySymbol,
            onValueChange = onCurrencyChange,
            label = { Text(stringResource(R.string.onboarding_currency)) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = languageCode == "en",
                onClick = { onLanguageChange("en") },
                label = { Text("English") }
            )
            FilterChip(
                selected = languageCode == "bn",
                onClick = { onLanguageChange("bn") },
                label = { Text("বাংলা") }
            )
        }
    }
}

@Composable
private fun SecurityAndSampleStep(state: OnboardingUiState, onUpdateSecurity: (String?, String?, Boolean?) -> Unit) {
    OutlinedTextField(
        value = state.ownerPin,
        onValueChange = { onUpdateSecurity(it, null, null) },
        label = { Text(stringResource(R.string.onboarding_owner_pin)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = state.confirmPin,
        onValueChange = { onUpdateSecurity(null, it, null) },
        label = { Text(stringResource(R.string.onboarding_confirm_pin)) },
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.onboarding_load_samples),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = stringResource(R.string.onboarding_load_samples_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = state.loadSampleProducts,
            onCheckedChange = { onUpdateSecurity(null, null, it) }
        )
    }
}
