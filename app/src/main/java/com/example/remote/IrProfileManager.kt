package com.example.remote

import com.example.data.model.HardwareCapabilities

/**
 * Phase 03 Infrared (IR) profile & capability manager.
 * Honestly reports built-in IR blaster availability and never fabricates IR success.
 */
object IrProfileManager {

    data class IrCommandFrame(
        val archetype: RemoteArchetype,
        val commandKey: String,
        val protocolName: String = "NEC-38kHz",
        val addressByte: Int,
        val commandByte: Int,
        val verifiedOnHardware: Boolean = false
    )

    const val EXTERNAL_IR_HUB_GUIDANCE =
        "No built-in IR blaster detected on this device. Connect a compatible external USB-C or Wi-Fi IR hub to control IR TVs, ACs, or fans."

    const val BUILT_IN_IR_NOTE =
        "Built-in IR blaster detected (38 kHz). IR commands are one-way line-of-sight pulses; the appliance cannot send delivery confirmation."

    private val necProfiles: Map<Pair<RemoteArchetype, String>, IrCommandFrame> = mapOf(
        // Conservative NEC reference definitions (marked unverified until physical hardware test)
        (RemoteArchetype.TV to "POWER") to IrCommandFrame(RemoteArchetype.TV, "POWER", addressByte = 0x04, commandByte = 0x08),
        (RemoteArchetype.TV to "VOL_UP") to IrCommandFrame(RemoteArchetype.TV, "VOL_UP", addressByte = 0x04, commandByte = 0x02),
        (RemoteArchetype.TV to "VOL_DOWN") to IrCommandFrame(RemoteArchetype.TV, "VOL_DOWN", addressByte = 0x04, commandByte = 0x03),
        (RemoteArchetype.TV to "MUTE") to IrCommandFrame(RemoteArchetype.TV, "MUTE", addressByte = 0x04, commandByte = 0x09),
        (RemoteArchetype.TV to "CH_UP") to IrCommandFrame(RemoteArchetype.TV, "CH_UP", addressByte = 0x04, commandByte = 0x00),
        (RemoteArchetype.TV to "CH_DOWN") to IrCommandFrame(RemoteArchetype.TV, "CH_DOWN", addressByte = 0x04, commandByte = 0x01),
        (RemoteArchetype.AC to "POWER") to IrCommandFrame(RemoteArchetype.AC, "POWER", addressByte = 0x88, commandByte = 0x00),
        (RemoteArchetype.AC to "TEMP_UP") to IrCommandFrame(RemoteArchetype.AC, "TEMP_UP", addressByte = 0x88, commandByte = 0x01),
        (RemoteArchetype.AC to "TEMP_DOWN") to IrCommandFrame(RemoteArchetype.AC, "TEMP_DOWN", addressByte = 0x88, commandByte = 0x02),
        (RemoteArchetype.FAN to "POWER") to IrCommandFrame(RemoteArchetype.FAN, "POWER", addressByte = 0x10, commandByte = 0x01),
        (RemoteArchetype.FAN to "FAN_SPEED") to IrCommandFrame(RemoteArchetype.FAN, "FAN_SPEED", addressByte = 0x10, commandByte = 0x02),
        (RemoteArchetype.FAN to "SWING") to IrCommandFrame(RemoteArchetype.FAN, "SWING", addressByte = 0x10, commandByte = 0x03),
        (RemoteArchetype.FAN to "TIMER") to IrCommandFrame(RemoteArchetype.FAN, "TIMER", addressByte = 0x10, commandByte = 0x04)
    )

    fun inspect(
        hardware: HardwareCapabilities,
        carrierFrequenciesHz: List<Int> = emptyList()
    ): IrHardwareStatus {
        return if (hardware.hasIrEmitter) {
            IrHardwareStatus(
                hasIrEmitter = true,
                statusLabel = "Built-in IR Blaster Available",
                guidance = BUILT_IN_IR_NOTE,
                carrierFrequenciesHz = carrierFrequenciesHz.ifEmpty { listOf(38_000) },
                requiresExternalHub = false
            )
        } else {
            IrHardwareStatus(
                hasIrEmitter = false,
                statusLabel = "External IR Hub Required",
                guidance = EXTERNAL_IR_HUB_GUIDANCE,
                carrierFrequenciesHz = emptyList(),
                requiresExternalHub = true
            )
        }
    }

    fun lookupFrame(archetype: RemoteArchetype, commandKey: String): IrCommandFrame? =
        necProfiles[archetype to commandKey.trim().uppercase()]

    fun supportedProfileCommands(archetype: RemoteArchetype): List<String> =
        necProfiles.keys.filter { it.first == archetype }.map { it.second }
}
