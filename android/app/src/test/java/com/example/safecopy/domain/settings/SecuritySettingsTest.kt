package com.example.safecopy.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SecuritySettingsTest {

    @Test
    fun `secure defaults match the original application behavior`() {
        val settings = SecuritySettings()

        assertEquals(1, settings.autoLockMinutes)
        assertEquals(true, settings.blockScreenshots)
        assertEquals(true, settings.hideInRecents)
    }

    @Test
    fun `all offered auto lock intervals are accepted`() {
        SecuritySettings.AUTO_LOCK_OPTIONS.forEach { minutes ->
            assertEquals(minutes, SecuritySettings(autoLockMinutes = minutes).autoLockMinutes)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `unsupported auto lock interval is rejected`() {
        SecuritySettings(autoLockMinutes = 0)
    }
}
