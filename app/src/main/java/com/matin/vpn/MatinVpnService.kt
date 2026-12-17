package com.matin.vpn

import android.net.VpnService
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.util.Log

/**
 * Android VPN service entry point.
 *
 * IMPORTANT: This scaffold deliberately does not call Builder.establish().
 * A real tunnel must not be reported as connected until a maintained VPN core
 * is integrated, configured with a validated profile, and its traffic loop is
 * running. Keep the UI connect action disabled until that work is complete.
 */
class MatinVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "VPN service scaffold started; no VPN core is integrated yet.")
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        closeTunInterface()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTunInterface()
        super.onDestroy()
    }

    private fun closeTunInterface() {
        try {
            tunInterface?.close()
        } catch (error: Exception) {
            Log.w(TAG, "Could not close TUN interface cleanly.", error)
        } finally {
            tunInterface = null
        }
    }

    private companion object {
        const val TAG = "MatinVpnService"
    }
}
