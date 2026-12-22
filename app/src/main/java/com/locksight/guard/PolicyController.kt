package com.locksight.guard

import android.app.AlarmManager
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
import android.os.UserManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import java.util.Calendar

object PolicyController {
    private const val PREFS = "locksight_prefs"
    private const val CHANNEL_ID = "locksight_timers"
    const val ACTION_SAFE_PAY_EXPIRED = "com.locksight.guard.ACTION_SAFE_PAY_EXPIRED"
    const val ACTION_SELF_HEAL_ACCESSIBILITY = "com.locksight.guard.ACTION_SELF_HEAL_ACCESSIBILITY"

    // Safe Payment Mode timing: 5-minute active window; 2 uses within 20 min -> 5-minute cooldown
    const val SAFE_PAY_DURATION_MS = 5 * 60 * 1000L
    private const val SAFE_PAY_WINDOW_MS = 20 * 60 * 1000L
    private const val SAFE_PAY_COOLDOWN_MS = 5 * 60 * 1000L

    private val timerHandler = Handler(Looper.getMainLooper())
    private var adBypassRunnable: Runnable? = null
    private var safePayAutoRestoreRunnable: Runnable? = null
    private var aiCooldownRunnable: Runnable? = null
    private var fullVpnCountdownRunnable: Runnable? = null
    private var fullVpnWindowRunnable: Runnable? = null
    private var adbCountdownRunnable: Runnable? = null
    private var adbWindowRunnable: Runnable? = null
    private var multiUserCountdownRunnable: Runnable? = null
    private var multiUserWindowRunnable: Runnable? = null
    private var removeDoCountdownRunnable: Runnable? = null

    @Volatile private var cachedBrowsers: Set<String>? = null
    @Volatile private var cachedEligibleGames: List<Pair<String, String>>? = null
    @Volatile private var cachedEligibleBanks: List<Pair<String, String>>? = null

    // Built-in Enterprise URLBlocklist for Chromium-based browsers (Chrome, Edge, Brave, Vivaldi, etc.)
    // Intentionally excludes clean movie/game piracy sites
    private val DEFAULT_MANAGED_BROWSER_BLOCKLIST = listOf(
        // Mixed-content leak / adult media hosts
        "bunkr.cr", "bunkr.si", "bunkr.sk", "bunkr.pk", "bunkr.ac", "bunkr.cat", "bunkr.fi", "bunkr.ru", "bunkr.ph", "bunkr.black", "bunkr.red",
        "erome.com", "redgifs.com", "coomer.su", "coomer.st", "coomer.party", "kemono.su", "kemono.cr", "kemono.party",
        "fapello.com", "fapello.su", "simpcity.su", "simpcity.cr", "cyberdrop.me", "saint2.su", "scrolller.com",
        "thothub.to", "thothub.ch", "thothub.lol", "thothub.org", "socialmediagirls.com", "dirtyship.com",
        "celebmasta.com", "celebmasta.net", "celebjihad.com", "imagefap.com", "luscious.net",
        // Creator / Cam / Adult video platforms
        "onlyfans.com", "fansly.com", "chaturbate.com", "stripchat.com", "bongacams.com", "cam4.com", "myfreecams.com", "livejasmin.com",
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "spankbang.com", "eporner.com", "hqporner.com",
        "youporn.com", "redtube.com", "beeg.com", "motherless.com", "tnaflix.com", "sex.com",
        "missav.com", "missav.ws", "jable.tv", "desipapa.com", "fsiblog.com", "viralkand.com",
        // Hentai / Adult boorus
        "hanime.tv", "nhentai.net", "rule34.xxx", "rule34.paheal.net", "e621.net", "gelbooru.com", "danbooru.donmai.us",
        "e-hentai.org", "exhentai.org", "hitomi.la", "hentaihaven.xxx", "xbooru.com",
        // Explicit sub-paths ONLY on general/pirate sites (keeps clean pages working)
        "1337x.to/xxx", "1337x.st/xxx", "reddit.com/r/nsfw", "reddit.com/r/porn", "reddit.com/r/gonewild",
        "reddit.com/r/realgirls", "reddit.com/r/hentai", "reddit.com/r/rule34",
        // Search query keyword blocks (enforced on ANY search engine even while Accessibility is OFF)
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

    fun dpm(ctx: Context): DevicePolicyManager =
        ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun admin(ctx: Context): ComponentName =
        ComponentName(ctx, AdminReceiver::class.java)

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDeviceOwner(ctx: Context): Boolean = dpm(ctx).isDeviceOwnerApp(ctx.packageName)

    // --- RESTORE NORMAL CONSUMER FEATURES DISABLED BY ANDROID DEVICE OWNER DEFAULTS ---
    fun restoreConsumerDefaults(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val dpm = dpm(ctx)
        val admin = admin(ctx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                dpm.setOrganizationName(admin, "LockSight Personal Shield")
            } catch (_: Exception) {}
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (!dpm.isBackupServiceEnabled(admin)) {
                    dpm.setBackupServiceEnabled(admin, true)
                }
            } catch (_: Exception) {}
        }

        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_BLUETOOTH_SHARING) } catch (_: Exception) {}
        if (!prefs(ctx).getBoolean("safe_payment_mode_active", false) &&
            !prefs(ctx).getBoolean("creative_vpn_active", false)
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

    // --- UNIVERSAL DEVICE OWNER ALWAYS-ON DPI VPN (NEVER CLEARS DISALLOW_CONFIG_VPN) ---
    fun setAlwaysOnDpiVpn(ctx: Context, enable: Boolean): Boolean {
        if (!isDeviceOwner(ctx) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            dpm(ctx).setAlwaysOnVpnPackage(
                admin(ctx),
                if (enable) ctx.packageName else null,
                false
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun syncSealStateWithDeviceOwner(ctx: Context) {
        val p = prefs(ctx)
        if (!isDeviceOwner(ctx) && (p.getBoolean("system_sealed", false) || p.getBoolean("acc2_sealed", false))) {
            p.edit()
                .putBoolean("system_sealed", false)
                .putBoolean("acc2_sealed", false)
                .apply()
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
        } catch (_: Exception) {
            isSystemSealed(ctx)
        }
    }

    fun isVpnLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            val dpmFlag = dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_CONFIG_VPN, false)
            val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
            dpmFlag || um.hasUserRestriction(UserManager.DISALLOW_CONFIG_VPN)
        } catch (_: Exception) {
            false
        }
    }

    fun isAdbLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_DEBUGGING_FEATURES, false)
        } catch (_: Exception) {
            false
        }
    }

    fun isUninstallBlocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            dpm(ctx).isUninstallBlocked(admin(ctx), ctx.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityServiceEnabled(ctx: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(ctx.packageName, ignoreCase = true)
    }

    fun isCustomDnsSaved(ctx: Context): Boolean {
        val saved = prefs(ctx).getString("acc1_main", "") ?: ""
        return saved.isNotBlank()
    }

    fun hasWriteSecureSettings(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // --- ENTERPRISE MANAGED BROWSER URLBLOCKLIST (DOMAINS + CUSTOM KEYWORDS EVEN DURING SAFE PAY) ---
    fun getCustomBlockedDomains(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("custom_blocked_domains", emptySet()) ?: emptySet()

    fun getBuiltInManagedBlockRuleCount(): Int = DEFAULT_MANAGED_BROWSER_BLOCKLIST.size

    fun getCustomBlockedKeywords(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("custom_blocked_keywords", emptySet()) ?: emptySet()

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
        if (cleaned.length < 3) {
            return "Enter at least 3 characters (a domain like site.com or a search keyword)."
        }

        val p = prefs(ctx)
        val isDomain = cleaned.contains(".") && !cleaned.contains(" ")
        return if (isDomain) {
            val updated = (p.getStringSet("custom_blocked_domains", emptySet()) ?: emptySet()).toMutableSet()
            updated.add(cleaned)
            p.edit().putStringSet("custom_blocked_domains", updated).commit()
            val appliedCount = applyManagedBrowserBlocklist(ctx)
            if (appliedCount > 0) {
                "Blocked domain '$cleaned' in Accessibility Guard + $appliedCount managed browser(s)!"
            } else {
                "Blocked domain '$cleaned' in Accessibility Guard! (Grant Device Owner to also enforce inside Chrome/Edge/Brave.)"
            }
        } else {
            val updated = (p.getStringSet("custom_blocked_keywords", emptySet()) ?: emptySet()).toMutableSet()
            updated.add(cleaned)
            p.edit().putStringSet("custom_blocked_keywords", updated).commit()
            val appliedCount = applyManagedBrowserBlocklist(ctx)
            if (appliedCount > 0) {
                "Blocked keyword '$cleaned' in Accessibility + $appliedCount managed browser(s) (works during Safe Pay)!"
            } else {
                "Blocked keyword '$cleaned' in Accessibility Guard! (Grant Device Owner to also enforce during Safe Pay.)"
            }
        }
    }

    fun applyManagedBrowserBlocklist(ctx: Context): Int {
        if (!isDeviceOwner(ctx)) return 0
        val appCtx = ctx.applicationContext

        val customKeywordPatterns = getCustomBlockedKeywords(appCtx).flatMap { kw ->
            val wildcardKw = kw.trim().lowercase().replace(Regex("\\s+"), "*")
            if (wildcardKw.length >= 3) {
                listOf("*?q=*$wildcardKw*", "*&q=*$wildcardKw*")
            } else {
                emptyList()
            }
        }

        val allRules = (DEFAULT_MANAGED_BROWSER_BLOCKLIST + getCustomBlockedDomains(appCtx) + customKeywordPatterns).distinct()
        val jsonList = JSONArray(allRules).toString()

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
                }
                dpm.setApplicationRestrictions(admin, pkg, bundle)
                applied++
            } catch (_: Exception) {}
        }
        prefs(appCtx).edit().putInt("managed_browsers_applied_count", applied).apply()
        return applied
    }

    // --- 1. NOTIFICATION ENGINE ---
    fun sendTimerNotification(ctx: Context, title: String, message: String, notifId: Int) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "LockSight Security Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(channel)
            }
            val tapIntent = Intent(ctx, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                ctx,
                notifId,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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

    // --- 2. SAFE-DNS VALIDATOR & 15-DAY CYCLE ROTATOR ---
    fun isValidProtectedDnsInput(rawInput: String): Boolean {
        val cleaned = cleanHost(rawInput)
        val verifiedFamilyProviders = setOf(
            "family.freedns.controld.com",
            "family.cloudflare-dns.com",
            "family.adguard-dns.com",
            "dns-family.adguard.com",
            "adult-filter-dns.cleanbrowsing.org",
            "family-filter-dns.cleanbrowsing.org"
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
        val cycleStart = p.getLong("dns_cycle_start_epoch", 0L).let {
            if (it == 0L) System.currentTimeMillis() else it
        }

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
        if (isAccount2Sealed(ctx)) {
            return false to "Account 2 is already permanently sealed and cannot be modified."
        }
        val rawMain = acc2Main.trim()
        val rawBypass = acc2Bypass.trim().ifEmpty { rawMain }
        if (rawMain.isEmpty()) return false to "Please enter your Account 2 Main NextDNS ID."
        if (!isValidProtectedDnsInput(rawMain) || !isValidProtectedDnsInput(rawBypass)) {
            return false to "Rejected: Unfiltered DNS detected! Enter a valid 6-char NextDNS ID or verified Family DNS."
        }

        val c2Main = cleanHost(rawMain)
        val c2Bypass = cleanHost(rawBypass)
        val p = prefs(ctx)
        val cycleStart = p.getLong("dns_cycle_start_epoch", 0L).let {
            if (it == 0L) System.currentTimeMillis() else it
        }

        p.edit()
            .putBoolean("use_dual_accounts", true)
            .putBoolean("acc2_sealed", true)
            .putLong("dns_cycle_start_epoch", cycleStart)
            .putString("acc2_main", c2Main)
            .putString("acc2_bypass", c2Bypass)
            .commit()

        if (p.getLong("gplinks_bypass_until", 0L) <= System.currentTimeMillis()) {
            applyPrivateDns(ctx, getActiveMainDns(ctx))
        }
        return true to "Account 2 Permanently Sealed! Rotates to Account 2 on Day 16."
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
        val elapsedDays = ((System.currentTimeMillis() - start).coerceAtLeast(0L) / (24 * 3600 * 1000L)).toInt()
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
        val bypassUntil = prefs(ctx).getLong("gplinks_bypass_until", 0L)
        val remMin = ((bypassUntil - System.currentTimeMillis()) / 60000L).coerceAtLeast(0L)
        return if (System.currentTimeMillis() < bypassUntil) {
            "${getActiveBypassDns(ctx)} (Bypass: ${remMin + 1}m)"
        } else {
            getActiveMainDns(ctx)
        }
    }

    // --- 3. SEAL & LOCK NEXTDNS, UNINSTALL PROTECTION & BROWSER URLBLOCKLIST ---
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

        try {
            dpm.setUninstallBlocked(admin, ctx.packageName, true)
        } catch (_: Exception) {}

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
            .commit()

        applyPrivateDns(appCtx, bypassHost)
        onUpdate()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("gplinks_bypass_until", 0L)
            if (savedUntil == until && System.currentTimeMillis() >= savedUntil) {
                prefs(appCtx).edit().putLong("gplinks_bypass_until", 0L).commit()
                applyPrivateDns(appCtx, getActiveMainDns(appCtx))
                sendTimerNotification(
                    appCtx,
                    "Ad-Blocker Restored",
                    "$durationMinutes-minute ad-wall bypass ended. Primary NextDNS profile (${getActiveMainDns(appCtx)}) is active again.",
                    1001
                )
                onUpdate()
            }
        }
        adBypassRunnable = runnable
        timerHandler.postDelayed(runnable, durationMs + 500L)
    }

    fun startAdShortenerBypass15Min(ctx: Context, onUpdate: () -> Unit) {
        startAdShortenerBypass(ctx, 15, onUpdate)
    }

    fun cancelAdShortenerBypassImmediately(ctx: Context): String {
        val appCtx = ctx.applicationContext
        adBypassRunnable?.let { timerHandler.removeCallbacks(it) }
        adBypassRunnable = null

        prefs(appCtx).edit().putLong("gplinks_bypass_until", 0L).commit()
        if (isDeviceOwner(appCtx)) {
            applyPrivateDns(appCtx, getActiveMainDns(appCtx))
        }
        return "Ad-Wall Bypass cancelled! Primary Ad-Blocking DNS (${getActiveMainDns(appCtx)}) restored."
    }

    fun revertToMainDnsIfExpired(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val until = prefs(ctx).getLong("gplinks_bypass_until", 0L)
        if (until > 0L && System.currentTimeMillis() >= until) {
            adBypassRunnable?.let { timerHandler.removeCallbacks(it) }
            adBypassRunnable = null
            prefs(ctx).edit().putLong("gplinks_bypass_until", 0L).apply()
            applyPrivateDns(ctx, getActiveMainDns(ctx))
        }
    }

    // --- 5. AI VISION SHIELD: 6-HOUR DOWNGRADE COOLDOWN ---
    fun requestAiLevelChange(ctx: Context, targetLevel: Int, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        val currentLevel = p.getInt("ai_level", 1)
        if (targetLevel == currentLevel) return "AI Shield is already at Level $targetLevel."

        if (targetLevel > currentLevel) {
            aiCooldownRunnable?.let { timerHandler.removeCallbacks(it) }
            aiCooldownRunnable = null
            p.edit()
                .putInt("ai_level", targetLevel)
                .putLong("ai_cooldown_ready_at", 0L)
                .putInt("ai_pending_level", 0)
                .commit()
            onUpdate()
            return "Upgraded immediately to Level $targetLevel!"
        }

        val now = System.currentTimeMillis()
        val readyAt = p.getLong("ai_cooldown_ready_at", 0L)
        val pendingLevel = p.getInt("ai_pending_level", 0)

        if (readyAt in 1..now && pendingLevel == targetLevel) {
            aiCooldownRunnable?.let { timerHandler.removeCallbacks(it) }
            aiCooldownRunnable = null
            p.edit()
                .putInt("ai_level", targetLevel)
                .putLong("ai_cooldown_ready_at", 0L)
                .putInt("ai_pending_level", 0)
                .commit()
            onUpdate()
            return "AI Shield lowered to Level $targetLevel."
        }

        val unlockTime = now + (6 * 3600 * 1000L)
        p.edit()
            .putLong("ai_cooldown_ready_at", unlockTime)
            .putInt("ai_pending_level", targetLevel)
            .commit()

        aiCooldownRunnable?.let { timerHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val savedReady = prefs(appCtx).getLong("ai_cooldown_ready_at", 0L)
            if (savedReady == unlockTime && System.currentTimeMillis() >= savedReady) {
                sendTimerNotification(
                    appCtx,
                    "AI Shield Cooldown Complete",
                    "Your 6-hour cooldown to switch to Level $targetLevel is now ready.",
                    1002
                )
                onUpdate()
            }
        }
        aiCooldownRunnable = runnable
        timerHandler.postDelayed(runnable, 6 * 3600 * 1000L + 1000L)

        onUpdate()
        return "6-Hour Cooldown started for Level $targetLevel. You will receive a notification when ready."
    }

    // --- 6A. SEALED CREATIVE APPS VPN MODE (TRUE BROWSERS + LOOPHOLE APPS ONLY) ---
    fun setCreativeVpnMode(ctx: Context, enable: Boolean): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        val appCtx = ctx.applicationContext
        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        val p = prefs(appCtx)

        return if (enable) {
            val wasLocked = isVpnLocked(appCtx)
            if (!wasLocked) {
                return "VPN is already unlocked. Lock Full VPN first before using Creative VPN Mode."
            }

            if (p.getBoolean("dpi_splitter_active", false) || p.getBoolean("dpi_active", false)) {
                setAlwaysOnDpiVpn(appCtx, false)
                try {
                    appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP"))
                } catch (_: Exception) {}
            }

            // Apply OS restriction changes synchronously so UI cards reflect the exact state right away
            try {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
                dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
            } catch (_: Exception) {}

            p.edit()
                .putBoolean("creative_vpn_was_locked", true)
                .putBoolean("creative_vpn_active", true)
                .commit()

            Thread {
                try {
                    refreshCachedBrowsers(appCtx)
                    val appsToSuspend = getAllRiskyAppsForVpnSuspension(appCtx)
                    p.edit().putStringSet("suspended_creative_vpn_pkgs", appsToSuspend.toSet()).apply()
                    dpm.setPackagesSuspended(admin, appsToSuspend, true)
                } catch (_: Exception) {}
            }.start()

            "Creative VPN Mode ON! Browsers and loophole apps are paused so your editor VPN can run safely."
        } else {
            val shouldRelock = p.getBoolean("creative_vpn_was_locked", true)
            try {
                if (shouldRelock) {
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
                }
                dpm.clearUserRestriction(admin, UserManager.DISALLOW_INSTALL_APPS)
            } catch (_: Exception) {}

            val savedSuspended = p.getStringSet("suspended_creative_vpn_pkgs", emptySet()) ?: emptySet()
            p.edit()
                .putBoolean("creative_vpn_active", false)
                .putBoolean("creative_vpn_was_locked", false)
                .remove("suspended_creative_vpn_pkgs")
                .commit()

            Thread {
                try {
                    val toRestore = (savedSuspended + getAllRiskyAppsForVpnSuspension(appCtx).toSet()).toTypedArray()
                    dpm.setPackagesSuspended(admin, toRestore, false)
                } catch (_: Exception) {}
            }.start()

            "Creative VPN Mode closed! VPN is relocked and all browsers are restored."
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

    // --- 6B. CHECKOUT-SAFE PAYMENT MODE (5-MIN WINDOW + 2 USES/20M -> 5-MIN COOLDOWN) ---
    fun getSafePayCooldownRemainingSec(ctx: Context): Long {
        val until = prefs(ctx).getLong("safe_pay_cooldown_until", 0L)
        return ((until - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
    }

    fun setSafePaymentMode(ctx: Context, enable: Boolean): String {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)

        return if (enable) {
            val now = System.currentTimeMillis()
            val cooldownRem = getSafePayCooldownRemainingSec(appCtx)
            if (cooldownRem > 0L) {
                val cm = cooldownRem / 60
                val cs = cooldownRem % 60
                return String.format("Safe Pay Cooldown: Wait %02d:%02d before next session.", cm, cs)
            }

            val use1 = p.getLong("safe_pay_use_1_at", 0L)
            val triggerCooldownOnExit: Boolean
            if (use1 == 0L || (now - use1) > SAFE_PAY_WINDOW_MS) {
                p.edit()
                    .putLong("safe_pay_use_1_at", now)
                    .putBoolean("safe_pay_cooldown_pending", false)
                    .commit()
                triggerCooldownOnExit = false
            } else {
                p.edit()
                    .putBoolean("safe_pay_cooldown_pending", true)
                    .commit()
                triggerCooldownOnExit = true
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
            p.edit()
                .putBoolean("safe_payment_mode_active", true)
                .putLong("safe_pay_until", until)
                .commit()

            LockSightAccessibilityService.requestSelfDisableForPaymentMode()
            scheduleSafePayAlarm(appCtx, until)

            val autoRestore = Runnable { handleSafePayTimerExpired(appCtx) }
            safePayAutoRestoreRunnable = autoRestore
            timerHandler.postDelayed(autoRestore, SAFE_PAY_DURATION_MS + 500L)

            if (triggerCooldownOnExit) {
                "Safe Pay ON (5m - 2nd use). A 5-minute cooldown will apply after this payment."
            } else {
                "Safe Pay ON (5m)! Browsers, YouTube & Shopping stay open on NextDNS + Domain Shield."
            }
        } else {
            cancelSafePayAlarms(appCtx)

            if (!isAccessibilityServiceEnabled(appCtx)) {
                tryAutoEnableAccessibility(appCtx)
            }
            if (!isAccessibilityServiceEnabled(appCtx)) {
                return "NEEDS_ACCESSIBILITY"
            }
            restoreAfterAccessibilityReenabled(appCtx)
            "Safe Payment Mode OFF! Aegis Shield & all apps restored."
        }
    }

    fun handleSafePayTimerExpired(ctx: Context) {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        if (!p.getBoolean("safe_payment_mode_active", false)) return

        val until = p.getLong("safe_pay_until", 0L)
        if (until > 0L && System.currentTimeMillis() < until - 2000L) return

        cancelSafePayAlarms(appCtx)
        p.edit().putLong("safe_pay_until", 0L).commit()

        val autoEnabled = tryAutoEnableAccessibility(appCtx)
        if (autoEnabled) {
            restoreAfterAccessibilityReenabled(appCtx)
            sendTimerNotification(
                appCtx,
                "Safe Payment Mode Ended",
                "5-minute payment window finished. Aegis Shield & all apps have been restored automatically.",
                1010
            )
        } else {
            sendAccessibilityRestoreNotification(
                appCtx,
                "Payment Done? Tap to Restore LockSight",
                "5-minute Safe Pay window ended. Tap here to open Accessibility Settings and flip LockSight ON."
            )
        }
    }

    fun checkAndRestoreSafePayIfExpired(ctx: Context) {
        val p = prefs(ctx)
        if (p.getBoolean("safe_payment_mode_active", false)) {
            val until = p.getLong("safe_pay_until", 0L)
            if (until > 0L && System.currentTimeMillis() >= until) {
                handleSafePayTimerExpired(ctx)
            }
        }
    }

    private fun scheduleSafePayAlarm(ctx: Context, triggerAtMillis: Long) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply {
                action = ACTION_SAFE_PAY_EXPIRED
            }
            val pending = PendingIntent.getBroadcast(
                ctx,
                1010,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } catch (_: Exception) {}
    }

    private fun cancelSafePayAlarms(ctx: Context) {
        safePayAutoRestoreRunnable?.let { timerHandler.removeCallbacks(it) }
        safePayAutoRestoreRunnable = null
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(ctx, AdminReceiver::class.java).apply {
                action = ACTION_SAFE_PAY_EXPIRED
            }
            val pending = PendingIntent.getBroadcast(
                ctx,
                1010,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pending)
        } catch (_: Exception) {}
    }

    private fun sendAccessibilityRestoreNotification(ctx: Context, title: String, message: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "LockSight Security Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(channel)
            }
            val accIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pending = PendingIntent.getActivity(
                ctx,
                1011,
                accIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
            nm.notify(1010, notif)
        } catch (_: Exception) {}
    }

    fun scheduleSelfHealAccessibility(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!isSystemSealed(appCtx) && !hasWriteSecureSettings(appCtx)) return
        if (prefs(appCtx).getBoolean("safe_payment_mode_active", false)) return

        timerHandler.postDelayed({ handleSelfHealAccessibility(appCtx) }, 1500L)

        try {
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(appCtx, AdminReceiver::class.java).apply {
                action = ACTION_SELF_HEAL_ACCESSIBILITY
            }
            val pending = PendingIntent.getBroadcast(
                appCtx,
                1012,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = System.currentTimeMillis() + 3000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (_: Exception) {}
    }

    fun handleSelfHealAccessibility(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!isSystemSealed(appCtx) && !hasWriteSecureSettings(appCtx)) return
        if (prefs(appCtx).getBoolean("safe_payment_mode_active", false)) return
        if (!isAccessibilityServiceEnabled(appCtx)) {
            tryAutoEnableAccessibility(appCtx)
        }
    }

    fun tryAutoEnableAccessibility(ctx: Context): Boolean {
        if (isAccessibilityServiceEnabled(ctx)) return true
        val myService = "${ctx.packageName}/${LockSightAccessibilityService::class.java.canonicalName}"

        if (hasWriteSecureSettings(ctx)) {
            try {
                val current = Settings.Secure.getString(
                    ctx.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: ""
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
        if (!p.getBoolean("safe_payment_mode_active", false)) return

        val savedSuspended = p.getStringSet("suspended_safe_pay_pkgs", emptySet()) ?: emptySet()
        if (isDeviceOwner(appCtx)) {
            Thread {
                try {
                    val appsToUnsuspend = (savedSuspended + getAllRiskyAppsForPaymentSuspension(appCtx).toSet()).toTypedArray()
                    if (!p.getBoolean("creative_vpn_active", false)) {
                        dpm(appCtx).clearUserRestriction(admin(appCtx), UserManager.DISALLOW_INSTALL_APPS)
                    }
                    dpm(appCtx).setPackagesSuspended(admin(appCtx), appsToUnsuspend, false)
                } catch (_: Exception) {}
            }.start()
        }

        val editor = p.edit()
            .putBoolean("safe_payment_mode_active", false)
            .putLong("safe_pay_until", 0L)
            .remove("suspended_safe_pay_pkgs")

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
        val loopholeTokens = listOf(
            "torproject", "torrent", "torrdroid", "moviebox", "hdobox", "beetv", "teatv", "netmirror", "stremio"
        )

        return pm.getInstalledApplications(0)
            .map { it.packageName }
            .filter { pkg ->
                val lower = pkg.lowercase()
                pkg != ctx.packageName &&
                        pkg != "com.android.settings" &&
                        (exactLoopholePackages.contains(lower) ||
                                dynamicPlayers.contains(pkg) ||
                                dynamicTorrents.contains(pkg) ||
                                (!browsers.contains(pkg) && loopholeTokens.any { lower.contains(it) }))
            }
            .toTypedArray()
    }

    // --- 7. FULL SYSTEM VPN ACCESS (6H / 12H DAYLIGHT TIMERS) ---
    fun startFullVpnCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val readyAt = System.currentTimeMillis() + (hours * 3600 * 1000L)
        prefs(appCtx).edit()
            .putLong("full_vpn_ready_at", readyAt)
            .putInt("full_vpn_countdown_hours", hours)
            .commit()

        fullVpnCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val savedReady = prefs(appCtx).getLong("full_vpn_ready_at", 0L)
            if (savedReady == readyAt && System.currentTimeMillis() >= savedReady) {
                sendTimerNotification(
                    appCtx,
                    "Full VPN Access Ready",
                    "Your $hours-hour VPN countdown is complete. Activate during Daylight (7 AM - 6 PM).",
                    1003
                )
                onUpdate()
            }
        }
        fullVpnCountdownRunnable = runnable
        timerHandler.postDelayed(runnable, hours * 3600 * 1000L + 1000L)
        onUpdate()
    }

    fun cancelFullVpnCountdown(ctx: Context): String {
        fullVpnCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        fullVpnCountdownRunnable = null
        prefs(ctx).edit().putLong("full_vpn_ready_at", 0L).putInt("full_vpn_countdown_hours", 0).commit()
        return "Full VPN unlock countdown cancelled."
    }

    fun activateFullVpnWindow(ctx: Context, minutes: Int, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Requires Device Owner mode."
        val now = System.currentTimeMillis()
        val readyAt = prefs(appCtx).getLong("full_vpn_ready_at", 0L)
        if (readyAt == 0L || now < readyAt) return "Countdown has not finished yet."
        if (!isDaylightWindow()) return "Blocked: Full VPN can only be activated in Daylight (7:00 AM - 6:00 PM)."

        fullVpnCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        fullVpnCountdownRunnable = null
        fullVpnWindowRunnable?.let { timerHandler.removeCallbacks(it) }

        if (prefs(appCtx).getBoolean("dpi_splitter_active", false) || prefs(appCtx).getBoolean("dpi_active", false)) {
            setAlwaysOnDpiVpn(appCtx, false)
            try { appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}
        }

        dpm(appCtx).clearUserRestriction(admin(appCtx), UserManager.DISALLOW_CONFIG_VPN)
        val lockAt = now + (minutes * 60 * 1000L)
        prefs(appCtx).edit()
            .putLong("full_vpn_active_until", lockAt)
            .putLong("full_vpn_ready_at", 0L)
            .putInt("full_vpn_countdown_hours", 0)
            .commit()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("full_vpn_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockFullVpn(appCtx)
                sendTimerNotification(
                    appCtx,
                    "Full VPN Window Expired",
                    "Your $minutes-minute VPN usage window has ended. VPN configuration is locked again.",
                    1004
                )
                onUpdate()
            }
        }
        fullVpnWindowRunnable = runnable
        timerHandler.postDelayed(runnable, minutes * 60 * 1000L + 1000L)

        onUpdate()
        return "Full VPN Unlocked for $minutes minutes!"
    }

    fun lockFullVpnNow(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)

        fullVpnCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        fullVpnCountdownRunnable = null
        fullVpnWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        fullVpnWindowRunnable = null

        // If Creative VPN Mode was active, cleanly restore browsers too so nothing stays suspended
        if (p.getBoolean("creative_vpn_active", false)) {
            setCreativeVpnMode(appCtx, false)
        }

        dpm(appCtx).addUserRestriction(admin(appCtx), UserManager.DISALLOW_CONFIG_VPN)
        p.edit()
            .putLong("full_vpn_active_until", 0L)
            .putLong("full_vpn_ready_at", 0L)
            .putInt("full_vpn_countdown_hours", 0)
            .commit()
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

    // --- 8A. SEPARATE ADB & DEVELOPER OPTIONS LOCK (6H / 12H DAYLIGHT TIMERS) ---
    fun isDaylightWindow(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour in 7..17
    }

    fun startAdbCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val readyAt = System.currentTimeMillis() + (hours * 3600 * 1000L)
        prefs(appCtx).edit()
            .putLong("adb_ready_at", readyAt)
            .putInt("adb_countdown_hours", hours)
            .commit()

        adbCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val savedReady = prefs(appCtx).getLong("adb_ready_at", 0L)
            if (savedReady == readyAt && System.currentTimeMillis() >= savedReady) {
                sendTimerNotification(
                    appCtx,
                    "ADB Unlock Window Ready",
                    "Your $hours-hour ADB countdown has finished! Open LockSight between 7 AM and 6 PM to activate your 1-hour window.",
                    1005
                )
                onUpdate()
            }
        }
        adbCountdownRunnable = runnable
        timerHandler.postDelayed(runnable, hours * 3600 * 1000L + 1000L)
        onUpdate()
    }

    fun cancelAdbCountdown(ctx: Context): String {
        adbCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        adbCountdownRunnable = null
        prefs(ctx).edit().putLong("adb_ready_at", 0L).putInt("adb_countdown_hours", 0).commit()
        return "ADB unlock countdown cancelled."
    }

    fun activateAdbWindow1Hour(ctx: Context, onUpdate: () -> Unit): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Device Owner not active."
        val readyAt = prefs(appCtx).getLong("adb_ready_at", 0L)
        val now = System.currentTimeMillis()
        if (readyAt == 0L || now < readyAt) return "Countdown not finished yet."
        if (!isDaylightWindow()) return "Blocked: ADB can only be unlocked in daylight (7:00 AM - 6:00 PM)."

        adbCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        adbCountdownRunnable = null

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, emptyList()) } catch (_: Exception) {}
        }

        val lockAt = now + (60 * 60 * 1000L)
        prefs(appCtx).edit()
            .putLong("adb_active_until", lockAt)
            .putLong("adb_ready_at", 0L)
            .putInt("adb_countdown_hours", 0)
            .commit()

        scheduleAdbRelockRunnable(appCtx, lockAt, onUpdate)
        onUpdate()
        return "ADB Unlocked for 1 Hour!"
    }

    private fun scheduleAdbRelockRunnable(appCtx: Context, lockAt: Long, onUpdate: () -> Unit) {
        adbWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        val delayMs = (lockAt - System.currentTimeMillis()).coerceAtLeast(0L) + 1000L
        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("adb_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockAdb(appCtx)
                sendTimerNotification(
                    appCtx,
                    "ADB & Developer Options Relocked",
                    "Your ADB window has expired. USB & Wireless Debugging are now locked.",
                    1006
                )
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
        if (!isDaylightWindow()) return "Daylight window ended (after 6:00 PM). Extension denied."
        val newLockAt = activeUntil + (60 * 60 * 1000L)
        prefs(appCtx).edit().putLong("adb_active_until", newLockAt).commit()
        scheduleAdbRelockRunnable(appCtx, newLockAt) {}
        return "ADB extended by 1 additional hour."
    }

    fun lockAdbImmediately(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        adbCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        adbCountdownRunnable = null
        adbWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        adbWindowRunnable = null

        val dpm = dpm(ctx)
        val admin = admin(ctx)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, listOf(ctx.packageName)) } catch (_: Exception) {}
        }
        prefs(ctx).edit()
            .putBoolean("adb_manually_sealed", true)
            .putLong("adb_active_until", 0L)
            .putLong("adb_ready_at", 0L)
            .putInt("adb_countdown_hours", 0)
            .commit()
        return "ADB, Developer Options & Force-Stop are now LOCKED."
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

    // --- 8B. OPTIONAL MULTI-USER, SYSTEM CLONER & PRIVATE SPACE LOCK (6H/12H -> 1-HOUR DAYLIGHT WINDOW) ---
    fun isMultiUserLocked(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        return try {
            val dpmFlag = dpm(ctx).getUserRestrictions(admin(ctx)).getBoolean(UserManager.DISALLOW_ADD_USER, false)
            val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
            dpmFlag || um.hasUserRestriction(UserManager.DISALLOW_ADD_USER)
        } catch (_: Exception) {
            false
        }
    }

    fun lockMultiUserAndClonerNow(ctx: Context): String {
        if (!isDeviceOwner(ctx)) return "Requires Device Owner mode."
        multiUserCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        multiUserCountdownRunnable = null
        multiUserWindowRunnable?.let { timerHandler.removeCallbacks(it) }
        multiUserWindowRunnable = null

        val dpm = dpm(ctx)
        val admin = admin(ctx)
        try { dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER) } catch (_: Exception) {}
        try { dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_MANAGED_PROFILE) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 35) {
            try { dpm.addUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}
        }
        prefs(ctx).edit()
            .putLong("multi_user_ready_at", 0L)
            .putLong("multi_user_active_until", 0L)
            .putInt("multi_user_countdown_hours", 0)
            .commit()
        return "Multiple Users, Guest Mode, System Cloner & Private Space are now LOCKED."
    }

    fun startMultiUserUnlockCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val readyAt = System.currentTimeMillis() + (hours * 3600 * 1000L)
        prefs(appCtx).edit()
            .putLong("multi_user_ready_at", readyAt)
            .putInt("multi_user_countdown_hours", hours)
            .commit()

        multiUserCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val savedReady = prefs(appCtx).getLong("multi_user_ready_at", 0L)
            if (savedReady == readyAt && System.currentTimeMillis() >= savedReady) {
                sendTimerNotification(
                    appCtx,
                    "Multi-User / Cloner Unlock Ready",
                    "Your $hours-hour countdown finished. Activate your 1-hour window during Daylight (7 AM - 6 PM).",
                    1013
                )
                onUpdate()
            }
        }
        multiUserCountdownRunnable = runnable
        timerHandler.postDelayed(runnable, hours * 3600 * 1000L + 1000L)
        onUpdate()
    }

    fun cancelMultiUserCountdown(ctx: Context): String {
        multiUserCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        multiUserCountdownRunnable = null
        prefs(ctx).edit()
            .putLong("multi_user_ready_at", 0L)
            .putInt("multi_user_countdown_hours", 0)
            .commit()
        return "Multi-User unlock countdown cancelled. Vault remains locked."
    }

    fun unlockMultiUserNow(ctx: Context, onUpdate: () -> Unit = {}): String {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return "Requires Device Owner mode."
        val readyAt = prefs(appCtx).getLong("multi_user_ready_at", 0L)
        val now = System.currentTimeMillis()
        if (readyAt == 0L || now < readyAt) return "Countdown not finished yet."
        if (!isDaylightWindow()) return "Blocked: Can only be unlocked in Daylight (7:00 AM - 6:00 PM)."

        multiUserCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        multiUserCountdownRunnable = null
        multiUserWindowRunnable?.let { timerHandler.removeCallbacks(it) }

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_USER) } catch (_: Exception) {}
        try { dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_MANAGED_PROFILE) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 35) {
            try { dpm.clearUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}
        }

        val lockAt = now + (60 * 60 * 1000L)
        prefs(appCtx).edit()
            .putLong("multi_user_ready_at", 0L)
            .putLong("multi_user_active_until", lockAt)
            .putInt("multi_user_countdown_hours", 0)
            .commit()

        val runnable = Runnable {
            val savedUntil = prefs(appCtx).getLong("multi_user_active_until", 0L)
            if (savedUntil == lockAt && System.currentTimeMillis() >= savedUntil) {
                checkAndRelockMultiUser(appCtx)
                sendTimerNotification(
                    appCtx,
                    "Multi-User & System Cloner Relocked",
                    "Your 1-hour Multi-User unlock window expired. Secondary spaces are locked again.",
                    1014
                )
                onUpdate()
            }
        }
        multiUserWindowRunnable = runnable
        timerHandler.postDelayed(runnable, 60 * 60 * 1000L + 1000L)
        onUpdate()
        return "Multi-User & System Cloner unlocked for 1 Hour!"
    }

    fun checkAndRelockMultiUser(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        val activeUntil = prefs(ctx).getLong("multi_user_active_until", 0L)
        if (activeUntil > 0L && System.currentTimeMillis() >= activeUntil) {
            lockMultiUserAndClonerNow(ctx)
        }
    }

    // --- 8C. IN-APP REMOVE DEVICE OWNER (6H / 12H DAYLIGHT COOLDOWN, ZERO FACTORY RESET) ---
    fun startRemoveDeviceOwnerCountdown(ctx: Context, hours: Int, onUpdate: () -> Unit) {
        val appCtx = ctx.applicationContext
        val readyAt = System.currentTimeMillis() + (hours * 3600 * 1000L)
        prefs(appCtx).edit()
            .putLong("remove_do_ready_at", readyAt)
            .putInt("remove_do_countdown_hours", hours)
            .commit()

        removeDoCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val savedReady = prefs(appCtx).getLong("remove_do_ready_at", 0L)
            if (savedReady == readyAt && System.currentTimeMillis() >= savedReady) {
                sendTimerNotification(
                    appCtx,
                    "Device Owner Removal Ready",
                    "Your $hours-hour countdown finished. Open LockSight between 7 AM and 6 PM to remove Device Owner.",
                    1015
                )
                onUpdate()
            }
        }
        removeDoCountdownRunnable = runnable
        timerHandler.postDelayed(runnable, hours * 3600 * 1000L + 1000L)
        onUpdate()
    }

    fun cancelRemoveDeviceOwnerCountdown(ctx: Context): String {
        removeDoCountdownRunnable?.let { timerHandler.removeCallbacks(it) }
        removeDoCountdownRunnable = null
        prefs(ctx).edit()
            .putLong("remove_do_ready_at", 0L)
            .putInt("remove_do_countdown_hours", 0)
            .commit()
        return "Device Owner removal countdown cancelled."
    }

    fun canRelinquishDeviceOwnerNow(ctx: Context): Boolean {
        if (!isDeviceOwner(ctx)) return false
        if (!isSystemSealed(ctx)) return true
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val removeReady = p.getLong("remove_do_ready_at", 0L) in 1..now
        val adbWindowOpen = p.getLong("adb_active_until", 0L) > now
        return isDaylightWindow() && (removeReady || adbWindowOpen)
    }

    @Suppress("DEPRECATION")
    fun relinquishDeviceOwnerCleanly(ctx: Context): Pair<Boolean, String> {
        val appCtx = ctx.applicationContext
        if (!isDeviceOwner(appCtx)) return false to "LockSight is not currently Device Owner."
        if (!canRelinquishDeviceOwnerNow(appCtx)) {
            return false to "Locked: Complete the 6h/12h countdown and confirm during Daylight (7 AM - 6 PM)."
        }

        val dpm = dpm(appCtx)
        val admin = admin(appCtx)
        val p = prefs(appCtx)

        // 1. Cancel all active timers, alarms & DPI VPN
        cancelSafePayAlarms(appCtx)
        listOf(
            adBypassRunnable, aiCooldownRunnable, fullVpnCountdownRunnable, fullVpnWindowRunnable,
            adbCountdownRunnable, adbWindowRunnable, multiUserCountdownRunnable,
            multiUserWindowRunnable, removeDoCountdownRunnable
        ).forEach { r -> r?.let { timerHandler.removeCallbacks(it) } }
        setAlwaysOnDpiVpn(appCtx, false)
        try { appCtx.startService(Intent(appCtx, LocalPacketVpnService::class.java).putExtra("mode", "STOP")) } catch (_: Exception) {}

        // 2. Unsuspend every app ever paused by Safe Pay or Creative VPN
        try {
            val savedPay = p.getStringSet("suspended_safe_pay_pkgs", emptySet()) ?: emptySet()
            val savedVpn = p.getStringSet("suspended_creative_vpn_pkgs", emptySet()) ?: emptySet()
            val allToRestore = (
                    savedPay + savedVpn +
                            getAllRiskyAppsForPaymentSuspension(appCtx).toSet() +
                            getAllRiskyAppsForVpnSuspension(appCtx).toSet()
                    ).toTypedArray()
            if (allToRestore.isNotEmpty()) {
                dpm.setPackagesSuspended(admin, allToRestore, false)
            }
        } catch (_: Exception) {}

        // 3. Clear managed browser URLBlocklist policies (Chrome, Edge, Brave, etc.)
        val allBrowsers = (KNOWN_MANAGED_BROWSER_PKGS + getCachedBrowserPackages(appCtx)).toSet()
        for (pkg in allBrowsers) {
            try { dpm.setApplicationRestrictions(admin, pkg, Bundle()) } catch (_: Exception) {}
        }

        // 4. Clear LockTask, Force-Stop lock & Uninstall lock
        try { dpm.setLockTaskPackages(admin, emptyArray()) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { dpm.setUserControlDisabledPackages(admin, emptyList()) } catch (_: Exception) {}
        }
        try { dpm.setUninstallBlocked(admin, appCtx.packageName, false) } catch (_: Exception) {}

        // 5. Clear ALL OS user restrictions
        val restrictionsToClear = listOf(
            UserManager.DISALLOW_CONFIG_PRIVATE_DNS,
            UserManager.DISALLOW_CONFIG_VPN,
            UserManager.DISALLOW_DEBUGGING_FEATURES,
            UserManager.DISALLOW_ADD_USER,
            UserManager.DISALLOW_ADD_MANAGED_PROFILE,
            UserManager.DISALLOW_INSTALL_APPS,
            UserManager.DISALLOW_BLUETOOTH_SHARING
        )
        for (r in restrictionsToClear) {
            try { dpm.clearUserRestriction(admin, r) } catch (_: Exception) {}
        }
        if (Build.VERSION.SDK_INT >= 34) {
            try { dpm.clearUserRestriction(admin, "no_add_clone_profile") } catch (_: Exception) {}
        }
        if (Build.VERSION.SDK_INT >= 35) {
            try { dpm.clearUserRestriction(admin, "no_add_private_profile") } catch (_: Exception) {}
        }

        // 6. Reset Private DNS to Automatic & restore consumer defaults
        try {
            dpm.setGlobalSetting(admin, "private_dns_mode", "opportunistic")
            dpm.setGlobalSetting(admin, "private_dns_specifier", "")
        } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try { dpm.setBackupServiceEnabled(admin, true) } catch (_: Exception) {}
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try { dpm.setOrganizationName(admin, null) } catch (_: Exception) {}
        }

        // 7. Reset saved seal/timer flags so Accessibility self-heal stays off
        p.edit()
            .putBoolean("system_sealed", false)
            .putBoolean("acc2_sealed", false)
            .putBoolean("safe_payment_mode_active", false)
            .putBoolean("creative_vpn_active", false)
            .putLong("gplinks_bypass_until", 0L)
            .putLong("full_vpn_ready_at", 0L)
            .putLong("full_vpn_active_until", 0L)
            .putLong("adb_ready_at", 0L)
            .putLong("adb_active_until", 0L)
            .putLong("multi_user_ready_at", 0L)
            .putLong("multi_user_active_until", 0L)
            .putLong("remove_do_ready_at", 0L)
            .putInt("remove_do_countdown_hours", 0)
            .remove("suspended_safe_pay_pkgs")
            .remove("suspended_creative_vpn_pkgs")
            .commit()

        // 8. Relinquish Device Owner cleanly (NEVER call removeActiveAdmin() on signed builds!)
        return try {
            dpm.clearDeviceOwnerApp(appCtx.packageName)
            LockSightAccessibilityService.requestSelfDisableForPaymentMode()
            true to "Device Owner removed and all system restrictions cleared! You can now uninstall LockSight normally."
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
            val current = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            val updated = if (current.isEmpty()) myService else if (!current.contains(myService)) "$current:$myService" else current
            dpm.setSecureSetting(admin, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            dpm.setSecureSetting(admin, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        } catch (_: Exception) {}
    }

    fun enforceAccessibilityWatchdog(ctx: Context) {}

    fun suspendAppTemporarily(ctx: Context, targetPkg: String, minutes: Int = 5) {
        if (!isDeviceOwner(ctx) || targetPkg == ctx.packageName || targetPkg == "com.android.settings") return
        val dpm = dpm(ctx)
        val admin = admin(ctx)
        dpm.setPackagesSuspended(admin, arrayOf(targetPkg), true)
        timerHandler.postDelayed({
            dpm.setPackagesSuspended(admin, arrayOf(targetPkg), false)
        }, minutes * 60 * 1000L)
    }

    // --- 10. INTELLIGENT DYNAMIC CATEGORY DETECTORS & APP CACHES ---
    fun refreshCachedBrowsers(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            // 1. Official Android browser category (excludes Image Toolbox, Flash.co, Seal, etc.)
            val appBrowserIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_APP_BROWSER)
            }
            val officialBrowsers = pm.queryIntentActivities(appBrowserIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .toSet()

            // 2. Fallback: must handle http + https + text/html (real web browsers only)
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
                    !nonBrowserCat &&
                            !lower.contains("imageresizer") &&
                            !lower.contains("termux") &&
                            !lower.contains("flashmonk") &&
                            !lower.contains("mediainfo")
                } catch (_: Exception) {
                    false
                }
            }.toSet()

            val combined = officialBrowsers + fallbackBrowsers
            cachedBrowsers = combined
            combined
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Dynamically detects ALL dedicated offline video players (VLC, Just Player, MX, MPV, Nova, etc.)
     * while automatically excluding audio players (Poweramp, Musicolet), image tools (Image Toolbox),
     * metadata inspectors (MediaInfo), and wildcard tools (Termux).
     */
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

            // Apps that handle text/plain (Termux, file managers, code editors) or image/jpeg (Image Toolbox, MediaInfo, Galleries)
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
                if (pkg == ctx.packageName ||
                    browsers.contains(pkg) ||
                    textHandlers.contains(pkg) ||
                    imageHandlers.contains(pkg) ||
                    safeKeepTokens.any { lower.contains(it) }
                ) {
                    return@filter false
                }

                // Exclude official Android Audio, Image, Game, Productivity, Maps, News, and Social categories
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val cat = pm.getApplicationInfo(pkg, 0).category
                        if (cat == ApplicationInfo.CATEGORY_AUDIO ||
                            cat == ApplicationInfo.CATEGORY_IMAGE ||
                            cat == ApplicationInfo.CATEGORY_GAME ||
                            cat == ApplicationInfo.CATEGORY_PRODUCTIVITY ||
                            cat == ApplicationInfo.CATEGORY_MAPS ||
                            cat == ApplicationInfo.CATEGORY_NEWS ||
                            cat == ApplicationInfo.CATEGORY_SOCIAL
                        ) {
                            return@filter false
                        }
                    }
                } catch (_: Exception) {}

                true
            }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    /** Dynamically detects ALL installed torrent apps without catching wildcard file/image tools like Image Toolbox. */
    fun getDynamicTorrentClients(ctx: Context): Set<String> {
        return try {
            val pm = ctx.packageManager
            // 1. Every real Android torrent client declares magnet: links (file/image tools never do)
            val magnetIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567")
            )
            val magnetApps = pm.queryIntentActivities(magnetIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .toSet()

            // 2. For .torrent files, strip out generic wildcard apps that also handle text/plain or image/jpeg
            val torrentFileIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse("file:///test.torrent"), "application/x-bittorrent")
            }
            val torrentFileApps = pm.queryIntentActivities(torrentFileIntent, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName }
                .toSet()

            val imageOrTextHandlers = (
                    pm.queryIntentActivities(
                        Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.jpg"), "image/jpeg"),
                        PackageManager.MATCH_ALL
                    ) + pm.queryIntentActivities(
                        Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///test.txt"), "text/plain"),
                        PackageManager.MATCH_ALL
                    )
                    ).map { it.activityInfo.packageName }.toSet()

            val safeTokens = listOf(
                "imageresizer", "toolbox", "termux", "files", "filemanager", "documentsui",
                "zarchiver", "gallery", "photos", "music", "audio", "poweramp", "musicolet", "mediainfo"
            )

            val verifiedTorrentFiles = torrentFileApps.filter { pkg ->
                val lower = pkg.lowercase()
                if (pkg == ctx.packageName ||
                    imageOrTextHandlers.contains(pkg) ||
                    safeTokens.any { lower.contains(it) }
                ) {
                    return@filter false
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val cat = pm.getApplicationInfo(pkg, 0).category
                        if (cat == ApplicationInfo.CATEGORY_IMAGE ||
                            cat == ApplicationInfo.CATEGORY_AUDIO ||
                            cat == ApplicationInfo.CATEGORY_GAME ||
                            cat == ApplicationInfo.CATEGORY_PRODUCTIVITY ||
                            cat == ApplicationInfo.CATEGORY_MAPS ||
                            cat == ApplicationInfo.CATEGORY_NEWS
                        ) {
                            return@filter false
                        }
                    }
                } catch (_: Exception) {}
                true
            }.toSet()

            (magnetApps + verifiedTorrentFiles) - ctx.packageName
        } catch (_: Exception) {
            emptySet()
        }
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
            } catch (_: Exception) {}
        }.start()
    }

    fun getEligibleAppsFastAsync(
        ctx: Context,
        isGames: Boolean,
        onReady: (List<Pair<String, String>>) -> Unit
    ) {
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
            val fresh = if (isGames) {
                getEligibleGameApps(ctx.applicationContext).also { cachedEligibleGames = it }
            } else {
                getEligibleBankingApps(ctx.applicationContext).also { cachedEligibleBanks = it }
            }
            timerHandler.post { onReady(fresh) }
        }.start()
    }

    private fun isForbiddenMediaOrSocialApp(ctx: Context, pkg: String): Boolean {
        if (getCachedBrowserPackages(ctx).contains(pkg)) return true
        val forbiddenKeywords = listOf(
            "browser", "opera", "chrome", "firefox", "brave", "ucmobile", "tor", "webview",
            "telegram", "reddit", "twitter", "instagram", "tiktok", "discord", "facebook", "whatsapp",
            "vlc", "mxtech", "video", "player", "torrent", "torrdroid", "flud",
            "moviebox", "hdobox", "beetv", "teatv", "gallery", "photos", "youtube", "netflix"
        )
        val lower = pkg.lowercase()
        return forbiddenKeywords.any { lower.contains(it) }
    }

    fun getEligibleGameApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val installed = pm.getInstalledApplications(0)
        val gameAndEmulatorKeywords = listOf(
            "dominations", "bgmi", "pubg", "tencent", "krafton", "activision", "supercell",
            "garena", "riot", "mihoyo", "hoyoverse", "epicgames", "roblox", "minecraft", "ea.",
            "ubisoft", "gameloft", "zynga", "miniclip", "playrix", "niantic", "rockstargames",
            "citron", "azahar", "suyu", "sudachi", "yuzu", "skyline", "dolphin", "cemu",
            "aps3e", "armsx3", "rpcs", "eden", "gamehub", "gamenative", "winlator", "mobox",
            "micewine", "ppsspp", "aethersx2", "nethersx2", "duckstation", "vita3k", "melonds",
            "drastic", "lemuroid", "retroarch", "moonlight", "artemis", "parsec", "steam",
            "xbox", "playstation", "geforcenow", "emulator", "game"
        )
        return installed
            .filter { info ->
                val pkg = info.packageName
                val lower = pkg.lowercase()
                val labelLower = pm.getApplicationLabel(info).toString().lowercase()
                val isSystemApp = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                @Suppress("DEPRECATION")
                val isFlaggedGame = info.category == ApplicationInfo.CATEGORY_GAME ||
                        (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                !isForbiddenMediaOrSocialApp(ctx, pkg) &&
                        !isSystemApp &&
                        (isFlaggedGame || gameAndEmulatorKeywords.any { lower.contains(it) || labelLower.contains(it) })
            }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }
    }

    fun getEligibleBankingApps(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val installed = pm.getInstalledApplications(0)
        val verifiedBanksAndFintech = setOf(
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
            "in.org.npci.upiapp", "com.dreamplug.androidapp", "com.mobikwik_new",
            "money.super.payments", "com.coupl.app", "indwin.c3.shareapp",
            "org.altruist.BajajExperia", "com.bajajfinservmarkets.app", "com.freecharge.android",
            "com.naviapp", "com.fampay.in", "money.jupiter", "com.epifi.paisa",
            "com.myairtelapp", "com.jio.myjio", "in.amazon.mShop.android.shopping",
            "com.indusind.indusmobile", "com.sbi.lotusintouch", "com.csam.icici.bank.imobile",
            "com.axis.mobile", "com.snapwork.hdfc", "com.canarabank.mobility",
            "com.msf.kbank.mobile", "com.idfcfirstbank.optimus", "com.fedmobile",
            "com.rblbank.mobank", "com.bob.bobworld", "com.Version1",
            "com.paypal.android.p2pmobile"
        )
        val financeAndDocKeywords = listOf(
            "bank", "upi", "paisa", "phonepe", "paytm", "indusmobile", "bhim", "yono", "imobile",
            "cred", "dreamplug", "mobikwik", "super.payments", "supermoney", "coupl", "slice", "bajaj",
            "kotak", "hdfc", "icici", "axis", "canara", "sbi", "idfc", "federal", "yesbank", "rbl",
            "freecharge", "navi", "fampay", "jupiter", "fi.money", "finserv", "finance", "wallet",
            "credit", "loan", "money", "zerodha", "kite", "groww", "upstox", "angel", "dhan", "coin",
            "revolut", "wise", "monzo", "chase", "venmo", "cashapp", "paypal",
            "digilocker", "aadhaar", "maadhaar", "umang", "incometax", "parivahan",
            "notion", "obsidian", "keep", "docs", "word", "excel", "acrobat", "scanner"
        )
        return installed
            .filter { info ->
                val pkg = info.packageName
                val lower = pkg.lowercase()
                val labelLower = pm.getApplicationLabel(info).toString().lowercase()
                !isForbiddenMediaOrSocialApp(ctx, pkg) &&
                        info.category != ApplicationInfo.CATEGORY_GAME &&
                        (verifiedBanksAndFintech.contains(pkg) ||
                                financeAndDocKeywords.any { lower.contains(it) || labelLower.contains(it) })
            }
            .map { pm.getApplicationLabel(it).toString() to it.packageName }
            .sortedBy { it.first.lowercase() }
    }

    fun enableZenLockTaskPermission(ctx: Context) {
        if (!isDeviceOwner(ctx)) return
        try {
            val dpm = dpm(ctx)
            val admin = admin(ctx)
            dpm.setLockTaskPackages(admin, arrayOf(ctx.packageName, "com.android.dialer", "com.google.android.dialer"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
        } catch (_: Exception) {}
    }
}