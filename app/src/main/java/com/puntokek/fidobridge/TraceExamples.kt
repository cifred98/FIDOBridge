@file:OptIn(ExperimentalUnsignedTypes::class)

package com.puntokek.fidobridge

import com.puntokek.fidobridge.protocol.AuthDataParser
import com.puntokek.fidobridge.protocol.AuthDataFlags
import com.puntokek.fidobridge.protocol.Ctap2Command
import com.puntokek.fidobridge.protocol.Ctap2StatusCode
import com.puntokek.fidobridge.protocol.GetInfoResponse
import com.puntokek.fidobridge.protocol.cbor.*
import com.puntokek.fidobridge.util.sha256
import com.puntokek.fidobridge.util.toHex

/** Display-only values. No API accepts a pasted packet, QR scan or credential response. */
internal data class TraceField(
    val name: String,
    val value: String,
    val meaning: String,
    val bytes: IntRange,
    val children: List<TraceField> = emptyList(),
    val bit: Int? = null,
) {
    init {
        require(bit == null || (bit in 0..7 && bytes.first == bytes.last))
    }
}

internal data class TraceExample(
    val group: TraceGroup,
    val layer: String,
    val title: String,
    val summary: String,
    val rawHex: String,
    val fields: List<TraceField>,
) {
    val byteTokens: List<String> = rawHex.split(' ')

    init {
        fun validate(field: TraceField, containing: IntRange) {
            require(!field.bytes.isEmpty() && field.bytes.first in containing && field.bytes.last in containing)
            field.children.forEach { validate(it, field.bytes) }
        }
        fields.forEach { validate(it, byteTokens.indices) }
    }
}

internal data class TraceSearchResults(val fields: List<TraceField>, val matches: Int)

internal fun TraceExample.findFields(query: String): TraceSearchResults {
    val terms = query.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    var matches = 0

    fun visit(field: TraceField): TraceField? {
        val content = "${field.name} ${field.value} ${field.meaning}"
        val directMatch = terms.all { content.contains(it, ignoreCase = true) }
        val matchingChildren = field.children.mapNotNull(::visit)
        return when {
            directMatch -> field.also { matches++ }
            matchingChildren.isNotEmpty() -> field.copy(children = matchingChildren)
            else -> null
        }
    }

    return TraceSearchResults(fields.mapNotNull(::visit), matches)
}

internal fun IntRange.byteLabel(): String =
    if (first == last) "Offset $first" else "Offsets $first–$last"

internal fun String.byteBinary(): String = toInt(16).toString(2).padStart(8, '0')

/**
 * The only inputs here are small, built-in illustrations, not copies of session data.
 * Use the same CBOR and WebAuthn readers as the app, without invoking a transport.
 */
internal object TraceExamples {
    val all by lazy { listOf(nfcSelection(), nfcRequest(), nfcResponse(), noMatch(), webAuthn(), hybrid()) }

    private fun ByteArray.hex() = toHex().uppercase().chunked(2).joinToString(" ")
    private fun Byte.hex() = "0x" + byteArrayOf(this).hex()

    // CTAP §11.3.3: selection response for an illustrative CTAP2-only applet.
    // This offline response is not a trace of FIDOBridge's own transport.
    private fun nfcSelection(): TraceExample {
        val version = "FIDO_2_0".encodeToByteArray()
        val bytes = version + byteArrayOf(0x90.toByte(), 0)
        return TraceExample(
            TraceGroup.NFC_CTAP, "NFC · Applet selection", "Recognize a FIDO applet",
            "The reader selected the fictional FIDO applet. The version marker and NFC status tell the reader it can continue; neither says a credential was used.",
            bytes.hex(),
            listOf(
                TraceField(
                    "Version information",
                    version.decodeToString(),
                    "Text identifying a CTAP2-only applet in this example. The reader can now request detailed capabilities with GetInfo. This is not a CBOR response.",
                    version.indices,
                ),
                nfcStatus(bytes, "The reader selected the applet successfully. No CTAP command has run yet."),
            ),
        )
    }

    // CTAP §11.3.7.1: NFCCTAP_MSG carrying the one-byte GetInfo command.
    private fun nfcRequest(): TraceExample {
        val bytes = byteArrayOf(0x80.toByte(), 0x10, 0, 0, 1, 4, 0)
        val command = requireNotNull(Ctap2Command.fromByte(bytes[5]))
        return TraceExample(
            TraceGroup.NFC_CTAP, "NFC · Request", "Ask about capabilities",
            "A reader sends an APDU (application protocol data unit). It carries a CTAP command, not a sign-in request.",
            bytes.hex(),
            listOf(
                TraceField("CLA · Class", bytes[0].hex(), "Marks a proprietary command class used by FIDO over NFC.", 0..0),
                TraceField("INS · Instruction", bytes[1].hex(), "NFCCTAP_MSG carries a Client to Authenticator Protocol message.", 1..1),
                TraceField("P1 · Parameter 1", bytes[2].hex(), "The reader has not requested support for polling a pending response.", 2..2),
                TraceField("P2 · Parameter 2", bytes[3].hex(), "Reserved for future use. Set to zero here.", 3..3),
                TraceField("Lc · Data length", "${bytes[4]} byte", "Number of command data bytes after Lc, excluding Le.", 4..4),
                TraceField("CTAP command", "${bytes[5].hex()} · ${command.name}", "Asks which versions and features the authenticator supports.", 5..5),
                TraceField("Le · Response limit", bytes[6].hex(), "In this short APDU, zero allows up to 256 response data bytes.", 6..6),
            ),
        )
    }

    private fun nfcResponse(): TraceExample {
        // Status byte, CBOR map, and two NFC status bytes. Dummy model ID, no credentials.
        val bytes = (
            "00 A4 01 81 68 46 49 44 4F 5F 32 5F 30 " +
                "03 50 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 " +
                "04 A3 62 72 6B F5 62 75 70 F5 62 75 76 F4 05 19 04 B0 90 00"
            ).split(" ").map { it.toInt(16).toByte() }.toByteArray()
        val info = (fromCborToEnd(bytes.copyOfRange(1, bytes.size - 2)) as CborLongMap).value
        val versions = (info.getValue(GetInfoResponse.VERSIONS) as CborArray).value
        val model = (info.getValue(GetInfoResponse.AAGUID) as CborByteString).value
        val options = (info.getValue(GetInfoResponse.OPTIONS) as CborTextStringMap).value
        val maxSize = (info.getValue(GetInfoResponse.MAX_MSG_SIZE) as CborLong).value
        fun option(name: String) = (options.getValue(name) as CborBoolean).value.toString()
        return TraceExample(
            TraceGroup.NFC_CTAP, "NFC · Response", "Read the capability map",
            "A CTAP status comes first, then a compact binary map (CBOR). Its keys describe a fictional authenticator, not this device.",
            bytes.hex(),
            listOf(
                ctapStatus(bytes.first(), "The capabilities were returned successfully."),
                TraceField("CBOR map header", "4 entries", "The next item is a map containing four numbered capability fields.", 1..1),
                TraceField("01 · Versions", versions.joinToString { (it as CborTextString).value }, "Protocol versions supported by the example authenticator.", 2..12),
                TraceField("03 · AAGUID", model.hex(), "A model identifier, not a user or account ID. This example uses a placeholder of 16 zero bytes.", 13..30),
                TraceField("04 · Options", "${options.size} flags", "Capabilities are not evidence that a specific sign-in took place.", 31..44, listOf(
                    TraceField("rk · Discoverable credentials", option("rk"), "The authenticator can find credentials for a site without receiving a list of IDs.", 33..36),
                    TraceField("up · User presence", option("up"), "The authenticator supports checking that a person is present.", 37..40),
                    TraceField("uv · User verification", option("uv"), "False here means built-in verification is supported but not configured.", 41..44),
                )),
                TraceField("05 · maxMsgSize", "$maxSize bytes", "Largest CTAP message the example authenticator accepts. This is not a single APDU's size.", 45..48),
                nfcStatus(bytes),
            ),
        )
    }

    private fun noMatch(): TraceExample {
        val bytes = byteArrayOf(0x2E, 0x90.toByte(), 0)
        return TraceExample(
            TraceGroup.NFC_CTAP, "NFC · Error response", "Why a tap can succeed but sign-in fails",
            "The NFC exchange completed, but CTAP returned an error. These two layers report separate results.",
            bytes.hex(),
            listOf(
                ctapStatus(bytes.first(), "No matching credential was available for the requested sign-in."),
                nfcStatus(bytes),
            ),
        )
    }

    private fun ctapStatus(code: Byte, meaning: String) = TraceField(
        "CTAP status", "${code.hex()} · ${Ctap2StatusCode.entries.first { it.code == code }.name}", meaning, 0..0,
    )

    private fun nfcStatus(
        bytes: ByteArray,
        meaning: String = "The APDU exchange completed. Check the separate CTAP status for the operation's outcome.",
    ) = TraceField(
        "SW1 and SW2 · NFC status", bytes.takeLast(2).toByteArray().hex(),
        meaning, (bytes.size - 2)..bytes.lastIndex,
    )

    // WebAuthn §6.1. Only the authenticatorData field, never an assertion or signature.
    private fun webAuthn(): TraceExample {
        val bytes = "example.test".sha256() + byteArrayOf(0x1D, 0, 0, 0, 2)
        val data = requireNotNull(AuthDataParser.parse(bytes))
        fun flag(name: String, mask: Byte, meaning: String): TraceField {
            val maskInt = mask.toInt() and 0xFF
            val set = data.flags.toInt() and maskInt != 0
            return TraceField(name, if (set) "Set" else "Clear", meaning, 32..32, bit = maskInt.countTrailingZeroBits())
        }
        return TraceExample(
            TraceGroup.WEBAUTHN, "WebAuthn · Sign-in", "Understand authenticator data",
            "This 37-byte authenticatorData sample illustrates what a website checks. It is not a complete or signed assertion.",
            bytes.hex(),
            listOf(
                TraceField("rpIdHash · Site binding", data.rpIdHash.hex(), "SHA-256 digest of the example relying party ID, example.test.", 0..31),
                TraceField("Flags", data.flags.hex(), "Each bit describes a different property of the example response.", 32..32, listOf(
                    flag("UP · User presence", AuthDataFlags.UP, "A person interacted with the authenticator."),
                    flag("UV · User verification", AuthDataFlags.UV, "The authenticator verified the user, for example with biometrics."),
                    flag("BE · Backup eligibility", AuthDataFlags.BE, "This credential can be backed up."),
                    flag("BS · Backup state", AuthDataFlags.BS, "This credential is currently backed up."),
                    flag("AT · Attested credential data", AuthDataFlags.AT, "Set when registration data follows the counter."),
                    flag("ED · Extension data", AuthDataFlags.ED, "Set when extension outputs follow the fixed fields and any attested data."),
                )),
                TraceField("signCount · Signature counter", data.signCount.toString(), "A four-byte counter. Some authenticators keep it at zero; it is not a reliable count of logins.", 33..36),
            ),
        )
    }

    // CTAP §11.5.1. Metadata only: keys 0 and 1 are deliberately absent.
    private fun hybrid(): TraceExample {
        val bytes = byteArrayOf(0xA4.toByte(), 2, 2, 4, 0xF4.toByte(), 5, 0x42, 0x67, 0x61, 6, 0x81.toByte(), 0)
        val hints = (fromCborToEnd(bytes) as CborLongMap).value
        val domains = (hints.getValue(2) as CborLong).value
        val assisted = (hints.getValue(4) as CborBoolean).value
        val intent = (hints.getValue(5) as CborByteString).value.decodeToString()
        val channels = (hints.getValue(6) as CborArray).value
        return TraceExample(
            TraceGroup.HYBRID, "QR hybrid · Setup", "Read the browser’s connection hints",
            "A metadata-only CBOR example before proximity checks and the encrypted channel. No public key or shared secret is included. This is not a usable QR code.",
            bytes.hex(),
            listOf(
                TraceField("CBOR map header", "4 entries", "The next item is a map containing four numbered metadata fields.", 0..0),
                TraceField("02 · Known domains", domains.toString(), "Number of assigned tunnel service domains the browser knows about.", 1..2),
                TraceField("04 · State-assisted transactions", assisted.toString(), "Whether the browser supports a later connection using saved pairing state.", 3..4),
                TraceField("05 · Flow hint", intent, "Here ga means getAssertion (sign-in). The hint guides the UI but does not authorize an operation.", 5..8),
                TraceField("06 · Data channels", channels.joinToString { (it as CborLong).value.toString() }, "0 means WebSocket. Bluetooth can still be used to establish proximity before messages travel through the tunnel.", 9..11),
            ),
        )
    }
}
