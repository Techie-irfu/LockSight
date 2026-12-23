package com.locksight.guard

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class SafePaymentTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val prefs = PolicyController.prefs(this)
        val payActive = prefs.getBoolean("safe_payment_mode_active", false) ||
                prefs.getBoolean("auto_safe_pay_active", false)

        if (payActive) {
            val result = PolicyController.setSafePaymentMode(this, false)
            if (result == "NEEDS_ACCESSIBILITY") {
                launchActivityFromTile(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }, 202)
                Toast.makeText(this, "Turn LockSight ON in Accessibility to restore protection.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, result, Toast.LENGTH_SHORT).show()
            }
            refreshTileState()
        } else {
            // Open sleek 1-tap Clean Launcher popup showing all selected trusted payment apps!
            val launcherIntent = Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_SAFE_PAY_LAUNCHER, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            launchActivityFromTile(launcherIntent, 203)
            refreshTileState()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchActivityFromTile(intent: Intent, reqCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTileState() {
        val tile = qsTile ?: return
        val p = PolicyController.prefs(this)
        val active = p.getBoolean("safe_payment_mode_active", false) || p.getBoolean("auto_safe_pay_active", false)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Safe Pay ON" else "Safe Pay"
        tile.updateTile()
    }
}