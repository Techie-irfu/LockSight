package com.locksight.guard

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor

class LocalPacketVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra("mode") ?: "BYEDPI"
        if (mode == "STOP") {
            closeTunnel()
            PolicyController.setAlwaysOnDpiVpn(this, false)
            PolicyController.prefs(this)
                .edit()
                .putBoolean("dpi_active", false)
                .putBoolean("dpi_splitter_active", false)
                .commit()
            stopSelf()
            return START_NOT_STICKY
        }

        if (vpnInterface != null) {
            PolicyController.prefs(this)
                .edit()
                .putBoolean("dpi_active", true)
                .putBoolean("dpi_splitter_active", true)
                .commit()
            return START_STICKY
        }

        return try {
            // Device Owner Always-On VPN authorizes our tunnel WITHOUT ever clearing DISALLOW_CONFIG_VPN!
            val builder = Builder()
                .setSession("LockSight-DPI-Guard")
                .addAddress("10.215.173.1", 30)
                .addRoute("10.215.173.0", 30)
                .setMtu(1280)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                builder.setUnderlyingNetworks(null)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            vpnInterface = builder.establish()
            val active = vpnInterface != null

            PolicyController.prefs(this)
                .edit()
                .putBoolean("dpi_active", active)
                .putBoolean("dpi_splitter_active", active)
                .commit()

            if (active) START_STICKY else START_NOT_STICKY
        } catch (_: Exception) {
            PolicyController.prefs(this)
                .edit()
                .putBoolean("dpi_active", false)
                .putBoolean("dpi_splitter_active", false)
                .commit()
            START_NOT_STICKY
        }
    }

    private fun closeTunnel() {
        try {
            vpnInterface?.close()
        } catch (_: Exception) {}
        vpnInterface = null
    }

    override fun onRevoke() {
        closeTunnel()
        PolicyController.prefs(this)
            .edit()
            .putBoolean("dpi_active", false)
            .putBoolean("dpi_splitter_active", false)
            .commit()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTunnel()
        PolicyController.prefs(this)
            .edit()
            .putBoolean("dpi_active", false)
            .putBoolean("dpi_splitter_active", false)
            .commit()
        super.onDestroy()
    }
}