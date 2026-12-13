package com.supperpos.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.supperpos.core.common.CurrencyGrouping
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppPreferencesDataSourceTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    @Test
    fun `updates session localization and collection cursors`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tmpFolder.newFile("test_prefs.preferences_pb") }
        )
        val source = AppPreferencesDataSource(dataStore)

        source.setSessionContext(
            businessId = "biz-1",
            branchId = "br-1",
            deviceId = "dev-1",
            deviceCode = "D02"
        )
        source.setOnboardingCompleted(true)
        source.setLocalization(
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
