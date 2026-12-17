package com.puntokek.fidobridge

private const val CTAP_SPEC =
    "https://fidoalliance.org/specs/fido-v2.3-ps-20260226/fido-client-to-authenticator-protocol-v2.3-ps-20260226.html"

internal enum class TraceGroup(
    val title: String,
    val summary: String,
    val coverage: String,
    val reference: String,
    val referenceUrl: String,
) {
    NFC_CTAP(
        "NFC and CTAP/CBOR",
        "See how an NFC envelope carries a command, response data, or protocol status.",
        "These examples explain the displayed short APDUs and CBOR fields. Extended APDUs, chaining and other commands are not shown.",
        "CTAP Proposed Standard · §6 and §11.3",
        CTAP_SPEC,
    ),
    HYBRID(
        "QR hybrid",
        "Follow the QR setup, proximity check and secure connection as separate stages.",
        "Only non-secret QR hints are decoded. Real QR codes, handshake records and encrypted traffic are not decoded.",
        "CTAP Proposed Standard · §11.5",
        CTAP_SPEC,
    ),
    WEBAUTHN(
        "WebAuthn",
        "Follow the password manager's approval and the site's verification as separate steps.",
        "The byte example covers a fixed authenticatorData header, not a full assertion. Attestation, extension outputs and signatures are not decoded.",
        "WebAuthn Level 3 · §6.1 and §7.2",
        "https://www.w3.org/TR/2026/REC-webauthn-3-20260825/",
    ),
}

internal data class TraceStage(val layer: String, val title: String, val explanation: String)
internal data class TraceOutcome(val title: String, val stages: List<TraceStage>)

internal data class TraceGuide(
    val group: TraceGroup,
    val title: String,
    val summary: String,
    val outcomes: List<TraceOutcome>,
) {
    val id: String get() = "guide-${group.name}"
}

/** Fixed, illustrative outcomes. These never run or read a session. */
internal val traceGuides = listOf(
    TraceGuide(
        TraceGroup.HYBRID,
        "Ready to sign in, or not connected yet?",
        "A scanned QR code is a starting point, not proof of a connection or a successful sign-in.",
        listOf(
            TraceOutcome("The secure channel opens", listOf(
                TraceStage("QR setup", "Connection details read", "The phone reads setup information displayed by the test browser."),
                TraceStage("Proximity", "Nearby phone recognized", "Bluetooth helps the browser check it is talking to a nearby phone. NFC is not needed."),
                TraceStage("Secure channel", "Connection authenticated", "The browser and phone finish establishing the protected channel. They can now exchange CTAP messages."),
                TraceStage("Credential provider", "Sign-in still needs approval", "A ready channel does not create a passkey or approve a request. The password manager still handles the user's decision."),
            )),
            TraceOutcome("The phone is not detected nearby", listOf(
                TraceStage("QR setup", "Connection details read", "The QR code can be recognized even when Bluetooth is off or unavailable."),
                TraceStage("Proximity", "No nearby phone detected", "This example stops before a secure channel opens. Check Bluetooth and Nearby devices permission, then start with a fresh QR code."),
            )),
        ),
    ),
    TraceGuide(
        TraceGroup.WEBAUTHN,
        "Sign-in accepted or cancelled",
        "The browser, password manager and website each have a different role. A provider response alone is not the final result.",
        listOf(
            TraceOutcome("The website accepts the sign-in", listOf(
                TraceStage("Website and browser", "Sign-in requested", "The test site provides a new challenge. The browser asks for a credential scoped to that site."),
                TraceStage("Credential provider", "User approves a passkey", "The password manager completes verification and returns an assertion."),
                TraceStage("Website", "Assertion accepted", "The site checks that the challenge and origin are correct, and verifies the signature before signing the user in."),
            )),
            TraceOutcome("The user cancels approval", listOf(
                TraceStage("Credential provider", "No approval received", "The user closes the password manager prompt. There is no assertion to send to the website."),
                TraceStage("Browser", "Operation ends without a credential", "A browser may report NotAllowedError. That name can also cover other outcomes, such as a timeout, so it does not prove that the user cancelled."),
            )),
        ),
    ),
)
