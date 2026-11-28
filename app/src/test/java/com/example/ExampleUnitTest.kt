package com.example

import com.example.database.AlarmSoundType
import com.example.database.PinHasher
import com.example.database.SensitivityLevel
import com.example.database.firestore.PremiumPlan
import com.example.database.firestore.SecurityEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun pin_hasher_salts_and_verifies_correctly() {
        val salt1 = PinHasher.generateSalt()
        val salt2 = PinHasher.generateSalt()
        assertNotEquals(salt1, salt2)

        val hash = PinHasher.hashPin("1234", salt1)
        assertTrue(PinHasher.verifyPin("1234", salt1, hash))
        assertFalse(PinHasher.verifyPin("9999", salt1, hash))
        assertFalse(PinHasher.verifyPin("1234", salt2, hash))
    }

    @Test
    fun enum_fallbacks_handle_unknown_values_safely() {
        assertEquals(SensitivityLevel.MEDIUM, SensitivityLevel.fromString("UNKNOWN"))
        assertEquals(AlarmSoundType.SIREN, AlarmSoundType.fromString("INVALID"))
        assertEquals(PremiumPlan.FREE, PremiumPlan.fromWire("unknown_plan"))
        assertEquals(SecurityEventType.LOCATION_UPDATE, SecurityEventType.fromRaw("NON_EXISTENT"))
    }
}
