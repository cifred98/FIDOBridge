package com.puntokek.fidobridge.debug

import com.puntokek.fidobridge.bridge.PendingCredentialOperation
import com.puntokek.fidobridge.transport.apdu.ApduRequest
import com.puntokek.fidobridge.transport.apdu.ApduResponse
import com.puntokek.fidobridge.transport.cable.CableQrCode
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusHistoryTest {
    @Test
    fun disabledHistoryNeverCollectsEvents() {
        val history = StatusHistory(enabled = false)
        SessionEvent.entries.forEach(history::record)
        assertTrue(history.entries.value.isEmpty())
    }

    @Test
    fun newestFirstEvictsOldestAndCanBeCleared() {
        val history = StatusHistory(enabled = true)
        history.record(SessionEvent.NFC_SELECTED)
        repeat(StatusHistory.MAX_ENTRIES - 1) { history.record(SessionEvent.GET_INFO) }
        history.record(SessionEvent.NFC_LOST)

        val entries = history.entries.value
        assertEquals(StatusHistory.MAX_ENTRIES, entries.size)
        assertEquals(SessionEvent.NFC_LOST, entries.first().event)
        assertTrue(entries.none { it.event == SessionEvent.NFC_SELECTED })
        history.clear()
        assertTrue(history.entries.value.isEmpty())
    }

    @Test
    fun eventKeysStayStableWhenNewEventsArriveOrHistoryIsCleared() {
        val history = StatusHistory(enabled = true)
        history.record(SessionEvent.GET_INFO)
        val first = history.entries.value.single()
        history.record(SessionEvent.GET_INFO)

        assertEquals(first, history.entries.value.last())
        val secondId = history.entries.value.first().id
        assertTrue(secondId > first.id)

        history.clear()
        history.record(SessionEvent.GET_INFO)
        assertTrue(history.entries.value.single().id > secondId)
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    @Test
    fun sessionObjectsDoNotFormatPayloads() {
        val sample = "example-test-payload".encodeToByteArray()
        val request = ApduRequest(0u, 0u, 0u, 0u, sample.toUByteArray(), 0u)
        val response = ApduResponse(ApduResponse.SW_NO_ERROR, sample)
        val qr = CableQrCode(sample, sample, null, null)
        val pending = PendingCredentialOperation(
            PendingCredentialOperation.Type.GET, "example", sample,
            "https://example.test", CompletableDeferred()
        )
        assertEquals("ApduRequest(redacted)", request.toString())
        assertEquals("ApduResponse(redacted)", response.toString())
        assertEquals("CableQrCode(redacted)", qr.toString())
        assertEquals("PendingCredentialOperation(redacted)", pending.toString())
    }
}
