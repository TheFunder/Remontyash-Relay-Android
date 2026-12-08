package com.remontyash.relay

import com.remontyash.relay.update.isNewerVersion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterVersionTest {
    @Test
    fun detectsNewerVersions() {
        assertTrue(isNewerVersion("v2.1.1", "2.1.0"))
        assertTrue(isNewerVersion("2.2.0", "2.1.9"))
        assertTrue(isNewerVersion("3.0", "2.9.9-debug"))
    }

    @Test
    fun ignoresSameOrOlder() {
        assertFalse(isNewerVersion("2.1.0", "2.1.0"))
        assertFalse(isNewerVersion("v2.0.9", "2.1.0"))
        assertFalse(isNewerVersion("2.1", "2.1.0"))
    }
}
