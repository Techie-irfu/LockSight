package com.locksight.guard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Transparent zero-flash trampoline activity used by Home Screen Widgets.
 * Runs Clean Launch for individual UPI/banking apps or toggles Ad-Wall / DPI Splitter
 * directly from the Home Screen without opening LockSight's full dashboard.
 */
class QuickActionActivity : Activity() {

    companion object {
        const val ACTION_CLEAN_LAUNCH = "com.locksight.guard.WIDGET_CLEAN_LAUNCH"
        const val ACTION_TOGGLE_AD_WALL = "com.locksight.guard.WIDGET_TOGGLE_AD_WALL"
        const val ACTION_TOGGLE_DPI = "com.locksight.guard.WIDGET_TOGGLE_DPI"
        const val EXTRA_PKG = "target_pkg"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (intent?.action) {
            ACTION_CLEAN_LAUNCH -> {
                val pkg = intent.getStringExtra(EXTRA_PKG)
                if (!pkg.isNullOrBlank()) {
                    val msg = PolicyController.cleanLaunchPaymentApp(this, pkg)
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                } else {
                    startActivity(
                        Intent(this, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_OPEN_SAFE_PAY_LAUNCHER, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                }
            }

            ACTION_TOGGLE_AD_WALL -> {
                if (!PolicyController.isDeviceOwner(this)) {
                    Toast.makeText(this, "Grant Device Owner first.", Toast.LENGTH_SHORT).show()
                } else {
                    val until = PolicyController.prefs(this).getLong("gplinks_bypass_until", 0L)
                    if (System.currentTimeMillis() < until) {
                        Toast.makeText(this, PolicyController.cancelAdShortenerBypassImmediately(this), Toast.LENGTH_SHORT).show()
                    } else {
                        PolicyController.startAdShortenerBypass(this, 15) {
                            QuickControlsWidgetProvider.refreshAll(this)
                        }
                        Toast.makeText(this, "LockSight: Ad-Wall Bypass ON (15m)", Toast.LENGTH_SHORT).show()
                    }
                    QuickControlsWidgetProvider.refreshAll(this)
                }
            }

            ACTION_TOGGLE_DPI -> {
                val prefs = PolicyController.prefs(this)
                val active = prefs.getBoolean("dpi_splitter_active", false) || prefs.getBoolean("dpi_active", false)
                if (active) {
                    PolicyController.setAlwaysOnDpiVpn(this, false)
                    try { startService(Intent(this, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}
                    prefs.edit().putBoolean("dpi_splitter_active", false).putBoolean("dpi_active", false).commit()
                    Toast.makeText(this, "LockSight: DPI Splitter stopped", Toast.LENGTH_SHORT).show()
                } else if (PolicyController.isDeviceOwner(this) && PolicyController.setAlwaysOnDpiVpn(this, true)) {
                    try {
                        startService(Intent(this, LocalPacketVpnService::class.java).putExtra("mode", "BYEDPI"))
                        prefs.edit().putBoolean("dpi_splitter_active", true).putBoolean("dpi_active", true).commit()
                        Toast.makeText(this, "LockSight: DPI Splitter ON", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(this, "Open LockSight once to start DPI.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                QuickControlsWidgetProvider.refreshAll(this)
            }
        }

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}