package com.example.safecopy.data.settings

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.safecopy.domain.watermark.WatermarkDetails
import com.example.safecopy.domain.watermark.WatermarkTemplate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SecuritySettingsRepositoryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefsName = "test_security_settings_${UUID.randomUUID()}"
    private val testContext = object : ContextWrapper(context) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            baseContext.getSharedPreferences(prefsName, mode)
    }

    @After
    fun removeTestPreferences() {
        context.deleteSharedPreferences(prefsName)
    }

    @Test
    fun missingOrInvalidTemplateFallsBackToDefault() {
        assertEquals(WatermarkTemplate.DEFAULT.pattern, repository().settings.value.watermarkTemplate.pattern)

        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertTrue(prefs.edit().putString("watermark_template", "{код}").commit())
        assertEquals(WatermarkTemplate.DEFAULT.pattern, repository().settings.value.watermarkTemplate.pattern)
    }

    @Test
    fun savingAndResettingTemplateSurviveRepositoryRecreation() {
        val template = checkNotNull(WatermarkTemplate.parse("{код} / {дата} / {получатель} / {цель}"))
        val initial = repository()
        initial.setAutoLockMinutes(5)
        assertTrue(initial.setWatermarkTemplate(template))

        val reopened = repository()
        val savedTemplate = reopened.settings.value.watermarkTemplate
        assertEquals(template.pattern, savedTemplate.pattern)
        val details = WatermarkDetails(
            code = "SC-7F3A",
            date = LocalDate.of(2026, 9, 6),
            recipient = "ИП\n  Петров",
            purpose = "Аренда",
            template = savedTemplate,
        )
        assertEquals("SC-7F3A / 06.09.2026 / ИП Петров / Аренда", details.text)
        assertEquals(5, reopened.settings.value.autoLockMinutes)
        assertTrue(reopened.setWatermarkTemplate(WatermarkTemplate.DEFAULT))

        assertEquals(WatermarkTemplate.DEFAULT.pattern, repository().settings.value.watermarkTemplate.pattern)
    }

    private fun repository() = SharedPreferencesSecuritySettingsRepository(testContext)
}
