package com.locksight.guard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Home Screen Widget showing direct 1-tap Clean Launch buttons for up to 6 chosen UPI/Banking apps.
 * Uses isolated QuickActionActivity (taskAffinity="com.locksight.guard.quickaction") so LockSight's
 * main dashboard never flashes or opens on top of your Home Screen.
 */
class SafePayWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH = "com.locksight.guard.REFRESH_SAFE_PAY_WIDGET"

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, SafePayWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                ids.forEach { updateWidget(ctx, mgr, it) }
            }
        }

        private fun updateWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(ctx.packageName, R.layout.widget_safe_pay)
            val pm = ctx.packageManager

            val installedApps = PolicyController.getSafePayWidgetPackages(ctx).mapNotNull { pkg ->
                try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() to pkg
                } catch (_: Exception) { null }
            }.sortedBy { it.first.lowercase() }.take(6)

            val refreshIntent = Intent(ctx, SafePayWidgetProvider::class.java).apply { action = ACTION_REFRESH }
            val refreshPi = PendingIntent.getBroadcast(
                ctx, 501, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh_pay, refreshPi)

            val btnIds = intArrayOf(
                R.id.btn_pay_1, R.id.btn_pay_2,
                R.id.btn_pay_3, R.id.btn_pay_4,
                R.id.btn_pay_5, R.id.btn_pay_6
            )
            val row2Id = R.id.row_pay_2
            val row3Id = R.id.row_pay_3

            if (installedApps.isEmpty()) {
                views.setViewVisibility(R.id.txt_pay_empty, View.VISIBLE)
                views.setViewVisibility(R.id.row_pay_1, View.GONE)
                views.setViewVisibility(row2Id, View.GONE)
                views.setViewVisibility(row3Id, View.GONE)
                val openIntent = Intent(ctx, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_NAV_TAB, "VAULTS")
                    putExtra(MainActivity.EXTRA_NAV_CARD, "SAFE_PAY")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val openPi = PendingIntent.getActivity(
                    ctx, 502, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.txt_pay_empty, openPi)
            } else {
                views.setViewVisibility(R.id.txt_pay_empty, View.GONE)
                views.setViewVisibility(R.id.row_pay_1, View.VISIBLE)
                views.setViewVisibility(row2Id, if (installedApps.size > 2) View.VISIBLE else View.GONE)
                views.setViewVisibility(row3Id, if (installedApps.size > 4) View.VISIBLE else View.GONE)

                for (i in btnIds.indices) {
                    if (i < installedApps.size) {
                        val (label, pkg) = installedApps[i]
                        views.setViewVisibility(btnIds[i], View.VISIBLE)
                        views.setTextViewText(btnIds[i], label)
                        val launchIntent = Intent(ctx, QuickActionActivity::class.java).apply {
                            action = QuickActionActivity.ACTION_CLEAN_LAUNCH
                            putExtra(QuickActionActivity.EXTRA_PKG, pkg)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        }
                        val pi = PendingIntent.getActivity(
                            ctx, 600 + i, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(btnIds[i], pi)
                    } else {
                        views.setViewVisibility(btnIds[i], View.GONE)
                    }
                }
            }

            mgr.updateAppWidget(widgetId, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refreshAll(context)
            Toast.makeText(context, "Safe Pay widget refreshed.", Toast.LENGTH_SHORT).show()
        }
    }
}