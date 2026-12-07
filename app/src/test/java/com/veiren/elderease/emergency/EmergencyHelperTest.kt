package com.veiren.elderease.emergency

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyHelperTest {

    @Test fun `phone numbers keep digits and a leading plus`() {
        assertEquals("09171234567", EmergencyHelper.cleanNumber("0917 123 4567"))
        assertEquals("+639171234567", EmergencyHelper.cleanNumber(" +63 (917) 123-4567 "))
        assertEquals("", EmergencyHelper.cleanNumber("call me"))
    }

    @Test fun `sos message names the person and omits location when unknown`() {
        val message = EmergencyHelper.sosMessage("Lola Nena", null)
        assertTrue(message.contains("Lola Nena"))
        assertFalse(message.contains("maps.google.com"))
    }
}
