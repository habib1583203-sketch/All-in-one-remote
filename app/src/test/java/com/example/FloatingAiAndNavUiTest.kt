package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.example.ai.VoiceUiState
import com.example.data.local.AppSettings
import com.example.data.local.DeviceEntity
import com.example.data.model.AiOverlayMode
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.ui.components.FloatingAiAssistantOverlay
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.AiUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class FloatingAiAndNavUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val hwNoIr = HardwareCapabilities(
        hasIrEmitter = false,
        hasBluetooth = true,
        isBluetoothEnabled = true,
        hasBle = true,
        hasWifi = true,
        isOnline = true,
        hasMicrophone = true,
        hasSpeechRecognizer = true,
        sdkInt = 36
    )

    private val tvDevice = DeviceEntity(
        id = "dev_tv",
        homeId = "h1",
        roomId = "r1",
        profileId = "tv_samsung",
        name = "Lounge TV",
        brand = "Samsung",
        model = "QLED",
        category = "ENTERTAINMENT",
        protocol = ProtocolType.WIFI_MDNS.name,
        address = "192.168.1.20:8002",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = "POWER,UP,DOWN,LEFT,RIGHT,OK,VOL_UP,VOL_DOWN,MUTE",
        isOnline = true,
        isPaired = true,
        connectionState = "CONNECTED"
    )

    private val fanDevice = DeviceEntity(
        id = "dev_fan",
        homeId = "h1",
        roomId = "r1",
        profileId = "fan_ceiling_ir",
        name = "Ceiling Fan",
        brand = "Orient",
        model = "Inverter Fan",
        category = "CLIMATE",
        protocol = ProtocolType.INFRARED.name,
        address = "Local IR",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "PENDING_HARDWARE",
        supportedCommandsCsv = "POWER,FAN_SPEED,SWING,TIMER",
        isOnline = false,
        isPaired = false,
        connectionState = "HW_CHECK_REQUIRED"
    )

    @Test
    fun `floating ai button displays only AI and opens compact chat sheet with expand minimize close`() {
        var mode by mutableStateOf(AiOverlayMode.COLLAPSED)
        var expandedClicked = false

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                Box(Modifier.fillMaxSize()) {
                    FloatingAiAssistantOverlay(
                        mode = mode,
                        savedXFraction = 1f,
                        savedYFraction = 0.8f,
                        onPositionChanged = { _, _ -> },
                        onOpenCompact = { mode = AiOverlayMode.COMPACT },
                        onClose = { mode = AiOverlayMode.COLLAPSED }
                    ) {
                        AiVoiceScreen(
                            settings = AppSettings(),
                            hardware = hwNoIr,
                            aiState = AiUiState.Idle,
                            useOfflineMode = false,
                            voiceState = VoiceUiState(),
                            chatMessages = listOf(
                                ChatMessage(id = "m1", role = ChatRole.USER, text = "Hello AI"),
                                ChatMessage(id = "m2", role = ChatRole.ASSISTANT, text = "Hi! How can I help?", modelLabel = "gemini-4-hydrogen")
                            ),
                            isCompactOverlay = true,
                            onToggleOfflineMode = {},
                            onSubmitPrompt = { _, _ -> },
                            onFallbackOffline = {},
                            onStartVoice = {},
                            onStopVoice = {},
                            onExecutePlanned = {},
                            onExpand = { expandedClicked = true },
                            onMinimize = { mode = AiOverlayMode.COLLAPSED },
                            onClose = { mode = AiOverlayMode.COLLAPSED }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("floating_ai_button").assertIsDisplayed()
        composeRule.onNodeWithText("AI", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("floating_ai_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_ai_compact_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Hi! How can I help?").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_attach_image_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_expand_button").performClick()
        assertTrue(expandedClicked)

        composeRule.onNodeWithTag("ai_minimize_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_ai_button").assertIsDisplayed()
    }

    @Test
    fun `universal remote adapts controls between tv and fan without showing unsupported buttons`() {
        var selectedId by mutableStateOf(tvDevice.id)

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                UniversalRemoteScreen(
                    devices = listOf(tvDevice, fanDevice),
                    selectedDeviceId = selectedId,
                    customLayouts = emptyList(),
                    hardware = hwNoIr,
                    hapticsEnabled = false,
                    lastResult = null,
                    onSelectDevice = { selectedId = it },
                    onSendCommand = { _, _, _ -> },
                    onSaveCustomLayout = { _, _ -> },
                    onOpenDevices = {}
                )
            }
        }
        composeRule.waitForIdle()

        // TV shows D-Pad OK, does NOT show Fan speed
        composeRule.onNodeWithTag("adaptive_panel_tv").assertIsDisplayed()
        composeRule.onNodeWithTag("remote_ok_button").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_panel_fan").assertDoesNotExist()

        // Switch to Fan — shows Fan controls, hides TV D-Pad
        composeRule.onNodeWithTag("remote_chip_dev_fan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_panel_fan").assertIsDisplayed()
        composeRule.onNodeWithTag("fan_speed_1").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_panel_tv").assertDoesNotExist()
    }

    @Test
    fun `urdu rtl layout renders universal remote and honest permission status cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    UniversalRemoteScreen(
                        devices = listOf(fanDevice),
                        selectedDeviceId = fanDevice.id,
                        customLayouts = emptyList(),
                        hardware = hwNoIr,
                        hapticsEnabled = false,
                        lastResult = null,
                        onSelectDevice = {},
                        onSendCommand = { _, _, _ -> },
                        onSaveCustomLayout = { _, _ -> },
                        onOpenDevices = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("universal_remote_screen").assertIsDisplayed()
        composeRule.onNodeWithText(AppLanguage.URDU.label).assertDoesNotExist() // no stray debug label
        composeRule.onNodeWithText("Permission Required").assertIsDisplayed()
    }
}
