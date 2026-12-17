package com.puntokek.fidobridge.protocol

import com.puntokek.fidobridge.bridge.PendingCredentialOperation
import com.puntokek.fidobridge.bridge.WebAuthnBridge
import com.puntokek.fidobridge.debug.DebugLog
import com.puntokek.fidobridge.debug.SessionEvent
import com.puntokek.fidobridge.protocol.cbor.*
import com.puntokek.fidobridge.transport.apdu.ApduResponse
import java.io.InputStream
import kotlinx.coroutines.CompletableDeferred

/**
 * Routes incoming CTAP2 commands to the appropriate handler.
 * Synchronous commands (GetInfo) return [CtapResult.Immediate].
 * Credential operations return [CtapResult.Async] for CredentialManager delegation.
 */
@OptIn(ExperimentalUnsignedTypes::class)
class Ctap2CommandRouter {

    /**
     * Process a CTAP2 command.
     * @param transport Actual entry point, or null when the caller has no transport information.
     * @param rawCommand the CTAP2 command byte
     * @param data the CBOR payload stream (without the command byte)
     */
    fun processCommand(
        rawCommand: UByte,
        data: InputStream,
        transport: LiveTransport? = null
    ): CtapResult {
        val command = Ctap2Command.fromByte(rawCommand.toByte())

        return try {
            if (command == null) {
                DebugLog.record(SessionEvent.UNSUPPORTED)
                return ctap2ErrorResponse(Ctap2StatusCode.INVALID_COMMAND)
            }
            when (command) {
                Ctap2Command.GET_INFO -> handleGetInfo(transport)
                Ctap2Command.MAKE_CREDENTIAL -> handleMakeCredential(data)
                Ctap2Command.GET_ASSERTION -> handleGetAssertion(data)
                else -> {
                    DebugLog.record(SessionEvent.UNSUPPORTED)
                    ctap2ErrorResponse(Ctap2StatusCode.INVALID_COMMAND)
                }
            }
        } catch (e: Ctap2Error) {
            DebugLog.record(SessionEvent.INVALID)
            ctap2ErrorResponse(e.status)
        } catch (e: Exception) {
            DebugLog.record(SessionEvent.INVALID)
            ctap2ErrorResponse(Ctap2StatusCode.OTHER)
        }
    }

    // ── Command handlers ─────────────────────────────────────────────────

    private fun handleGetInfo(transport: LiveTransport?): CtapResult {
        val responseBytes = Ctap2Authenticator.handleGetInfo(transport).toCtap2SuccessResponse()
        DebugLog.record(SessionEvent.GET_INFO)
        return CtapResult.Immediate(ApduResponse(ApduResponse.SW_NO_ERROR, responseBytes))
    }

    private fun handleMakeCredential(data: InputStream): CtapResult {
        val rawBytes = data.readAllBytes()
        val params = fromCborToEnd(rawBytes)
            ?: ctap2Error(Ctap2StatusCode.INVALID_CBOR, "Invalid CBOR in MakeCredential")

        val clientDataHash = params.getRequired(MakeCredentialParam.CLIENT_DATA_HASH).unbox<ByteArray>()
        val rpId = WebAuthnBridge.extractRpId(params, MakeCredentialParam.RP)
        val requestJson = WebAuthnBridge.buildCreateRequestJson(params)
        val origin = "https://$rpId"

        DebugLog.record(SessionEvent.CREATE)

        return CtapResult.Async(PendingCredentialOperation(
            type = PendingCredentialOperation.Type.CREATE,
            requestJson = requestJson,
            clientDataHash = clientDataHash,
            origin = origin,
            deferred = CompletableDeferred()
        ))
    }

    private fun handleGetAssertion(data: InputStream): CtapResult {
        val rawBytes = data.readAllBytes()
        val params = fromCborToEnd(rawBytes)
            ?: ctap2Error(Ctap2StatusCode.INVALID_CBOR, "Invalid CBOR in GetAssertion")

        val clientDataHash = params.getRequired(GetAssertionParam.CLIENT_DATA_HASH).unbox<ByteArray>()
        val rpId = params.getRequired(GetAssertionParam.RP_ID).unbox<String>()
        val requestJson = WebAuthnBridge.buildGetRequestJson(params)
        val origin = "https://$rpId"

        DebugLog.record(SessionEvent.GET)

        return CtapResult.Async(PendingCredentialOperation(
            type = PendingCredentialOperation.Type.GET,
            requestJson = requestJson,
            clientDataHash = clientDataHash,
            origin = origin,
            deferred = CompletableDeferred()
        ))
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private fun ctap2ErrorResponse(status: Ctap2StatusCode): CtapResult.Immediate {
        return CtapResult.Immediate(
            ApduResponse(ApduResponse.SW_NO_ERROR, byteArrayOf(status.code))
        )
    }
}
