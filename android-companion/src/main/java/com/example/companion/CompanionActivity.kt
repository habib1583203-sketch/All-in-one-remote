package com.example.companion

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Visible consent-first Companion UI.
 * Never bypasses Android MediaProjection dialog, SAF file consent, or accessibility protections.
 */
class CompanionActivity : ComponentActivity() {
    private val sessionManager = CompanionSessionManager()
    private val protocolClient = CompanionProtocolClient(sessionManager)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                    CompanionScreen(
                        activity = this,
                        sessionManager = sessionManager,
                        onConnect = { hostPort, onStatus, onEnvelope ->
                            protocolClient.connect(hostPort, onStatus, onEnvelope)
                        },
                        onStopShare = {
                            protocolClient.disconnect()
                            sessionManager.disconnect()
                            stopService(Intent(this, CompanionScreenShareService::class.java))
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        protocolClient.disconnect()
        super.onDestroy()
    }
}

@Composable
private fun CompanionScreen(
    activity: Activity,
    sessionManager: CompanionSessionManager,
    onConnect: (String, (String) -> Unit, (Boolean, String) -> Unit) -> Unit,
    onStopShare: () -> Unit
) {
    var currentPin by remember { mutableStateOf(sessionManager.generatePairingPin()) }
    var hostPort by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Waiting for owner-approved pairing.") }
    var hasActiveSession by remember { mutableStateOf(false) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    val selectedScopes = remember {
        mutableStateListOf(CompanionScope.SCREEN_SHARE_CONSENT, CompanionScope.REMOTE_ASSIST_VIEW)
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            sessionManager.confirmMediaProjectionConsent()
            activity.startForegroundService(Intent(activity, CompanionScreenShareService::class.java))
            statusText = "MediaProjection consent granted. Foreground service active (video frame encoder pending physical QA)."
        } else {
            statusText = "Screen share consent denied by user."
        }
    }

    val safFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        selectedFileName = uri?.lastPathSegment
        if (uri != null) {
            statusText = "File selected via Android SAF consent: ${uri.lastPathSegment}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("ALL IN ONE REMOTE — Companion", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Visible consent mode only. Screen sharing always prompts Android MediaProjection and displays a persistent notification.",
            style = MaterialTheme.typography.bodySmall
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Single-Use Pairing PIN: $currentPin", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { currentPin = sessionManager.generatePairingPin() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Rotate PIN") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Approved Permission Scopes", style = MaterialTheme.typography.titleMedium)
                CompanionScope.entries.forEach { scope ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = scope in selectedScopes,
                            onCheckedChange = { checked ->
                                if (checked) selectedScopes.add(scope) else selectedScopes.remove(scope)
                            }
                        )
                        Text(scope.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Button(
                    onClick = {
                        val s = sessionManager.approveSession(
                            submittedPin = currentPin,
                            controllerName = "Android Main Controller",
                            scopes = selectedScopes.toSet(),
                            durationMinutes = 30L
                        )
                        hasActiveSession = s != null
                        statusText = if (s != null) "Session approved (30 min limit)." else "PIN expired — rotate PIN."
                    },
                    enabled = selectedScopes.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Approve Local Session") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Controller WSS Endpoint", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = hostPort,
                    onValueChange = { hostPort = it },
                    label = { Text("host:port (e.g. 192.168.1.50:8443)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        onConnect(
                            hostPort.trim(),
                            { status -> activity.runOnUiThread { statusText = status } },
                            { ok, reason ->
                                activity.runOnUiThread {
                                    statusText = if (ok) "Envelope OK: $reason" else "Blocked: $reason"
                                    if (sessionManager.currentSession() == null) hasActiveSession = false
                                }
                            }
                        )
                    },
                    enabled = hasActiveSession && CompanionSessionManager.isValidHostPort(hostPort),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Connect WSS Session") }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val mpm = activity.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                },
                enabled = hasActiveSession && CompanionScope.SCREEN_SHARE_CONSENT in selectedScopes,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Share Screen") }
            OutlinedButton(
                onClick = { safFilePicker.launch(arrayOf("*/*")) },
                enabled = hasActiveSession && CompanionScope.FILE_TRANSFER in selectedScopes,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text("Pick File") }
        }

        OutlinedButton(
            onClick = {
                onStopShare()
                hasActiveSession = false
                currentPin = sessionManager.generatePairingPin()
                statusText = "Disconnected. Active session and MediaProjection revoked."
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Disconnect & Stop Sharing") }

        Text("Status: $statusText", style = MaterialTheme.typography.bodyMedium)
        selectedFileName?.let { Text("Authorized SAF selection: $it", style = MaterialTheme.typography.bodySmall) }
    }
}
