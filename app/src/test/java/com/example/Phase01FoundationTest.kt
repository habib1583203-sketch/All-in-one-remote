package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.compat.DeviceCompatibility
import com.example.core.compat.OemBucket
import com.example.core.compat.PerformanceTier
import com.example.core.contracts.PlatformArchitectureCatalog
import com.example.core.diagnostics.StartupMetrics
import com.example.core.i18n.MultilingualTextPolicy
import com.example.core.i18n.SupportedScript
import com.example.ui.components.AllInOneTopBar
import com.example.ui.navigation.MainDestination
import com.example.ui.theme.AllInOneRemoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase01FoundationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetMetrics() {
        StartupMetrics.resetForTesting()
    }

    @Test
    fun `architecture catalog defines all eleven foundation module contracts`() {
        val modules = PlatformArchitectureCatalog.modules
        assertEquals(11, modules.size)
        assertEquals((1..11).toList(), modules.map { it.number })
        modules.forEach { mod ->
            assertTrue("Missing name for module ${mod.number}", mod.name.isNotBlank())
            assertTrue("Missing contract for module ${mod.number}", mod.contractName.endsWith("Contract"))
        }
    }

    @Test
    fun `primary navigation contains strictly four destinations without settings`() {
        val routes = MainDestination.entries.map { it.route }
        assertEquals(listOf("remote", "devices", "ai", "activity"), routes)
        assertFalse(routes.contains("settings"))
    }

    @Test
    fun `oem normalization recognizes all target global android manufacturers`() {
        assertEquals(OemBucket.SAMSUNG, DeviceCompatibility.normalizeOemBucket("samsung", "samsung"))
        assertEquals(OemBucket.TECNO, DeviceCompatibility.normalizeOemBucket("TECNO", "TECNO"))
        assertEquals(OemBucket.INFINIX, DeviceCompatibility.normalizeOemBucket("Infinix Mobility", "Infinix"))
        assertEquals(OemBucket.ITEL, DeviceCompatibility.normalizeOemBucket("itel", "itel"))
        assertEquals(OemBucket.VIVO, DeviceCompatibility.normalizeOemBucket("vivo", "vivo"))
        assertEquals(OemBucket.OPPO, DeviceCompatibility.normalizeOemBucket("OPPO", "OPPO"))
        assertEquals(OemBucket.ONEPLUS, DeviceCompatibility.normalizeOemBucket("OnePlus", "OnePlus"))
        assertEquals(OemBucket.XIAOMI, DeviceCompatibility.normalizeOemBucket("Xiaomi", "xiaomi"))
        assertEquals(OemBucket.REDMI, DeviceCompatibility.normalizeOemBucket("Xiaomi", "Redmi"))
        assertEquals(OemBucket.POCO, DeviceCompatibility.normalizeOemBucket("Xiaomi", "POCO"))
        assertEquals(OemBucket.HUAWEI, DeviceCompatibility.normalizeOemBucket("HUAWEI", "HUAWEI"))
        assertEquals(OemBucket.NOKIA, DeviceCompatibility.normalizeOemBucket("HMD Global", "Nokia"))
        assertEquals(OemBucket.REALME, DeviceCompatibility.normalizeOemBucket("realme", "realme"))
        assertEquals(OemBucket.MOTOROLA, DeviceCompatibility.normalizeOemBucket("motorola", "moto"))
        assertEquals(OemBucket.GOOGLE_PIXEL, DeviceCompatibility.normalizeOemBucket("Google", "google"))
        assertEquals(OemBucket.SONY, DeviceCompatibility.normalizeOemBucket("Sony", "Sony"))
        assertEquals(OemBucket.ASUS, DeviceCompatibility.normalizeOemBucket("asus", "asus"))
        assertEquals(OemBucket.OTHER, DeviceCompatibility.normalizeOemBucket("UnknownBrand", "generic"))
    }

    @Test
    fun `performance tier and huawei gms fallback behave honestly for low-ram and non-gms devices`() {
        assertEquals(PerformanceTier.REDUCED, DeviceCompatibility.resolvePerformanceTier(totalRamMb = 2048, isLowRamDevice = false))
        assertEquals(PerformanceTier.REDUCED, DeviceCompatibility.resolvePerformanceTier(totalRamMb = 6144, isLowRamDevice = true))
        assertEquals(PerformanceTier.BALANCED, DeviceCompatibility.resolvePerformanceTier(totalRamMb = 4096, isLowRamDevice = false))
        assertEquals(PerformanceTier.HIGH, DeviceCompatibility.resolvePerformanceTier(totalRamMb = 8192, isLowRamDevice = false))

        val notes = DeviceCompatibility.buildCompatibilityNotes(
            apiLevel = 34,
            oemBucket = OemBucket.HUAWEI,
            hasGooglePlayServices = false,
            isLowRamDevice = true,
            totalRamMb = 2048,
            hasIrEmitter = false
        )
        assertTrue(notes.any { it.contains("Huawei", ignoreCase = true) && it.contains("Google Play Services") })
        assertTrue(notes.any { it.contains("Lightweight visual mode", ignoreCase = true) })
        assertTrue(notes.any { it.contains("infrared", ignoreCase = true) })
    }

    @Test
    fun `startup metrics accurately record cold start first frame warm resume and trim memory`() {
        StartupMetrics.markProcessCreateStart(1_000L)
        StartupMetrics.recordAppCheckInit(14L)
        StartupMetrics.recordColdStartComposeMounted(1_085L)
        StartupMetrics.recordFirstFrameRendered(1_140L)
        StartupMetrics.recordBackgroundInit(42L)
        StartupMetrics.markWarmResumeStart(5_000L)
        StartupMetrics.recordWarmResumeComplete(5_028L)
        StartupMetrics.recordDeviceMemory(totalRamMb = 4096L, isLowRamDevice = false)
        StartupMetrics.recordTrimMemory(15)
        StartupMetrics.recordStartupError("test_phase", "sample non-fatal")

        val snap = StartupMetrics.snapshot()
        assertEquals(85L, snap.coldStartToComposeMs)
        assertEquals(140L, snap.firstFrameRenderMs)
        assertEquals(28L, snap.lastWarmResumeMs)
        assertEquals(14L, snap.appCheckInitMs)
        assertEquals(42L, snap.backgroundInitMs)
        assertEquals(4096L, snap.totalDeviceRamMb)
        assertEquals(1, snap.trimMemoryEvents)
        assertEquals(15, snap.lastTrimMemoryLevel)
        assertNotNull(snap.toDisplaySummary())
        assertTrue(snap.toDisplaySummary().contains("85 ms"))
        assertTrue(snap.toDisplaySummary().contains("140 ms"))
        assertTrue(snap.startupErrors.single().contains("test_phase"))
    }

    @Test
    fun `multilingual policy detects ltr and rtl scripts and rejects math unicode substitutes`() {
        assertEquals("en", MultilingualTextPolicy.DEFAULT_UI_LANGUAGE_CODE)
        assertEquals(SupportedScript.LATIN, MultilingualTextPolicy.detectPrimaryScript("Turn on living room TV"))
        assertEquals(LayoutDirection.Ltr, MultilingualTextPolicy.layoutDirectionForText("Turn on living room TV"))

        assertEquals(SupportedScript.ARABIC_SCRIPT, MultilingualTextPolicy.detectPrimaryScript("ٹی وی آن کریں"))
        assertEquals(LayoutDirection.Rtl, MultilingualTextPolicy.layoutDirectionForText("ټی وی چالان کړئ"))
        assertEquals(LayoutDirection.Rtl, MultilingualTextPolicy.layoutDirectionForText("شغّل التلفاز"))
        assertEquals(LayoutDirection.Rtl, MultilingualTextPolicy.layoutDirectionForText("تلویزیون را روشن کن"))

        assertEquals(SupportedScript.DEVANAGARI, MultilingualTextPolicy.detectPrimaryScript("टीवी चालू करें"))
        assertEquals(SupportedScript.CJK, MultilingualTextPolicy.detectPrimaryScript("打开客厅电视"))

        assertFalse(MultilingualTextPolicy.hasDisallowedMathUnicodeSubstitutes("اردو پښتو English"))
        assertTrue(MultilingualTextPolicy.hasDisallowedMathUnicodeSubstitutes("\uD835\uDC00\uD835\uDC01")) // 𝐀𝐁
    }

    @Test
    fun `top right overflow menu opens settings diagnostics compatibility updates and about`() {
        var opened = ""
        composeRule.setContent {
            AllInOneRemoteTheme {
                AllInOneTopBar(
                    title = "All In One Remote",
                    subtitle = "Unified Secure Control Hub",
                    onOpenSettings = { opened = "settings" },
                    onOpenDiagnostics = { opened = "diagnostics" },
                    onOpenCompatibility = { opened = "compatibility" },
                    onOpenUpdates = { opened = "updates" },
                    onOpenAbout = { opened = "about" }
                )
            }
        }
        composeRule.onNodeWithTag("overflow_menu_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_diagnostics").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_compatibility").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_updates").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_about").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        assertEquals("settings", opened)
    }
}
