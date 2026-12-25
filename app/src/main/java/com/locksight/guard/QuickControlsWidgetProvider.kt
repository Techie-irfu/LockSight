package com.locksight.guard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Compact 3-button Home Screen Widget for Safe Pay, Ad-Wall 15m Bypass, and DPI Splitter.
 * Both Ad-Wall and DPI Split run directly inside onReceive() (zero Activity launch, zero UI flash).
 */
class QuickControlsWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_AD_WALL = "com.locksight.guard.BROADCAST_WIDGET_AD_WALL"
        const val ACTION_WIDGET_DPI = "com.locksight.guard.BROADCAST_WIDGET_DPI"

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, QuickControlsWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                ids.forEach { updateWidget(ctx, mgr, it) }
            }
        }

        private fun updateWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(ctx.packageName, R.layout.widget_quick_controls)
            val prefs = PolicyController.prefs(ctx)

            val adUntil = prefs.getLong("gplinks_bypass_until", 0L)
            val adActive = System.currentTimeMillis() < adUntil
            val adRemMin = ((adUntil - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
            views.setTextViewText(R.id.txt_qc_adwall_sub, if (adActive) "${adRemMin + 1}m left" else "15m Tap")

            val dpiActive = prefs.getBoolean("dpi_splitter_active", false) || prefs.getBoolean("dpi_active", false)
            views.setTextViewText(R.id.txt_qc_dpi_sub, if (dpiActive) "ACTIVE" else "Off")

            val safePayPi = PendingIntent.getActivity(
                ctx,
                701,
                Intent(ctx, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_SAFE_PAY_LAUNCHER, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_qc_safepay, safePayPi)

            // Direct Broadcast -> zero Activity launch
            val adWallPi = PendingIntent.getBroadcast(
                ctx,
                702,
                Intent(ctx, QuickControlsWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_AD_WALL
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_qc_adwall, adWallPi)

            // Direct Broadcast -> toggles DPI Splitter silently without opening LockSight!
            val dpiPi = PendingIntent.getBroadcast(
                ctx,
                703,
                Intent(ctx, QuickControlsWidgetProvider::class.java).apply {
                    action = ACTION_WIDGET_DPI
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_qc_dpi, dpiPi)

            mgr.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_AD_WALL -> {
                if (!PolicyController.isDeviceOwner(context)) {
                    Toast.makeText(context, "Grant Device Owner first.", Toast.LENGTH_SHORT).show()
                    return
                }
                val until = PolicyController.prefs(context).getLong("gplinks_bypass_until", 0L)
                if (System.currentTimeMillis() < until) {
                    Toast.makeText(context, PolicyController.cancelAdShortenerBypassImmediately(context), Toast.LENGTH_SHORT).show()
                } else {
                    PolicyController.startAdShortenerBypass(context, 15) {
                        refreshAll(context)
                    }
                    Toast.makeText(context, "LockSight: Ad-Wall Bypass ON (15m)", Toast.LENGTH_SHORT).show()
                }
                refreshAll(context)
            }

            ACTION_WIDGET_DPI -> {
                val prefs = PolicyController.prefs(context)
                val active = prefs.getBoolean("dpi_splitter_active", false) || prefs.getBoolean("dpi_active", false)
                if (active) {
                    PolicyController.setAlwaysOnDpiVpn(context, false)
                    try {
                        context.startService(Intent(context, LocalPacketVpnService::class.java).putExtra("mode", "STOP"))
                    } catch (_: Exception) {
                        try { context.stopService(Intent(context, LocalPacketVpnService::class.java)) } catch (_: Exception) {}
                    }
                    prefs.edit().putBoolean("dpi_splitter_active", false).putBoolean("dpi_active", false).commit()
                    Toast.makeText(context, "LockSight: DPI Splitter stopped", Toast.LENGTH_SHORT).show()
                } else if (PolicyController.isDeviceOwner(context) && PolicyController.setAlwaysOnDpiVpn(context, true)) {
                    try {
                        context.startService(Intent(context, LocalPacketVpnService::class.java).putExtra("mode", "BYEDPI"))
                        prefs.edit().putBoolean("dpi_splitter_active", true).putBoolean("dpi_active", true).commit()
                        Toast.makeText(context, "LockSight: DPI Splitter ON", Toast.LENGTH_SHORT).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "Open LockSight once to start DPI.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Open LockSight to grant VPN permission first.", Toast.LENGTH_SHORT).show()
                }
                refreshAll(context)
            }
        }
    }
}