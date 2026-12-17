package com.puntokek.fidobridge.protocol

import com.puntokek.fidobridge.protocol.cbor.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalUnsignedTypes::class)
class LiveCapabilitiesTest {
    @Test
    fun unknownRouteDoesNotGuessNfcOrProviderFeatures() {
        val info = Ctap2Authenticator.handleGetInfo() as CborLongMap
        assertEquals(setOf(GetInfoResponse.VERSIONS, GetInfoResponse.AAGUID), info.value.keys)
        assertNull(info.getOptional(GetInfoResponse.TRANSPORTS))
        assertEquals(
            CborArray(arrayOf(CborTextString("FIDO_2_0"))),
            info.getRequired(GetInfoResponse.VERSIONS)
        )
    }

    @Test
    fun onlyObservedTransportIsAdvertised() {
        val expected = mapOf(LiveTransport.NFC to "nfc", LiveTransport.HYBRID to "hybrid")
        for ((transport, name) in expected) {
            val info = Ctap2Authenticator.handleGetInfo(transport) as CborLongMap
            assertEquals(
                setOf(GetInfoResponse.VERSIONS, GetInfoResponse.AAGUID, GetInfoResponse.TRANSPORTS),
                info.value.keys
            )
            assertEquals(
                CborArray(arrayOf(CborTextString(name))),
                info.getRequired(GetInfoResponse.TRANSPORTS)
            )
        }
    }
}
