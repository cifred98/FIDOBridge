package com.puntokek.fidobridge.ui.connect

import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectReadinessTest {
    private val ready = ConnectReadiness(
        hasHce = true, nfcEnabled = true, hasBle = true, canAdvertise = true,
        canConnect = true, bluetoothEnabled = true, hasAdvertiser = true,
        hasCamera = true, canUseCamera = true,
    )

    @Test fun qrDoesNotRequireNfcOrCardEmulation() {
        val noNfc = ready.copy(hasHce = false, nfcEnabled = false)
        assertEquals(NfcReadiness.UNAVAILABLE, noNfc.nfc)
        assertEquals(QrReadiness.READY, noNfc.qr())
        assertEquals(QrReadiness.READY, ready.copy(nfcEnabled = false).qr())
        assertEquals(NfcReadiness.DISABLED, ready.copy(nfcEnabled = false).nfc)
    }

    @Test fun nfcDoesNotRequireCameraOrNearbyDevices() {
        val nfcOnly = ready.copy(hasBle = false, hasCamera = false, canConnect = false, canAdvertise = false)
        assertEquals(NfcReadiness.READY, nfcOnly.nfc)
        assertEquals(QrReadiness.NO_BLUETOOTH, nfcOnly.qr())
    }

    @Test fun partialGrantsNeverStartScanning() {
        assertEquals(QrReadiness.NEEDS_PERMISSION, ready.copy(canUseCamera = false).qr())
        assertEquals(QrReadiness.NEEDS_PERMISSION, ready.copy(canAdvertise = false).qr())
        assertEquals(QrReadiness.NEEDS_PERMISSION, ready.copy(canConnect = false).qr())
    }

    @Test fun manualEntryReplacesOnlyTheCamera() {
        val noCamera = ready.copy(hasCamera = false, canUseCamera = false)
        assertEquals(QrReadiness.NO_CAMERA, noCamera.qr())
        assertEquals(QrReadiness.READY, noCamera.qr(manual = true))
        assertEquals(QrReadiness.NEEDS_PERMISSION, noCamera.copy(canConnect = false).qr(manual = true))
        assertEquals(QrReadiness.NEEDS_PERMISSION, noCamera.copy(canAdvertise = false).qr(manual = true))
        assertEquals(QrReadiness.NO_BLUETOOTH, noCamera.copy(hasBle = false).qr(manual = true))
    }

    @Test fun enabledBluetoothMustProvideAnAdvertiser() {
        val noAdvertiser = ready.copy(hasAdvertiser = false)
        for (manual in listOf(true, false)) {
            assertEquals(QrReadiness.NO_ADVERTISING, noAdvertiser.qr(manual))
            assertEquals(QrReadiness.BLUETOOTH_OFF, noAdvertiser.copy(bluetoothEnabled = false).qr(manual))
        }
    }
}
