package com.puntokek.fidobridge.protocol

import com.puntokek.fidobridge.protocol.cbor.*
import com.puntokek.fidobridge.settings.AppSettings

/** Only actual entry points can supply this hint, never a saved Lab profile. */
enum class LiveTransport(val wireName: String) {
    NFC("nfc"),
    HYBRID("hybrid")
}

@OptIn(ExperimentalUnsignedTypes::class)
object Ctap2Authenticator {
    /**
     * Report the existing CTAP2 baseline, not a user-editable set of claims.
     * The selected provider is not known at discovery time. Omit optional
     * capabilities, algorithms and limits we cannot verify on its behalf.
     * The AAGUID remains tied to the existing attestation identity.
     */
    fun handleGetInfo(transport: LiveTransport? = null): CborValue {
        val fields = mutableMapOf<Long, CborValue>(
            GetInfoResponse.VERSIONS to CborArray(arrayOf(CborTextString("FIDO_2_0"))),
            GetInfoResponse.AAGUID to CborByteString(AppSettings.getAaguid().copyOf())
        )
        if (transport != null) {
            fields[GetInfoResponse.TRANSPORTS] = CborArray(arrayOf(CborTextString(transport.wireName)))
        }
        return CborLongMap(fields)
    }
}
