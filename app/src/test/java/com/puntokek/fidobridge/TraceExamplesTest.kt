package com.puntokek.fidobridge

import org.junit.Assert.*
import org.junit.Test

class TraceExamplesTest {
    private val samples = TraceExamples.all
    private fun TraceExample.value(key: String) = fields.single { it.name.startsWith(key) }.value

    @Test fun examplesHaveBoundedHexAndExplanations() {
        assertEquals(5, samples.map { it.title }.distinct().size)
        for (sample in samples) {
            assertTrue(sample.rawHex.matches(Regex("[A-F0-9]{2}( [A-F0-9]{2}){0,127}")))
            assertTrue(sample.fields.isNotEmpty())
            for (field in sample.fields.flatMap { listOf(it) + it.children }) {
                assertTrue(field.name.isNotBlank() && field.value.isNotBlank() && field.meaning.isNotBlank())
            }
        }
    }

    @Test fun capabilityMapIsDecodedFromTheSample() {
        assertEquals("0x04 · GET_INFO", samples.first().value("CTAP command"))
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
        assertEquals(listOf("02", "04", "05", "06"), qr.fields.map { it.name.take(2) })
        assertEquals("ga", qr.value("05"))
        assertEquals("A4 02 02 04 F4 05 42 67 61 06 81 00", qr.rawHex)
    }
}
