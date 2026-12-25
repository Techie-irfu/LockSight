package com.locksight.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat

/**
 * Lightweight foreground watcher that runs ONLY during an active Auto Safe Pay / Clean Launch session.
 * Uses 0% CPU the rest of the day.
 * - Filters UsageEvents strictly >= (startedAtMs - 300ms) so pre-launch Home Screen events
 *   NEVER cause a split-second Accessibility ON/OFF flicker while GPay is opening!
 * - Stays uninterrupted across GPay -> NPCI UPI PIN pad -> OEM Secure Keyboard / Biometrics.
 * - Restores Accessibility cleanly when user exits to Home, opens another user app, triggers
 *   split-screen with a second user app, locks screen, or hits the 5-minute safety ceiling.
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
    private var lastTransientOverlayTime = 0L
    private var consecutiveExitPolls = 0
    private var launcherPackages: Set<String> = emptySet()

    private val pollRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

            // 1. Screen turned off or hard 5-minute ceiling reached -> restore immediately
            if (!pm.isInteractive || (now - startedAtMs) >= PolicyController.SAFE_PAY_DURATION_MS) {
                finishAndRestore()
                return
            }

            // Wait at least 1.6s after session start for GPay cold launch to settle before checking exits
            val elapsedSinceStart = now - startedAtMs
            if (elapsedSinceStart < 1600L) {
                handler.postDelayed(this, 400L)
                return
            }

            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm == null) {
                finishAndRestore()
                return
            }

            // CRITICAL FIX: Never inspect events older than (startedAtMs - 250ms) so the Home Launcher
            // event from tapping the widget NEVER triggers a false exit & Accessibility flicker!
            val windowStart = maxOf(startedAtMs - 250L, now - 6000L)
            var latestPkg: String? = null
            var latestTime = 0L
            val recentUserLaunchableApps = HashSet<String>()

            try {
                val events = usm.queryEvents(windowStart, now)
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
                        if ((now - ev.timeStamp) <= 1600L && isRealUserApp(p)) {
                            recentUserLaunchableApps.add(p)
                        }
                    }
                }
            } catch (_: Exception) {}

            // 2. Split-screen anti-loophole: 2 distinct real user apps active together -> restore immediately
            if (recentUserLaunchableApps.size >= 2 &&
                recentUserLaunchableApps.any { it != targetPkg && it != packageName }
            ) {
                finishAndRestore()
                return
            }

            if (latestPkg != null) {
                when {
                    latestPkg == targetPkg -> {
                        targetSeenInForeground = true
                        lastTransientOverlayTime = 0L
                        consecutiveExitPolls = 0
                    }
                    isHomeLauncher(latestPkg) -> {
                        // Only count Home as an exit if it happened AFTER GPay was seen (or >5s after launch)
                        if (targetSeenInForeground || elapsedSinceStart > 5000L) {
                            consecutiveExitPolls++
                            if (consecutiveExitPolls >= 2) {
                                finishAndRestore()
                                return
                            }
                        }
                    }
                    isPaymentOrSystemHelper(latestPkg) -> {
                        // NPCI UPI PIN pad, OEM Secure Keyboard, Biometric/Keyguard prompt, GMS auth
                        consecutiveExitPolls = 0
                        if (lastTransientOverlayTime == 0L) lastTransientOverlayTime = now
                        if (now - lastTransientOverlayTime > 60_000L) {
                            finishAndRestore()
                            return
                        }
                    }
                    latestPkg == packageName && elapsedSinceStart < 4500L -> {
                        consecutiveExitPolls = 0
                    }
                    else -> {
                        // Another real user app (floating Settings, Video Player, Gallery, Browser) -> restore immediately!
                        if (targetSeenInForeground || elapsedSinceStart > 2200L) {
                            finishAndRestore()
                            return
                        }
                    }
                }
            } else if (!targetSeenInForeground && elapsedSinceStart > 12_000L) {
                finishAndRestore()
                return
            }

            handler.postDelayed(this, 450L)
        }
    }

    private fun resolveHomeLaunchers(): Set<String> {
        return try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun isHomeLauncher(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return launcherPackages.contains(pkg) ||
                lower.contains("launcher") ||
                lower.contains("trebuchet")
    }

    private fun isRealUserApp(pkg: String): Boolean {
        if (pkg == packageName || isHomeLauncher(pkg) || isPaymentOrSystemHelper(pkg)) return false
        return try {
            packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun isPaymentOrSystemHelper(pkg: String): Boolean {
        if (isHomeLauncher(pkg) || pkg == "com.android.settings") return false
        val lower = pkg.lowercase()
        val knownHelper = lower == "android" ||
                lower == "com.android.systemui" ||
                lower.contains("npci") ||
                lower.contains("securitykeyboard") ||
                lower.contains("securekeyboard") ||
                lower.contains("safeinput") ||
                lower.contains("secureinput") ||
                lower.contains("securepay") ||
                lower.contains("payguard") ||
                lower.contains("paymentprotection") ||
                lower.contains("biometric") ||
                lower.contains("keyguard") ||
                lower.contains("fingerprint") ||
                lower.contains("faceunlock") ||
                lower.contains("permissioncontroller") ||
                lower.contains("inputmethod") ||
                lower.contains("gboard") ||
                lower.contains("swiftkey") ||
                lower.contains("keyboard") ||
                lower.contains("autofill") ||
                lower.contains("com.google.android.gms") ||
                lower.contains("com.google.android.gsf") ||
                lower.contains("oplus.safecenter") ||
                lower.contains("coloros.safecenter") ||
                lower.contains("oplus.pay")
        if (knownHelper) return true

        return try {
            packageManager.getLaunchIntentForPackage(pkg) == null
        } catch (_: Exception) {
            false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        targetPkg = intent?.getStringExtra(EXTRA_TARGET_PKG) ?: ""
        if (targetPkg.isEmpty()) {
            finishAndRestore()
            return START_NOT_STICKY
        }

        launcherPackages = resolveHomeLaunchers()
        startedAtMs = System.currentTimeMillis()
        targetSeenInForeground = false
        lastTransientOverlayTime = 0L
        consecutiveExitPolls = 0

        startForegroundNotification()
        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, 900L)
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
            .setContentText("UPI PIN & payment screens are uninterrupted. Protection resumes when you exit.")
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