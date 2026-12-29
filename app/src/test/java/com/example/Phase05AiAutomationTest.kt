package com.example

import android.app.Application
import android.speech.SpeechRecognizer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiErrorCategory
import com.example.ai.AiErrorClassifier
import com.example.ai.AiTroubleshootingAssistant
import com.example.ai.CentralAiCommandOrchestrator
import com.example.ai.DetectedLanguage
import com.example.ai.DeviceMatchOutcome
import com.example.ai.MultiDeviceRoutineOrchestrator
import com.example.ai.NaturalLanguageIntentEngine
import com.example.ai.NlIntentKind
import com.example.ai.OrchestrationStatus
import com.example.ai.PendingAiCommandConfirmation
import com.example.ai.RoutineRunOverallStatus
import com.example.ai.RoutineStepRequest
import com.example.ai.VoiceController
import com.example.ai.VoiceUiState
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AppLanguage
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.UserRole
import com.example.data.model.WifiNetworkSnapshot
import com.example.data.model.WifiScanState
import com.example.engine.LocalCommandInterpreter
import com.example.remote.RemoteCommandTransport
import com.example.remote.UniversalRemoteControlEngine
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.viewmodel.AiUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase05AiAutomationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nowMs = 1_750_000_000_000L

    private fun livingTv(id: String = "tv_1", name: String = "Living Room TV", online: Boolean = true, paired: Boolean = true) =
        DeviceEntity(
            id = id,
            homeId = "home_1",
            roomId = "room_1",
            profileId = "p_tv",
            name = name,
            brand = "Samsung",
            model = "QLED Q70",
            category = "ENTERTAINMENT",
            protocol = "WEBSOCKET",
            address = "192.168.1.20:8002",
            compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
            testingStatus = "SIMULATED",
            supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,CH_UP,CH_DOWN",
            isOnline = online,
            isPaired = paired,
            isSensitive = false
        )

    private fun bedroomAc(online: Boolean = true, paired: Boolean = true) = DeviceEntity(
        id = "ac_1",
        homeId = "home_1",
        roomId = "room_2",
        profileId = "p_ac",
        name = "Bedroom AC",
        brand = "Daikin",
        model = "Split 1.5T",
        category = "CLIMATE",
        protocol = "INFRARED",
        address = "IR Blaster",
        compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
        testingStatus = "SIMULATED",
        supportedCommandsCsv = "POWER,TEMP_SET,TEMP_UP,TEMP_DOWN,MODE_COOL,MODE_HEAT,FAN_SPEED",
        isOnline = online,
        isPaired = paired,
        isSensitive = false
    )

    private fun windowsPc(online: Boolean = true, paired: Boolean = true) = DeviceEntity(
        id = "pc_1",
        homeId = "home_1",
        roomId = "room_1",
        profileId = "p_pc",
        name = "Work PC",
        brand = "Windows Receiver",
        model = "Desktop",
        category = "OTHER",
        protocol = "WINDOWS_RECEIVER",
        address = "192.168.1.50:8765",
        compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
        testingStatus = "SIMULATED",
        supportedCommandsCsv = "PLAY_PAUSE,LOCK_PC,MUTE,SLIDE_NEXT,DISCONNECT",
        isOnline = online,
        isPaired = paired,
        isSensitive = true
    )

    private fun sessionFor(deviceId: String) = TrustedSessionEntity(
        sessionId = "sess_$deviceId",
        deviceId = deviceId,
        peerName = deviceId,
        peerRole = "APPLIANCE",
        certFingerprint = "AA:BB:CC",
        scopesCsv = "CONTROL",
        isTrusted = true,
        isActive = true,
        expiresAt = nowMs + 600_000L,
        createdAt = nowMs - 1_000L
    )

    private fun buildOrchestrator(
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity> = devices.map { sessionFor(it.id) },
        hardware: HardwareCapabilities = HardwareCapabilities(hasWifi = true, isOnline = true, hasIrEmitter = true, hasBluetooth = true, isBluetoothEnabled = true),
        role: UserRole = UserRole.OWNER,
        requireTwoStep: Boolean = true,
        transport: RemoteCommandTransport = RemoteCommandTransport { d, action, _, _ ->
            CommandExecutionResult(
                commandId = "cmd_1",
                deviceId = d.id,
                deviceName = d.name,
                action = action,
                status = CommandStatus.ACTION_CONFIRMED,
                detail = "Executed $action on ${d.name}"
            )
        }
    ): CentralAiCommandOrchestrator {
        val engine = UniversalRemoteControlEngine(
            devicesProvider = { devices },
            sessionsProvider = { sessions },
            hardwareProvider = { hardware },
            transport = transport,
            clockMs = { nowMs }
        )
        return CentralAiCommandOrchestrator(
            engine = engine,
            devicesProvider = { devices },
            sessionsProvider = { sessions },
            hardwareProvider = { hardware },
            roleProvider = { role },
            requireTwoStepSensitiveProvider = { requireTwoStep },
            clockMs = { nowMs }
        )
    }

    @Test
    fun multilingualLanguageDetectionAndTypoCorrection() {
        val devices = listOf(livingTv(), bedroomAc(), windowsPc())

        val enTypo = NaturalLanguageIntentEngine.parse("trun off living room tv", devices)
        assertEquals(DetectedLanguage.ENGLISH, enTypo.detectedLanguage)
        assertEquals(NlIntentKind.DEVICE_COMMAND, enTypo.kind)
        assertEquals("POWER", enTypo.commandKey)
        assertEquals("OFF", enTypo.parameter)
        assertTrue(enTypo.correctedTypos.any { it.contains("trun off") })

        val urdu = NaturalLanguageIntentEngine.parse("ٹی وی خاموش کرو", devices)
        assertEquals(DetectedLanguage.URDU, urdu.detectedLanguage)
        assertEquals("MUTE", urdu.commandKey)

        val romanUrdu = NaturalLanguageIntentEngine.parse("TV band karo", devices)
        assertEquals(DetectedLanguage.ROMAN_URDU, romanUrdu.detectedLanguage)
        assertEquals("POWER", romanUrdu.commandKey)
        assertEquals("OFF", romanUrdu.parameter)

        val pashto = NaturalLanguageIntentEngine.parse("د ټلویزیون غږ لوړ کړه", devices)
        assertEquals(DetectedLanguage.PASHTO, pashto.detectedLanguage)
        assertEquals("VOL_UP", pashto.commandKey)

        val romanPashto = NaturalLanguageIntentEngine.parse("TV ghag loar ka", devices)
        assertEquals(DetectedLanguage.ROMAN_PASHTO, romanPashto.detectedLanguage)
        assertEquals("VOL_UP", romanPashto.commandKey)
    }

    @Test
    fun ambiguousDeviceSelectionRequestsClarification() = runTest {
        val tv1 = livingTv(id = "tv_1", name = "Living Room TV")
        val tv2 = livingTv(id = "tv_2", name = "Bedroom TV")
        val orch = buildOrchestrator(listOf(tv1, tv2))

        val res = orch.process("mute the tv", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.NEEDS_CLARIFICATION, res.status)
        assertEquals(2, res.clarificationCandidates.size)
        assertTrue(res.parsedIntent.matchOutcome is DeviceMatchOutcome.Ambiguous)
    }

    @Test
    fun unsupportedCapabilityRejectedSafely() = runTest {
        val tv = livingTv()
        val orch = buildOrchestrator(listOf(tv))

        val res = orch.process("set living room tv temperature to 22C", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.UNSUPPORTED, res.status)
    }

    @Test
    fun unauthorizedRoleAndMissingPermissionBlocked() = runTest {
        val pc = windowsPc()
        val guestOrch = buildOrchestrator(listOf(pc), role = UserRole.GUEST)
        val guestRes = guestOrch.process("lock pc", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.REJECTED, guestRes.status)

        val ownerOrch = buildOrchestrator(listOf(pc), role = UserRole.OWNER)
        val permDenied = ownerOrch.process("lock pc", executeIfAllowed = true, userConfirmed = true, permissionGranted = false)
        assertEquals(OrchestrationStatus.REJECTED, permDenied.status)
    }

    @Test
    fun sensitiveActionRequiresExplicitConfirmationBeforeExecuting() = runTest {
        val pc = windowsPc()
        var execCalls = 0
        val orch = buildOrchestrator(
            devices = listOf(pc),
            transport = { d, action, _, _ ->
                execCalls++
                CommandExecutionResult("c1", d.id, d.name, action, CommandStatus.ACTION_CONFIRMED, "Locked")
            }
        )

        val unconfirmed = orch.process("lock pc", executeIfAllowed = true, userConfirmed = false)
        assertEquals(OrchestrationStatus.NEEDS_CONFIRMATION, unconfirmed.status)
        assertEquals(0, execCalls)

        val confirmed = orch.executeConfirmed(pc.id, "LOCK_PC")
        assertEquals(OrchestrationStatus.EXECUTED, confirmed.status)
        assertEquals(1, execCalls)
    }

    @Test
    fun acTemperatureParameterValidationAndDuplicatePrevention() = runTest {
        val ac = bedroomAc()
        val orch = buildOrchestrator(listOf(ac), requireTwoStep = false)

        val outOfRange = orch.process("set bedroom ac temperature to 45C", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.REJECTED, outOfRange.status)

        val first = orch.process("set bedroom ac temperature to 22C", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.EXECUTED, first.status)

        val dup = orch.process("set bedroom ac temperature to 22C", executeIfAllowed = true, userConfirmed = true)
        assertEquals(OrchestrationStatus.REJECTED, dup.status)
        assertTrue(dup.summary.contains("Duplicate", ignoreCase = true))
    }

    @Test
    fun multiDeviceRoutineHandlesPartialFailureDuplicatesAndScheduling() = runTest {
        val tv = livingTv(online = true, paired = true)
        val offlineTv = livingTv(id = "tv_2", name = "Guest TV", online = false, paired = true)
        val orch = buildOrchestrator(listOf(tv, offlineTv), requireTwoStep = false)
        val routineOrch = MultiDeviceRoutineOrchestrator(orch, clockMs = { nowMs })

        val steps = listOf(
            RoutineStepRequest(tv.id, tv.name, "MUTE", ""),
            RoutineStepRequest(tv.id, tv.name, "MUTE", ""), // duplicate
            RoutineStepRequest(offlineTv.id, offlineTv.name, "MUTE", "")
        )
        val report = routineOrch.executeRoutine("Night Check", steps, userConfirmed = true)
        assertEquals(RoutineRunOverallStatus.PARTIAL_FAILURE, report.overallStatus)
        assertEquals(3, report.stepOutcomes.size)
        assertEquals(OrchestrationStatus.EXECUTED, report.stepOutcomes[0].status)
        assertEquals(OrchestrationStatus.REJECTED, report.stepOutcomes[1].status)
        assertEquals(OrchestrationStatus.FAILED, report.stepOutcomes[2].status)

        val schedAuto = AutomationEntity(
            id = "auto_sched",
            homeId = "home_1",
            name = "Bedtime",
            description = "Dim lights",
            triggerType = "SCHEDULE",
            triggerDetail = "22:30 daily",
            conditionDetail = "",
            actionsSpec = "${tv.id}:MUTE",
            isEnabled = true
        )
        assertTrue(routineOrch.isScheduleDue(schedAuto, 22, 30))
        assertFalse(routineOrch.isScheduleDue(schedAuto, 22, 31))
        assertTrue(routineOrch.formatScheduleDescription(schedAuto).contains("22:30"))
    }

    @Test
    fun multiDeviceRoutineRespectsCancellation() = runTest {
        val tv = livingTv()
        val orch = buildOrchestrator(
            devices = listOf(tv),
            transport = { _, _, _, _ -> throw CancellationException("User cancelled") }
        )
        val routineOrch = MultiDeviceRoutineOrchestrator(orch, clockMs = { nowMs })
        val report = routineOrch.executeRoutine(
            "Cancel Test",
            listOf(RoutineStepRequest(tv.id, tv.name, "MUTE", "")),
            userConfirmed = true
        )
        assertEquals(OrchestrationStatus.CANCELLED, report.stepOutcomes.first().status)
    }

    @Test
    fun geminiErrorClassifierSeparatesAuthQuotaTimeoutNetworkAndRedactsSecrets() {
        val appCheckErr = AiErrorClassifier.classify(RuntimeException("HTTP 403 App Check token rejected key=AIzaFakeSecret1234567890"))
        assertEquals(AiErrorCategory.APP_CHECK_DENIED, appCheckErr.category)
        assertFalse(appCheckErr.canFallbackModel)
        assertFalse(appCheckErr.userMessage.contains("AIzaFakeSecret"))

        val sanitized = AiErrorClassifier.sanitize("Error with Bearer eyJhbGciOiJIUzI1NiJ9.abcdef and AIzaSyTestKey123456789")
        assertFalse(sanitized.contains("AIzaSyTestKey"))
        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"))

        val quotaErr = AiErrorClassifier.classify(RuntimeException("HTTP 429 quota exceeded"))
        assertEquals(AiErrorCategory.QUOTA_EXCEEDED, quotaErr.category)
        assertTrue(quotaErr.canFallbackModel)

        val timeoutErr = AiErrorClassifier.classify(SocketTimeoutException("timeout"))
        assertEquals(AiErrorCategory.TIMEOUT, timeoutErr.category)
        assertTrue(timeoutErr.canFallbackModel)

        val netErr = AiErrorClassifier.classify(IOException("Unable to resolve host"))
        assertEquals(AiErrorCategory.NETWORK_UNAVAILABLE, netErr.category)
        assertFalse(netErr.canFallbackModel)

        val configErr = AiErrorClassifier.classify(IllegalStateException("Default FirebaseApp is not initialized"))
        assertEquals(AiErrorCategory.MISSING_CONFIG, configErr.category)
        assertFalse(configErr.canFallbackModel)
    }

    @Test
    fun troubleshootingAssistantUsesRealHardwareAndPermissionState() {
        val report = AiTroubleshootingAssistant.diagnose(
            hardware = HardwareCapabilities(hasWifi = false, isOnline = false, hasIrEmitter = false, hasBluetooth = true, isBluetoothEnabled = false),
            wifiState = WifiScanState(network = WifiNetworkSnapshot(isConnectedToWifi = false)),
            devices = listOf(livingTv(online = false, paired = false)),
            sessions = emptyList(),
            micPermissionGranted = false,
            locationPermissionGranted = false
        )
        val titles = report.findings.map { it.title }
        assertTrue(titles.any { it.contains("Wi-Fi Disconnected") })
        assertTrue(titles.any { it.contains("No Built-In IR Blaster") })
        assertTrue(titles.any { it.contains("Microphone Permission") })
        assertTrue(titles.any { it.contains("Pairing Required") })
        assertTrue(report.headline.contains("blocker", ignoreCase = true))
    }

    @Test
    fun offlineInterpreterSupportsRomanUrduAndAmbiguity() {
        val tv1 = livingTv(id = "tv_1", name = "Living Room TV")
        val singlePlan = LocalCommandInterpreter.interpret("TV band karo", listOf(tv1))
        assertTrue(singlePlan.usedFallbackEngine)
        assertEquals(1, singlePlan.commands.size)
        assertEquals("POWER", singlePlan.commands.first().action)
        assertEquals("OFF", singlePlan.commands.first().parameter)

        val tv2 = livingTv(id = "tv_2", name = "Bedroom TV")
        val ambigPlan = LocalCommandInterpreter.interpret("TV band karo", listOf(tv1, tv2))
        assertTrue(ambigPlan.commands.isEmpty())
    }

    @Test
    fun voiceControllerLocalesAndPermissionErrorDescriptionsAreHonest() {
        assertEquals("en-US", VoiceController.localeTagFor(AppLanguage.ENGLISH))
        assertEquals("ur-PK", VoiceController.localeTagFor(AppLanguage.URDU))
        assertEquals("ps-AF", VoiceController.localeTagFor(AppLanguage.PASHTO))
        assertTrue(
            VoiceController.describeSpeechError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                .contains("permission", ignoreCase = true)
        )
        assertTrue(
            VoiceController.describeSpeechError(SpeechRecognizer.ERROR_NETWORK)
                .contains("offline", ignoreCase = true)
        )

        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val vc = VoiceController(ctx)
        vc.reportPermissionDenied()
        assertTrue(vc.state.value.permissionDenied)
        vc.cancelAll()
        assertFalse(vc.state.value.isListening)
        assertFalse(vc.state.value.permissionDenied)
        vc.release()
    }

    @Test
    fun aiVoiceScreenRendersClarificationConfirmationDiagnosticsAndRtl() {
        val tv1 = livingTv(id = "tv_1", name = "Living Room TV")
        val tv2 = livingTv(id = "tv_2", name = "Bedroom TV")
        val confirm = PendingAiCommandConfirmation(
            id = "c_1",
            deviceId = tv1.id,
            deviceName = tv1.name,
            commandKey = "POWER",
            parameter = "OFF",
            reason = "Review before powering off.",
            detectedLanguage = DetectedLanguage.URDU,
            isSensitive = true,
            createdAtMs = nowMs
        )

        composeRule.setContent {
            AllInOneRemoteTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AiVoiceScreen(
                        settings = AppSettings(language = AppLanguage.URDU, aiEnabled = true),
                        hardware = HardwareCapabilities(hasWifi = true, isOnline = true),
                        aiState = AiUiState.Idle,
                        useOfflineMode = false,
                        voiceState = VoiceUiState(
                            permissionDenied = true,
                            errorMessage = "Microphone permission was denied."
                        ),
                        aiErrorCategory = AiErrorCategory.APP_CHECK_DENIED,
                        clarificationCandidates = listOf(tv1, tv2),
                        pendingAiConfirmation = confirm,
                        onToggleOfflineMode = {},
                        onSubmitPrompt = { _, _ -> },
                        onFallbackOffline = {},
                        onStartVoice = {},
                        onStopVoice = {},
                        onExecutePlanned = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("ai_chat_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_clarification_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_confirmation_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_confirm_execute_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_confirm_cancel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_voice_status_bar").assertIsDisplayed()
        composeRule.onNodeWithText("App Check Blocked").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_message_list")
            .performScrollToNode(hasTestTag("ai_diagnose_button"))
        composeRule.onNodeWithTag("ai_diagnose_button").assertIsDisplayed()
    }
}
