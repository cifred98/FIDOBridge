package com.puntokek.fidobridge.ui.cable

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.puntokek.fidobridge.transport.cable.CableTransportService
import com.puntokek.fidobridge.ui.connect.*

@Composable
internal fun CableQrScanScreen(
    onBack: () -> Unit,
    onOpenExamples: () -> Unit,
    isRouteCurrent: () -> Boolean,
) {
    val context = LocalContext.current
    val currentSession by CableTransportService.currentSession.collectAsState()
    val status by CableTransportService.status.collectAsState()
    var device by rememberReadiness()
    var manual by rememberSaveable { mutableStateOf(!device.hasCamera) }
    var requested by rememberSaveable { mutableStateOf(currentSession != null) }
    var requestedPermissions by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var inputGeneration by remember { mutableIntStateOf(0) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Partial grants and previously granted permissions may not all appear in the result.
        device = context.readReadiness()
        requestedPermissions = true
    }

    fun open(intent: Intent) {
        if (!context.openSettings(intent)) problem = "Open Android Settings to check access, then try again."
    }

    // ML Kit may finish between a navigation/mode event and Compose disposing the old preview.
    fun currentInput(generation: Int, fromManual: Boolean): Boolean =
        isRouteCurrent() && inputGeneration == generation && manual == fromManual &&
            problem == null && !requested && CableTransportService.currentSession.value == null

    fun start(code: String, generation: Int, fromManual: Boolean) {
        if (!currentInput(generation, fromManual)) return
        // A radio may have been switched off while the camera was running.
        device = context.readReadiness()
        if (device.qr(fromManual) != QrReadiness.READY) return
        if (!code.startsWith("FIDO:/", ignoreCase = true) ||
            !CableTransportService.startSessionFromQr(code)
        ) {
            problem = "This isn’t a valid FIDO passkey code. Request a new code in your browser."
        } else {
            requested = true
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TextButton(onClick = onBack) { Text("Back to Connect") }
            Text("Browser QR", style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() })
            if (currentSession != null || requested) {
                val active = currentSession != null
                Text(
                    if (active) sessionMessage(status)
                    else "Session ended. Check your browser for the result or request a fresh code.",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.politeAnnouncement(),
                )
                if (active) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Keep both devices nearby. Approve only the request you started.")
                    OutlinedButton(onClick = {
                        CableTransportService.cancelSession()
                        onBack()
                    }) { Text("Cancel session") }
                } else {
                    Button(onClick = {
                        device = context.readReadiness()
                        inputGeneration++
                        requested = false
                    }) { Text(if (manual) "Enter another code" else "Scan again") }
                    ProviderHelpButton(afterSession = true)
                    ExamplesLink(onOpenExamples)
                }
                return@Column
            }

            val issue = problem
            val readiness = device.qr(manual)
            if (issue != null) {
                Text(issue, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.politeAnnouncement())
                Button(onClick = {
                    device = context.readReadiness()
                    inputGeneration++
                    problem = null
                }) { Text("Try again") }
            } else when (readiness) {
                QrReadiness.NO_BLUETOOTH -> Text(
                    "QR sign-in needs Bluetooth Low Energy on this phone.",
                    modifier = Modifier.politeAnnouncement(),
                )
                QrReadiness.NO_CAMERA -> Text(
                    "No supported camera found. Enter a test code instead.",
                    modifier = Modifier.politeAnnouncement(),
                )
                QrReadiness.NEEDS_PERMISSION -> {
                    val missingCamera = !manual && !device.canUseCamera
                    val missingNearby = !device.canAdvertise || !device.canConnect
                    val missingLabels = buildList {
                        if (missingCamera) add("camera")
                        if (missingNearby) add("Nearby devices")
                    }.joinToString(" and ")
                    Text(
                        if (requestedPermissions) "Access still needed: $missingLabels."
                        else "Allow $missingLabels access to continue.",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.politeAnnouncement(),
                    )
                    if (missingCamera) Text("Camera access is used only for scanning. You can enter a test code without it.")
                    if (missingNearby) Text("Nearby devices access is needed for Bluetooth, with or without the camera.")
                    Button(onClick = {
                        val missing = buildList {
                            if (missingCamera) add(Manifest.permission.CAMERA)
                            if (!device.canAdvertise) add(Manifest.permission.BLUETOOTH_ADVERTISE)
                            if (!device.canConnect) add(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        permissionLauncher.launch(missing.toTypedArray())
                    }) { Text("Allow required permissions") }
                    if (requestedPermissions) {
                        Text("If Android doesn’t ask again, enable access in the app’s settings.")
                    }
                    OutlinedButton(onClick = {
                        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)))
                    }) { Text("Open app settings") }
                }
                QrReadiness.BLUETOOTH_OFF, QrReadiness.NO_ADVERTISING -> {
                    Text(
                        if (!device.bluetoothEnabled) "Turn on Bluetooth to reach the nearby browser."
                        else "Bluetooth advertising isn’t available. Check settings or try a phone that supports it.",
                        modifier = Modifier.politeAnnouncement(),
                    )
                    Button(onClick = { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
                        Text("Open Bluetooth settings")
                    }
                    TextButton(onClick = { device = context.readReadiness() }) { Text("Check again") }
                }
                QrReadiness.READY -> {
                    val generation = inputGeneration
                    key(generation) {
                        if (manual) {
                            ManualEntry { start(it, generation, fromManual = true) }
                        } else {
                            Text("Point the camera at the passkey QR code in your browser. Scanning starts a session.")
                            QrScannerView(
                                onQrCodeScanned = { start(it, generation, fromManual = false) },
                                onError = {
                                    if (currentInput(generation, fromManual = false)) {
                                        problem = "Camera unavailable. Check camera access, close other camera apps, or enter a test code."
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (device.hasCamera && device.hasBle) {
                TextButton(onClick = {
                    inputGeneration++
                    manual = !manual
                    problem = null
                }) { Text(if (manual) "Use camera" else "Enter a test code manually") }
            }

            // Do not invite navigation while the camera or manual-entry UI is accepting a code.
            if (issue != null || readiness != QrReadiness.READY) {
                Text("You can explore example exchanges without starting a session.")
                ExamplesLink(onOpenExamples)
            }
        }
    }
}

// Never echo free-form transport errors or the scanned secret in the UI.
private fun sessionMessage(status: String) = when (status) {
    "BLE Advertising...", "Advertising & connecting..." -> "Looking for the nearby browser…"
    "Connecting to tunnel..." -> "Connecting to the browser…"
    "Noise handshake..." -> "Establishing a secure connection…"
    "Active — processing commands" -> "Connected. Waiting for the browser…"
    else -> "Starting the session…"
}

@Composable
private fun ManualEntry(submit: (String) -> Unit) {
    // Do not save QR payloads across screens or configuration changes.
    var input by remember { mutableStateOf("") }
    Text("Ready for manual entry. Use only a fresh FIDO code from your own test browser.",
        modifier = Modifier.politeAnnouncement())
    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        label = { Text("FIDO QR code content") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            val value = input.trim()
            input = ""
            submit(value)
        },
        enabled = input.isNotBlank(),
    ) { Text("Start session") }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun QrScannerView(onQrCodeScanned: (String) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val onCode by rememberUpdatedState(onQrCodeScanned)
    val fail by rememberUpdatedState(onError)
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    var streaming by remember(view) { mutableStateOf(false) }
    Text(
        if (streaming) "Camera ready. Waiting for a passkey QR code." else "Starting camera…",
        modifier = Modifier.politeAnnouncement(),
    )
    AndroidView(
        factory = { view },
        modifier = Modifier.fillMaxWidth().aspectRatio(1.25f).clip(MaterialTheme.shapes.large),
    )

    DisposableEffect(owner, view) {
        // Only main-thread callbacks touch these flags. ML Kit processes images asynchronously.
        val main = ContextCompat.getMainExecutor(context)
        val streamObserver = Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }
        view.previewStreamState.observe(owner, streamObserver)
        var disposed = false
        var finished = false
        var provider: ProcessCameraProvider? = null
        var cameraState: LiveData<CameraState>? = null
        val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )

        fun reportFailure() {
            if (!disposed && !finished) {
                finished = true
                fail()
            }
        }

        val cameraObserver = Observer<CameraState> { state ->
            // Binding can succeed before Android reports that the camera cannot open.
            if (state?.error != null) reportFailure()
        }

        analysis.setAnalyzer(main) { frame ->
            val image = frame.image
            if (disposed || finished || image == null) {
                frame.close()
                return@setAnalyzer
            }
            try {
                scanner.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                    .addOnCompleteListener(main) { task ->
                        frame.close()
                        if (disposed || finished || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            return@addOnCompleteListener
                        }
                        if (!task.isSuccessful) {
                            reportFailure()
                            return@addOnCompleteListener
                        }
                        val code = task.result.firstNotNullOfOrNull { barcode ->
                            barcode.rawValue?.takeIf { it.startsWith("FIDO:/", ignoreCase = true) }
                        } ?: return@addOnCompleteListener
                        finished = true
                        onCode(code)
                    }
            } catch (_: Exception) {
                frame.close()
                reportFailure()
            }
        }

        try {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!disposed) {
                    try {
                        val camera = future.get()
                        provider = camera
                        val selector = if (camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        } else CameraSelector.DEFAULT_FRONT_CAMERA
                        val boundCamera = camera.bindToLifecycle(owner, selector, preview, analysis)
                        cameraState = boundCamera.cameraInfo.cameraState
                        cameraState?.observe(owner, cameraObserver)
                    } catch (_: Exception) {
                        reportFailure()
                    }
                }
            }, main)
        } catch (_: Exception) {
            reportFailure()
        }

        onDispose {
            disposed = true
            view.previewStreamState.removeObserver(streamObserver)
            cameraState?.removeObserver(cameraObserver)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            scanner.close()
        }
    }
}
