package com.puntokek.fidobridge.transport.cable

import android.bluetooth.BluetoothManager
import android.bluetooth.le.*
import android.content.Context
import android.os.ParcelUuid
import com.puntokek.fidobridge.debug.DebugLog
import com.puntokek.fidobridge.debug.SessionEvent
import java.util.UUID

/**
 * Manages BLE advertising for caBLE discovery.
 *
 * When a QR code is scanned, we derive an EID from the QR secret and
 * advertise it as service data under the FIDO caBLE BLE service UUID.
 * The client (browser) scans for this advertisement and connects.
 */
class CableBleAdvertiser(private val context: Context) {

    companion object {
        private val CABLE_SERVICE_UUID = ParcelUuid(
            UUID.fromString(CableConstants.CABLE_BLE_SERVICE_UUID)
        )
    }

    private var advertiser: BluetoothLeAdvertiser? = null
    private var isAdvertising = false

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            DebugLog.record(SessionEvent.BLE_READY)
            isAdvertising = true
        }

        override fun onStartFailure(errorCode: Int) {
            DebugLog.record(SessionEvent.BLE_FAILED)
            isAdvertising = false
        }
    }

    /**
     * Start BLE advertising with the given advert payload (20 bytes: encrypted EID + HMAC tag).
     *
     * @param advertPayload The 20-byte BLE service data (from CableCrypto.encryptEid)
     * @return true if advertising was initiated (actual start is async via callback)
     */
    fun startAdvertising(advertPayload: ByteArray): Boolean {
        require(advertPayload.size == CableConstants.ADVERT_SIZE) {
            "Advert payload must be ${CableConstants.ADVERT_SIZE} bytes"
        }

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            return false
        }

        advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            return false
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(false)
            .setTimeout(0) // no timeout
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(CABLE_SERVICE_UUID)
            .addServiceData(CABLE_SERVICE_UUID, advertPayload)
            .build()

        try {
            advertiser?.startAdvertising(settings, data, advertiseCallback)
            return true
        } catch (e: SecurityException) {
            return false
        }
    }

    /**
     * Stop BLE advertising.
     */
    fun stopAdvertising() {
        if (isAdvertising) {
            try {
                advertiser?.stopAdvertising(advertiseCallback)
            } catch (_: SecurityException) {
                // Permission may have been withdrawn after starting.
            }
            isAdvertising = false
        }
    }

    fun isCurrentlyAdvertising(): Boolean = isAdvertising
}
