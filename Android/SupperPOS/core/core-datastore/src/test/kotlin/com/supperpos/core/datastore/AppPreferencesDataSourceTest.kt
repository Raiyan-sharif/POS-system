package com.supperpos.core.datastore

import com.supperpos.core.common.CurrencyGrouping
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class TestInMemoryAppPreferencesDataSource : AppPreferencesDataSource(mockk(relaxed = true)) {
    private val state = MutableStateFlow(AppPreferences())
    private val cursors = mutableMapOf<String, Long>()

    override val preferences: Flow<AppPreferences> = state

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

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        state.value = state.value.copy(onboardingCompleted = completed)
    }

    override suspend fun setLocalization(
        languageCode: String,
        useBanglaDigits: Boolean,
        currencySymbol: String,
        grouping: CurrencyGrouping
    ) {
        state.value = state.value.copy(
            languageCode = languageCode,
            useBanglaDigits = useBanglaDigits,
            currencySymbol = currencySymbol,
            currencyGrouping = grouping
        )
    }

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

    override suspend fun getCollectionCursor(collection: String): Long = cursors[collection] ?: 0L
    override suspend fun setCollectionCursor(collection: String, serverUpdatedAt: Long) {
        cursors[collection] = serverUpdatedAt
    }
}

class AppPreferencesDataSourceTest {

    @Test
    fun `updates session localization and collection cursors`() = runTest {
        val source = TestInMemoryAppPreferencesDataSource()

        source.completeOnboardingSetup(
            businessId = "biz-1",
            branchId = "br-1",
            deviceId = "dev-1",
            deviceCode = "D02",
            currentUserId = "usr-1",
            languageCode = "bn",
            useBanglaDigits = true,
            currencySymbol = "৳",
            grouping = CurrencyGrouping.SOUTH_ASIAN
        )
        source.setCollectionCursor("products", 1_750_000_000_000L)

        val prefs = source.preferences.first()
        assertEquals("biz-1", prefs.businessId)
        assertEquals("br-1", prefs.branchId)
        assertEquals("D02", prefs.deviceCode)
        assertTrue(prefs.onboardingCompleted)
        assertEquals("bn", prefs.languageCode)
        assertTrue(prefs.useBanglaDigits)
        assertEquals(1_750_000_000_000L, source.getCollectionCursor("products"))
        assertEquals(0L, source.getCollectionCursor("sales"))
    }
}
