package com.example.discovery

import com.example.core.contracts.DiscoveryEngineContract
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.engine.WifiScannerLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Phase 02 Bounded Private-LAN Discovery Manager.
 * Strictly refuses public/external networks, caps probes to the local /24 subnet,
 * and enforces cooperative timeouts and cancellation.
 */
class LanDiscoveryManager(
    private val wifiDiscoveryManager: WifiDiscoveryManager,
) : DiscoveryEngineContract {

    override val engineId: String = "lan_discovery_manager"
    override val supportsBackgroundRefresh: Boolean = false

    @Volatile
    private var cancelled: Boolean = false

    override suspend fun startDiscovery() {
        cancelled = false
    }

    override suspend fun stopDiscovery() {
        cancelled = true
    }

    /**
     * Checks whether the active IPv4 address is strictly inside RFC 1918 private LAN ranges.
     */
    fun isPrivateNetworkAuthorized(localIp: String?): Boolean {
        return WifiScannerLogic.isPrivateLanIpv4(localIp)
    }

    /**
     * Executes a bounded private-LAN scan with explicit timeout and cancellation safety.
     * Never scans public IPv4 ranges or cellular networks.
     */
    suspend fun scanPrivateLan(
        previousDevices: List<WifiLiveDevice>,
        previousNetwork: WifiNetworkSnapshot,
        timeoutMs: Long = DEFAULT_LAN_TIMEOUT_MS,
        onProgress: (Float, String) -> Unit,
    ): LanScanOutcome {
        cancelled = false
        val currentNet = wifiDiscoveryManager.inspectNetwork()
        if (!currentNet.isConnectedToWifi) {
            return LanScanOutcome.WifiUnavailable(
                snapshot = currentNet,
                message = "Wi-Fi is disconnected. Connect to an authorized local Wi-Fi network to discover LAN devices."
            )
        }
        if (!isPrivateNetworkAuthorized(currentNet.localIp)) {
            return LanScanOutcome.PublicNetworkBlocked(
                snapshot = currentNet,
                message = "Network (${currentNet.localIp ?: "unknown"}) is not a private LAN subnet. Scanning blocked for safety."
            )
        }
        return try {
            val result = withTimeoutOrNull(timeoutMs) {
                wifiDiscoveryManager.runSafeScan(
                    previousDevices = previousDevices,
                    previousNetwork = previousNetwork,
                    onProgress = onProgress,
                )
            }
            if (cancelled) {
                LanScanOutcome.Cancelled(currentNet)
            } else if (result == null) {
                LanScanOutcome.TimedOut(
                    snapshot = currentNet,
                    message = "LAN scan timed out after ${timeoutMs / 1000}s."
                )
            } else {
                LanScanOutcome.Completed(
                    snapshot = result.first,
                    wifiDevices = result.second,
                )
            }
        } catch (_: CancellationException) {
            LanScanOutcome.Cancelled(currentNet)
        } catch (t: Throwable) {
            LanScanOutcome.Failed(
                snapshot = currentNet,
                message = t.localizedMessage ?: "LAN discovery encountered an unexpected error."
            )
        }
    }

    sealed interface LanScanOutcome {
        data class Completed(val snapshot: WifiNetworkSnapshot, val wifiDevices: List<WifiLiveDevice>) : LanScanOutcome
        data class WifiUnavailable(val snapshot: WifiNetworkSnapshot, val message: String) : LanScanOutcome
        data class PublicNetworkBlocked(val snapshot: WifiNetworkSnapshot, val message: String) : LanScanOutcome
        data class TimedOut(val snapshot: WifiNetworkSnapshot, val message: String) : LanScanOutcome
        data class Cancelled(val snapshot: WifiNetworkSnapshot) : LanScanOutcome
        data class Failed(val snapshot: WifiNetworkSnapshot, val message: String) : LanScanOutcome
    }

    companion object {
        const val DEFAULT_LAN_TIMEOUT_MS = 22_000L
    }
}
