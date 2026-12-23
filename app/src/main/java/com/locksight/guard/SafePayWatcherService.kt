package com.locksight.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat

/**
 * Lightweight foreground watcher that runs ONLY while a selected UPI/Banking app is open in Auto Safe Pay.
 * Uses 0% CPU the rest of the day. The exact split-second the user exits the payment app, turns off the
 * screen, opens Recents, or triggers Split-Screen/Floating Window, Accessibility flips right back ON!
 */
class SafePayWatcherService : Service() {

    companion object {
        const val EXTRA_TARGET_PKG = "target_payment_pkg"
        private const val CHANNEL_ID = "locksight_safepay_watcher"
        private const val NOTIF_ID = 1099
    }

    private val handler = Handler(Looper.getMainLooper())
    private var targetPkg: String = ""
    private var startedAtMs: Long = 0L
    private var targetSeenInForeground = false
    private var lastNonTargetSystemTime = 0L

    private val pollRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

            // 1. Screen turned off or hard 5-minute safety cap reached -> restore immediately!
            if (!pm.isInteractive || (now - startedAtMs) >= PolicyController.SAFE_PAY_DURATION_MS) {
                finishAndRestore()
                return
            }

            // 2. Check UsageEvents over the last 3.5 seconds
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm == null) {
                finishAndRestore()
                return
            }

            var latestPkg: String? = null
            var latestTime = 0L
            val recentNonSystemApps = HashSet<String>()

            try {
                val events = usm.queryEvents(now - 3500L, now)
                val ev = UsageEvents.Event()
                while (events.hasNextEvent()) {
                    events.getNextEvent(ev)
                    val isFg = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                            @Suppress("DEPRECATION")
                            (ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
                    if (isFg && !ev.packageName.isNullOrEmpty()) {
                        val p = ev.packageName
                        if (ev.timeStamp >= latestTime) {
                            latestTime = ev.timeStamp
                            latestPkg = p
                        }
                        if (!isTransientSystemOverlay(p) && (now - ev.timeStamp) <= 1500L) {
                            recentNonSystemApps.add(p)
                        }
                    }
                }
            } catch (_: Exception) {}

            // 3. Split-screen / floating-window anti-loophole: if 2 distinct non-system apps are active together -> restore!
            if (recentNonSystemApps.size >= 2 && recentNonSystemApps.any { it != targetPkg && it != packageName }) {
                finishAndRestore()
                return
            }

            if (latestPkg != null) {
                when {
                    latestPkg == targetPkg -> {
                        targetSeenInForeground = true
                        lastNonTargetSystemTime = 0L
                    }
                    isTransientSystemOverlay(latestPkg) -> {
                        // Allow brief biometric prompt, PIN screen, or SMS autofill up to 10s
                        if (lastNonTargetSystemTime == 0L) lastNonTargetSystemTime = now
                        if (now - lastNonTargetSystemTime > 10_000L) {
                            finishAndRestore()
                            return
                        }
                    }
                    latestPkg == packageName && (now - startedAtMs) < 3000L -> {
                        // Grace period while Clean Launch transitions from LockSight to GPay
                    }
                    else -> {
                        // User switched to Home, Recents, Browser, Gallery, or any other app -> restore immediately!
                        if (targetSeenInForeground || (now - startedAtMs) > 3500L) {
                            finishAndRestore()
                            return
                        }
                    }
                }
            } else if (!targetSeenInForeground && (now - startedAtMs) > 8000L) {
                // Target app never opened -> restore cleanly
                finishAndRestore()
                return
            }

            handler.postDelayed(this, 400L)
        }
    }

    private fun isTransientSystemOverlay(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "android" ||
                lower == "com.android.systemui" ||
                lower.contains("biometric") ||
                lower.contains("keyguard") ||
                lower.contains("permissioncontroller") ||
                lower.contains("inputmethod") ||
                lower.contains("gboard") ||
                lower.contains("keyboard") ||
                lower.contains("autofill") ||
                lower.contains("com.google.android.gms") ||
                lower.contains("npci")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        targetPkg = intent?.getStringExtra(EXTRA_TARGET_PKG) ?: ""
        if (targetPkg.isEmpty()) {
            finishAndRestore()
            return START_NOT_STICKY
        }

        startedAtMs = System.currentTimeMillis()
        targetSeenInForeground = false
        lastNonTargetSystemTime = 0L

        startForegroundNotification()
        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, 450L)
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Safe Pay Active Session",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("LockSight Auto Safe Pay Active")
            .setContentText("Protection will resume automatically the moment you leave your payment app.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun finishAndRestore() {
        handler.removeCallbacks(pollRunnable)
        PolicyController.restoreFromAutoSafePay(this)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        if (PolicyController.prefs(this).getBoolean("auto_safe_pay_active", false)) {
            PolicyController.restoreFromAutoSafePay(this)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}