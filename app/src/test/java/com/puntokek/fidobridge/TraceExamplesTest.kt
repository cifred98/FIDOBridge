package com.puntokek.fidobridge

import org.junit.Assert.*
import org.junit.Test

class TraceExamplesTest {
    private val samples = TraceExamples.all
    private fun TraceExample.value(key: String) = fields.single { it.name.startsWith(key) }.value

    @Test fun examplesHaveBoundedHexAndExplanations() {
        assertEquals(6, samples.map { it.title }.distinct().size)
        for (sample in samples) {
            assertTrue(sample.rawHex.matches(Regex("[A-F0-9]{2}( [A-F0-9]{2}){0,127}")))
            assertTrue(sample.fields.isNotEmpty())
            for (field in sample.fields.flatMap { listOf(it) + it.children }) {
                assertTrue(field.name.isNotBlank() && field.value.isNotBlank() && field.meaning.isNotBlank())
            }
        }
    }

    @Test fun capabilityMapIsDecodedFromTheSample() {
        assertEquals("0x04 · GET_INFO", samples.single { it.layer == "NFC · Request" }.value("CTAP command"))
        val response = samples.single { it.layer == "NFC · Response" }
        assertEquals("FIDO_2_0", response.value("01"))
        assertEquals("1200 bytes", response.value("05"))
        assertEquals(listOf("true", "true", "false"), response.fields.single { it.name.startsWith("04") }.children.map { it.value })
    }

    @Test fun nfcCompletionDoesNotImplyCredentialSuccess() {
        val noMatch = samples.single { it.layer == "NFC · Error response" }
        assertEquals("90 00", noMatch.value("SW1"))
        assertEquals("0x2E · NO_CREDENTIALS", noMatch.value("CTAP status"))
    }

    @Test fun webAuthnSeparatesBackupStateFromVerification() {
        val webAuthn = samples.single { it.layer.startsWith("WebAuthn") }
        val flags = webAuthn.fields.single { it.name == "Flags" }.children
        assertEquals(listOf("UP", "UV", "BE", "BS"), flags.filter { it.value == "Set" }.map { it.name.take(2) })
        assertEquals("2", webAuthn.value("signCount"))
        assertEquals(37, webAuthn.rawHex.split(' ').size)
    }

    @Test fun qrExampleContainsOnlyNonSecretHints() {
        val qr = samples.single { it.layer.startsWith("QR hybrid") }
        assertEquals("CBOR map header", qr.fields.first().name)
        assertEquals(listOf("02", "04", "05", "06"), qr.fields.drop(1).map { it.name.take(2) })
        assertEquals("ga", qr.value("05"))
        assertEquals("A4 02 02 04 F4 05 42 67 61 06 81 00", qr.rawHex)
    }

    @Test fun everyByteOfEachExampleHasExactlyOneTopLevelMapping() {
        for (sample in samples) {
            assertEquals(
                sample.byteTokens.indices.toList(),
                sample.fields.flatMap { it.bytes.toList() },
            )
        }
    }

    @Test fun nestedValuesPointToTheirEncodedBytes() {
        val nfcResponse = samples.single { it.layer == "NFC · Response" }
        val optional = nfcResponse.fields.single { it.name.startsWith("04") }.children
        assertEquals(listOf("62 72 6B F5", "62 75 70 F5", "62 75 76 F4"), optional.map {
            nfcResponse.byteTokens.slice(it.bytes).joinToString(" ")
        })
        val webAuthn = samples.single { it.layer.startsWith("WebAuthn") }
        val flags = webAuthn.fields.single { it.name == "Flags" }.children
        assertTrue(flags.all { flag -> webAuthn.byteTokens.slice(flag.bytes) == listOf("1D") })
        assertEquals("Offset 32", flags.first().bytes.byteLabel())
    }

    @Test fun searchRetainsOnlyRelevantChildrenWhenTheParentDoesNotMatch() {
        val sample = samples.single { it.layer == "NFC · Response" }
        val result = sample.findFields("  BUILT-in  configured ")
        assertEquals(1, result.matches)
        val options = result.fields.single()
        assertTrue(options.name.startsWith("04"))
        assertTrue(options.children.single().name.startsWith("uv"))
        assertEquals("Offsets 41–44", options.children.single().bytes.byteLabel())
    }

    @Test fun searchUsesNamesValuesAndExplanationsAndCanBeCleared() {
        val sample = samples.single { it.layer == "NFC · Response" }
        assertEquals(1, sample.findFields("fido_2_0").matches)
        assertEquals(1, sample.findFields("model identifier").matches)
        assertEquals(1, sample.findFields("maxmsgsize").matches)
        assertTrue(sample.findFields("unrelated").fields.isEmpty())
        assertEquals(sample.fields, sample.findFields(" ").fields)
    }

    @Test fun walkthroughsDistinguishTransportReadinessFromCredentialApproval() {
        val hybrid = traceGuides.single { it.group == TraceGroup.HYBRID }
        assertEquals(
            listOf("QR setup", "Proximity", "Secure channel", "Credential provider"),
            hybrid.outcomes.first().stages.map { it.layer },
        )
        assertEquals(listOf("QR setup", "Proximity"), hybrid.outcomes.last().stages.map { it.layer })
    }

    @Test fun cancelledWebAuthnExampleDoesNotEndInSiteVerification() {
        val webAuthn = traceGuides.single { it.group == TraceGroup.WEBAUTHN }
        assertEquals("Website", webAuthn.outcomes.first().stages.last().layer)
        assertEquals("Browser", webAuthn.outcomes.last().stages.last().layer)
        assertTrue(webAuthn.outcomes.last().stages.last().explanation.contains("timeout"))
    }

    @Test fun anAppletSelectedSuccessfullyHasNoCtapStatusOrCredentialResult() {
        val applet = samples.single { it.layer == "NFC · Applet selection" }
        assertEquals("FIDO_2_0", applet.value("Version information"))
        assertEquals("90 00", applet.value("SW1"))
        assertEquals("46 49 44 4F 5F 32 5F 30", applet.byteTokens.slice(applet.fields.first().bytes).joinToString(" "))
        assertFalse(applet.fields.any { it.name == "CTAP status" })
    }

    @Test fun sharedFlagByteUsesRightToLeftBitOffsets() {
        val sample = samples.single { it.group == TraceGroup.WEBAUTHN }
        val fields = sample.fields.single { it.name == "Flags" }.children
        assertEquals(listOf(0, 2, 3, 4, 6, 7), fields.map { it.bit })
        for (flag in fields) {
            val binary = sample.byteTokens[flag.bytes.first].byteBinary()
            assertEquals("00011101", binary)
            assertEquals(flag.value == "Set", binary[7 - requireNotNull(flag.bit)] == '1')
        }
    }
}
