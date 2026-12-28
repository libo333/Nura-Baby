package com.nurababy.app.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationRulesTest {

    @Test
    fun firstTimeUidIsReported() {
        assertTrue(RegistrationRules.shouldReportRegister("1099", emptySet()))
    }

    @Test
    fun alreadyRegisteredUidIsNotReportedAgain() {
        assertFalse(RegistrationRules.shouldReportRegister("1099", setOf("1099", "2000")))
    }

    @Test
    fun blankUidIsNeverReported() {
        assertFalse(RegistrationRules.shouldReportRegister("", emptySet()))
        assertFalse(RegistrationRules.shouldReportRegister("   ", emptySet()))
    }
}
