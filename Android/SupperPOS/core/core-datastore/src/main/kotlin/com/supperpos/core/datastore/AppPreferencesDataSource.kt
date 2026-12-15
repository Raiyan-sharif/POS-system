package com.supperpos.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.common.MoneyFormatConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppPreferences(
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val deviceCode: String = "D01",
    val currentUserId: String = "",
    val activeShiftId: String = "",
    val onboardingCompleted: Boolean = false,
    val languageCode: String = "en",
    val useBanglaDigits: Boolean = false,
    val currencySymbol: String = "৳",
    val currencyGrouping: CurrencyGrouping = CurrencyGrouping.SOUTH_ASIAN,
    val autoLockMinutes: Int = 5,
    val requirePinForRefunds: Boolean = true,
    val allowNegativeStock: Boolean = true,
    val wifiOnlySync: Boolean = false,
    val lastSyncAtMillis: Long = 0L,
    val serverClockOffsetMillis: Long = 0L
) {
    fun toMoneyFormatConfig(): MoneyFormatConfig = MoneyFormatConfig(
        currencySymbol = currencySymbol,
        grouping = currencyGrouping,
        useBanglaDigits = useBanglaDigits
    )
}

@Singleton
open class AppPreferencesDataSource @Inject constructor(private val dataStore: DataStore<Preferences>) {
    open val preferences: Flow<AppPreferences> = dataStore.data.map { prefs ->
        AppPreferences(
            businessId = prefs[KEY_BUSINESS_ID].orEmpty(),
            branchId = prefs[KEY_BRANCH_ID].orEmpty(),
            deviceId = prefs[KEY_DEVICE_ID].orEmpty(),
            deviceCode = prefs[KEY_DEVICE_CODE] ?: "D01",
            currentUserId = prefs[KEY_CURRENT_USER_ID].orEmpty(),
            activeShiftId = prefs[KEY_ACTIVE_SHIFT_ID].orEmpty(),
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            languageCode = prefs[KEY_LANGUAGE_CODE] ?: "en",
            useBanglaDigits = prefs[KEY_USE_BANGLA_DIGITS] ?: false,
            currencySymbol = prefs[KEY_CURRENCY_SYMBOL] ?: "৳",
            currencyGrouping = prefs[KEY_CURRENCY_GROUPING]
                ?.let { runCatching { CurrencyGrouping.valueOf(it) }.getOrNull() }
                ?: CurrencyGrouping.SOUTH_ASIAN,
            autoLockMinutes = prefs[KEY_AUTO_LOCK_MINUTES] ?: 5,
            requirePinForRefunds = prefs[KEY_REQUIRE_PIN_REFUNDS] ?: true,
            allowNegativeStock = prefs[KEY_ALLOW_NEGATIVE_STOCK] ?: true,
            wifiOnlySync = prefs[KEY_WIFI_ONLY_SYNC] ?: false,
            lastSyncAtMillis = prefs[KEY_LAST_SYNC_AT] ?: 0L,
            serverClockOffsetMillis = prefs[KEY_SERVER_CLOCK_OFFSET] ?: 0L
        )
    }

    open suspend fun setSessionContext(businessId: String, branchId: String, deviceId: String, deviceCode: String) {
        dataStore.edit { prefs ->
            prefs[KEY_BUSINESS_ID] = businessId
            prefs[KEY_BRANCH_ID] = branchId
            prefs[KEY_DEVICE_ID] = deviceId
            prefs[KEY_DEVICE_CODE] = deviceCode
        }
    }

    open suspend fun completeOnboardingSetup(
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
        dataStore.edit { prefs ->
            prefs[KEY_BUSINESS_ID] = businessId
            prefs[KEY_BRANCH_ID] = branchId
            prefs[KEY_DEVICE_ID] = deviceId
            prefs[KEY_DEVICE_CODE] = deviceCode
            prefs[KEY_CURRENT_USER_ID] = currentUserId
            prefs[KEY_LANGUAGE_CODE] = languageCode
            prefs[KEY_USE_BANGLA_DIGITS] = useBanglaDigits
            prefs[KEY_CURRENCY_SYMBOL] = currencySymbol
            prefs[KEY_CURRENCY_GROUPING] = grouping.name
            prefs[KEY_ONBOARDING_COMPLETED] = true
        }
    }

    open suspend fun setCurrentUser(userId: String) {
        dataStore.edit { prefs -> prefs[KEY_CURRENT_USER_ID] = userId }
    }

    open suspend fun setActiveShift(shiftId: String) {
        dataStore.edit { prefs -> prefs[KEY_ACTIVE_SHIFT_ID] = shiftId }
    }

    open suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    open suspend fun setLocalization(
        languageCode: String,
        useBanglaDigits: Boolean,
        currencySymbol: String,
        grouping: CurrencyGrouping
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_LANGUAGE_CODE] = languageCode
            prefs[KEY_USE_BANGLA_DIGITS] = useBanglaDigits
            prefs[KEY_CURRENCY_SYMBOL] = currencySymbol
            prefs[KEY_CURRENCY_GROUPING] = grouping.name
        }
    }

    suspend fun setSecurityPreferences(
        autoLockMinutes: Int,
        requirePinForRefunds: Boolean,
        allowNegativeStock: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_LOCK_MINUTES] = autoLockMinutes
            prefs[KEY_REQUIRE_PIN_REFUNDS] = requirePinForRefunds
            prefs[KEY_ALLOW_NEGATIVE_STOCK] = allowNegativeStock
        }
    }

    open suspend fun setSyncMetadata(
        wifiOnlySync: Boolean? = null,
        lastSyncAtMillis: Long? = null,
        serverClockOffsetMillis: Long? = null
    ) {
        dataStore.edit { prefs ->
            wifiOnlySync?.let { prefs[KEY_WIFI_ONLY_SYNC] = it }
            lastSyncAtMillis?.let { prefs[KEY_LAST_SYNC_AT] = it }
            serverClockOffsetMillis?.let { prefs[KEY_SERVER_CLOCK_OFFSET] = it }
        }
    }

    open suspend fun getCollectionCursor(collection: String): Long {
        val key = longPreferencesKey("pull_cursor_$collection")
        return dataStore.data.first()[key] ?: 0L
    }

    open suspend fun setCollectionCursor(collection: String, serverUpdatedAt: Long) {
        val key = longPreferencesKey("pull_cursor_$collection")
        dataStore.edit { prefs -> prefs[key] = serverUpdatedAt }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_BUSINESS_ID = stringPreferencesKey("business_id")
        private val KEY_BRANCH_ID = stringPreferencesKey("branch_id")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_DEVICE_CODE = stringPreferencesKey("device_code")
        private val KEY_CURRENT_USER_ID = stringPreferencesKey("current_user_id")
        private val KEY_ACTIVE_SHIFT_ID = stringPreferencesKey("active_shift_id")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_LANGUAGE_CODE = stringPreferencesKey("language_code")
        private val KEY_USE_BANGLA_DIGITS = booleanPreferencesKey("use_bangla_digits")
        private val KEY_CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        private val KEY_CURRENCY_GROUPING = stringPreferencesKey("currency_grouping")
        private val KEY_AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        private val KEY_REQUIRE_PIN_REFUNDS = booleanPreferencesKey("require_pin_refunds")
        private val KEY_ALLOW_NEGATIVE_STOCK = booleanPreferencesKey("allow_negative_stock")
        private val KEY_WIFI_ONLY_SYNC = booleanPreferencesKey("wifi_only_sync")
        private val KEY_LAST_SYNC_AT = longPreferencesKey("last_sync_at")
        private val KEY_SERVER_CLOCK_OFFSET = longPreferencesKey("server_clock_offset")
    }
}
