package com.puntokek.fidobridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.puntokek.fidobridge.transport.cable.CableTransportService
import com.puntokek.fidobridge.ui.cable.CableQrScanScreen
import com.puntokek.fidobridge.ui.connect.ConnectScreen
import com.puntokek.fidobridge.ui.theme.FIDOBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FIDOBridgeTheme { MainScreen() } }
    }
}

private enum class Destination(val label: String) {
    CONNECT("Connect"), LAB("Developer Lab"), TRACE("Inspector"),
}

@Composable
private fun MainScreen() {
    var tab by rememberSaveable { mutableStateOf(Destination.CONNECT) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var scanEntry by rememberSaveable { mutableIntStateOf(0) }
    val screenState = rememberSaveableStateHolder()

    fun openExamples() {
        // A stale QR action must not take the user away from a newly active session.
        if (scanning && CableTransportService.currentSession.value != null) return
        scanning = false
        // An explicit shortcut starts at the index; a regular tab switch restores its pane.
        screenState.removeState(Destination.TRACE.name)
        tab = Destination.TRACE
    }

    BackHandler(enabled = scanning || tab != Destination.CONNECT) {
        if (scanning) scanning = false else tab = Destination.CONNECT
    }

    Scaffold(
        bottomBar = {
            if (!scanning) NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        icon = { DestinationIcon(destination) },
                        label = { Text(destination.label) },
                        selected = tab == destination,
                        onClick = { tab = destination },
                    )
                }
            }
        },
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding()) {
            if (scanning) {
                val entry = scanEntry
                key(entry) {
                    CableQrScanScreen(
                        onBack = { scanning = false },
                        onOpenExamples = ::openExamples,
                        isRouteCurrent = { scanning && scanEntry == entry },
                    )
                }
            } else {
                screenState.SaveableStateProvider(tab.name) {
                    when (tab) {
                        Destination.CONNECT -> ConnectScreen(
                            onScan = {
                                scanEntry++
                                scanning = true
                            },
                            onOpenExamples = ::openExamples,
                        )
                        Destination.LAB -> LabScreen()
                        Destination.TRACE -> TraceScreen()
                    }
                }
            }
        }
    }
}

// Simple theme-aware line icons. Each is labelled by its NavigationBarItem.
@Composable
private fun DestinationIcon(destination: Destination) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        fun point(x: Int, y: Int) = Offset(size.width * x / 24f, size.height * y / 24f)
        fun line(x1: Int, y1: Int, x2: Int, y2: Int) =
            drawLine(ink, point(x1, y1), point(x2, y2), 2.dp.toPx(), StrokeCap.Round)
        fun ring(x: Int, y: Int, radius: Int) =
            drawCircle(ink, radius.dp.toPx(), point(x, y), style = Stroke(2.dp.toPx()))

        when (destination) {
            Destination.CONNECT -> {
                ring(6, 12, 4)
                ring(18, 12, 4)
                line(10, 12, 14, 12)
            }
            Destination.LAB -> {
                line(3, 7, 6, 7)
                ring(9, 7, 3)
                line(12, 7, 21, 7)
                line(3, 17, 12, 17)
                ring(15, 17, 3)
                line(18, 17, 21, 17)
            }
            Destination.TRACE -> {
                ring(10, 10, 7)
                line(15, 15, 21, 21)
            }
        }
    }
}
