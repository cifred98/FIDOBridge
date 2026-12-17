package com.puntokek.fidobridge

import android.app.Application
import com.puntokek.fidobridge.bridge.PendingCredentialOperation
import com.puntokek.fidobridge.crypto.AttestationKey
import com.puntokek.fidobridge.crypto.mds.MdsRepository
import com.puntokek.fidobridge.protocol.Ctap2CommandRouter
import com.puntokek.fidobridge.settings.AppSettings
import com.puntokek.fidobridge.settings.AuthenticatorOptions
import com.puntokek.fidobridge.settings.RpIdOverrideRepository
import com.puntokek.fidobridge.transport.cable.CableTransportService

class FidoBridgeApplication : Application() {

    companion object {
        lateinit var commandRouter: Ctap2CommandRouter
            private set

        @Volatile
        private var pendingOperation: PendingCredentialOperation? = null

        @Synchronized
        fun setPendingOperation(op: PendingCredentialOperation) {
            pendingOperation?.deferred?.cancel()
            pendingOperation = op
        }

        @Synchronized
        fun consumePendingOperation(): PendingCredentialOperation? {
            val op = pendingOperation
            pendingOperation = null
            return op
        }

        @Synchronized
        fun cancelPendingOperation() {
            pendingOperation?.deferred?.cancel()
            pendingOperation = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        AuthenticatorOptions.init(this)
        RpIdOverrideRepository.init(this)
        MdsRepository.init(this)
        AttestationKey.init(this)
        CableTransportService.init(this)
        commandRouter = Ctap2CommandRouter()
    }
}
