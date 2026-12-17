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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.puntokek.fidobridge.transport.cable.CableTransportService

@Composable
internal fun ConnectScreen(onScan: () -> Unit) {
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
                    when (device.nfc) {
                        NfcReadiness.UNAVAILABLE -> Text(
                            "NFC card emulation is unavailable on this phone. It isn’t needed for QR sign-in."
                        )
                        NfcReadiness.DISABLED -> {
                            Text("Turn on NFC before holding your phone against the reader.")
                            OutlinedButton(onClick = {
                                settingsFailed = !context.openSettings(Intent(Settings.ACTION_NFC_SETTINGS))
                            }) { Text("Open NFC settings") }
                            if (settingsFailed) Text("Open Settings and search for NFC.")
                        }
                        NfcReadiness.READY -> Text(
                            "NFC is on. Choose security key on your other device and hold your unlocked phone against the reader until the request finishes."
                        )
                    }
                }
            }
            Text(
                "Use a passkey provider that supports FIDOBridge. Only approve requests you started.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
