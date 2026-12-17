package com.puntokek.fidobridge.ui.connect

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.puntokek.fidobridge.transport.cable.CableTransportService

@Composable
internal fun ConnectScreen(onScan: () -> Unit, onOpenExamples: () -> Unit) {
    val context = LocalContext.current
    val device by rememberReadiness()
    val session by CableTransportService.currentSession.collectAsState()
    var settingsFailed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("FIDOBridge", style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() })
            Text(
                "Use your phone as a security key. Start a passkey request on your other device, " +
                    "then approve it in your password manager.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scan QR code", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    Text(
                        if (session != null) "A QR session is in progress."
                        else when (device.qr()) {
                            QrReadiness.NO_BLUETOOTH -> "This phone needs Bluetooth Low Energy for QR sign-in."
                            QrReadiness.NO_ADVERTISING -> "Bluetooth advertising is unavailable. Check your Bluetooth settings."
                            QrReadiness.NO_CAMERA -> "No camera detected. You can enter a test QR code manually."
                            QrReadiness.NEEDS_PERMISSION -> "Set up camera and Nearby devices access. NFC is not required."
                            QrReadiness.BLUETOOTH_OFF -> "Turn on Bluetooth to connect to a nearby browser."
                            QrReadiness.READY -> "Choose another device in your browser and scan its passkey code. Keep both devices online and close together."
                        },
                        modifier = Modifier.politeAnnouncement(),
                    )
                    if (session != null || device.hasBle) {
                        Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                            Text(when {
                                session != null -> "View session"
                                !device.hasCamera -> "Enter test code"
                                device.qr() == QrReadiness.READY -> "Open scanner"
                                else -> "Set up QR"
                            })
                        }
                    }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tap with NFC", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    Text(
                        when (device.nfc) {
                            NfcReadiness.UNAVAILABLE ->
                                "NFC card emulation is unavailable on this phone. It isn’t needed for QR sign-in."
                            NfcReadiness.DISABLED ->
                                "Turn on NFC before holding your phone against the reader."
                            NfcReadiness.READY ->
                                "NFC is on. Choose security key on your other device and hold your unlocked phone against the reader until the request finishes."
                        },
                        modifier = Modifier.politeAnnouncement(),
                    )
                    if (device.nfc == NfcReadiness.DISABLED) {
                        OutlinedButton(onClick = {
                            settingsFailed = !context.openSettings(Intent(Settings.ACTION_NFC_SETTINGS))
                        }) { Text("Open NFC settings") }
                        if (settingsFailed) Text("Open Settings and search for NFC.", modifier = Modifier.politeAnnouncement())
                    }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Explore offline", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    Text("See what goes over NFC and browser QR with annotated examples. No reader, browser or test account needed.")
                    ExamplesLink(onOpenExamples)
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Password manager", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    Text("FIDOBridge uses Android’s credential provider. Only approve requests you started.")
                    ProviderHelpButton()
                }
            }
        }
    }
}

@Composable
internal fun ExamplesLink(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text("View protocol examples") }
}

internal fun Modifier.politeAnnouncement(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

@Composable
internal fun ProviderHelpButton(afterSession: Boolean = false) {
    val context = LocalContext.current
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var settingsUnavailable by remember { mutableStateOf(false) }
    TextButton(onClick = {
        settingsUnavailable = false
        showHelp = true
    }) {
        Text(if (afterSession) "Trouble adding a passkey?" else "Password manager setup")
    }
    if (!showHelp) return

    AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text(if (afterSession) "If Add passkey was denied" else "Set up your password manager") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "In Android Settings, choose a provider that supports passkeys. " +
                        "Check its documentation for whether it accepts passkey requests through FIDOBridge.",
                )
                Text(
                    "For testing, unlock a dedicated test vault and start Add passkey again from your test site. " +
                        "Scan a fresh code or tap again and review the site and request before approving.",
                )
                Text(
                    "If you cancelled the prompt, retry only if you meant to add the passkey. " +
                        "If the provider says the app or request is untrusted, stop and check provider support. " +
                        "Don’t dismiss a trust warning to make a test pass.",
                )
                if (settingsUnavailable) {
                    Text("Search Android Settings for passwords or passkeys.", modifier = Modifier.politeAnnouncement())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                settingsUnavailable = !context.openSettings(Intent(Settings.ACTION_CREDENTIAL_PROVIDER)) &&
                    !context.openSettings(Intent(Settings.ACTION_SETTINGS))
            }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = { showHelp = false }) { Text("Close") } },
    )
}

/** Recheck grants and radios when returning from Android settings or a permission dialog. */
@Composable
internal fun rememberReadiness(): MutableState<ConnectReadiness> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember(context) { mutableStateOf(context.readReadiness()) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state.value = context.readReadiness()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return state
}

@SuppressLint("MissingPermission") // Both Nearby devices permissions are checked before adapter access.
internal fun Context.readReadiness(): ConnectReadiness {
    fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    val hasHce = packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
    val hasBle = packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    val advertise = granted(Manifest.permission.BLUETOOTH_ADVERTISE)
    var connect = granted(Manifest.permission.BLUETOOTH_CONNECT)
    var enabled = false
    var advertiser = false
    if (hasBle && advertise && connect) {
        try {
            val adapter = getSystemService(BluetoothManager::class.java)?.adapter
            enabled = adapter?.isEnabled == true
            advertiser = enabled && adapter?.bluetoothLeAdvertiser != null
        } catch (_: SecurityException) {
            // Access may have been revoked since checkSelfPermission.
            connect = false
        }
    }
    return ConnectReadiness(
        hasHce = hasHce,
        nfcEnabled = hasHce && getSystemService(NfcManager::class.java)?.defaultAdapter?.isEnabled == true,
        hasBle = hasBle,
        canAdvertise = advertise,
        canConnect = connect,
        bluetoothEnabled = enabled,
        hasAdvertiser = advertiser,
        hasCamera = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
        canUseCamera = granted(Manifest.permission.CAMERA),
    )
}

internal fun Context.openSettings(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
