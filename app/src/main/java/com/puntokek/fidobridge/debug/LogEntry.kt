package com.puntokek.fidobridge.debug

import java.time.Instant

/**
 * The live diagnostic boundary: callers may select a fixed event, never supply
 * arbitrary text, a packet or a provider exception. Example bytes belong to
 * the offline inspector, not this timeline.
 */
internal enum class SessionEvent(val layer: String, val title: String, val explanation: String) {
    NFC_SELECTED("NFC", "Reader selected FIDO", "The NFC reader asked the phone to act as a security key."),
    NFC_REQUEST("NFC", "Command received", "The reader sent an APDU, an NFC command envelope."),
    NFC_PENDING("NFC", "Waiting for a result", "A credential request is already in progress."),
    NFC_RESPONSE("NFC", "Response prepared", "The bridge prepared a reply. This does not confirm the reader received it."),
    NFC_UNSUPPORTED("NFC", "Unsupported command", "The bridge did not recognize this NFC command."),
    NFC_FAILED("NFC", "Command failed", "The bridge could not process the NFC request. Try a new tap."),
    NFC_LOST("NFC", "Reader disconnected", "The NFC session ended. Keep the phone near the reader while approving."),
    QR_INVALID("Hybrid", "QR code not recognized", "Use a fresh sign-in QR code from your test browser."),
    QR_STARTED("Hybrid", "QR session started", "The phone is preparing a connection to the browser."),
    TUNNEL_CONNECTED("Hybrid", "Tunnel connected", "The relay is reachable. The browser connection is not yet verified."),
    TUNNEL_FAILED("Hybrid", "Tunnel unavailable", "Check the network and start a fresh QR session."),
    BLE_READY("Hybrid", "Bluetooth advertising started", "The phone is announcing its presence to the nearby browser."),
    BLE_FAILED("Hybrid", "Bluetooth advertising failed", "Check Bluetooth, Nearby devices permission and device support."),
    HANDSHAKE_FAILED("Hybrid", "Secure connection failed", "The phone and browser could not finish setting up their encrypted channel."),
    HYBRID_READY("Hybrid", "Ready for commands", "The encrypted channel is active. No sign-in result yet."),
    HYBRID_FAILED("Hybrid", "Session error", "The hybrid transport could not complete a step. Start a fresh session."),
    HYBRID_ENDED("Hybrid", "Session ended", "The hybrid connection closed. Check the browser for the final outcome."),
    GET_INFO("CTAP", "GetInfo", "The client asked which capabilities the bridge advertises."),
    CREATE("CTAP", "MakeCredential", "The client asked to register a passkey."),
    GET("CTAP", "GetAssertion", "The client asked to sign in with an existing passkey."),
    UNSUPPORTED("CTAP", "Unsupported operation", "This bridge does not implement the requested command."),
    INVALID("CTAP", "Request rejected", "The bridge could not interpret or process the request."),
    PROVIDER_WAITING("Provider", "Waiting for the password manager", "The bridge is requesting a credential operation through Android."),
    PROVIDER_RESULT("Provider", "Result received", "The provider returned a result. The test site still needs to verify it."),
    PROVIDER_CANCELLED("Provider", "Cancelled", "The password manager flow ended without approval."),
    PROVIDER_EMPTY("Provider", "No matching credential", "Check that the test vault has a passkey for this test site."),
    PROVIDER_FAILED("Provider", "Credential operation failed", "Check the configured provider and its support for this operation.")
}

internal data class LogEntry(val id: Long, val timestamp: Instant, val event: SessionEvent)
