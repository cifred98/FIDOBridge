package com.puntokek.fidobridge.ui.connect

internal enum class NfcReadiness { UNAVAILABLE, DISABLED, READY }
internal enum class QrReadiness {
    NO_BLUETOOTH, NO_CAMERA, NEEDS_PERMISSION, BLUETOOTH_OFF, NO_ADVERTISING, READY,
}

/** A snapshot only. Never infer provider trust or a successful sign-in from radio state. */
internal data class ConnectReadiness(
    val hasHce: Boolean,
    val nfcEnabled: Boolean,
    val hasBle: Boolean,
    val canAdvertise: Boolean,
    val canConnect: Boolean,
    val bluetoothEnabled: Boolean,
    val hasAdvertiser: Boolean,
    val hasCamera: Boolean,
    val canUseCamera: Boolean,
) {
    val nfc: NfcReadiness
        get() = when {
            !hasHce -> NfcReadiness.UNAVAILABLE
            !nfcEnabled -> NfcReadiness.DISABLED
            else -> NfcReadiness.READY
        }

    /** Manual test entry replaces only the camera, not Bluetooth proximity. */
    fun qr(manual: Boolean = false): QrReadiness = when {
        !hasBle -> QrReadiness.NO_BLUETOOTH
        !manual && !hasCamera -> QrReadiness.NO_CAMERA
        !canConnect || !canAdvertise || (!manual && !canUseCamera) -> QrReadiness.NEEDS_PERMISSION
        !bluetoothEnabled -> QrReadiness.BLUETOOTH_OFF
        !hasAdvertiser -> QrReadiness.NO_ADVERTISING
        else -> QrReadiness.READY
    }
}
