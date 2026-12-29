package com.zahira.launcher.data

import org.junit.Assert.*
import org.junit.Test

class PinHasherTest {
    @Test fun saltIsRandomAndHashIsDeterministic() {
        val salt = PinHasher.newSalt()
        assertNotEquals(salt, PinHasher.newSalt())
        assertEquals(PinHasher.hash("1234", salt), PinHasher.hash("1234", salt))
    }
    @Test fun correctPinAuthenticatesAndWrongPinFails() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("1234", salt)
        assertTrue(PinHasher.verify("1234", salt, hash))
        assertFalse(PinHasher.verify("4321", salt, hash))
        assertNotEquals(hash, PinHasher.hash("1234", PinHasher.newSalt()))
    }
}
