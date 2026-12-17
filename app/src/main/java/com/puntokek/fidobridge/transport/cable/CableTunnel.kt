package com.puntokek.fidobridge.transport.cable

import com.puntokek.fidobridge.debug.DebugLog
import com.puntokek.fidobridge.debug.SessionEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import okhttp3.*
import okio.ByteString
import okio.ByteString.Companion.toByteString

/**
 * WebSocket tunnel client for caBLE.
 *
 * Connects to the tunnel relay server and provides a bidirectional
 * byte-oriented channel for the Noise handshake and subsequent CTAP2 messaging.
 *
 * The tunnel URL format: wss://{domain}/cable/connect/{tunnelId}
 */
class CableTunnel {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000L
    }

    private var webSocket: WebSocket? = null
    private val client = OkHttpClient.Builder()
        .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
        .build()

    /** Incoming messages from the tunnel */
    val incoming: Channel<ByteArray> = Channel(Channel.UNLIMITED)

    /** Signals when the WebSocket connection is established */
    val connected = CompletableDeferred<Boolean>()

    /** Signals when the connection is closed */
    val closed = CompletableDeferred<Unit>()

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            DebugLog.record(SessionEvent.TUNNEL_CONNECTED)
            // Extract routing ID from response header
            val routingIdHex = response.header("X-caBLE-Routing-ID")
            if (routingIdHex != null) {
                routingId = routingIdHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            }
            connected.complete(true)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            incoming.trySend(bytes.toByteArray())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            incoming.trySend(text.toByteArray())
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            incoming.close()
            if (!closed.isCompleted) closed.complete(Unit)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            DebugLog.record(SessionEvent.TUNNEL_FAILED)
            if (!connected.isCompleted) connected.complete(false)
            incoming.close(t)
            if (!closed.isCompleted) closed.complete(Unit)
        }
    }

    /**
     * Connect to the tunnel relay server as the authenticator (new tunnel).
     *
     * URL format: wss://{domain}/cable/new/{tunnelId_hex}
     * Subprotocol: fido.cable
     *
     * @param domain The tunnel server domain (e.g., "cable.ua5v.com")
     * @param tunnelId The 16-byte tunnel ID (hex-encoded in the URL)
     * @return true if connection was initiated successfully
     */
    fun connect(domain: String, tunnelId: ByteArray): Boolean {
        val tunnelIdHex = tunnelId.joinToString("") { "%02X".format(it) }
        val url = "wss://$domain${CableConstants.TUNNEL_PATH_NEW}$tunnelIdHex"

        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", CableConstants.WS_SUBPROTOCOL)
            .header("Origin", "wss://$domain")
            .build()

        webSocket = client.newWebSocket(request, listener)
        return true
    }

    /**
     * Get the routing ID returned by the tunnel server in the connection response.
     * Available after [connected] completes with true.
     */
    var routingId: ByteArray? = null
        private set

    /**
     * Send binary data over the tunnel.
     */
    fun send(data: ByteArray): Boolean {
        val ws = webSocket ?: return false
        return ws.send(data.toByteString())
    }

    /**
     * Receive the next message from the tunnel (suspending).
     * Returns null if the channel is closed.
     */
    suspend fun receive(): ByteArray? {
        return try {
            incoming.receive()
        } catch (e: ClosedReceiveChannelException) {
            null
        }
    }

    /**
     * Close the tunnel connection.
     */
    fun close() {
        webSocket?.close(1000, "Session ended")
        webSocket = null
        incoming.close()
        if (!closed.isCompleted) closed.complete(Unit)
    }
}
