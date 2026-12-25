package com.locksight.guard

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.math.abs

object PolicyController {
    private const val PREFS = "locksight_prefs"
    private const val CHANNEL_ID = "locksight_timers"
    const val ACTION_SAFE_PAY_EXPIRED = "com.locksight.guard.ACTION_SAFE_PAY_EXPIRED"
    const val ACTION_SELF_HEAL_ACCESSIBILITY = "com.locksight.guard.ACTION_SELF_HEAL_ACCESSIBILITY"
    const val ACTION_UNSUSPEND_STRIKE_APP = "com.locksight.guard.ACTION_UNSUSPEND_STRIKE_APP"
    const val ACTION_COOLDOWN_ALARM = "com.locksight.guard.ACTION_COOLDOWN_ALARM"

    const val SAFE_PAY_DURATION_MS = 5 * 60 * 1000L
    private const val SAFE_PAY_WINDOW_MS = 20 * 60 * 1000L
    private const val SAFE_PAY_COOLDOWN_MS = 5 * 60 * 1000L

    private const val REQ_ALARM_AI = 3102
    private const val REQ_ALARM_VPN = 3103
    private const val REQ_ALARM_ADB = 3105
    private const val REQ_ALARM_MULTI = 3113
    private const val REQ_ALARM_REMOVE_DO = 3115

    private val timerHandler = Handler(Looper.getMainLooper())
    private var adBypassRunnable: Runnable? = null
    private var safePayAutoRestoreRunnable: Runnable? = null
    private var fullVpnWindowRunnable: Runnable? = null
    private var adbWindowRunnable: Runnable? = null
    private var multiUserWindowRunnable: Runnable? = null

    @Volatile private var cachedBrowsers: Set<String>? = null
    @Volatile private var cachedEligibleGames: List<Pair<String, String>>? = null
    @Volatile private var cachedEligibleBanks: List<Pair<String, String>>? = null
    @Volatile private var cachedStrictPayments: List<Pair<String, String>>? = null
    @Volatile private var networkTimeSyncInProgress = false

    private val appStrikeTimestamps = HashMap<String, MutableList<Long>>()

    private val DEFAULT_MANAGED_BROWSER_BLOCKLIST = listOf(
        "bunkr.cr", "bunkr.si", "bunkr.sk", "bunkr.pk", "bunkr.ac", "bunkr.cat", "bunkr.fi", "bunkr.ru", "bunkr.ph", "bunkr.black", "bunkr.red",
        "erome.com", "redgifs.com", "coomer.su", "coomer.st", "coomer.party", "kemono.su", "kemono.cr", "kemono.party",
        "fapello.com", "fapello.su", "simpcity.su", "simpcity.cr", "cyberdrop.me", "saint2.su", "scrolller.com",
        "thothub.to", "thothub.ch", "thothub.lol", "thothub.org", "socialmediagirls.com", "dirtyship.com",
        "celebmasta.com", "celebmasta.net", "celebjihad.com", "imagefap.com", "luscious.net",
        "onlyfans.com", "fansly.com", "chaturbate.com", "stripchat.com", "bongacams.com", "cam4.com", "myfreecams.com", "livejasmin.com",
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "spankbang.com", "eporner.com", "hqporner.com",
        "youporn.com", "redtube.com", "beeg.com", "motherless.com", "tnaflix.com", "sex.com",
        "missav.com", "missav.ws", "jable.tv", "desipapa.com", "fsiblog.com", "viralkand.com",
        "hanime.tv", "nhentai.net", "rule34.xxx", "rule34.paheal.net", "e621.net", "gelbooru.com", "danbooru.donmai.us",
        "e-hentai.org", "exhentai.org", "hitomi.la", "hentaihaven.xxx", "xbooru.com",
        "1337x.to/xxx", "1337x.st/xxx", "reddit.com/r/nsfw", "reddit.com/r/porn", "reddit.com/r/gonewild",
        "reddit.com/r/realgirls", "reddit.com/r/hentai", "reddit.com/r/rule34",
        "*?q=porn*", "*?q=xxx*", "*?q=nude*", "*?q=nudes*", "*?q=sex*", "*?q=hentai*", "*?q=erome*",
        "*?q=bunkr*", "*?q=redgifs*", "*?q=coomer*", "*?q=pornhub*", "*?q=xvideos*", "*?q=xnxx*",
        "*?q=onlyfans*", "*?q=rule34*", "*?q=fapello*", "*?q=simpcity*", "*?q=desipapa*"
    )

    private val KNOWN_MANAGED_BROWSER_PKGS = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
        "com.microsoft.emmx", "com.microsoft.emmx.beta",
        "com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly",
        "com.vivaldi.browser", "com.kiwibrowser.browser", "org.cromite.cromite", "org.chromium.chrome"
    )

    private val FORBIDDEN_WHITELIST_ROOTS = setOf(
        "porn", "pornhub", "xvideos", "xnxx", "xhamster", "xxx", "nude", "nudes", "naked",
        "sex", "anal", "vagina", "pussy", "boobs", "cock", "dick", "blowjob", "handjob",
        "creampie", "cumshot", "gangbang", "hentai", "rule34", "onlyfans", "redgifs",
        "erome", "bunkr", "coomer", "fapello", "celebmasta", "chaturbate", "stripchat", "fucking"
    )

    fun dpm(ctx: Context): DevicePolicyManager =
        ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun admin(ctx: Context): ComponentName =
        ComponentName(ctx, AdminReceiver::class.java)

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDeviceOwner(ctx: Context): Boolean = dpm(ctx).isDeviceOwnerApp(ctx.packageName)

    // --- DOZE-SAFE ALARM ENGINE (WAKES ON TIME EVEN WHILE PHONE SLEEPS ON DESK, 0% IDLE CPU) ---
    private fun toggleAlarmReqCode(key: String): Int = 3200 + (key.hashCode() and 0x3FF)

    private fun scheduleCooldownAlarm(
        ctx: Context,
        delayMs: Long,
        reqCode: Int,
        checkKey: String,
        title: String,
        message: String,
        notifId: Int,
        navTab: String?,
        navCard: String?
    ) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply {
                action = ACTION_COOLDOWN_ALARM
                putExtra("check_key", checkKey)
                putExtra("title", title)
                putExtra("message", message)
                putExtra("notif_id", notifId)
                if (navTab != null) putExtra("nav_tab", navTab)
                if (navCard != null) putExtra("nav_card", navCard)
            }
            val pending = PendingIntent.getBroadcast(
                ctx, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAtElapsed = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(1000L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, pending)
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsed, pending)
            }
        } catch (_: Exception) {}
    }

    private fun cancelCooldownAlarm(ctx: Context, reqCode: Int) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply { action = ACTION_COOLDOWN_ALARM }
            val pending = PendingIntent.getBroadcast(
                ctx, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pending)
        } catch (_: Exception) {}
    }

    fun handleCooldownAlarmFired(ctx: Context, intent: Intent) {
        val checkKey = intent.getStringExtra("check_key") ?: return
        val title = intent.getStringExtra("title") ?: return
        val message = intent.getStringExtra("message") ?: return
        val notifId = intent.getIntExtra("notif_id", 1300)
        val navTab = intent.getStringExtra("nav_tab")
        val navCard = intent.getStringExtra("nav_card")
        val p = prefs(ctx)

        val shouldFire = when {
            checkKey.startsWith("toggle:") -> {
                val key = checkKey.removePrefix("toggle:")
                p.getLong("cd_wall_$key", 0L) > 0L && getToggleCooldownRemainingMs(ctx, key) <= 5000L
            }
            checkKey == "ai" -> p.getLong("ai_cooldown_ready_at", 0L) > 0L && getTrustedCurrentTimeMs(ctx) >= p.getLong("ai_cooldown_ready_at", 0L) - 5000L
            checkKey == "vpn" -> p.getLong("full_vpn_ready_at", 0L) > 0L && getTrustedCurrentTimeMs(ctx) >= p.getLong("full_vpn_ready_at", 0L) - 5000L
            checkKey == "adb" -> p.getLong("adb_ready_at", 0L) > 0L && getTrustedCurrentTimeMs(ctx) >= p.getLong("adb_ready_at", 0L) - 5000L
            checkKey == "multi" -> p.getLong("multi_user_ready_at", 0L) > 0L && getTrustedCurrentTimeMs(ctx) >= p.getLong("multi_user_ready_at", 0L) - 5000L
            checkKey == "remove_do" -> p.getLong("remove_do_ready_at", 0L) > 0L && getRemoveDoRemainingMs(ctx) <= 5000L
            else -> true
        }

        if (shouldFire) {
            sendTimerNotification(ctx, title, message, notifId, navTab = navTab, navCard = navCard)
        }
    }

    /** Re-arms any in-progress cooldown alarms cleanly after a phone reboot. */
    fun reschedulePendingCooldownAlarmsAfterBoot(ctx: Context) {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        val now = getTrustedCurrentTimeMs(appCtx)

        val toggleMeta = listOf(
            "aegis_private_shield" to "Private Window & Incognito Shield",
            "aegis_escalating_suspend" to "Escalating Timed App Cooldown",
            "focus_yt_shorts" to "Block YouTube Shorts",
            "focus_ig_reels" to "Block Instagram Reels",
            "dpc_${UserManager.DISALLOW_CONFIG_DATE_TIME}" to "Lock Date & Time Settings",
            "dpc_${UserManager.DISALLOW_SAFE_BOOT}" to "Block Android Safe Mode Boot",
            "dpc_${UserManager.DISALLOW_FACTORY_RESET}" to "Block Settings Factory Reset",
            "dpc_${UserManager.DISALLOW_INSTALL_APPS}" to "Strict Block: New App Installs"
        )
        for ((key, label) in toggleMeta) {
            val wall = p.getLong("cd_wall_$key", 0L)
            if (wall > 0L) {
                val rem = (wall - now).coerceAtLeast(5000L)
                val (tab, card) = resolveDestinationForToggleKey(key)
                val msg = if (requiresDaylightForToggle(key))
                    "Your cooldown finished. Tap to open LockSight during Daylight (7 AM - 6 PM) and turn off $label."
                else
                    "Your cooldown finished. Tap to open $label and turn it off."
                scheduleCooldownAlarm(
                    appCtx, rem, toggleAlarmReqCode(key), "toggle:$key",
                    "$label Unlock Ready", msg, 1300 + (key.hashCode() and 0x7F), tab, card
                )
            }
        }

        val vpnReady = p.getLong("full_vpn_ready_at", 0L)
        if (vpnReady > now) {
            val hrs = p.getInt("full_vpn_countdown_hours", 6)
            scheduleCooldownAlarm(appCtx, vpnReady - now, REQ_ALARM_VPN, "vpn", "Full VPN Access Ready", "Your $hrs-hour VPN countdown is complete. Activate during Daylight (7 AM - 6 PM).", 1003, "VAULTS", "VPN")
        }
        val adbReady = p.getLong("adb_ready_at", 0L)
        if (adbReady > now) {
            val hrs = p.getInt("adb_countdown_hours", 6)
            scheduleCooldownAlarm(appCtx, adbReady - now, REQ_ALARM_ADB, "adb", "ADB Unlock Window Ready", "Your $hrs-hour ADB countdown finished. Activate during Daylight (7 AM - 6 PM).", 1005, "VAULTS", "ADB")
        }
        val multiReady = p.getLong("multi_user_ready_at", 0L)
        if (multiReady > now) {
            val hrs = p.getInt("multi_user_countdown_hours", 6)
            scheduleCooldownAlarm(appCtx, multiReady - now, REQ_ALARM_MULTI, "multi", "Multi-User / Cloner Unlock Ready", "Your $hrs-hour countdown finished. Activate during Daylight (7 AM - 6 PM).", 1013, "VAULTS", "MULTI_USER")
        }
        val remDoReady = p.getLong("remove_do_ready_at", 0L)
        if (remDoReady > now) {
            val hrs = p.getInt("remove_do_countdown_hours", 48)
            scheduleCooldownAlarm(appCtx, remDoReady - now, REQ_ALARM_REMOVE_DO, "remove_do", "Device Owner Removal Ready", "Your $hrs-hour countdown finished. Tap to confirm during Daylight (7 AM - 6 PM).", 1015, "VAULTS", "REMOVE_DO")
        }
    }

    // --- ZERO-COST INTERNET NETWORK TIME GUARD ---
    fun syncTrustedNetworkTimeAsync(ctx: Context, onComplete: ((Boolean) -> Unit)? = null) {
        if (networkTimeSyncInProgress) {
            onComplete?.invoke(hasVerifiedNetworkTimeThisBoot(ctx))
            return
        }
        networkTimeSyncInProgress = true
        val appCtx = ctx.applicationContext
        Thread {
            val endpoints = listOf(
                "https://clients3.google.com/generate_204",
                "https://www.google.com/generate_204",
                "https://1.1.1.1/"
            )
            var verifiedUtc = 0L
            for (urlStr in endpoints) {
                try {
                    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 5000
                        readTimeout = 5000
                        useCaches = false
                    }
                    conn.connect()
                    val serverDate = conn.date
                    conn.disconnect()
                    if (serverDate > 1_700_000_000_000L) {
                        verifiedUtc = serverDate
                        break
                    }
                } catch (_: Exception) {}
            }

            if (verifiedUtc > 0L) {
                prefs(appCtx).edit()
                    .putLong("net_time_anchor_utc", verifiedUtc)
                    .putLong("net_time_anchor_elapsed", SystemClock.elapsedRealtime())
                    .putInt("net_time_anchor_boot", getBootCount(appCtx))
                    .apply()
            }
            networkTimeSyncInProgress = false
            timerHandler.post { onComplete?.invoke(verifiedUtc > 0L) }
        }.start()
    }

    fun hasVerifiedNetworkTimeThisBoot(ctx: Context): Boolean {
        val p = prefs(ctx)
        return p.getLong("net_time_anchor_utc", 0L) > 0L &&
                p.getInt("net_time_anchor_boot", -1) == getBootCount(ctx)
    }

    fun getTrustedCurrentTimeMs(ctx: Context): Long {
        val p = prefs(ctx)
        val anchorUtc = p.getLong("net_time_anchor_utc", 0L)
        val anchorElapsed = p.getLong("net_time_anchor_elapsed", 0L)
        val anchorBoot = p.getInt("net_time_anchor_boot", -1)
        if (anchorUtc > 0L && anchorBoot == getBootCount(ctx)) {
            val delta = (SystemClock.elapsedRealtime() - anchorElapsed).coerceAtLeast(0L)
            return anchorUtc + delta
        }
        return System.currentTimeMillis()
    }

    fun isLocalClockTampered(ctx: Context): Boolean {
        if (!hasVerifiedNetworkTimeThisBoot(ctx)) return false
        return abs(System.currentTimeMillis() - getTrustedCurrentTimeMs(ctx)) > 5 * 60 * 1000L
    }

    // --- CLOUD DAILY FEED PARSER ---
    fun getCloudDailyReminders(ctx: Context): List<SpiritualReminder> {
        val raw = prefs(ctx).getString("cached_cloud_daily_feed", "") ?: ""
        if (!raw.startsWith("[")) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<SpiritualReminder>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val tagsArr = obj.optJSONArray("tags")
                val tags = mutableListOf<String>()
                if (tagsArr != null) {
                    for (t in 0 until tagsArr.length()) tags.add(tagsArr.optString(t))
                }
                list.add(
                    SpiritualReminder(
                        tradition = obj.optString("tradition", "Universal"),
                        categoryBadge = obj.optString("categoryBadge", "CLOUD REFLECTION"),
                        title = obj.optString("title", "Daily Reflection"),
                        arabicOrOriginal = obj.optString("arabicOrOriginal", ""),
                        quote = obj.optString("quote", ""),
                        source = obj.optString("source", ""),
                        actionStep = obj.optString("actionStep", ""),
                        tags = tags.ifEmpty { listOf("Daily Feed") }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun restoreConsumerDefaults(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val dpm = dpm(ctx)
        val admin = admin(ctx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try { dpm.setOrganizationName(admin, "LockSight Personal Shield") } catch (_: Exception) {}
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (!dpm.isBackupServiceEnabled(admin)) dpm.setBackupServiceEnabled(admin, true)
            } catch (_: Exception) {}
        }
        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_BLUETOOTH_SHARING) } catch (_: Exception) {}
        if (!prefs(ctx).getBoolean("safe_payment_mode_active", false) &&
            !prefs(ctx).getBoolean("creative_vpn_active", false) &&
            !prefs(ctx).getBoolean("dpc_lock_installs", false)
        ) {
            try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS) } catch (_: Exception) {}
        }
        if (!isMultiUserLocked(ctx)) {
            try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_MANAGED_PROFILE) } catch (_: Exception) {}
            if (Build.VERSION.SDK_INT >= 34) {
                try { dpm.clearUserRestriction(admin, "no_add_clone_profile") } catch (_: Exception) {}
            }
        }
    }

    fun setAlwaysOnDpiVpn(ctx: Context, enable: Boolean): Boolean {
        if (!isDeviceOwner(ctx) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            dpm(ctx).setAlwaysOnVpnPackage(admin(ctx), if (enable) ctx.packageName else null, false)
            true
        } catch (_: Exception) { false }
    }

    fun syncSealStateWithDeviceOwner(ctx: Context) {
        val p = prefs(ctx)
        if (!isDeviceOwner(ctx) && (p.getBoolean("system_sealed", false) || p.getBoolean("acc2_sealed", false))) {
            p.edit().putBoolean("system_sealed", false).putBoolean("acc2_sealed", false).apply()
        }
    }

    fun isSystemSealed(ctx: Context): Boolean {
        syncSealStateWithDeviceOwner(ctx)
        return isDeviceOwner(ctx) && prefs(ctx).getBoolean("system_sealed", false)
    }

    fun isAccount2Sealed(ctx: Context): Boolean {
        syncSealStateWithDeviceOwner(ctx)
        return isDeviceOwner(ctx) && prefs(ctx).getBoolean("acc2_sealed", false)
    }

    fun isPrivateDnsLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_CONFIG_PRIVATE_DNS, false)
        } catch (_: Exception) { isSystemSealed(ctx) }
    }

    fun isVpnLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            val dpmFlag = dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_CONFIG_VPN, false)
            val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
            dpmFlag || um.hasUserRestriction(UserManager.DISALLOW_CONFIG_VPN)
        } catch (_: Exception) { false }
    }

    fun isAdbLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_DEBUGGING_FEATURES, false)
        } catch (_: Exception) { false }
    }

    fun isUninstallBlocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try { dpm(ctx).isUninstallBlocked(admin(ctx), ctx.packageName) } catch (_: Exception) { false }
    }

    fun isAccessibilityServiceEnabled(ctx: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(ctx.packageName, ignoreCase = true)
    }

    fun isCustomDnsSaved(ctx: Context): Boolean =
        (prefs(ctx).getString("acc1_main", "") ?: "").isNotBlank()

    fun hasWriteSecureSettings(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun hasUsageStatsPermission(ctx: Context): Boolean {
        return try {
            val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) { false }
    }

    // --- UNIVERSAL COOLDOWN ENGINE (DOZE-SAFE ALARMMANAGER + DIRECT CARD DEEP-LINKING) ---
    fun requiresDaylightForToggle(key: String): Boolean =
        key == "dpc_${UserManager.DISALLOW_CONFIG_DATE_TIME}" || key == "dpc_${UserManager.DISALLOW_SAFE_BOOT}"

    private fun resolveDestinationForToggleKey(key: String): Pair<String, String> = when {
        key.startsWith("aegis_") -> "SHIELD" to "AEGIS"
        key.startsWith("focus_") -> "VAULTS" to "FOCUS"
        key.startsWith("dpc_") -> "VAULTS" to "DPC"
        else -> "VAULTS" to "FOCUS"
    }

    fun startToggleOffCooldown(ctx: Context, key: String, durationMinutes: Int, label: String): String {
        val appCtx = ctx.applicationContext
        val durationMs = durationMinutes * 60 * 1000L
        val trustedNow = getTrustedCurrentTimeMs(appCtx)
        val readyAt = trustedNow + durationMs
        val elapsedReadyAt = SystemClock.elapsedRealtime() + durationMs

        prefs(appCtx).edit()
            .putLong("cd_wall_$key", readyAt)
            .putLong("cd_elap_$key", elapsedReadyAt)
            .putInt("cd_boot_$key", getBootCount(appCtx))
            .putInt("cd_mins_$key", durationMinutes)
            .commit()

        val (navTab, navCard) = resolveDestinationForToggleKey(key)
        val msg = if (requiresDaylightForToggle(key))
            "Your cooldown finished. Tap to open LockSight during Daylight (7 AM - 6 PM) and turn off $label."
        else
            "Your cooldown finished. Tap to open $label and turn it off."

        scheduleCooldownAlarm(
            ctx = appCtx,
            delayMs = durationMs + 500L,
            reqCode = toggleAlarmReqCode(key),
            checkKey = "toggle:$key",
            title = "$label Unlock Ready",
            message = msg,
            notifId = 1300 + (key.hashCode() and 0x7F),
            navTab = navTab,
            navCard = navCard
        )

        val timeText = if (durationMinutes >= 60) "${durationMinutes / 60}h" else "${durationMinutes}m"
        return "$timeText cooldown started to turn off $label."
    }

    fun cancelToggleCooldown(ctx: Context, key: String, label: String): String {
        clearToggleCooldown(ctx, key)
        return "Cancelled unlock timer for $label."
    }

    fun getToggleCooldownRemainingMs(ctx: Context, key: String): Long {
        val p = prefs(ctx)
        val targetUtc = p.getLong("cd_wall_$key", 0L)
        if (targetUtc == 0L) return 0L

        val startBoot = p.getInt("cd_boot_$key", -1)
        val elapReady = p.getLong("cd_elap_$key", 0L)
        return if (startBoot == getBootCount(ctx) && elapReady > 0L) {
            (elapReady - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        } else {
            (targetUtc - getTrustedCurrentTimeMs(ctx)).coerceAtLeast(0L)
        }
    }

    fun isToggleCooldownRunning(ctx: Context, key: String): Boolean =
        prefs(ctx).getLong("cd_wall_$key", 0L) > 0L && getToggleCooldownRemainingMs(ctx, key) > 0L

    fun isToggleCooldownReady(ctx: Context, key: String): Boolean {
        val p = prefs(ctx)
        if (p.getLong("cd_wall_$key", 0L) == 0L) return false
        if (getToggleCooldownRemainingMs(ctx, key) > 0L) return false
        val mins = p.getInt("cd_mins_$key", 0)
        val rebooted = p.getInt("cd_boot_$key", -1) != getBootCount(ctx)
        if (mins >= 720 && rebooted && !hasVerifiedNetworkTimeThisBoot(ctx)) {
            syncTrustedNetworkTimeAsync(ctx)
            return false
        }
        return true
    }

    fun canTurnOffToggleNow(ctx: Context, key: String): Boolean {
        if (!isToggleCooldownReady(ctx, key)) return false
        return if (requiresDaylightForToggle(key)) isDaylightWindow(ctx) else true
    }

    fun clearToggleCooldown(ctx: Context, key: String) {
        cancelCooldownAlarm(ctx.applicationContext, toggleAlarmReqCode(key))
        prefs(ctx).edit()
            .remove("cd_wall_$key")
            .remove("cd_elap_$key")
            .remove("cd_boot_$key")
            .remove("cd_mins_$key")
            .commit()
    }

    // --- DOMAIN, KEYWORD & LOOPHOLE-PROOF SAFE WHITELIST ---
    fun getCustomBlockedDomains(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("custom_blocked_domains", emptySet()) ?: emptySet()

    fun getBuiltInManagedBlockRuleCount(): Int = DEFAULT_MANAGED_BROWSER_BLOCKLIST.size

    fun getCustomBlockedKeywords(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("custom_blocked_keywords", emptySet()) ?: emptySet()

    fun getCustomSafeWhitelist(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("custom_safe_whitelist", emptySet()) ?: emptySet()

    fun addCustomSafeWhitelistWord(ctx: Context, rawWord: String): String {
        val cleaned = rawWord.trim().lowercase()
        if (cleaned.length < 4) return "Enter a specific safe word (at least 4 characters)."
        val words = cleaned.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        if (FORBIDDEN_WHITELIST_ROOTS.contains(cleaned) ||
            words.any { FORBIDDEN_WHITELIST_ROOTS.contains(it) } ||
            LockSightAccessibilityService.BLOCKED_SEARCH_KEYWORDS.any { it == cleaned } ||
            LockSightAccessibilityService.BLOCKED_URL_DOMAINS.any { cleaned.contains(it.trimEnd('.')) } ||
            getCustomBlockedDomains(ctx).contains(cleaned) ||
            getCustomBlockedKeywords(ctx).contains(cleaned)
        ) {
            return "Rejected: Explicit or blocked terms cannot be added to the Safe Whitelist."
        }
        val p = prefs(ctx)
        val updated = (p.getStringSet("custom_safe_whitelist", emptySet()) ?: emptySet()).toMutableSet()
        if (updated.contains(cleaned)) return "'$cleaned' is already in your Safe Whitelist."
        updated.add(cleaned)
        p.edit().putStringSet("custom_safe_whitelist", updated).commit()
        return "Added '$cleaned' to your Safe Whitelist."
    }

    fun removeCustomSafeWhitelistWord(ctx: Context, word: String) {
        val p = prefs(ctx)
        val updated = (p.getStringSet("custom_safe_whitelist", emptySet()) ?: emptySet()).toMutableSet()
        updated.remove(word.lowercase())
        p.edit().putStringSet("custom_safe_whitelist", updated).commit()
    }

    fun getTotalCustomRuleCount(ctx: Context): Int =
        getCustomBlockedDomains(ctx).size + getCustomBlockedKeywords(ctx).size

    fun getTotalManagedBlockRuleCount(ctx: Context): Int =
        DEFAULT_MANAGED_BROWSER_BLOCKLIST.size + getCustomBlockedDomains(ctx).size + getCustomBlockedKeywords(ctx).size

    fun addCustomDomainOrKeyword(ctx: Context, rawInput: String): String {
        val cleaned = rawInput.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
        if (cleaned.length < 3) return "Enter at least 3 characters (a domain like site.com or a search keyword)."

        val p = prefs(ctx)
        val isDomain = cleaned.contains(".") && !cleaned.contains(" ")

        if (isDomain) {
            val inBuiltInBrowser = DEFAULT_MANAGED_BROWSER_BLOCKLIST.any { it.equals(cleaned, ignoreCase = true) }
            val inBuiltInAcc = LockSightAccessibilityService.BLOCKED_URL_DOMAINS.any {
                val base = it.trimEnd('.')
                cleaned == base || cleaned.startsWith("$base.") || cleaned.endsWith(".$base")
            }
            if (inBuiltInBrowser || inBuiltInAcc) return "'$cleaned' is already protected by LockSight's built-in blocklist."
            val updated = (p.getStringSet("custom_blocked_domains", emptySet()) ?: emptySet()).toMutableSet()
            if (updated.contains(cleaned)) return "'$cleaned' is already in your custom blocked domains."
            updated.add(cleaned)
            p.edit().putStringSet("custom_blocked_domains", updated).commit()
            val appliedCount = applyManagedBrowserBlocklist(ctx)
            return if (appliedCount > 0) "Blocked domain '$cleaned' across Accessibility + $appliedCount browser(s)."
            else "Blocked domain '$cleaned' in Accessibility Guard."
        } else {
            val inBuiltInKw = LockSightAccessibilityService.BLOCKED_SEARCH_KEYWORDS.any { it.equals(cleaned, ignoreCase = true) } ||
                    LockSightAccessibilityService.BLOCKED_URL_DOMAINS.any { it.trimEnd('.').equals(cleaned, ignoreCase = true) } ||
                    DEFAULT_MANAGED_BROWSER_BLOCKLIST.any { it.substringBefore('.').equals(cleaned, ignoreCase = true) || it == "*?q=$cleaned*" }
            if (inBuiltInKw) return "'$cleaned' is already blocked by LockSight's built-in shield."
            val updated = (p.getStringSet("custom_blocked_keywords", emptySet()) ?: emptySet()).toMutableSet()
            if (updated.contains(cleaned)) return "'$cleaned' is already in your custom blocked keywords."
            updated.add(cleaned)
            p.edit().putStringSet("custom_blocked_keywords", updated).commit()
            val appliedCount = applyManagedBrowserBlocklist(ctx)
            return if (appliedCount > 0) "Blocked keyword '$cleaned' across Accessibility + $appliedCount browser(s)."
            else "Blocked keyword '$cleaned' in Accessibility Guard."
        }
    }

    fun applyManagedBrowserBlocklist(ctx: Context): Int {
        if (!isDeviceOwner(ctx)) return 0
        val appCtx = ctx.applicationContext
        val customKeywordPatterns = getCustomBlockedKeywords(appCtx).flatMap { kw ->
            val wildcardKw = kw.trim().lowercase().replace(Regex("\\s+"), "*")
            if (wildcardKw.length >= 3) listOf("*?q=*$wildcardKw*", "*&q=*$wildcardKw*") else emptyList()
        }

        val allRules = (DEFAULT_MANAGED_BROWSER_BLOCKLIST + getCustomBlockedDomains(appCtx) + customKeywordPatterns).distinct()
        val jsonList = JSONArray(allRules).toString()
        val disableIncognito = isPrivateWindowShieldEnabled(appCtx)
        val targetBrowsers = (KNOWN_MANAGED_BROWSER_PKGS + getCachedBrowserPackages(appCtx)).toSet()
        val pm = appCtx.packageManager
        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        var applied = 0

        for (pkg in targetBrowsers) {
            if (pkg == appCtx.packageName) continue
            try {
                pm.getPackageInfo(pkg, 0)
                val bundle = Bundle().apply {
                    putString("URLBlocklist", jsonList)
                    putBoolean("ForceGoogleSafeSearch", true)
                    putInt("IncognitoModeAvailability", if (disableIncognito) 1 else 0)
                }
                dpm.setApplicationRestrictions(admin, pkg, bundle)
                applied++
            } catch (_: Exception) {}
        }
        prefs(appCtx).edit().putInt("managed_browsers_applied_count", applied).apply()
        return applied
    }

    // --- PRIVATE WINDOW SHIELD & ESCALATING APP COOLDOWN ---
    fun isPrivateWindowShieldEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("private_window_shield_enabled", true)

    fun setPrivateWindowShieldEnabled(ctx: Context, enable: Boolean) {
        prefs(ctx).edit().putBoolean("private_window_shield_enabled", enable).commit()
        if (enable) clearToggleCooldown(ctx, "aegis_private_shield")
        Thread { applyManagedBrowserBlocklist(ctx.applicationContext) }.start()
    }

    fun isEscalatingSuspendEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("escalating_app_suspend_enabled", true)

    fun setEscalatingSuspendEnabled(ctx: Context, enable: Boolean) {
        prefs(ctx).edit().putBoolean("escalating_app_suspend_enabled", enable).commit()
        if (enable) clearToggleCooldown(ctx, "aegis_escalating_suspend")
    }

    fun recordExplicitStrikeAndMaybeSuspend(ctx: Context, targetPkg: String): String? {
        if (!isEscalatingSuspendEnabled(ctx) || !isDeviceOwner(ctx)) return null
        val lower = targetPkg.lowercase()
        if (targetPkg == ctx.packageName || targetPkg == "com.android.settings" ||
            lower.contains("dialer") || lower.contains("phone") || lower.contains("systemui")
        ) return null

        val now = System.currentTimeMillis()
        val strikes = synchronized(appStrikeTimestamps) {
            val list = appStrikeTimestamps.getOrPut(targetPkg) { mutableListOf() }
            list.removeAll { (now - it) > 15 * 60 * 1000L }
            list.add(now)
            list.size
        }

        if (strikes < 3) return null
        synchronized(appStrikeTimestamps) { appStrikeTimestamps[targetPkg]?.clear() }

        val p = prefs(ctx)
        val tierKey = "strike_tier_$targetPkg"
        val lastTierAtKey = "strike_tier_at_$targetPkg"
        val lastTierAt = p.getLong(lastTierAtKey, 0L)
        val prevTier = if ((now - lastTierAt) > 6 * 3600 * 1000L) 0 else p.getInt(tierKey, 0)
        val newTier = (prevTier + 1).coerceAtMost(3)
        val pauseMin = when (newTier) { 1 -> 5; 2 -> 15; else -> 30 }

        val until = now + (pauseMin * 60 * 1000L)
        val activeSuspended = (p.getStringSet("strike_suspended_pkgs", emptySet()) ?: emptySet()).toMutableSet()
        activeSuspended.add(targetPkg)

        p.edit()
            .putInt(tierKey, newTier)
            .putLong(lastTierAtKey, now)
            .putLong("strike_until_$targetPkg", until)
            .putStringSet("strike_suspended_pkgs", activeSuspended)
            .commit()

        try {
            dpm(ctx).setPackagesSuspended(admin(ctx), arrayOf(targetPkg), true)
            scheduleStrikeUnsuspendAlarm(ctx.applicationContext, targetPkg, until)
        } catch (_: Exception) { return null }

        val appLabel = try {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(targetPkg, 0)).toString()
        } catch (_: Exception) { targetPkg.substringAfterLast('.') }

        sendTimerNotification(
            ctx,
            "$appLabel Paused for $pauseMin Minutes",
            "Explicit content was detected 3 times in $appLabel. It will restore automatically in $pauseMin minutes.",
            1020 + (targetPkg.hashCode() and 0xFF),
            navTab = "SHIELD",
            navCard = "AEGIS"
        )
        return "LockSight: $appLabel paused for $pauseMin mins after 3 explicit detections."
    }

    private fun scheduleStrikeUnsuspendAlarm(ctx: Context, targetPkg: String, triggerAt: Long) {
        val delayMs = (triggerAt - System.currentTimeMillis()).coerceAtLeast(1000L)
        timerHandler.postDelayed({ checkAndUnsuspendExpiredStrikeApps(ctx) }, delayMs + 500L)
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply {
                action = ACTION_UNSUSPEND_STRIKE_APP
                putExtra("target_pkg", targetPkg)
            }
            val reqCode = 2000 + (targetPkg.hashCode() and 0x7FF)
            val pending = PendingIntent.getBroadcast(
                ctx, reqCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            else am.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: Exception) {}
    }

    fun checkAndUnsuspendExpiredStrikeApps(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val p = prefs(ctx)
        val active = (p.getStringSet("strike_suspended_pkgs", emptySet()) ?: emptySet()).toMutableSet()
        if (active.isEmpty()) return

        val now = System.currentTimeMillis()
        val toRestore = mutableListOf<String>()
        for (pkg in active) {
            val until = p.getLong("strike_until_$pkg", 0L)
            if (until == 0L || now >= until) toRestore.add(pkg)
        }
        if (toRestore.isNotEmpty()) {
            try { dpm(ctx).setPackagesSuspended(admin(ctx), toRestore.toTypedArray(), false) } catch (_: Exception) {}
            val ed = p.edit()
            toRestore.forEach { active.remove(it); ed.remove("strike_until_$it") }
            ed.putStringSet("strike_suspended_pkgs", active).apply()
        }
    }

    // --- ACCESSIBILITY WATCHDOG ALERT ---
    fun sendAccessibilityWatchdogAlert(ctx: Context) {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        if (!isSystemSealed(appCtx)) return
        if (p.getBoolean("safe_payment_mode_active", false) || p.getBoolean("auto_safe_pay_active", false)) return

        sendTimerNotification(
            appCtx,
            "LockSight Protection Paused!",
            "Accessibility Guard was stopped by the system. Tap to restore protection immediately.",
            1018
        )
    }

    fun cancelAccessibilityWatchdogAlert(ctx: Context) {
        try { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(1018) } catch (_: Exception) {}
    }

    // --- FOCUS MODE (INDEPENDENT SETTERS) ---
    fun isYouTubePackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "com.google.android.youtube" ||
                lower.contains("revanced.android.youtube") ||
                lower.contains("morphe.android.youtube") ||
                lower.endsWith(".android.youtube") ||
                lower.endsWith(".youtube")
    }

    fun isShortFormBlockerActive(ctx: Context, pkg: String): Boolean {
        val p = prefs(ctx)
        if (isYouTubePackage(pkg) && p.getBoolean("focus_block_yt_shorts", false)) return true
        if (pkg.equals("com.instagram.android", ignoreCase = true) && p.getBoolean("focus_block_ig_reels", false)) return true
        return false
    }

    fun setYtShortsBlocked(ctx: Context, enable: Boolean) {
        prefs(ctx).edit().putBoolean("focus_block_yt_shorts", enable).commit()
        if (enable) clearToggleCooldown(ctx, "focus_yt_shorts")
    }

    fun setIgReelsBlocked(ctx: Context, enable: Boolean) {
        prefs(ctx).edit().putBoolean("focus_block_ig_reels", enable).commit()
        if (enable) clearToggleCooldown(ctx, "focus_ig_reels")
    }

    fun setShortFormBlocker(ctx: Context, blockYtShorts: Boolean, blockIgReels: Boolean) {
        val p = prefs(ctx)
        val prevYt = p.getBoolean("focus_block_yt_shorts", false)
        val prevIg = p.getBoolean("focus_block_ig_reels", false)
        p.edit()
            .putBoolean("focus_block_yt_shorts", blockYtShorts)
            .putBoolean("focus_block_ig_reels", blockIgReels)
            .commit()
        if (blockYtShorts && !prevYt) clearToggleCooldown(ctx, "focus_yt_shorts")
        if (blockIgReels && !prevIg) clearToggleCooldown(ctx, "focus_ig_reels")
    }

    fun getFocusBlockedApps(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("focus_blocked_apps", emptySet()) ?: emptySet()

    fun setFocusBlockedApps(ctx: Context, pkgs: Set<String>) {
        prefs(ctx).edit().putStringSet("focus_blocked_apps", pkgs).commit()
    }

    fun startIroncladLockdown(ctx: Context, minutes: Int): String {
        val until = System.currentTimeMillis() + (minutes * 60 * 1000L)
        prefs(ctx).edit().putLong("ironclad_lockdown_until", until).commit()
        val focusApps = getFocusBlockedApps(ctx)
        if (isDeviceOwner(ctx) && focusApps.isNotEmpty()) {
            Thread {
                try { dpm(ctx).setPackagesSuspended(admin(ctx), focusApps.toTypedArray(), true) } catch (_: Exception) {}
            }.start()
            timerHandler.postDelayed({ checkAndEndIroncladLockdown(ctx.applicationContext) }, minutes * 60 * 1000L + 1000L)
        }
        return "Ironclad Focus Lock active for $minutes minutes."
    }

    fun getIroncladRemainingMs(ctx: Context): Long =
        (prefs(ctx).getLong("ironclad_lockdown_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isIroncladActive(ctx: Context): Boolean = getIroncladRemainingMs(ctx) > 0L

    fun checkAndEndIroncladLockdown(ctx: Context) {
        val p = prefs(ctx)
        val until = p.getLong("ironclad_lockdown_until", 0L)
        if (until > 0L && System.currentTimeMillis() >= until) {
            p.edit().putLong("ironclad_lockdown_until", 0L).apply()
            val focusApps = getFocusBlockedApps(ctx)
            if (isDeviceOwner(ctx) && focusApps.isNotEmpty()) {
                Thread {
                    try { dpm(ctx).setPackagesSuspended(admin(ctx), focusApps.toTypedArray(), false) } catch (_: Exception) {}
                }.start()
            }
            sendTimerNotification(
                ctx,
                "Ironclad Focus Complete",
                "Your focus session finished and paused distraction apps have been restored.",
                1019,
                navTab = "VAULTS",
                navCard = "FOCUS"
            )
        }
    }

    fun getFocusBlockReasonForApp(ctx: Context, pkg: String): String? {
        if (!isIroncladActive(ctx)) return null
        if (getFocusBlockedApps(ctx).contains(pkg)) {
            val mins = (getIroncladRemainingMs(ctx) / 60000L) + 1
            return "Blocked during Ironclad Focus ($mins mins left)."
        }
        return null
    }

    // --- ADVANCED OS VAULT (OPTIONAL DPC RESTRICTIONS) ---
    fun isDpcRestrictionActive(ctx: Context, restriction: String): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(restriction, false)
        } catch (_: Exception) { false }
    }

    fun setDpcRestriction(ctx: Context, restriction: String, enable: Boolean): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        return try {
            if (enable) {
                dpm(ctx).addUserRestriction(admin(ctx), restriction)
                if (restriction == UserManager.DISALLOW_INSTALL_APPS) prefs(ctx).edit().putBoolean("dpc_lock_installs", true).apply()
                clearToggleCooldown(ctx, "dpc_$restriction")
                "System restriction enabled."
            } else {
                dpm(ctx).clearUserRestriction(admin(ctx), restriction)
                if (restriction == UserManager.DISALLOW_INSTALL_APPS) prefs(ctx).edit().putBoolean("dpc_lock_installs", false).apply()
                clearToggleCooldown(ctx, "dpc_$restriction")
                "System restriction turned off."
            }
        } catch (e: Exception) {
            "Could not update restriction: ${e.message}"
        }
    }

    // --- 1. NOTIFICATION ENGINE (WITH DIRECT CARD DEEP-LINKING) ---
    fun sendTimerNotification(
        ctx: Context,
        title: String,
        message: String,
        notifId: Int,
        navTab: String? = null,
        navCard: String? = null
    ) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(CHANNEL_ID, "LockSight Security Alerts", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(channel)
            }
            val tapIntent = Intent(ctx, MainActivity::class.java).apply {
                if (navTab != null) putExtra(MainActivity.EXTRA_NAV_TAB, navTab)
                if (navCard != null) putExtra(MainActivity.EXTRA_NAV_CARD, navCard)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pending = PendingIntent.getActivity(
                ctx, notifId, tapIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            nm.notify(notifId, notif)
        } catch (_: Exception) {}
    }

    // --- 2. SAFE-DNS VALIDATOR, 15-DAY ROTATOR & LIVE DNS CHECK ---
    fun isValidProtectedDnsInput(rawInput: String): Boolean {
        val cleaned = cleanHost(rawInput)
        val verifiedFamilyProviders = setOf(
            "family.freedns.controld.com", "family.cloudflare-dns.com",
            "family.adguard-dns.com", "dns-family.adguard.com",
            "adult-filter-dns.cleanbrowsing.org", "family-filter-dns.cleanbrowsing.org"
        )
        if (verifiedFamilyProviders.contains(cleaned)) return true
        if (cleaned.endsWith(".dns.nextdns.io")) {
            val idPart = cleaned.removeSuffix(".dns.nextdns.io")
            return idPart.length in 5..12 && idPart.all { it.isLetterOrDigit() }
        }
        return false
    }

    fun saveDnsProfiles(
        ctx: Context,
        useDualAccounts: Boolean,
        acc1Main: String,
        acc1Bypass: String,
        acc2Main: String,
        acc2Bypass: String
    ) {
        val c1Main = cleanHost(acc1Main)
        val c1Bypass = cleanHost(acc1Bypass.ifBlank { c1Main })
        val hasValidAcc2 = useDualAccounts && acc2Main.trim().isNotEmpty()
        val c2Main = if (hasValidAcc2) cleanHost(acc2Main) else ""
        val c2Bypass = if (hasValidAcc2) cleanHost(acc2Bypass.ifBlank { c2Main }) else ""
        val p = prefs(ctx)
        val cycleStart = p.getLong("dns_cycle_start_epoch", 0L).let { if (it == 0L) System.currentTimeMillis() else it }

        p.edit()
            .putBoolean("use_dual_accounts", hasValidAcc2)
            .putBoolean("acc2_sealed", hasValidAcc2)
            .putLong("dns_cycle_start_epoch", cycleStart)
            .putString("acc1_main", c1Main)
            .putString("acc1_bypass", c1Bypass)
            .putString("acc2_main", c2Main)
            .putString("acc2_bypass", c2Bypass)
            .commit()
    }

    fun sealSecondAccountPostSeal(ctx: Context, acc2Main: String, acc2Bypass: String): Pair<Boolean, String> {
        if (isAccount2Sealed(ctx)) return false to "Account 2 is already permanently sealed."
        val rawMain = acc2Main.trim()
        val rawBypass = acc2Bypass.trim().ifEmpty { rawMain }
        if (rawMain.isEmpty()) return false to "Please enter your Account 2 Main NextDNS ID."
        if (!isValidProtectedDnsInput(rawMain) || !isValidProtectedDnsInput(rawBypass)) {
            return false to "Rejected: Enter a valid 6-char NextDNS ID or verified Family DNS."
        }
        val c2Main = cleanHost(rawMain)
        val c2Bypass = cleanHost(rawBypass)
        val p = prefs(ctx)
        val cycleStart = p.getLong("dns_cycle_start_epoch", 0L).let { if (it == 0L) System.currentTimeMillis() else it }

        p.edit()
            .putBoolean("use_dual_accounts", true)
            .putBoolean("acc2_sealed", true)
            .putLong("dns_cycle_start_epoch", cycleStart)
            .putString("acc2_main", c2Main)
            .putString("acc2_bypass", c2Bypass)
            .commit()

        if (p.getLong("gplinks_bypass_until", 0L) <= System.currentTimeMillis()) applyPrivateDns(ctx, getActiveMainDns(ctx))
        return true to "Account 2 permanently sealed! Rotates to Account 2 on Day 16."
    }

    private fun cleanHost(input: String): String {
        var s = input.trim().lowercase()
        if (s.isEmpty()) return "family.freedns.controld.com"
        s = s.removePrefix("https://").removePrefix("http://").removePrefix("tls://").removePrefix("quic://")
        if (s.startsWith("dns.nextdns.io/")) {
            val id = s.removePrefix("dns.nextdns.io/").substringBefore("/")
            return "$id.dns.nextdns.io"
        }
        s = s.substringBefore("/")
        return if (s.contains(".")) s else "$s.dns.nextdns.io"
    }

    fun getCurrentCycleDay(ctx: Context): Int {
        val start = prefs(ctx).getLong("dns_cycle_start_epoch", 0L)
        if (start == 0L) return 1
        val elapsedDays = ((getTrustedCurrentTimeMs(ctx) - start).coerceAtLeast(0L) / (24 * 3600 * 1000L)).toInt()
        return (elapsedDays % 30) + 1
    }

    fun isCurrentlyOnAccount1Slot(ctx: Context): Boolean {
        val p = prefs(ctx)
        val dual = p.getBoolean("use_dual_accounts", false)
        val saved2 = p.getString("acc2_main", "") ?: ""
        if (!dual || saved2.isBlank()) return true
        return getCurrentCycleDay(ctx) <= 15
    }

    fun getRotationStatusLabel(ctx: Context): String {
        val p = prefs(ctx)
        val dual = p.getBoolean("use_dual_accounts", false)
        val saved2 = p.getString("acc2_main", "") ?: ""
        if (!dual || saved2.isBlank()) return "Single Account (Full Month)"
        val cycleDay = getCurrentCycleDay(ctx)
        return if (cycleDay <= 15) "Dual Mode • Acc 1 (Day $cycleDay/15)" else "Dual Mode • Acc 2 (Day $cycleDay/30)"
    }

    fun getActiveMainDns(ctx: Context): String {
        val p = prefs(ctx)
        val saved1 = p.getString("acc1_main", "") ?: ""
        val saved2 = p.getString("acc2_main", "") ?: ""
        val chosen = if (isCurrentlyOnAccount1Slot(ctx)) saved1 else saved2.ifBlank { saved1 }
        return chosen.ifBlank { "family.freedns.controld.com" }
    }

    fun getActiveBypassDns(ctx: Context): String {
        val p = prefs(ctx)
        val saved1 = p.getString("acc1_bypass", "") ?: ""
        val saved2 = p.getString("acc2_bypass", "") ?: ""
        val chosen = if (isCurrentlyOnAccount1Slot(ctx)) saved1 else saved2.ifBlank { saved1 }
        return chosen.ifBlank { getActiveMainDns(ctx) }
    }

    fun getCurrentLiveDnsEndpoint(ctx: Context): String {
        val mode = try { Settings.Global.getString(ctx.contentResolver, "private_dns_mode") } catch (_: Exception) { null }
        val spec = try { Settings.Global.getString(ctx.contentResolver, "private_dns_specifier") } catch (_: Exception) { null }

        if (mode == "hostname" && !spec.isNullOrBlank()) {
            val bypassUntil = prefs(ctx).getLong("gplinks_bypass_until", 0L)
            val remMin = ((bypassUntil - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
            return if (System.currentTimeMillis() < bypassUntil) "$spec (Bypass: ${remMin + 1}m)" else spec
        }
        return if (isSystemSealed(ctx)) "Not Active (Re-syncing...)" else "System Default (Not Sealed)"
    }

    // --- 3. SEAL & LOCK NEXTDNS ---
    fun sealAndLockSystem(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val dpm = dpm(ctx)
        val admin = admin(ctx)
        val p = prefs(ctx)
        if (p.getLong("dns_cycle_start_epoch", 0L) == 0L) {
            p.edit().putLong("dns_cycle_start_epoch", System.currentTimeMillis()).commit()
        }
        p.edit().putBoolean("system_sealed", true).commit()

        try {
            applyPrivateDns(ctx, getActiveMainDns(ctx))
            dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
        } catch (_: Exception) {}

        try { dpm.setUninstallBlocked(admin, ctx.packageName, true) } catch (_: Exception) {}
        Thread { applyManagedBrowserBlocklist(ctx.applicationContext) }.start()
        enforceAccessibilityService(ctx)
    }

    fun applyPrivateDns(ctx: Context, hostname: String) {
        if (!isDeviceOwner(ctx)) return
        try {
            val dpm = dpm(ctx)
            val admin = admin(ctx)
            dpm.setGlobalSetting(admin, "private_dns_mode", "hostname")
            dpm.setGlobalSetting(admin, "private_dns_specifier", hostname)
        } catch (_: Exception) {}
    }

    // --- 4. AD-WALL BYPASS ---
    fun startAdShortenerBypass(ctx: Context, durationMinutes: Int, onUpdate: () -> Unit) {
        if (!isDeviceOwner(ctx)) return
        val appCtx = ctx.applicationContext
        val bypassHost = getActiveBypassDns(appCtx)
        val durationMs = durationMinutes * 60 * 1000L
        val until = System.currentTimeMillis() + durationMs

        adBypassRunnable?.let { timerHandler.removeCallbacks(it) }
        prefs(appCtx).edit()
            .putLong("gplinks_bypass_until", until)
            .putInt("last_bypass_duration_min", durationMinutes)
            .putInt("selected_bypass_minutes", durationMinutes)
            .commit()

        applyPrivateDns(appCtx, bypassHost)
        try { QuickControlsWidgetProvider.refreshAll(appCtx) } catch (_: Exception) {}
        onUpdate()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("gplinks_bypass_until", 0L)
            if (savedUntil == until && System.currentTimeMillis() >= savedUntil) {
                prefs(appCtx).edit().putLong("gplinks_bypass_until", 0L).commit()
                applyPrivateDns(appCtx, getActiveMainDns(appCtx))
                try { QuickControlsWidgetProvider.refreshAll(appCtx) } catch (_: Exception) {}
                sendTimerNotification(
                    appCtx,
                    "Ad-Blocker Restored",
                    "$durationMinutes-minute ad-wall bypass ended. Primary NextDNS profile (${getActiveMainDns(appCtx)}) is active again.",
                    1001,
                    navTab = "SHIELD",
                    navCard = "DNS"
                )
                onUpdate()
            }
        }
        adBypassRunnable = runnable
        timerHandler.postDelayed(runnable, durationMs + 500L)
    }

    fun startAdShortenerBypass15Min(ctx: Context, onUpdate: () -> Unit) = startAdShortenerBypass(ctx, 15, onUpdate)

    fun cancelAdShortenerBypassImmediately(ctx: Context): String {
        val appCtx = ctx.applicationContext
        adBypassRunnable?.let { timerHandler.removeCallbacks(it) }
        adBypassRunnable = null
        prefs(appCtx).edit().putLong("gplinks_bypass_until", 0L).commit()
        if (isDeviceOwner(appCtx)) applyPrivateDns(appCtx, getActiveMainDns(appCtx))
        try { QuickControlsWidgetProvider.refreshAll(appCtx) } catch (_: Exception) {}
        return "Ad-Wall Bypass cancelled. Primary Ad-Blocking DNS restored."
    }

    fun revertToMainDnsIfExpired(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val until = prefs(ctx).getLong("gplinks_bypass_until", 0L)
        if (until > 0L && System.currentTimeMillis() >= until) {
            adBypassRunnable?.let { timerHandler.removeCallbacks(it) }
            adBypassRunnable = null
            prefs(ctx).edit().putLong("gplinks_bypass_until", 0L).apply()
            applyPrivateDns(ctx, getActiveMainDns(ctx))
            try { QuickControlsWidgetProvider.refreshAll(ctx) } catch (_: Exception) {}
        }
    }

    // --- 5. AI VISION SHIELD: 6-HOUR DOWNGRADE COOLDOWN (DOZE-SAFE) ---
    fun requestAiLevelChange(ctx: Context, targetLevel: Int, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        val currentLevel = p.getInt("ai_level", 1)
        if (targetLevel == currentLevel) return "AI Shield is already at Level $targetLevel."

        if (targetLevel > currentLevel) {
            cancelCooldownAlarm(appCtx, REQ_ALARM_AI)
            p.edit().putInt("ai_level", targetLevel).putLong("ai_cooldown_ready_at", 0L).putInt("ai_pending_level", 0).commit()
            onUpdate()
            return "Upgraded immediately to Level $targetLevel."
        }

        val now = getTrustedCurrentTimeMs(appCtx)
        val readyAt = p.getLong("ai_cooldown_ready_at", 0L)
        val pendingLevel = p.getInt("ai_pending_level", 0)

        if (readyAt in 1..now && pendingLevel == targetLevel) {
            cancelCooldownAlarm(appCtx, REQ_ALARM_AI)
            p.edit().putInt("ai_level", targetLevel).putLong("ai_cooldown_ready_at", 0L).putInt("ai_pending_level", 0).commit()
            onUpdate()
            return "AI Shield lowered to Level $targetLevel."
        }

        val durationMs = 6 * 3600 * 1000L
        val unlockTime = now + durationMs
        p.edit().putLong("ai_cooldown_ready_at", unlockTime).putInt("ai_pending_level", targetLevel).commit()

        scheduleCooldownAlarm(
            appCtx, durationMs + 500L, REQ_ALARM_AI, "ai",
            "AI Shield Cooldown Complete",
            "Your 6-hour cooldown to switch to Level $targetLevel is now ready.",
            1002, "SHIELD", "AEGIS"
        )
        onUpdate()
        return "6-Hour Cooldown started for Level $targetLevel."
    }

    // --- 6A. SEALED CREATIVE APPS VPN MODE ---
    fun setCreativeVpnMode(ctx: Context, enable: Boolean): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        val appCtx = ctx.applicationContext
        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        val p = prefs(appCtx)

        return if (enable) {
            if (!isVpnLocked(appCtx)) return "VPN is already unlocked. Lock Full VPN first before using Creative VPN Mode."
            if (p.getBoolean("dpi_splitter_active", false) || p.getBoolean("dpi_active", false)) {
                setAlwaysOnDpiVpn(appCtx, false)
                try { appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}
            }
            try {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
                dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
            } catch (_: Exception) {}

            p.edit().putBoolean("creative_vpn_was_locked", true).putBoolean("creative_vpn_active", true).commit()

            Thread {
                try {
                    refreshCachedBrowsers(appCtx)
                    val appsToSuspend = getAllRiskyAppsForVpnSuspension(appCtx)
                    p.edit().putStringSet("suspended_creative_vpn_pkgs", appsToSuspend.toSet()).apply()
                    dpm.setPackagesSuspended(admin, appsToSuspend, true)
                } catch (_: Exception) {}
            }.start()

            "Creative VPN Mode ON! Browsers and loophole apps are paused while your editor VPN runs."
        } else {
            val shouldRelock = p.getBoolean("creative_vpn_was_locked", true)
            try {
                if (shouldRelock) dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
                if (!p.getBoolean("dpc_lock_installs", false)) dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
            } catch (_: Exception) {}

            val savedSuspended = p.getStringSet("suspended_creative_vpn_pkgs", emptySet()) ?: emptySet()
            p.edit().putBoolean("creative_vpn_active", false).putBoolean("creative_vpn_was_locked", false).remove("suspended_creative_vpn_pkgs").commit()

            Thread {
                try {
                    val toRestore = (savedSuspended + getAllRiskyAppsForVpnSuspension(appCtx).toSet()).toTypedArray()
                    dpm.setPackagesSuspended(admin, toRestore, false)
                } catch (_: Exception) {}
            }.start()

            "Creative VPN Mode closed. VPN is relocked and all browsers are restored."
        }
    }

    private fun getAllRiskyAppsForVpnSuspension(ctx: Context): Array<String> {
        val pm = ctx.packageManager
        val detectedBrowsers = getCachedBrowserPackages(ctx)
        val dynamicTorrents = getDynamicTorrentClients(ctx)

        val safeNeverSuspend = setOf(
            ctx.packageName, "com.android.settings",
            "com.lemon.lvoverseas", "com.frontrow.vlog", "com.camerasideas.instashot",
            "com.nexstreaming.app.kinemasterfree", "com.adobe.lrmobile", "com.canva.editor",
            "com.instagram.barcelona", "com.instagram.android", "com.instagram.basel",
            "com.whatsapp", "com.whatsapp.w4b", "com.google.android.youtube",
            "com.google.android.apps.chromecast.app", "com.google.android.apps.docs",
            "com.google.android.apps.docs.editors.docs", "com.google.android.apps.docs.editors.sheets",
            "com.google.android.apps.docs.editors.slides", "com.google.android.apps.authenticator2",
            "com.oneplus.calculator", "com.coloros.calculator", "com.google.android.calculator",
            "com.oneplus.backuprestore", "com.coloros.backuprestore", "com.heytap.themestore",
            "ru.tech.imageresizershrinker", "com.termux"
        )

        val exactVpnRiskPackages = setOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "com.microsoft.emmx", "com.microsoft.emmx.beta",
            "com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly",
            "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.focus",
            "com.opera.browser", "com.opera.mini.native", "com.opera.gx", "com.opera.touch",
            "com.vivaldi.browser", "com.duckduckgo.mobile.android", "com.sec.android.app.sbrowser",
            "com.ucmobile.intl", "com.kiwibrowser.browser", "org.cromite.cromite", "mark.via.gp",
            "com.heytap.browser", "com.coloros.browser", "com.mi.globalbrowser", "com.vivo.browser",
            "org.torproject.torbrowser", "org.torproject.torbrowser_alpha",
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "org.telegram.plus", "tw.nekomimi.nekogram", "nekox.messenger", "com.nicegram",
            "uz.unnarsx.cherrygram", "org.vidogram.messenger",
            "com.reddit.frontpage", "com.rubenmayayo.reddit", "ml.docilealligator.infinityforreddit",
            "com.laurencedawson.reddit_sync", "com.andrewshu.android.reddit",
            "com.twitter.android", "com.discord", "com.tumblr",
            "com.delphicoder.flud", "com.utorrent.client", "com.bittorrent.client",
            "org.proninyaroslav.libretorrent", "intelligems.torrdroid", "com.biglybt.android.client"
        )

        val safeLoopholeTokens = listOf(
            "torproject", "torrent", "torrdroid", "moviebox", "hdobox", "beetv", "teatv", "netmirror", "stremio"
        )

        return pm.getInstalledApplications(0)
            .map { it.packageName }
            .filter { pkg ->
                val lower = pkg.lowercase()
                !safeNeverSuspend.contains(pkg) &&
                        (detectedBrowsers.contains(pkg) ||
                                exactVpnRiskPackages.contains(lower) ||
                                dynamicTorrents.contains(pkg) ||
                                safeLoopholeTokens.any { lower.contains(it) })
            }
            .toTypedArray()
    }

    // --- 6B. AUTO SAFE PAY, 6-APP WIDGET STORAGE & COLD-KILL GPAY CLEAN LAUNCH ---
    fun forceDisableAccessibilityFast(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (hasWriteSecureSettings(appCtx)) {
            try {
                val current = Settings.Secure.getString(
                    appCtx.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: ""
                if (current.contains(appCtx.packageName, ignoreCase = true)) {
                    val remaining = current.split(":")
                        .filter { it.isNotBlank() && !it.contains(appCtx.packageName, ignoreCase = true) }
                        .joinToString(":")
                    Settings.Secure.putString(appCtx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, remaining)
                }
            } catch (_: Exception) {}
        }
        LockSightAccessibilityService.requestSelfDisableForPaymentMode()
    }

    fun isAutoSafePayEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean("auto_safe_pay_enabled", true)

    fun setAutoSafePayEnabled(ctx: Context, enable: Boolean) {
        prefs(ctx).edit().putBoolean("auto_safe_pay_enabled", enable).commit()
    }

    fun getAutoSafePayPackages(ctx: Context): Set<String> {
        val saved = prefs(ctx).getStringSet("auto_safe_pay_pkgs", null)
        val raw = saved ?: setOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.fedmobile"
        )
        val pm = ctx.packageManager
        return raw.filter { pkg ->
            try { pm.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }
        }.toSet()
    }

    fun setAutoSafePayPackages(ctx: Context, pkgs: Set<String>) {
        prefs(ctx).edit().putStringSet("auto_safe_pay_pkgs", pkgs).commit()
        try { SafePayWidgetProvider.refreshAll(ctx) } catch (_: Exception) {}
    }

    fun getSafePayWidgetPackages(ctx: Context): Set<String> {
        val saved = prefs(ctx).getStringSet("safe_pay_widget_pkgs", null)
        if (saved == null) return getAutoSafePayPackages(ctx)
        val pm = ctx.packageManager
        return saved.filter { pkg ->
            try { pm.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }
        }.toSet()
    }

    fun setSafePayWidgetPackages(ctx: Context, pkgs: Set<String>) {
        prefs(ctx).edit().putStringSet("safe_pay_widget_pkgs", pkgs).commit()
        try { SafePayWidgetProvider.refreshAll(ctx) } catch (_: Exception) {}
    }

    fun isAutoSafePayPackage(ctx: Context, pkg: String): Boolean {
        if (!isAutoSafePayEnabled(ctx)) return false
        if (!hasWriteSecureSettings(ctx) || !hasUsageStatsPermission(ctx)) return false
        val p = prefs(ctx)
        if (p.getBoolean("auto_safe_pay_active", false) || p.getBoolean("safe_payment_mode_active", false)) return false
        val lastExit = p.getLong("auto_safe_pay_last_exit_at", 0L)
        if (System.currentTimeMillis() - lastExit < 2500L) return false
        return getAutoSafePayPackages(ctx).contains(pkg)
    }

    fun enterAutoSafePayForPackage(ctx: Context, targetPkg: String): Boolean {
        val appCtx = ctx.applicationContext
        if (!hasWriteSecureSettings(appCtx) || !hasUsageStatsPermission(appCtx)) return false

        prefs(appCtx).edit()
            .putBoolean("auto_safe_pay_active", true)
            .putString("auto_safe_pay_pkg", targetPkg)
            .putLong("safe_pay_until", System.currentTimeMillis() + SAFE_PAY_DURATION_MS)
            .commit()

        forceDisableAccessibilityFast(appCtx)
        try {
            val svcIntent = Intent(appCtx, SafePayWatcherService::class.java).apply {
                putExtra(SafePayWatcherService.EXTRA_TARGET_PKG, targetPkg)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startForegroundService(svcIntent)
            else appCtx.startService(svcIntent)
            return true
        } catch (_: Exception) {
            restoreFromAutoSafePay(appCtx)
            return false
        }
    }

    fun cleanLaunchPaymentApp(ctx: Context, targetPkg: String): String {
        val appCtx = ctx.applicationContext
        val launchIntent = appCtx.packageManager.getLaunchIntentForPackage(targetPkg)
            ?: return "App is not installed on this device."

        if (LockSightAccessibilityService.hasOtherVisibleAppWindow(targetPkg)) {
            return "Close floating, PiP, or split-screen windows before using Safe Pay."
        }

        prefs(appCtx).edit()
            .putBoolean("auto_safe_pay_active", true)
            .putString("auto_safe_pay_pkg", targetPkg)
            .putLong("safe_pay_until", System.currentTimeMillis() + SAFE_PAY_DURATION_MS)
            .commit()

        forceDisableAccessibilityFast(appCtx)

        Thread {
            try {
                val deadline = System.currentTimeMillis() + 1400L
                while (isAccessibilityServiceEnabled(appCtx) && System.currentTimeMillis() < deadline) {
                    forceDisableAccessibilityFast(appCtx)
                    Thread.sleep(60L)
                }
                Thread.sleep(100L)

                val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                try { am?.killBackgroundProcesses(targetPkg) } catch (_: Exception) {}

                if (isDeviceOwner(appCtx)) {
                    dpm(appCtx).setPackagesSuspended(admin(appCtx), arrayOf(targetPkg), true)
                    Thread.sleep(250L)
                    try { am?.killBackgroundProcesses(targetPkg) } catch (_: Exception) {}
                    dpm(appCtx).setPackagesSuspended(admin(appCtx), arrayOf(targetPkg), false)
                    Thread.sleep(220L)
                } else {
                    Thread.sleep(180L)
                }

                if (hasUsageStatsPermission(appCtx) && hasWriteSecureSettings(appCtx)) {
                    val svcIntent = Intent(appCtx, SafePayWatcherService::class.java).apply {
                        putExtra(SafePayWatcherService.EXTRA_TARGET_PKG, targetPkg)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appCtx.startForegroundService(svcIntent)
                    else appCtx.startService(svcIntent)
                } else {
                    scheduleSafePayAlarm(appCtx, System.currentTimeMillis() + SAFE_PAY_DURATION_MS)
                }

                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                appCtx.startActivity(launchIntent)
            } catch (_: Exception) {
                restoreFromAutoSafePay(appCtx)
            }
        }.start()

        return "Safe Pay active! Resetting app process and launching..."
    }

    fun restoreFromAutoSafePay(ctx: Context) {
        val appCtx = ctx.applicationContext
        prefs(appCtx).edit()
            .putBoolean("auto_safe_pay_active", false)
            .putString("auto_safe_pay_pkg", "")
            .putLong("safe_pay_until", 0L)
            .putLong("auto_safe_pay_last_exit_at", System.currentTimeMillis())
            .commit()
        tryAutoEnableAccessibility(appCtx)
    }

    fun getSafePayCooldownRemainingSec(ctx: Context): Long =
        ((prefs(ctx).getLong("safe_pay_cooldown_until", 0L) - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)

    fun setSafePaymentMode(ctx: Context, enable: Boolean): String {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)

        return if (enable) {
            val now = System.currentTimeMillis()
            val cooldownRem = getSafePayCooldownRemainingSec(appCtx)
            if (cooldownRem > 0L) return String.format("Safe Pay Cooldown: Wait %02d:%02d.", cooldownRem / 60, cooldownRem % 60)

            val use1 = p.getLong("safe_pay_use_1_at", 0L)
            if (use1 == 0L || (now - use1) > SAFE_PAY_WINDOW_MS) {
                p.edit().putLong("safe_pay_use_1_at", now).putBoolean("safe_pay_cooldown_pending", false).commit()
            } else {
                p.edit().putBoolean("safe_pay_cooldown_pending", true).commit()
            }

            cancelSafePayAlarms(appCtx)
            if (isDeviceOwner(appCtx)) {
                Thread {
                    try {
                        refreshCachedBrowsers(appCtx)
                        applyManagedBrowserBlocklist(appCtx)
                        val appsToSuspend = getAllRiskyAppsForPaymentSuspension(appCtx)
                        p.edit().putStringSet("suspended_safe_pay_pkgs", appsToSuspend.toSet()).apply()
                        dpm(appCtx).setPackagesSuspended(admin(appCtx), appsToSuspend, true)
                        dpm(appCtx).addUserRestriction(admin(appCtx), UserManager.DISALLOW_INSTALL_APPS)
                    } catch (_: Exception) {}
                }.start()
            }

            val until = now + SAFE_PAY_DURATION_MS
            p.edit().putBoolean("safe_payment_mode_active", true).putLong("safe_pay_until", until).commit()
            forceDisableAccessibilityFast(appCtx)
            scheduleSafePayAlarm(appCtx, until)

            val autoRestore = Runnable { handleSafePayTimerExpired(appCtx) }
            safePayAutoRestoreRunnable = autoRestore
            timerHandler.postDelayed(autoRestore, SAFE_PAY_DURATION_MS + 500L)
            "Safe Pay ON (5m)."
        } else {
            cancelSafePayAlarms(appCtx)
            if (!isAccessibilityServiceEnabled(appCtx)) tryAutoEnableAccessibility(appCtx)
            if (!isAccessibilityServiceEnabled(appCtx)) return "NEEDS_ACCESSIBILITY"
            restoreAfterAccessibilityReenabled(appCtx)
            "Safe Payment Mode OFF. Protection restored."
        }
    }

    fun handleSafePayTimerExpired(ctx: Context) {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        if (p.getBoolean("auto_safe_pay_active", false)) {
            restoreFromAutoSafePay(appCtx)
            return
        }
        if (!p.getBoolean("safe_payment_mode_active", false)) return
        val until = p.getLong("safe_pay_until", 0L)
        if (until > 0L && System.currentTimeMillis() < until - 2000L) return

        cancelSafePayAlarms(appCtx)
        p.edit().putLong("safe_pay_until", 0L).commit()

        val autoEnabled = tryAutoEnableAccessibility(appCtx)
        if (autoEnabled) {
            restoreAfterAccessibilityReenabled(appCtx)
            sendTimerNotification(appCtx, "Safe Payment Mode Ended", "Payment window finished. Aegis Shield has been restored automatically.", 1010)
        } else {
            sendAccessibilityRestoreNotification(appCtx, "Payment Done? Tap to Restore LockSight", "Safe Pay ended. Tap here to open Accessibility Settings and turn LockSight ON.")
        }
    }

    fun checkAndRestoreSafePayIfExpired(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean("safe_payment_mode_active", false) || p.getBoolean("auto_safe_pay_active", false)) {
            val until = p.getLong("safe_pay_until", 0L)
            if (until > 0L && System.currentTimeMillis() >= until) handleSafePayTimerExpired(ctx)
        }
    }

    private fun scheduleSafePayAlarm(ctx: Context, triggerAtMillis: Long) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply { action = ACTION_SAFE_PAY_EXPIRED }
            val pending = PendingIntent.getBroadcast(ctx, 1010, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            else am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } catch (_: Exception) {}
    }

    private fun cancelSafePayAlarms(ctx: Context) {
        safePayAutoRestoreRunnable?.let { timerHandler.removeCallbacks(it) }
        safePayAutoRestoreRunnable = null
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply { action = ACTION_SAFE_PAY_EXPIRED }
            val pending = PendingIntent.getBroadcast(ctx, 1010, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.cancel(pending)
        } catch (_: Exception) {}
    }

    private fun sendAccessibilityRestoreNotification(ctx: Context, title: String, message: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "LockSight Security Alerts", NotificationManager.IMPORTANCE_HIGH))
            }
            val accIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            val pending = PendingIntent.getActivity(ctx, 1011, accIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle(title).setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(pending).setAutoCancel(true).build()
            nm.notify(1010, notif)
        } catch (_: Exception) {}
    }

    fun scheduleSelfHealAccessibility(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!isSystemSealed(appCtx) && !hasWriteSecureSettings(appCtx)) return
        if (prefs(appCtx).getBoolean("safe_payment_mode_active", false) || prefs(appCtx).getBoolean("auto_safe_pay_active", false)) return

        timerHandler.postDelayed({ handleSelfHealAccessibility(appCtx) }, 1500L)
        try {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(appCtx, AdminReceiver::class.java).apply { action = ACTION_SELF_HEAL_ACCESSIBILITY }
            val pending = PendingIntent.getBroadcast(appCtx, 1012, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val triggerAt = System.currentTimeMillis() + 3000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            else am.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: Exception) {}
    }

    fun handleSelfHealAccessibility(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!isSystemSealed(appCtx) && !hasWriteSecureSettings(appCtx)) return
        if (prefs(appCtx).getBoolean("safe_payment_mode_active", false) || prefs(appCtx).getBoolean("auto_safe_pay_active", false)) return
        if (!isAccessibilityServiceEnabled(appCtx)) tryAutoEnableAccessibility(appCtx)
    }

    fun tryAutoEnableAccessibility(ctx: Context): Boolean {
        if (isAccessibilityServiceEnabled(ctx)) return true
        val myService = "${ctx.packageName}/${LockSightAccessibilityService::class.java.canonicalName}"

        if (hasWriteSecureSettings(ctx)) {
            try {
                val current = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
                val updated = when {
                    current.isEmpty() -> myService
                    !current.contains(myService) -> "$current:$myService"
                    else -> current
                }
                Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
                Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                if (isAccessibilityServiceEnabled(ctx)) return true
            } catch (_: Exception) {}
        }

        enforceAccessibilityService(ctx)
        return isAccessibilityServiceEnabled(ctx)
    }

    fun restoreAfterAccessibilityReenabled(ctx: Context) {
        val appCtx = ctx.applicationContext
        cancelSafePayAlarms(appCtx)

        val p = prefs(appCtx)
        if (p.getBoolean("auto_safe_pay_active", false)) {
            p.edit().putBoolean("auto_safe_pay_active", false).putString("auto_safe_pay_pkg", "").putLong("safe_pay_until", 0L).commit()
            try { appCtx.stopService(Intent(appCtx, SafePayWatcherService::class.java)) } catch (_: Exception) {}
        }
        if (!p.getBoolean("safe_payment_mode_active", false)) return

        val savedSuspended = p.getStringSet("suspended_safe_pay_pkgs", emptySet()) ?: emptySet()
        if (isDeviceOwner(appCtx)) {
            Thread {
                try {
                    val appsToUnsuspend = (savedSuspended + getAllRiskyAppsForPaymentSuspension(appCtx).toSet()).toTypedArray()
                    if (!p.getBoolean("creative_vpn_active", false) && !p.getBoolean("dpc_lock_installs", false)) {
                        dpm(appCtx).clearUserRestriction(admin(appCtx), UserManager.DISALLOW_INSTALL_APPS)
                    }
                    dpm(appCtx).setPackagesSuspended(admin(appCtx), appsToUnsuspend, false)
                } catch (_: Exception) {}
            }.start()
        }

        val editor = p.edit().putBoolean("safe_payment_mode_active", false).putLong("safe_pay_until", 0L).remove("suspended_safe_pay_pkgs")
        if (p.getBoolean("safe_pay_cooldown_pending", false)) {
            editor.putLong("safe_pay_cooldown_until", System.currentTimeMillis() + SAFE_PAY_COOLDOWN_MS)
            editor.putBoolean("safe_pay_cooldown_pending", false)
            editor.putLong("safe_pay_use_1_at", 0L)
        }
        editor.commit()
    }

    private fun getAllRiskyAppsForPaymentSuspension(ctx: Context): Array<String> {
        val pm = ctx.packageManager
        val browsers = getCachedBrowserPackages(ctx)
        val dynamicPlayers = getDynamicOfflineVideoPlayers(ctx)
        val dynamicTorrents = getDynamicTorrentClients(ctx)

        val exactLoopholePackages = setOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "org.telegram.plus", "tw.nekomimi.nekogram", "nekox.messenger", "com.nicegram",
            "uz.unnarsx.cherrygram", "org.vidogram.messenger",
            "com.reddit.frontpage", "com.rubenmayayo.reddit", "ml.docilealligator.infinityforreddit",
            "com.laurencedawson.reddit_sync", "com.andrewshu.android.reddit",
            "com.twitter.android", "com.discord", "com.tumblr",
            "org.videolan.vlc", "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro",
            "com.brouken.player", "org.courville.nova", "is.xyz.mpv", "com.kmplayer",
            "video.player.videoplayer", "com.playit.videoplayer", "dev.anilbeesetti.nextplayer",
            "com.bsplayer.bspandroid.free", "com.coloros.video", "com.heytap.video", "com.oplus.video",
            "com.miui.videoplayer", "com.samsung.android.video", "com.vivo.video",
            "org.torproject.torbrowser", "org.torproject.torbrowser_alpha",
            "com.delphicoder.flud", "com.utorrent.client", "com.bittorrent.client",
            "org.proninyaroslav.libretorrent", "intelligems.torrdroid", "com.biglybt.android.client"
        )
        val loopholeTokens = listOf("torproject", "torrent", "torrdroid", "moviebox", "hdobox", "beetv", "teatv", "netmirror", "stremio")

        return pm.getInstalledApplications(0)
            .map { it.packageName }
            .filter { pkg ->
                val lower = pkg.lowercase()
                pkg != ctx.packageName && pkg != "com.android.settings" &&
                        (exactLoopholePackages.contains(lower) || dynamicPlayers.contains(pkg) || dynamicTorrents.contains(pkg) ||
                                (!browsers.contains(pkg) && loopholeTokens.any { lower.contains(it) }))
            }
            .toTypedArray()
    }

    // --- 7. FULL SYSTEM VPN ACCESS (6H / 12H DAYLIGHT DOZE-SAFE ALARMS) ---
    fun startFullVpnCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val durationMs = hours * 3600 * 1000L
        val readyAt = getTrustedCurrentTimeMs(appCtx) + durationMs
        prefs(appCtx).edit().putLong("full_vpn_ready_at", readyAt).putInt("full_vpn_countdown_hours", hours).commit()

        scheduleCooldownAlarm(
            appCtx, durationMs + 500L, REQ_ALARM_VPN, "vpn",
            "Full VPN Access Ready",
            "Your $hours-hour VPN countdown is complete. Activate during Daylight (7 AM - 6 PM).",
            1003, "VAULTS", "VPN"
        )
        onUpdate()
    }

    fun cancelFullVpnCountdown(ctx: Context): String {
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_VPN)
        prefs(ctx).edit().putLong("full_vpn_ready_at", 0L).putInt("full_vpn_countdown_hours", 0).commit()
        return "Full VPN unlock countdown cancelled."
    }

    fun activateFullVpnWindow(ctx: Context, minutes: Int, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Requires Device Owner mode."
        val now = getTrustedCurrentTimeMs(appCtx)
        val readyAt = prefs(appCtx).getLong("full_vpn_ready_at", 0L)
        if (readyAt == 0L || now < readyAt) return "Countdown has not finished yet."
        if (!isDaylightWindow(appCtx)) return "Blocked: Full VPN can only be activated in Daylight (7:00 AM - 6:00 PM)."

        cancelCooldownAlarm(appCtx, REQ_ALARM_VPN)
        fullVpnWindowRunnable?.let { timerHandler.removeCallbacks(it) }

        if (prefs(appCtx).getBoolean("dpi_splitter_active", false) || prefs(appCtx).getBoolean("dpi_active", false)) {
            setAlwaysOnDpiVpn(appCtx, false)
            try { appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}
        }

        dpm(appCtx).clearUserRestriction(admin(appCtx), UserManager.DISALLOW_CONFIG_VPN)
        val lockAt = System.currentTimeMillis() + (minutes * 60 * 1000L)
        prefs(appCtx).edit().putLong("full_vpn_active_until", lockAt).putLong("full_vpn_ready_at", 0L).putInt("full_vpn_countdown_hours", 0).commit()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("full_vpn_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockFullVpn(appCtx)
                sendTimerNotification(appCtx, "Full VPN Window Expired", "Your $minutes-minute VPN window ended. VPN configuration is locked again.", 1004, navTab = "VAULTS", navCard = "VPN")
                onUpdate()
            }
        }
        fullVpnWindowRunnable = runnable
        timerHandler.postDelayed(runnable, minutes * 60 * 1000L + 1000L)
        onUpdate()
        return "Full VPN unlocked for $minutes minutes."
    }

    fun lockFullVpnNow(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        cancelCooldownAlarm(appCtx, REQ_ALARM_VPN)
        fullVpnWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        fullVpnWindowRunnable = null
        if (p.getBoolean("creative_vpn_active", false)) setCreativeVpnMode(appCtx, false)

        dpm(appCtx).addUserRestriction(admin(appCtx), UserManager.DISALLOW_CONFIG_VPN)
        p.edit().putLong("full_vpn_active_until", 0L).putLong("full_vpn_ready_at", 0L).putInt("full_vpn_countdown_hours", 0).commit()
        return "VPN configuration is now permanently locked."
    }

    fun checkAndRelockFullVpn(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val activeUntil = prefs(ctx).getLong("full_vpn_active_until", 0L)
        val creativeMode = prefs(ctx).getBoolean("creative_vpn_active", false)
        if (!creativeMode && activeUntil > 0L && System.currentTimeMillis() >= activeUntil) {
            fullVpnWindowRunnable?.let { timerHandler.removeCallbacks(it) }
            fullVpnWindowRunnable = null
            dpm(ctx).addUserRestriction(admin(ctx), UserManager.DISALLOW_CONFIG_VPN)
            prefs(ctx).edit().putLong("full_vpn_active_until", 0L).apply()
        }
    }

    // --- 8A. OPTIONAL ADB & DEVELOPER OPTIONS LOCK (DOZE-SAFE) ---
    fun isDaylightWindow(ctx: Context? = null): Boolean {
        val cal = Calendar.getInstance()
        if (ctx != null) cal.timeInMillis = getTrustedCurrentTimeMs(ctx)
        return cal.get(Calendar.HOUR_OF_DAY) in 7..17
    }

    fun startAdbCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val durationMs = hours * 3600 * 1000L
        val readyAt = getTrustedCurrentTimeMs(appCtx) + durationMs
        prefs(appCtx).edit().putLong("adb_ready_at", readyAt).putInt("adb_countdown_hours", hours).commit()

        scheduleCooldownAlarm(
            appCtx, durationMs + 500L, REQ_ALARM_ADB, "adb",
            "ADB Unlock Window Ready",
            "Your $hours-hour ADB countdown finished. Activate during Daylight (7 AM - 6 PM).",
            1005, "VAULTS", "ADB"
        )
        onUpdate()
    }

    fun cancelAdbCountdown(ctx: Context): String {
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_ADB)
        prefs(ctx).edit().putLong("adb_ready_at", 0L).putInt("adb_countdown_hours", 0).commit()
        return "ADB unlock countdown cancelled."
    }

    fun activateAdbWindow1Hour(ctx: Context, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Device Owner not active."
        val readyAt = prefs(appCtx).getLong("adb_ready_at", 0L)
        val now = getTrustedCurrentTimeMs(appCtx)
        if (readyAt == 0L || now < readyAt) return "Countdown not finished yet."
        if (!isDaylightWindow(appCtx)) return "Blocked: ADB can only be unlocked in daylight (7:00 AM - 6:00 PM)."

        cancelCooldownAlarm(appCtx, REQ_ALARM_ADB)

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, emptyList()) } catch (_: Exception) {}
        }

        val lockAt = System.currentTimeMillis() + (60 * 60 * 1000L)
        prefs(appCtx).edit().putLong("adb_active_until", lockAt).putLong("adb_ready_at", 0L).putInt("adb_countdown_hours", 0).commit()
        scheduleAdbRelockRunnable(appCtx, lockAt, onUpdate)
        onUpdate()
        return "ADB unlocked for 1 hour."
    }

    private fun scheduleAdbRelockRunnable(appCtx: Context, lockAt: Long, onUpdate: () -> Unit) {
        adbWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        val delayMs = (lockAt - System.currentTimeMillis()).coerceAtLeast(0L) + 1000L
        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("adb_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockAdb(appCtx)
                sendTimerNotification(appCtx, "ADB & Developer Options Relocked", "Your ADB window expired. USB and Wireless Debugging are locked again.", 1006, navTab = "VAULTS", navCard = "ADB")
                onUpdate()
            }
        }
        adbWindowRunnable = runnable
        timerHandler.postDelayed(runnable, delayMs)
    }

    fun extendAdb1Hour(ctx: Context): String {
        val appCtx = ctx.applicationContext
        val activeUntil = prefs(appCtx).getLong("adb_active_until", 0L)
        if (System.currentTimeMillis() >= activeUntil) return "ADB is not currently unlocked."
        if (!isDaylightWindow(appCtx)) return "Daylight window ended (after 6:00 PM)."
        val newLockAt = activeUntil + (60 * 60 * 1000L)
        prefs(appCtx).edit().putLong("adb_active_until", newLockAt).commit()
        scheduleAdbRelockRunnable(appCtx, newLockAt) {}
        return "ADB extended by 1 hour."
    }

    fun lockAdbImmediately(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_ADB)
        adbWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        adbWindowRunnable = null

        val dpm = dpm(ctx)
        val admin = admin(ctx)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, listOf(ctx.packageName)) } catch (_: Exception) {}
        }
        prefs(ctx).edit().putBoolean("adb_manually_sealed", true).putLong("adb_active_until", 0L).putLong("adb_ready_at", 0L).putInt("adb_countdown_hours", 0).commit()
        return "ADB, Developer Options & Force-Stop are now locked."
    }

    fun checkAndRelockAdb(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val activeUntil = prefs(ctx).getLong("adb_active_until", 0L)
        if (activeUntil > 0L && System.currentTimeMillis() >= activeUntil) {
            adbWindowRunnable?.let { timerHandler.removeCallbacks(it) }
            adbWindowRunnable = null
            val dpm = dpm(ctx)
            val admin = admin(ctx)
            dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try { dpm.setUserControlDisabledPackages(admin, listOf(ctx.packageName)) } catch (_: Exception) {}
            }
            prefs(ctx).edit().putLong("adb_active_until", 0L).apply()
        }
    }

    // --- 8B. MULTI-USER, SYSTEM CLONER & PRIVATE SPACE LOCK (DOZE-SAFE) ---
    fun isMultiUserLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            val dpmFlag = dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_ADD_USER, false)
            val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
            dpmFlag || um.hasUserRestriction(UserManager.DISALLOW_ADD_USER)
        } catch (_: Exception) { false }
    }

    fun lockMultiUserAndClonerNow(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_MULTI)
        multiUserWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        multiUserWindowRunnable = null

        val dpm = dpm(ctx)
        val admin = admin(ctx)
        try { dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER) } catch (_: Exception) {}
        try { dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_MANAGED_PROFILE) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 35) {
            try { dpm.addUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}
        }
        prefs(ctx).edit().putLong("multi_user_ready_at", 0L).putLong("multi_user_active_until", 0L).putInt("multi_user_countdown_hours", 0).commit()
        return "Multiple Users, Guest Mode, System Cloner & Private Space locked."
    }

    fun startMultiUserUnlockCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val durationMs = hours * 3600 * 1000L
        val readyAt = getTrustedCurrentTimeMs(appCtx) + durationMs
        prefs(appCtx).edit().putLong("multi_user_ready_at", readyAt).putInt("multi_user_countdown_hours", hours).commit()

        scheduleCooldownAlarm(
            appCtx, durationMs + 500L, REQ_ALARM_MULTI, "multi",
            "Multi-User / Cloner Unlock Ready",
            "Your $hours-hour countdown finished. Activate during Daylight (7 AM - 6 PM).",
            1013, "VAULTS", "MULTI_USER"
        )
        onUpdate()
    }

    fun cancelMultiUserCountdown(ctx: Context): String {
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_MULTI)
        prefs(ctx).edit().putLong("multi_user_ready_at", 0L).putInt("multi_user_countdown_hours", 0).commit()
        return "Multi-User unlock countdown cancelled."
    }

    fun unlockMultiUserNow(ctx: Context, onUpdate: () -> Unit = {}): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Requires Device Owner mode."
        val readyAt = prefs(appCtx).getLong("multi_user_ready_at", 0L)
        val now = getTrustedCurrentTimeMs(appCtx)
        if (readyAt == 0L || now < readyAt) return "Countdown not finished yet."
        if (!isDaylightWindow(appCtx)) return "Blocked: Can only be unlocked in Daylight (7:00 AM - 6:00 PM)."

        cancelCooldownAlarm(appCtx, REQ_ALARM_MULTI)
        multiUserWindowRunnable?.let { timerHandler.removeCallbacks(it) }

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_USER) } catch (_: Exception) {}
        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_MANAGED_PROFILE) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 35) {
            try { dpm.clearUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}
        }

        val lockAt = System.currentTimeMillis() + (60 * 60 * 1000L)
        prefs(appCtx).edit().putLong("multi_user_ready_at", 0L).putLong("multi_user_active_until", lockAt).putInt("multi_user_countdown_hours", 0).commit()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("multi_user_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockMultiUser(appCtx)
                sendTimerNotification(appCtx, "Multi-User & System Cloner Relocked", "Your 1-hour Multi-User unlock window expired.", 1014, navTab = "VAULTS", navCard = "MULTI_USER")
                onUpdate()
            }
        }
        multiUserWindowRunnable = runnable
        timerHandler.postDelayed(runnable, 60 * 60 * 1000L + 1000L)
        onUpdate()
        return "Multi-User & System Cloner unlocked for 1 hour."
    }

    fun checkAndRelockMultiUser(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val activeUntil = prefs(ctx).getLong("multi_user_active_until", 0L)
        if (activeUntil > 0L && System.currentTimeMillis() >= activeUntil) lockMultiUserAndClonerNow(ctx)
    }

    // --- 8C. NETWORK-TIME & CLOCK-SAFE REMOVE DEVICE OWNER (DOZE-SAFE) ---
    fun getPreferredRemovalCooldownHours(ctx: Context): Int =
        prefs(ctx).getInt("preferred_remove_do_hours", 48).coerceIn(24, 72)

    fun setPreferredRemovalCooldownHours(ctx: Context, hours: Int): String {
        val valid = when { hours >= 72 -> 72; hours >= 48 -> 48; else -> 24 }
        val current = getPreferredRemovalCooldownHours(ctx)
        if (isSystemSealed(ctx) && valid < current) {
            return "Once sealed, you can only increase the removal cooldown (currently ${current}h)."
        }
        prefs(ctx).edit().putInt("preferred_remove_do_hours", valid).commit()
        return "Removal cooldown set to $valid hours."
    }

    private fun getBootCount(ctx: Context): Int = try {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
    } catch (_: Exception) { 0 }

    fun getRemoveDoRemainingMs(ctx: Context): Long {
        val p = prefs(ctx)
        val targetUtc = p.getLong("remove_do_ready_at", 0L)
        if (targetUtc == 0L) return 0L
        val startBoot = p.getInt("remove_do_start_boot", -1)
        val elapsedReadyAt = p.getLong("remove_do_elapsed_ready_at", 0L)
        return if (startBoot == getBootCount(ctx) && elapsedReadyAt > 0L) {
            (elapsedReadyAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        } else {
            (targetUtc - getTrustedCurrentTimeMs(ctx)).coerceAtLeast(0L)
        }
    }

    fun startRemoveDeviceOwnerCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val enforcedHours = maxOf(hours, getPreferredRemovalCooldownHours(appCtx))
        val durationMs = enforcedHours * 3600 * 1000L
        val readyAt = getTrustedCurrentTimeMs(appCtx) + durationMs
        val elapsedReadyAt = SystemClock.elapsedRealtime() + durationMs

        prefs(appCtx).edit()
            .putLong("remove_do_ready_at", readyAt)
            .putLong("remove_do_elapsed_ready_at", elapsedReadyAt)
            .putInt("remove_do_start_boot", getBootCount(appCtx))
            .putInt("remove_do_countdown_hours", enforcedHours)
            .commit()

        scheduleCooldownAlarm(
            appCtx, durationMs + 500L, REQ_ALARM_REMOVE_DO, "remove_do",
            "Device Owner Removal Ready",
            "Your $enforcedHours-hour countdown finished. Tap to confirm during Daylight (7 AM - 6 PM).",
            1015, "VAULTS", "REMOVE_DO"
        )
        onUpdate()
    }

    fun cancelRemoveDeviceOwnerCountdown(ctx: Context): String {
        cancelCooldownAlarm(ctx.applicationContext, REQ_ALARM_REMOVE_DO)
        prefs(ctx).edit().putLong("remove_do_ready_at", 0L).putLong("remove_do_elapsed_ready_at", 0L).putInt("remove_do_countdown_hours", 0).commit()
        return "Device Owner removal countdown cancelled."
    }

    fun canRelinquishDeviceOwnerNow(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        if (!isSystemSealed(ctx)) return true
        val p = prefs(ctx)
        val hasCountdown = p.getLong("remove_do_ready_at", 0L) > 0L
        if (!hasCountdown || getRemoveDoRemainingMs(ctx) > 0L) return false

        val rebooted = p.getInt("remove_do_start_boot", -1) != getBootCount(ctx)
        if (rebooted && !hasVerifiedNetworkTimeThisBoot(ctx)) {
            syncTrustedNetworkTimeAsync(ctx)
            return false
        }
        return isDaylightWindow(ctx)
    }

    @Suppress("DEPRECATION")
    fun relinquishDeviceOwnerCleanly(ctx: Context): Pair<Boolean, String> {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return false to "LockSight is not currently Device Owner."
        if (!canRelinquishDeviceOwnerNow(appCtx)) {
            return false to "Locked: Complete the ${getPreferredRemovalCooldownHours(appCtx)}-hour countdown (with internet time verified) during Daylight (7 AM - 6 PM)."
        }

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        val p = prefs(appCtx)

        cancelSafePayAlarms(appCtx)
        cancelAccessibilityWatchdogAlert(appCtx)
        listOf(REQ_ALARM_AI, REQ_ALARM_VPN, REQ_ALARM_ADB, REQ_ALARM_MULTI, REQ_ALARM_REMOVE_DO)
            .forEach { cancelCooldownAlarm(appCtx, it) }
        listOf(adBypassRunnable, fullVpnWindowRunnable, adbWindowRunnable, multiUserWindowRunnable)
            .forEach { r -> r?.let { timerHandler.removeCallbacks(it) } }
        setAlwaysOnDpiVpn(appCtx, false)
        try { appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}
        try { appCtx.stopService(Intent(appCtx, SafePayWatcherService::class.java)) } catch (_: Exception) {}

        try {
            val savedPay = p.getStringSet("suspended_safe_pay_pkgs", emptySet()) ?: emptySet()
            val savedVpn = p.getStringSet("suspended_creative_vpn_pkgs", emptySet()) ?: emptySet()
            val savedStrike = p.getStringSet("strike_suspended_pkgs", emptySet()) ?: emptySet()
            val savedFocus = getFocusBlockedApps(appCtx)
            val allToRestore = (
                    savedPay + savedVpn + savedStrike + savedFocus +
                            getAllRiskyAppsForPaymentSuspension(appCtx).toSet() +
                            getAllRiskyAppsForVpnSuspension(appCtx).toSet()
                    ).toTypedArray()
            if (allToRestore.isNotEmpty()) dpm.setPackagesSuspended(admin, allToRestore, false)
        } catch (_: Exception) {}

        val allBrowsers = (KNOWN_MANAGED_BROWSER_PKGS + getCachedBrowserPackages(appCtx)).toSet()
        for (pkg in allBrowsers) {
            try { dpm.setApplicationRestrictions(admin, pkg, Bundle()) } catch (_: Exception) {}
        }

        try { dpm.setLockTaskPackages(admin, emptyArray()) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, emptyList()) } catch (_: Exception) {}
        }
        try { dpm.setUninstallBlocked(admin, appCtx.packageName, false) } catch (_: Exception) {}

        val restrictionsToClear = listOf(
            UserManager.DISALLOW_CONFIG_PRIVATE_DNS, UserManager.DISALLOW_CONFIG_VPN,
            UserManager.DISALLOW_DEBUGGING_FEATURES, UserManager.DISALLOW_ADD_USER,
            UserManager.DISALLOW_ADD_MANAGED_PROFILE, UserManager.DISALLOW_INSTALL_APPS,
            UserManager.DISALLOW_BLUETOOTH_SHARING, UserManager.DISALLOW_CONFIG_DATE_TIME,
            UserManager.DISALLOW_SAFE_BOOT, UserManager.DISALLOW_FACTORY_RESET
        )
        for (r in restrictionsToClear) {
            try { dpm.clearUserRestriction(admin, r) } catch (_: Exception) {}
        }
        if (Build.VERSION.SDK_INT >= 34) try { dpm.clearUserRestriction(admin, "no_add_clone_profile") } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 35) try { dpm.clearUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}

        try {
            dpm.setGlobalSetting(admin, "private_dns_mode", "opportunistic")
            dpm.setGlobalSetting(admin, "private_dns_specifier", "")
        } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) try { dpm.setBackupServiceEnabled(admin, true) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) try { dpm.setOrganizationName(admin, null) } catch (_: Exception) {}

        p.edit()
            .putBoolean("system_sealed", false)
            .putBoolean("acc2_sealed", false)
            .putBoolean("safe_payment_mode_active", false)
            .putBoolean("auto_safe_pay_active", false)
            .putBoolean("creative_vpn_active", false)
            .putBoolean("dpc_lock_installs", false)
            .putLong("gplinks_bypass_until", 0L)
            .putLong("full_vpn_ready_at", 0L)
            .putLong("full_vpn_active_until", 0L)
            .putLong("adb_ready_at", 0L)
            .putLong("adb_active_until", 0L)
            .putLong("multi_user_ready_at", 0L)
            .putLong("multi_user_active_until", 0L)
            .putLong("remove_do_ready_at", 0L)
            .putLong("remove_do_elapsed_ready_at", 0L)
            .putLong("ironclad_lockdown_until", 0L)
            .putInt("remove_do_countdown_hours", 0)
            .remove("suspended_safe_pay_pkgs")
            .remove("suspended_creative_vpn_pkgs")
            .remove("strike_suspended_pkgs")
            .commit()

        return try {
            dpm.clearDeviceOwnerApp(appCtx.packageName)
            forceDisableAccessibilityFast(appCtx)
            true to "Device Owner removed and all locks cleared! You can now uninstall LockSight normally."
        } catch (e: Exception) {
            false to "Could not remove Device Owner: ${e.message}"
        }
    }

    // --- 9. SAFE ACCESSIBILITY PERMIT ---
    fun enforceAccessibilityService(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        try {
            val dpm = dpm(ctx)
            val admin = admin(ctx)
            dpm.setPermittedAccessibilityServices(admin, null)
            val myService = "${ctx.packageName}/${LockSightAccessibilityService::class.java.canonicalName}"
            val current = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            val updated = if (current.isEmpty()) myService else if (!current.contains(myService)) "$current:$myService" else current
            dpm.setSecureSetting(admin, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            dpm.setSecureSetting(admin, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        } catch (_: Exception) {}
    }

    fun enforceAccessibilityWatchdog(ctx: Context) {}

    // --- 10. INTELLIGENT DYNAMIC CATEGORY DETECTORS & STRICT APP PICKERS ---
    fun refreshCachedBrowsers(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            val appBrowserIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_APP_BROWSER) }
            val officialBrowsers = pm.queryIntentActivities(appBrowserIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }.toSet()

            val httpHandlers = pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW, Uri.parse("http://locksight-check.invalid")).addCategory(Intent.CATEGORY_BROWSABLE),
                PackageManager.MATCH_ALL
            ).map { it.activityInfo.packageName }.toSet()

            val httpsHandlers = pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://locksight-check.invalid")).addCategory(Intent.CATEGORY_BROWSABLE),
                PackageManager.MATCH_ALL
            ).map { it.activityInfo.packageName }.toSet()

            val htmlHandlers = pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.html"), "text/html"),
                PackageManager.MATCH_ALL
            ).map { it.activityInfo.packageName }.toSet()

            val fallbackBrowsers = httpHandlers.intersect(httpsHandlers).intersect(htmlHandlers).filter { pkg ->
                try {
                    val info = pm.getApplicationInfo(pkg, 0)
                    val nonBrowserCat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (
                            info.category == ApplicationInfo.CATEGORY_AUDIO ||
                                    info.category == ApplicationInfo.CATEGORY_IMAGE ||
                                    info.category == ApplicationInfo.CATEGORY_GAME ||
                                    info.category == ApplicationInfo.CATEGORY_PRODUCTIVITY ||
                                    info.category == ApplicationInfo.CATEGORY_SOCIAL
                            )
                    val lower = pkg.lowercase()
                    !nonBrowserCat && !lower.contains("imageresizer") && !lower.contains("termux") &&
                            !lower.contains("flashmonk") && !lower.contains("mediainfo")
                } catch (_: Exception) { false }
            }.toSet()

            val combined = officialBrowsers + fallbackBrowsers
            cachedBrowsers = combined
            combined
        } catch (_: Exception) { emptySet() }
    }

    fun getDynamicOfflineVideoPlayers(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            val mp4Intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.mp4"), "video/mp4")
            val mkvIntent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.mkv"), "video/x-matroska")
            val webmIntent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.webm"), "video/webm")

            val videoCandidates = (
                    pm.queryIntentActivities(mp4Intent, PackageManager.MATCH_ALL) +
                            pm.queryIntentActivities(mkvIntent, PackageManager.MATCH_ALL) +
                            pm.queryIntentActivities(webmIntent, PackageManager.MATCH_ALL)
                    ).map { it.activityInfo.packageName }.toSet()

            val textHandlers = pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.txt"), "text/plain"),
                PackageManager.MATCH_ALL
            ).map { it.activityInfo.packageName }.toSet()

            val imageHandlers = pm.queryIntentActivities(
                Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.jpg"), "image/jpeg"),
                PackageManager.MATCH_ALL
            ).map { it.activityInfo.packageName }.toSet()

            val browsers = getCachedBrowserPackages(ctx)
            val safeKeepTokens = listOf(
                "audio", "music", "poweramp", "musicolet", "mediainfo", "termux", "imageresizer",
                "toolbox", "gallery", "photos", "camera", "files", "filemanager", "documentsui",
                "myfiles", "zarchiver", "capcut", "lvoverseas", "frontrow.vlog", "inshot",
                "kinemaster", "lightroom", "canva", "filmora", "lumafusion", "snapseed",
                "instagram", "whatsapp", "youtube", "drive", "docs", "dropbox", "onedrive",
                "telegram", "chrome", "android.settings", "seal", "ytdlnis"
            )

            videoCandidates.filter { pkg ->
                val lower = pkg.lowercase()
                if (pkg == ctx.packageName || browsers.contains(pkg) || textHandlers.contains(pkg) ||
                    imageHandlers.contains(pkg) || safeKeepTokens.any { lower.contains(it) }
                ) return@filter false

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val cat = pm.getApplicationInfo(pkg, 0).category
                        if (cat == ApplicationInfo.CATEGORY_AUDIO || cat == ApplicationInfo.CATEGORY_IMAGE ||
                            cat == ApplicationInfo.CATEGORY_GAME || cat == ApplicationInfo.CATEGORY_PRODUCTIVITY ||
                            cat == ApplicationInfo.CATEGORY_MAPS || cat == ApplicationInfo.CATEGORY_NEWS ||
                            cat == ApplicationInfo.CATEGORY_SOCIAL
                        ) return@filter false
                    }
                } catch (_: Exception) {}
                true
            }.toSet()
        } catch (_: Exception) { emptySet() }
    }

    fun getDynamicTorrentClients(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            val magnetIntent = Intent(Intent.ACTION_VIEW, Uri.parse("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
            val magnetApps = pm.queryIntentActivities(magnetIntent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()

            val torrentFileIntent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse("file:///test.torrent"), "application/x-bittorrent") }
            val torrentFileApps = pm.queryIntentActivities(torrentFileIntent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()

            val imageOrTextHandlers = (
                    pm.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.jpg"), "image/jpeg"), PackageManager.MATCH_ALL) +
                            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.txt"), "text/plain"), PackageManager.MATCH_ALL)
                    ).map { it.activityInfo.packageName }.toSet()

            val safeTokens = listOf("imageresizer", "toolbox", "termux", "files", "filemanager", "documentsui", "zarchiver", "gallery", "photos", "music", "audio", "poweramp", "musicolet", "mediainfo")

            val verifiedTorrentFiles = torrentFileApps.filter { pkg ->
                val lower = pkg.lowercase()
                if (pkg == ctx.packageName || imageOrTextHandlers.contains(pkg) || safeTokens.any { lower.contains(it) }) return@filter false
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val cat = pm.getApplicationInfo(pkg, 0).category
                        if (cat == ApplicationInfo.CATEGORY_IMAGE || cat == ApplicationInfo.CATEGORY_AUDIO ||
                            cat == ApplicationInfo.CATEGORY_GAME || cat == ApplicationInfo.CATEGORY_PRODUCTIVITY ||
                            cat == ApplicationInfo.CATEGORY_MAPS || cat == ApplicationInfo.CATEGORY_NEWS
                        ) return@filter false
                    }
                } catch (_: Exception) {}
                true
            }.toSet()

            (magnetApps + verifiedTorrentFiles) - ctx.packageName
        } catch (_: Exception) { emptySet() }
    }

    private fun getDynamicUpiApps(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=test@upi&pn=Test"))
            pm.queryIntentActivities(upiIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .filter { pkg ->
                    val lower = pkg.lowercase()
                    pkg != ctx.packageName && !getCachedBrowserPackages(ctx).contains(pkg) &&
                            !lower.contains("whatsapp") && !lower.contains("amazon")
                }
                .toSet()
        } catch (_: Exception) { emptySet() }
    }

    fun getCachedBrowserPackages(ctx: Context): Set<String> = cachedBrowsers ?: refreshCachedBrowsers(ctx)
    fun getAllBrowserPackages(ctx: Context): Set<String> = getCachedBrowserPackages(ctx)

    fun getFastExcludedAppsSet(ctx: Context): Set<String> {
        val p = prefs(ctx)
        val games = p.getStringSet("excluded_games", emptySet()) ?: emptySet()
        val banks = p.getStringSet("excluded_banks", emptySet()) ?: emptySet()
        val legacy = p.getStringSet("excluded_apps", emptySet()) ?: emptySet()
        return games + banks + legacy
    }

    fun getAllExcludedApps(ctx: Context): Set<String> = getFastExcludedAppsSet(ctx)

    fun prewarmExcludedAppCachesAsync(ctx: Context) {
        val appCtx = ctx.applicationContext
        Thread {
            try {
                refreshCachedBrowsers(appCtx)
                cachedEligibleGames = getEligibleGameApps(appCtx)
                cachedEligibleBanks = getEligibleBankingApps(appCtx)
                cachedStrictPayments = getEligiblePaymentAppsForSafePay(appCtx)
            } catch (_: Exception) {}
        }.start()
    }

    fun getEligibleAppsFastAsync(ctx: Context, isGames: Boolean, onReady: (List<Pair<String, String>>) -> Unit) {
        val cached = if (isGames) cachedEligibleGames else cachedEligibleBanks
        if (cached != null) {
            onReady(cached)
            Thread {
                if (isGames) cachedEligibleGames = getEligibleGameApps(ctx.applicationContext)
                else cachedEligibleBanks = getEligibleBankingApps(ctx.applicationContext)
            }.start()
            return
        }
        Thread {
            val fresh = if (isGames) getEligibleGameApps(ctx.applicationContext).also { cachedEligibleGames = it }
            else getEligibleBankingApps(ctx.applicationContext).also { cachedEligibleBanks = it }
            timerHandler.post { onReady(fresh) }
        }.start()
    }

    fun getStrictPaymentAppsFastAsync(ctx: Context, onReady: (List<Pair<String, String>>) -> Unit) {
        val cached = cachedStrictPayments
        if (cached != null) {
            onReady(cached)
            Thread { cachedStrictPayments = getEligiblePaymentAppsForSafePay(ctx.applicationContext) }.start()
            return
        }
        Thread {
            val fresh = getEligiblePaymentAppsForSafePay(ctx.applicationContext).also { cachedStrictPayments = it }
            timerHandler.post { onReady(fresh) }
        }.start()
    }

    fun getAllInstalledUserAppsAsync(ctx: Context, onReady: (List<Pair<String, String>>) -> Unit) {
        val appCtx = ctx.applicationContext
        Thread {
            val pm = appCtx.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .distinct()
                .filter { it != appCtx.packageName && it != "com.android.settings" }
                .mapNotNull { pkg ->
                    try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() to pkg } catch (_: Exception) { null }
                }
                .sortedBy { it.first.lowercase() }
            timerHandler.post { onReady(apps) }
        }.start()
    }

    private fun isForbiddenMediaOrSocialApp(ctx: Context, pkg: String): Boolean {
        if (getCachedBrowserPackages(ctx).contains(pkg)) return true
        val forbiddenKeywords = listOf(
            "browser", "opera", "chrome", "firefox", "brave", "ucmobile", "torproject", "webview",
            "telegram", "reddit", "twitter", "instagram", "tiktok", "discord", "facebook", "whatsapp",
            "vlc", "mxtech", "video", "player", "torrent", "torrdroid", "flud", "musicolet", "poweramp",
            "mediainfo", "moviebox", "hdobox", "beetv", "teatv", "gallery", "photos", "youtube", "netflix"
        )
        val lower = pkg.lowercase()
        return forbiddenKeywords.any { lower.contains(it) }
    }

    private fun isGameApp(info: ApplicationInfo): Boolean {
        val lower = info.packageName.lowercase()
        @Suppress("DEPRECATION")
        val flagged = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && info.category == ApplicationInfo.CATEGORY_GAME) ||
                (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        return flagged || lower.contains("pubg") || lower.contains("bgmi") ||
                lower.contains("krafton") || lower.contains("tencent") || lower.contains("garena")
    }

    fun getEligibleGameApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val installed = pm.getInstalledApplications(0)
        val gameAndEmulatorKeywords = listOf(
            "dominations", "bgmi", "pubg", "tencent", "krafton", "activision", "supercell",
            "garena", "riot", "mihoyo", "hoyoverse", "epicgames", "roblox", "minecraft", "com.ea.",
            "ubisoft", "gameloft", "zynga", "miniclip", "playrix", "niantic", "rockstargames",
            "citron", "azahar", "suyu", "sudachi", "yuzu", "skyline", "dolphin", "cemu",
            "aps3e", "armsx3", "rpcs", "eden", "gamehub", "gamenative", "winlator", "mobox",
            "micewine", "ppsspp", "aethersx2", "nethersx2", "duckstation", "vita3k", "melonds",
            "drastic", "lemuroid", "retroarch", "moonlight", "artemis", "parsec", "steam",
            "xbox", "playstation", "geforcenow", "emulator", "ps3native", "launchbox", "pluvia"
        )
        return installed
            .filter { info ->
                val pkg = info.packageName
                if (pm.getLaunchIntentForPackage(pkg) == null) return@filter false
                val lower = pkg.lowercase()
                val labelLower = pm.getApplicationLabel(info).toString().lowercase()
                val isSystemApp = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                !isForbiddenMediaOrSocialApp(ctx, pkg) && !isSystemApp &&
                        (isGameApp(info) || gameAndEmulatorKeywords.any { lower.contains(it) || labelLower.contains(it) })
            }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }
    }

    fun getEligiblePaymentAppsForSafePay(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val dynamicUpi = getDynamicUpiApps(ctx)
        val installed = pm.getInstalledApplications(0)

        val verifiedPaymentAndBankPkgs = setOf(
            "com.google.android.apps.nbu.paisa.user", "com.google.android.apps.walletnfcrel",
            "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp", "com.dreamplug.androidapp",
            "com.mobikwik_new", "money.super.payments", "com.coupl.app", "indwin.c3.shareapp",
            "org.altruist.BajajExperia", "com.bajajfinservmarkets.app", "com.freecharge.android",
            "com.naviapp", "com.fampay.in", "money.jupiter", "com.epifi.paisa", "in.jfs.jiofinance",
            "com.indusind.indusmobile", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus",
            "com.csam.icici.bank.imobile", "com.axis.mobile", "com.snapwork.hdfc",
            "com.canarabank.mobility", "com.msf.kbank.mobile", "com.idfcfirstbank.optimus",
            "com.fedmobile", "com.rblbank.mobank", "com.bob.bobworld", "com.Version1",
            "com.paypal.android.p2pmobile", "com.revolut.revolut", "com.transferwise.android",
            "com.venmo", "com.squareup.cash", "com.chase.sig.android"
        )
        val strictBankTokens = listOf(
            "bank", ".upi", "upiapp", "paisa", "phonepe", "paytm", "indusmobile", "bhim", "yono",
            "icici.bank.imobile", "imobilepay", "dreamplug", "mobikwik", "super.payments", "jiofinance",
            "bajajfinserv", "kotak", "hdfc", "icici", "axis.mobile", "canarabank", "com.sbi.", "idfcfirst",
            "fedmobile", "yesbank", "rblbank", "bobworld", "freecharge", "fampay", "money.jupiter",
            "epifi", "paypal", "revolut", "monzo", "venmo", "cashapp", "walletnfcrel",
            "zerodha", "groww", "upstox", "angelbroking"
        )

        return installed
            .filter { info ->
                val pkg = info.packageName
                if (pm.getLaunchIntentForPackage(pkg) == null) return@filter false
                if (isGameApp(info)) return@filter false
                val lower = pkg.lowercase()
                if (pkg == ctx.packageName || isForbiddenMediaOrSocialApp(ctx, pkg)) return@filter false
                if (lower.contains("overlay") || lower.contains("credentialmanager") ||
                    lower.contains("ocrscanner") || lower.contains("musicolet") ||
                    lower.contains("google.android.apps.docs") || lower.contains("microsoft.office") ||
                    lower.contains("google.android.keep") || lower.contains("pdfscanner")
                ) return@filter false

                dynamicUpi.contains(pkg) ||
                        verifiedPaymentAndBankPkgs.contains(pkg) ||
                        strictBankTokens.any { lower.contains(it) }
            }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }
    }

    fun getEligibleBankingApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val strictPayments = getEligiblePaymentAppsForSafePay(ctx).map { it.second }.toSet()
        val installed = pm.getInstalledApplications(0)

        val kycAndDocPkgs = setOf(
            "in.gov.uidai.pehchaan", "in.gov.uidai.mAadhaarPlus", "com.digilocker.android",
            "in.gov.umang.negd.g2c", "com.nic.mparivahan", "com.google.android.apps.docs",
            "com.google.android.apps.docs.editors.docs", "com.google.android.apps.docs.editors.sheets",
            "com.microsoft.office.word", "com.microsoft.office.excel", "com.adobe.reader",
            "com.google.android.keep", "notion.id", "md.obsidian"
        )
        val kycTokens = listOf("digilocker", "uidai", "aadhaar", "umang", "mparivahan", "incometax", "pdfgear")

        return installed
            .filter { info ->
                val pkg = info.packageName
                if (pm.getLaunchIntentForPackage(pkg) == null) return@filter false
                if (isGameApp(info)) return@filter false
                val lower = pkg.lowercase()
                if (pkg == ctx.packageName || isForbiddenMediaOrSocialApp(ctx, pkg)) return@filter false
                if (lower.contains("overlay") || lower.contains("credentialmanager") || lower.contains("ocrscanner")) return@filter false

                strictPayments.contains(pkg) || kycAndDocPkgs.contains(pkg) || kycTokens.any { lower.contains(it) }
            }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }
    }

    // --- 11. ALL-BRAND ZEN SANCTUARY LOCKTASK + EMERGENCY DIALER ---
    private fun getResolvedDialerPackages(ctx: Context): Set<String> {
        val result = mutableSetOf(
            ctx.packageName,
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.incallui",
            "com.oplus.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.vivo.dialer",
            "com.android.contacts"
        )
        try {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            tm?.defaultDialerPackage?.let { if (it.isNotBlank()) result.add(it) }
        } catch (_: Exception) {}

        val pm = ctx.packageManager
        try {
            pm.queryIntentActivities(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")), PackageManager.MATCH_ALL)
                .forEach { result.add(it.activityInfo.packageName) }
            pm.queryIntentActivities(Intent("com.android.phone.EmergencyDialer.DIAL"), PackageManager.MATCH_ALL)
                .forEach { result.add(it.activityInfo.packageName) }
        } catch (_: Exception) {}
        return result
    }

    fun enableZenLockTaskPermission(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        try {
            val dpm = dpm(ctx)
            val admin = admin(ctx)
            dpm.setLockTaskPackages(admin, getResolvedDialerPackages(ctx).toTypedArray())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
        } catch (_: Exception) {}
    }

    fun launchEmergencyDialer(ctx: Context): Boolean {
        val attempts = listOf(
            Intent("com.android.phone.EmergencyDialer.DIAL").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in attempts) {
            try {
                if (intent.resolveActivity(ctx.packageManager) != null) {
                    ctx.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {}
        }
        try {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val defaultDialer = tm?.defaultDialerPackage
            if (!defaultDialer.isNullOrBlank()) {
                val launch = ctx.packageManager.getLaunchIntentForPackage(defaultDialer)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(launch)
                    return true
                }
            }
        } catch (_: Exception) {}
        return false
    }
}