package com.remontyash.relay

import com.remontyash.relay.core.ErrorHumanizer
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.data.AppSettings
import com.remontyash.relay.data.BackdropPreset
import com.remontyash.relay.data.RoutingMode
import com.remontyash.relay.ui.theme.glassPaletteFor
import com.remontyash.relay.ui.theme.tuneBackdropPalette
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class UiAndErrorTest {
    private val testJson = Json { ignoreUnknownKeys = true }

    private fun luminance(r: Float, g: Float, b: Float): Float {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        return (mx + mn) * 0.5f
    }

    @Test
    fun lightModePaletteClampsPreventMuddyBackgroundAcrossExtremeSliders() {
        val hueShifts = listOf(-180, -90, 0, 75, 180)
        val saturations = listOf(40, 105, 150)

        for (preset in BackdropPreset.entries) {
            val base = glassPaletteFor(preset, dark = false)
            for (hue in hueShifts) {
                for (sat in saturations) {
                    val tuned = tuneBackdropPalette(base, dark = false, hueShiftDeg = hue, saturationPct = sat)
                    val bgL = luminance(tuned.bgBase.red, tuned.bgBase.green, tuned.bgBase.blue)
                    val coreL = luminance(tuned.orbCore.red, tuned.orbCore.green, tuned.orbCore.blue)
                    val midL = luminance(tuned.orbMid.red, tuned.orbMid.green, tuned.orbMid.blue)
                    val accL = luminance(tuned.accent.red, tuned.accent.green, tuned.accent.blue)

                    assertTrue("bgBase too dark for $preset hue=$hue sat=$sat: $bgL", bgL >= 0.93f)
                    assertTrue("orbCore too dark for $preset hue=$hue sat=$sat: $coreL", coreL >= 0.77f)
                    assertTrue("orbMid too dark for $preset hue=$hue sat=$sat: $midL", midL >= 0.65f)
                    assertTrue("accent too bright for light text/buttons $preset hue=$hue sat=$sat: $accL", accL <= 0.48f)
                }
            }
        }
    }

    @Test
    fun errorHumanizerTranslatesHttpAndNetworkErrorsWithoutRawJargon() {
        val http500 = ErrorHumanizer.humanize("Сервер подписки вернул HTTP 500")
        assertEquals(ErrorKind.SERVER, http500.kind)
        assertFalse(http500.message.contains("500"))
        assertEquals("HTTP 500", http500.detail)

        val dns = ErrorHumanizer.humanize("Ошибка загрузки (UnknownHostException)")
        assertEquals(ErrorKind.NETWORK, dns.kind)
        assertTrue(dns.title.contains("сети", ignoreCase = true))

        val emptySub = ErrorHumanizer.humanize("Подписка загружена, но валидные узлы не найдены")
        assertEquals(ErrorKind.SUBSCRIPTION, emptySub.kind)
        assertFalse(emptySub.message.contains("узл", ignoreCase = true))

        val generic = ErrorHumanizer.humanize("Узел недоступен; проверка узла, узлу, узлом, узле, узлы, узлов, узлам, узлами, узлах")
        assertFalse(generic.message.contains("узел", ignoreCase = true))
        assertFalse(generic.message.contains("узл", ignoreCase = true))
        assertTrue(generic.message.startsWith("Сервер "))
        assertTrue(generic.message.contains("сервера"))
        assertTrue(generic.message.contains("серверах"))
    }

    @Test
    fun opticalUiFlagDefaultsOnAndDecodesLegacySettingsCleanly() {
        val defaults = AppSettings()
        assertTrue(defaults.opticalUiEnabled)
        assertEquals(BackdropPreset.ASTAT_OBSIDIAN, defaults.opticalBackdropPreset)
        assertEquals(88, defaults.fluteStrength)
        assertEquals(13, BackdropPreset.entries.size)
        assertEquals("Список", RoutingMode.RU_BLOCKED.shortLabel)

        val legacyJson = """{"darkMode":true,"backdropPreset":"SPOTIFY_WRAPPED","backdropIntensity":90}"""
        val decoded = testJson.decodeFromString<AppSettings>(legacyJson)
        assertTrue(decoded.opticalUiEnabled)
        assertEquals(BackdropPreset.SPOTIFY_WRAPPED, decoded.backdropPreset)
        assertEquals(BackdropPreset.ASTAT_OBSIDIAN, decoded.opticalBackdropPreset)
        assertEquals(88, decoded.fluteStrength)

        val optOutJson = """{"opticalUiEnabled":false}"""
        assertFalse(testJson.decodeFromString<AppSettings>(optOutJson).opticalUiEnabled)
    }
}
