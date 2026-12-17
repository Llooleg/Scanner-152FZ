package com.example.safecopy.domain.auth

import com.example.safecopy.domain.settings.SecuritySettings
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import com.example.safecopy.domain.watermark.WatermarkTemplate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoLockControllerTest {

    @Test
    fun `unlocked session locks after selected interval`() = runTest {
        val session = unlockedSession()
        val settings = FakeSecuritySettingsRepository().apply { setAutoLockMinutes(5) }
        val controller = AutoLockController(session, settings, this)

        controller.onBackground()
        advanceTimeBy(5 * 60_000L - 1)
        assertTrue(session.isUnlocked.value)

        advanceTimeBy(1)
        runCurrent()
        assertFalse(session.isUnlocked.value)
    }

    @Test
    fun `returning to foreground cancels pending lock`() = runTest {
        val session = unlockedSession()
        val controller = AutoLockController(session, FakeSecuritySettingsRepository(), this)

        controller.onBackground()
        advanceTimeBy(30_000L)
        controller.onForeground()
        advanceTimeBy(60_000L)
        runCurrent()

        assertTrue(session.isUnlocked.value)
    }

    @Test
    fun `going background again restarts interval`() = runTest {
        val session = unlockedSession()
        val controller = AutoLockController(session, FakeSecuritySettingsRepository(), this)

        controller.onBackground()
        advanceTimeBy(30_000L)
        controller.onBackground()
        advanceTimeBy(59_999L)
        assertTrue(session.isUnlocked.value)

        advanceTimeBy(1)
        runCurrent()
        assertFalse(session.isUnlocked.value)
    }

    @Test
    fun `locked session stays locked without timer`() = runTest {
        val session = SessionManager()
        val controller = AutoLockController(session, FakeSecuritySettingsRepository(), this)

        controller.onBackground()
        advanceTimeBy(60_000L)
        runCurrent()

        assertFalse(session.isUnlocked.value)
    }

    private fun unlockedSession() = SessionManager().apply {
        unlock(MasterKey.adopt(ByteArray(MasterKey.SIZE_BYTES) { 7 }))
    }

    private class FakeSecuritySettingsRepository : SecuritySettingsRepository {
        override val settings = MutableStateFlow(SecuritySettings())

        override fun setAutoLockMinutes(minutes: Int) {
            settings.value = settings.value.copy(autoLockMinutes = minutes)
        }

        override fun setBlockScreenshots(enabled: Boolean) {
            settings.value = settings.value.copy(blockScreenshots = enabled)
        }

        override fun setHideInRecents(enabled: Boolean) {
            settings.value = settings.value.copy(hideInRecents = enabled)
        }

        override fun setWatermarkTemplate(template: WatermarkTemplate): Boolean {
            settings.value = settings.value.copy(watermarkTemplate = template)
            return true
        }
    }
}
