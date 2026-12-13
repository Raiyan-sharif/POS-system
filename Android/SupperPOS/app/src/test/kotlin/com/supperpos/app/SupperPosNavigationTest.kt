package com.supperpos.app

import com.supperpos.app.navigation.SecondaryDestination
import com.supperpos.app.navigation.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupperPosNavigationTest {

    @Test
    fun `top level destinations include sell products reports and more`() {
        assertEquals(4, TopLevelDestination.entries.size)
        val routes = TopLevelDestination.entries.map { it.route }.toSet()
        assertTrue(routes.containsAll(setOf("sales", "products", "reports", "more")))
    }

    @Test
    fun `all navigation routes are unique`() {
        val allRoutes = TopLevelDestination.entries.map { it.route } +
            SecondaryDestination.entries.map { it.route }
        assertEquals(allRoutes.size, allRoutes.toSet().size)
    }
}
