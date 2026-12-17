package com.puntokek.fidobridge.transport.cable

import android.content.Context
import androidx.annotation.MainThread
import com.puntokek.fidobridge.FidoBridgeApplication
import com.puntokek.fidobridge.debug.DebugLog
import com.puntokek.fidobridge.debug.SessionEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages the caBLE transport lifecycle.
 *
 * Responsible for:
 * - Initiating sessions from scanned QR codes
 * - Managing BLE advertising
 * - Coordinating the tunnel and Noise handshake
 * - Routing CTAP2 commands to [Ctap2CommandRouter]
 * - Delegating credential operations to [CredentialBridgeActivity]
 *
 * This is a singleton accessed via [FidoBridgeApplication].
 */
object CableTransportService {

    private lateinit var appContext: Context

    private val _currentSession = MutableStateFlow<CableSession?>(null)
    val currentSession: StateFlow<CableSession?> = _currentSession.asStateFlow()

    private val _status = MutableStateFlow("Idle")
    val status: StateFlow<String> = _status.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Start a caBLE session from a scanned QR code.
     *
     * @param qrContent The raw QR code string (expected format: "FIDO:/...")
     * @return true if the QR code was valid and a session was started
     */
    @MainThread
    fun startSessionFromQr(qrContent: String): Boolean {
        val qrCode = CableQrCode.parse(qrContent)
        if (qrCode == null) {
            DebugLog.record(SessionEvent.QR_INVALID)
            _status.value = "Invalid QR code"
            return false
        }

        // Cancel any existing session
        _currentSession.value?.close()

        val session = CableSession(qrCode, appContext)
        _currentSession.value = session
        _status.value = "Starting..."

        scope.launch {
            // Cancel/retry can replace the session before this job gets a turn.
            if (_currentSession.value !== session) return@launch
            try {
                _status.value = "Advertising & connecting..."
                val job = session.start()

                // Monitor session state changes
                launch {
                    while (_currentSession.value === session) {
                        _status.value = when (session.state) {
                            CableSession.State.IDLE -> "Idle"
                            CableSession.State.ADVERTISING -> "BLE Advertising..."
                            CableSession.State.TUNNEL_CONNECTING -> "Connecting to tunnel..."
                            CableSession.State.NOISE_HANDSHAKE -> "Noise handshake..."
                            CableSession.State.ACTIVE -> "Active — processing commands"
                            CableSession.State.CLOSED -> break
                        }
                        delay(200)
                    }
                }

                job.join()
                finishSession(session, "Session ended")
            } catch (e: Exception) {
                if (_currentSession.value === session) {
                    DebugLog.record(SessionEvent.HYBRID_FAILED)
                    finishSession(session, "Error: session failed")
                }
            }
        }

        return true
    }

    // Publication and UI actions share the main dispatcher. Do not clear a
    // replacement session when the previous session finishes winding down.
    @MainThread
    private fun finishSession(session: CableSession, status: String) {
        if (_currentSession.value !== session) return
        _status.value = status
        _currentSession.value = null
    }

    /** Cancel the current session (if any). */
    @MainThread
    fun cancelSession() {
        _currentSession.value?.close()
        _currentSession.value = null
        _status.value = "Idle"
    }
}
