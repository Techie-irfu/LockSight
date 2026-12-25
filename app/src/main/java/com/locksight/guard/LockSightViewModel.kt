package com.locksight.guard

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

enum class MainTab { HOME, SHIELD, VAULTS, ZEN }
enum class SubScreen { NONE, ONBOARDING, CHECKLIST, FEATURES, ABOUT, ARCADE }

data class SpiritualReminder(
    val tradition: String,
    val categoryBadge: String,
    val title: String,
    val arabicOrOriginal: String,
    val quote: String,
    val source: String,
    val actionStep: String,
    val tags: List<String>
)

data class UpdateDialogData(
    val installedVersion: String,
    val latestVersion: String,
    val isNewer: Boolean,
    val highlights: List<String>,
    val fixes: List<String>,
    val htmlUrl: String,
    val directApkUrl: String
)

data class LockSightUiState(
    val currentTab: MainTab = MainTab.HOME,
    val subScreen: SubScreen = SubScreen.NONE,
    val onboardingStartStep: Int = 0,
    val activeArcadeGame: String? = null,
    val pendingScrollTarget: String? = null,
    val showSafePayOverlay: Boolean = false,
    val zenSubTab: Int = 0,
    val tickCounter: Long = 0L,

    // Protection status (8 core layers)
    val isOwner: Boolean = false,
    val isSealed: Boolean = false,
    val isAcc2Sealed: Boolean = false,
    val isDnsLocked: Boolean = false,
    val isVpnLocked: Boolean = false,
    val isAdbLocked: Boolean = false,
    val isMultiUserLocked: Boolean = false,
    val isAccEnabled: Boolean = false,
    val isUninstallBlocked: Boolean = false,
    val hasNotifPerm: Boolean = false,
    val isBgUnrestricted: Boolean = false,
    val hasWriteSecure: Boolean = false,
    val hasUsageStats: Boolean = false,
    val isShizukuReady: Boolean = false,
    val completedLayers: Int = 0,

    // DNS & Bypass
    val rotationLabel: String = "Single Account (Full Month)",
    val liveDnsEndpoint: String = "System Default (Not Sealed)",
    val adBypassRemMin: Long = 0L,
    val isAdBypassActive: Boolean = false,
    val selectedBypassMin: Int = 10,

    // Aegis AI & Domains
    val aiLevel: Int = 1,
    val aiTelemetry: String = "Aegis Vision Standby",
    val privateWindowShield: Boolean = true,
    val escalatingSuspend: Boolean = true,
    val excludedGamesCount: Int = 0,
    val excludedBanksCount: Int = 0,
    val builtInRulesCount: Int = 0,
    val customDomainsCount: Int = 0,
    val customKeywordsCount: Int = 0,
    val safeWhitelistCount: Int = 0,
    val appliedBrowsersCount: Int = 0,

    // Safe Pay & DPI & Creative VPN
    val isAutoSafePayEnabled: Boolean = true,
    val autoSafePayCount: Int = 0,
    val isSafePayActive: Boolean = false,
    val safePayRemSec: Long = 0L,
    val safePayCooldownSec: Long = 0L,
    val isDpiActive: Boolean = false,
    val isCreativeVpnActive: Boolean = false,

    // Vaults, Network Time & Timers
    val isDaylight: Boolean = true,
    val networkTimeVerified: Boolean = false,
    val clockTampered: Boolean = false,
    val vpnReadyRemMs: Long = 0L,
    val vpnReadyNow: Boolean = false,
    val vpnActiveRemMin: Long = 0L,
    val vpnCountdownHours: Int = 6,

    val multiReadyRemMs: Long = 0L,
    val multiReadyNow: Boolean = false,
    val multiActiveRemMin: Long = 0L,
    val multiCountdownHours: Int = 6,

    val adbReadyRemMs: Long = 0L,
    val adbReadyNow: Boolean = false,
    val adbActiveRemMin: Long = 0L,
    val adbCountdownHours: Int = 6,

    val removeDoPreferredHours: Int = 48,
    val removeDoRemMs: Long = 0L,
    val removeDoReadyNow: Boolean = false,
    val canRemoveDoNow: Boolean = false,

    // Focus Mode & Ironclad Lock
    val blockYtShorts: Boolean = false,
    val blockIgReels: Boolean = false,
    val focusAppsCount: Int = 0,
    val ironcladRemMs: Long = 0L,
    val hasActiveToggleCooldown: Boolean = false,

    // Zen, Streak, Faith, Daily Push & Language
    val cleanDays: Long = 0L,
    val cleanHours: Long = 0L,
    val cleanMins: Long = 0L,
    val selectedFaith: String = "Universal",
    val selectedLangCode: String = "system",
    val dailyPushEnabled: Boolean = true,
    val todayCompletedHabits: Set<String> = emptySet(),
    val allReminders: List<SpiritualReminder> = emptyList(),

    // Dev Logger (Rotation-safe)
    val devDiagUnlocked: Boolean = false,
    val devDiagCapturing: Boolean = false,
    val devDiagRemSec: Int = 0,
    val devDiagLines: Int = 0,

    // Modals, Shizuku & User 999 Cleaner
    val updateDialog: UpdateDialogData? = null,
    val checkingUpdates: Boolean = false,
    val shizukuStatusText: String = "",
    val shizukuBusy: Boolean = false,
    val shizukuExtraUsersDetected: String? = null,
    val shizukuCleaningUsers: Boolean = false
)

class LockSightViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(LockSightUiState())
    val state: StateFlow<LockSightUiState> = _state.asStateFlow()

    val offlineReminders = listOf(
        SpiritualReminder(
            "Islamic",
            "QURANIC COMMAND • SURAH AN-NUR",
            "Guarding the Gaze & Sweetness of Iman",
            "قُل لِّلْمُؤْمِنِينَ يَغُضُّوا مِنْ أَبْصَارِهِمْ وَيَحْفَظُوا فُرُوجَهُمْ ۚ ذَٰلِكَ أَزْكَىٰ لَهُمْ",
            "\"Tell the believing men to lower their gaze and guard their chastity. That is purer for them. Indeed, Allah is All-Aware of what they do.\"",
            "Surah An-Nur (24:30)",
            "Iman Action: Whoever lowers his gaze for Allah receives a light and sweetness of faith directly in his heart.",
            listOf("Hifz al-Basar", "Sweetness of Iman", "Purity")
        ),
        SpiritualReminder(
            "Islamic",
            "TAQWA IN SOLITUDE • SURAH AL-ALAQ",
            "When the Door Is Locked & the Room Is Dark",
            "أَلَمْ يَعْلَم بِأَنَّ اللَّهَ يَرَىٰ",
            "\"Does he not know that Allah sees?\"",
            "Surah Al-Alaq (96:14) & Sunan Ibn Majah (4245)",
            "Iman Action: Beware of sins committed alone with your phone. Make Allah more honored in your sight than any human being.",
            listOf("Muraqabah", "Secret Deeds", "Taqwa")
        ),
        SpiritualReminder(
            "Islamic",
            "PROPHETIC PROMISE • DIVINE COMPENSATION",
            "The Guarantee of Replacement (Al-'Iwad)",
            "إِنَّكَ لَنْ تَدَعَ شَيْئًا لِلَّهِ عَزَّ وَجَلَّ إِلَّا بَدَّلَكَ اللَّهُ بِهِ مَا هُوَ خَيْرٌ لَكَ مِنْهُ",
            "\"You will never leave anything for the sake of Allah Almighty, except that Allah will replace it with something far better for you.\"",
            "Musnad Ahmad (23074 - Sahih)",
            "Iman Action: Every urge you walk away from is recorded as a real victory and replaced with barakah and peace.",
            listOf("Sabr", "Barakah", "Clarity")
        ),
        SpiritualReminder(
            "Islamic",
            "MEDICINE OF THE HEART",
            "Breaking the Chain at the First Thought",
            "الخطرات مبدأ الآفات، فمن ملك خاطره ملك زمام نفسه",
            "\"The gaze generates a thought, the thought generates a desire, and the desire becomes an action. Stopping the first fleeting thought is easy; stopping it after it takes root is like moving a mountain.\"",
            "Imam Ibn al-Qayyim - Al-Jawab al-Kafi",
            "Iman Action: Never negotiate with the first urge. Put the phone down and stand up in the first five seconds.",
            listOf("Tazkiyah", "First 5 Seconds", "Self-Control")
        ),
        SpiritualReminder(
            "Hindu",
            "BHAGAVAD GITA • SANKHYA YOGA",
            "Mastering the Restless Senses (Indriya-Jaya)",
            "इन्द्रियाणां हि चरतां यन्मनोऽनुविधीयते । तदस्य हरति प्रज्ञां वायुर्नावमिवम्भसि ॥",
            "\"As a strong wind sweeps away a boat on water, even one roaming sense on which the mind focuses can carry away a person's intelligence.\"",
            "Bhagavad Gita (2.67)",
            "Dharma Action: Step away from the screen for 3 minutes. When the senses are steady, Buddhi becomes unshakable.",
            listOf("Indriya-Jaya", "Buddhi", "Self-Mastery")
        ),
        SpiritualReminder(
            "Hindu",
            "BHAGAVAD GITA • KARMA YOGA",
            "Conquering the Insatiable Fire of Lust",
            "एवं बुद्धेः परं बुद्ध्वा संस्तभ्यात्मानमात्मना । जहि शत्रुं महाबाहो कामरूपं दुरासदम् ॥",
            "\"Knowing yourself to be above the material senses, steady the mind with deliberate intelligence and conquer this insatiable enemy known as lust.\"",
            "Bhagavad Gita (3.43)",
            "Dharma Action: Feeding desire never ends it; it is like pouring ghee onto fire. Starve the urge and reclaim your inner Ojas.",
            listOf("Ojas", "Brahmacharya", "Discipline")
        ),
        SpiritualReminder(
            "Christian",
            "BOOK OF JOB & MATTHEW",
            "A Sacred Covenant With the Eyes",
            "Job 31:1 • Matthew 5:8",
            "\"I have made a covenant with my eyes; how then could I gaze with lust? Blessed are the pure in heart, for they shall see God.\"",
            "Job 31:1 & Matthew 5:8",
            "Grace Action: Guard the gateway of your sight for the next 10 minutes, and calm will return to your spirit.",
            listOf("Covenant", "Pure Heart", "Light")
        ),
        SpiritualReminder(
            "Christian",
            "FIRST CORINTHIANS",
            "Taking the Way of Escape",
            "1 Corinthians 10:13",
            "\"God is faithful; He will not let you be tempted beyond what you can bear. When you are tempted, He will also provide a way out so that you can endure it.\"",
            "1 Corinthians 10:13",
            "Grace Action: This shield is your way out right now. Open Zen Sanctuary for 5 minutes and walk away victorious.",
            listOf("Endurance", "Way of Escape", "Strength")
        ),
        SpiritualReminder(
            "Universal",
            "BEHAVIORAL NEUROSCIENCE",
            "The 8-Minute Dopamine Spike",
            "PREFRONTAL CORTEX OVERRIDE",
            "\"A compulsive urge is a temporary neurochemical surge in the midbrain. It cannot sustain peak intensity for more than 8 to 10 minutes unless you feed it new visual triggers.\"",
            "Neurobiology of Habit & Dopamine Regulation",
            "Action Protocol: Every time you ride out an urge without acting on it, you physically weaken the addiction pathway.",
            listOf("Neuroplasticity", "Dopamine Reset", "Focus")
        ),
        SpiritualReminder(
            "Universal",
            "STOIC PHILOSOPHY • SELF-COMMAND",
            "Sovereignty Over Your Own Mind",
            "ΑΥΤΑΡΚΕΙΑ • SELF-MASTERY",
            "\"No man is free who is not master of himself. Conquer your impulses in the first five seconds before they conquer your day.\"",
            "Epictetus - Discourses",
            "Action Protocol: Trade 5 minutes of artificial stimulation for 24 hours of real self-respect and sharp focus.",
            listOf("Stoicism", "Sovereignty", "Discipline")
        )
    )

    init {
        val ctx = application.applicationContext
        val prefs = PolicyController.prefs(ctx)
        if (prefs.getLong("clean_streak_start", 0L) == 0L) {
            prefs.edit().putLong("clean_streak_start", System.currentTimeMillis()).apply()
        }
        if (!prefs.getBoolean("onboarding_completed_v14", false)) {
            _state.update { it.copy(subScreen = SubScreen.ONBOARDING, onboardingStartStep = 0) }
        }
        refreshState()
        syncNetworkTime()
        startSmartTicker()
    }

    private fun startSmartTicker() {
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val s = _state.value
                val needsFastTick = s.devDiagCapturing ||
                        s.isSafePayActive ||
                        s.safePayCooldownSec > 0L ||
                        s.ironcladRemMs > 0L ||
                        s.hasActiveToggleCooldown
                val isThirtySecBoundary = (s.tickCounter % 30L) == 0L
                if (needsFastTick || isThirtySecBoundary) {
                    refreshState()
                } else {
                    _state.update { it.copy(tickCounter = it.tickCounter + 1L) }
                }
            }
        }
    }

    fun syncNetworkTime(onDone: ((Boolean) -> Unit)? = null) {
        PolicyController.syncTrustedNetworkTimeAsync(getApplication()) { ok ->
            refreshState()
            onDone?.invoke(ok)
        }
    }

    fun setDailyPushEnabled(enable: Boolean) {
        val ctx = getApplication<Application>()
        PolicyController.prefs(ctx).edit().putBoolean("daily_push_enabled", enable).commit()
        if (enable) DailyFeedWorker.scheduleDailyFeed(ctx)
        refreshState()
    }

    fun selectTab(tab: MainTab) {
        _state.update { it.copy(currentTab = tab, subScreen = SubScreen.NONE, activeArcadeGame = null) }
        refreshState()
    }

    fun navigateToCard(tab: MainTab, targetKey: String) {
        _state.update {
            it.copy(
                currentTab = tab,
                subScreen = SubScreen.NONE,
                activeArcadeGame = null,
                pendingScrollTarget = targetKey
            )
        }
        refreshState()
    }

    fun clearScrollTarget() {
        _state.update { it.copy(pendingScrollTarget = null) }
    }

    fun openDailyRemindersShortcut() {
        _state.update {
            it.copy(
                currentTab = MainTab.ZEN,
                zenSubTab = 1,
                subScreen = SubScreen.NONE,
                activeArcadeGame = null
            )
        }
        refreshState()
    }

    fun openSubScreen(screen: SubScreen) {
        _state.update { it.copy(subScreen = screen, activeArcadeGame = null) }
        refreshState()
    }

    fun openOnboardingAtStep(step: Int) {
        _state.update { it.copy(subScreen = SubScreen.ONBOARDING, onboardingStartStep = step) }
        refreshState()
    }

    fun closeSubScreen() {
        _state.update { it.copy(subScreen = SubScreen.NONE, activeArcadeGame = null) }
        refreshState()
    }

    fun setActiveArcadeGame(gameName: String?) {
        _state.update { it.copy(activeArcadeGame = gameName) }
    }

    fun openSafePayLauncherOverlay() {
        _state.update { it.copy(showSafePayOverlay = true) }
        refreshState()
    }

    fun dismissSafePayLauncherOverlay() {
        _state.update { it.copy(showSafePayOverlay = false) }
    }

    fun handleBackPress(): Boolean {
        val s = _state.value
        if (s.showSafePayOverlay) {
            dismissSafePayLauncherOverlay()
            return true
        }
        if (s.subScreen == SubScreen.ARCADE && s.activeArcadeGame != null) {
            setActiveArcadeGame(null)
            return true
        }
        if (s.subScreen != SubScreen.NONE && s.subScreen != SubScreen.ONBOARDING) {
            closeSubScreen()
            return true
        }
        if (s.subScreen == SubScreen.ONBOARDING) {
            completeOnboarding()
            return true
        }
        if (s.currentTab != MainTab.HOME) {
            selectTab(MainTab.HOME)
            return true
        }
        return false
    }

    fun selectZenSubTab(idx: Int) {
        _state.update { it.copy(zenSubTab = idx) }
    }

    fun completeOnboarding() {
        PolicyController.prefs(getApplication()).edit()
            .putBoolean("onboarding_completed_v14", true)
            .putBoolean("faith_chosen_once", true)
            .apply()
        _state.update { it.copy(subScreen = SubScreen.NONE, onboardingStartStep = 0) }
        refreshState()
    }

    fun toggleDevDiagUnlocked(): Boolean {
        val next = !_state.value.devDiagUnlocked
        _state.update { it.copy(devDiagUnlocked = next) }
        refreshState()
        return next
    }

    fun dismissUpdateDialog() {
        _state.update { it.copy(updateDialog = null) }
    }

    fun openLocalWhatsNewDialog() {
        val ctx = getApplication<Application>()
        val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.5.0" } catch (_: Exception) { "1.5.0" }
        _state.update {
            it.copy(
                updateDialog = UpdateDialogData(
                    installedVersion = ver,
                    latestVersion = ver,
                    isNewer = false,
                    highlights = listOf(
                        "Home Screen Widgets: 1-tap individual Safe Pay UPI launcher (zero UI flash) + Quick Controls widget.",
                        "1-Tap Hidden User 999 Cleaner built into Shizuku activation & Setup-LockSight.bat (fixes iQOO/Vivo/OnePlus leftover clone profiles).",
                        "Zero-Backend Daily Push Notifications synced automatically from GitHub daily_feed.json.",
                        "Free Internet Network Time Guard blocks manual clock-forwarding + reboot bypasses on long cooldowns.",
                        "Hardened DPC Vault: Lock Date & Time now uses 24h / 48h / 72h Daylight cooldowns, and Safe Mode Boot uses 12h / 24h / 48h Daylight cooldowns.",
                        "Upgraded Zen Focus Arcade with richer visuals, smoother gameplay, and combo feedback."
                    ),
                    fixes = listOf(
                        "Fixed GPay UPI PIN screen Accessibility flicker by whitelisting NPCI PIN pads, OEM secure keyboards, and launcherless payment overlays.",
                        "Fixed Emergency Call Dialer inside Zen Sanctuary Lockout across all Android brands.",
                        "Fixed BGMI showing inside Banking/Safe Pay pickers and fixed squished in-app LockSight logo.",
                        "Added browser-tab favicon on GitHub Pages and THIRD_PARTY_NOTICES.md for AGPL-3.0 / Apache-2.0 clarity."
                    ),
                    htmlUrl = "https://github.com/Techie-irfu/LockSight/releases/latest",
                    directApkUrl = "https://github.com/Techie-irfu/LockSight/releases/latest"
                )
            )
        }
    }

    fun checkForGithubUpdates(onToast: (String) -> Unit) {
        if (_state.value.checkingUpdates) return
        _state.update { it.copy(checkingUpdates = true) }
        onToast("Checking GitHub for updates...")

        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            try {
                val installedVer = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.5.0"
                val defaultUrl = "https://github.com/Techie-irfu/LockSight/releases/latest"
                var latestTag = ""
                var rawBody = ""
                var htmlUrl = defaultUrl
                var apkUrl = defaultUrl

                val conn = (URL("https://api.github.com/repos/Techie-irfu/LockSight/releases/latest")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "LockSight-Android/$installedVer")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val code = conn.responseCode
                if (code == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val json = JSONObject(body)
                    latestTag = json.optString("tag_name", "").trim()
                    rawBody = json.optString("body", "")
                    htmlUrl = json.optString("html_url", defaultUrl)
                    apkUrl = htmlUrl
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "").lowercase()
                            if (name.endsWith(".apk") && name.contains("arm64")) {
                                apkUrl = asset.optString("browser_download_url", htmlUrl)
                                break
                            }
                        }
                    }
                } else {
                    conn.disconnect()
                    val webConn = (URL(defaultUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "LockSight-Android/$installedVer")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    val loc = webConn.getHeaderField("Location") ?: ""
                    webConn.disconnect()
                    if (loc.contains("/releases/tag/")) {
                        latestTag = loc.substringAfter("/releases/tag/").substringBefore("?").trim()
                        htmlUrl = loc
                        apkUrl = "https://github.com/Techie-irfu/LockSight/releases/download/$latestTag/LockSight-$latestTag-arm64-v8a.apk"
                    } else {
                        _state.update { it.copy(checkingUpdates = false) }
                        onToast("Could not reach GitHub right now (Status $code).")
                        return@launch
                    }
                }

                val cleanLatest = latestTag.removePrefix("v").removePrefix("V")
                val isNewer = isVersionNewer(latestTag, installedVer)
                val (highlights, fixes) = parseReleaseNotesCleanly(rawBody)

                _state.update {
                    it.copy(
                        checkingUpdates = false,
                        updateDialog = UpdateDialogData(
                            installedVersion = installedVer,
                            latestVersion = cleanLatest.ifBlank { installedVer },
                            isNewer = isNewer,
                            highlights = highlights,
                            fixes = fixes,
                            htmlUrl = htmlUrl,
                            directApkUrl = apkUrl
                        )
                    )
                }
            } catch (_: Exception) {
                _state.update { it.copy(checkingUpdates = false) }
                onToast("Could not check for updates. Verify internet connection.")
            }
        }
    }

    private fun parseReleaseNotesCleanly(raw: String): Pair<List<String>, List<String>> {
        if (raw.isBlank()) return listOf("Open the GitHub release page to view full details.") to emptyList()
        val trimmed = raw.substringBefore("### Which File Should I Download")
            .substringBefore("### How to Update")
            .replace("**", "")
            .replace("`", "")

        val highlights = mutableListOf<String>()
        val fixes = mutableListOf<String>()
        var inFixes = false

        for (line in trimmed.lines()) {
            val l = line.trim()
            if (l.startsWith("#")) {
                if (l.contains("fix", ignoreCase = true) || l.contains("calibrat", ignoreCase = true)) inFixes = true
                continue
            }
            if (l.startsWith("- ") || l.startsWith("* ")) {
                val item = l.drop(2).trim()
                if (item.isNotBlank()) {
                    if (inFixes) fixes.add(item) else highlights.add(item)
                }
            }
        }
        if (highlights.isEmpty() && fixes.isEmpty()) highlights.add("Performance improvements and security updates.")
        return highlights to fixes
    }

    private fun isVersionNewer(latestTag: String, currentVer: String): Boolean {
        val latestParts = latestTag.removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
        val currentParts = currentVer.removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun runShizukuActivation(onDone: (String) -> Unit) {
        if (_state.value.shizukuBusy || _state.value.shizukuCleaningUsers) return
        _state.update {
            it.copy(
                shizukuBusy = true,
                shizukuExtraUsersDetected = null,
                shizukuStatusText = "Checking device users & starting Shizuku activation..."
            )
        }
        ShizukuHelper.runFullShizukuActivationAsync(
            ctx = getApplication(),
            onLog = { msg -> _state.update { it.copy(shizukuStatusText = msg) } },
            onComplete = { _, resultMsg ->
                if (resultMsg.startsWith("EXTRA_USERS:")) {
                    val found = resultMsg.removePrefix("EXTRA_USERS:")
                    val friendly = "Hidden clone profile detected ($found). Tap 'Remove Hidden User 999' below, then tap Activate again."
                    _state.update {
                        it.copy(
                            shizukuBusy = false,
                            shizukuExtraUsersDetected = found,
                            shizukuStatusText = friendly
                        )
                    }
                    refreshState()
                    onDone(friendly)
                } else {
                    _state.update {
                        it.copy(
                            shizukuBusy = false,
                            shizukuExtraUsersDetected = null,
                            shizukuStatusText = resultMsg
                        )
                    }
                    refreshState()
                    onDone(resultMsg)
                }
            }
        )
    }

    fun runShizukuRemoveExtraUsers(onDone: (String) -> Unit) {
        if (_state.value.shizukuCleaningUsers || _state.value.shizukuBusy) return
        _state.update { it.copy(shizukuCleaningUsers = true, shizukuStatusText = "Scanning for hidden Clone App containers (User 999)...") }
        ShizukuHelper.removeExtraUsersAsync(
            onLog = { msg -> _state.update { it.copy(shizukuStatusText = msg) } },
            onComplete = { ok, resultMsg ->
                _state.update {
                    it.copy(
                        shizukuCleaningUsers = false,
                        shizukuExtraUsersDetected = if (ok) null else it.shizukuExtraUsersDetected,
                        shizukuStatusText = resultMsg
                    )
                }
                refreshState()
                onDone(resultMsg)
            }
        )
    }

    fun refreshState() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshStateInternal()
        }
    }
    private fun refreshStateInternal() {
        val ctx = getApplication<Application>()
        val prefs = PolicyController.prefs(ctx)
        val now = System.currentTimeMillis()
        val trustedNow = PolicyController.getTrustedCurrentTimeMs(ctx)

        val isOwner = PolicyController.isDeviceOwner(ctx)
        val isSealed = PolicyController.isSystemSealed(ctx)
        val isAcc2Sealed = PolicyController.isAccount2Sealed(ctx)
        val isDnsLocked = PolicyController.isPrivateDnsLocked(ctx)
        val isVpnLocked = PolicyController.isVpnLocked(ctx)
        val isAdbLocked = PolicyController.isAdbLocked(ctx)
        val isMultiLocked = PolicyController.isMultiUserLocked(ctx)
        val isAccOn = PolicyController.isAccessibilityServiceEnabled(ctx)
        val isUninstall = PolicyController.isUninstallBlocked(ctx)
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val pmPower = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val isBgUnrestricted = pmPower.isIgnoringBatteryOptimizations(ctx.packageName)
        val hasCustomDns = PolicyController.isCustomDnsSaved(ctx)
        val hasUsageStats = PolicyController.hasUsageStatsPermission(ctx)

        val layers = listOf(
            isOwner,
            isAccOn,
            hasNotif,
            isBgUnrestricted,
            hasUsageStats,
            (hasCustomDns && isDnsLocked),
            isVpnLocked,
            (isSealed && isUninstall)
        ).count { it }

        val bypassUntil = prefs.getLong("gplinks_bypass_until", 0L)
        val adBypassActive = now < bypassUntil
        val adBypassRemMin = ((bypassUntil - now) / 60000L).coerceAtLeast(0L)

        val safePayActive = prefs.getBoolean("safe_payment_mode_active", false) ||
                prefs.getBoolean("auto_safe_pay_active", false)
        val safePayUntil = prefs.getLong("safe_pay_until", 0L)
        val safePayRemSec = if (safePayActive) ((safePayUntil - now) / 1000L).coerceAtLeast(0L) else 0L

        val vpnReadyAt = prefs.getLong("full_vpn_ready_at", 0L)
        val vpnActiveUntil = prefs.getLong("full_vpn_active_until", 0L)
        val multiReadyAt = prefs.getLong("multi_user_ready_at", 0L)
        val multiActiveUntil = prefs.getLong("multi_user_active_until", 0L)
        val adbReadyAt = prefs.getLong("adb_ready_at", 0L)
        val adbActiveUntil = prefs.getLong("adb_active_until", 0L)

        val removeDoRemMs = PolicyController.getRemoveDoRemainingMs(ctx)
        val removeDoReadyNow = prefs.getLong("remove_do_ready_at", 0L) > 0L && removeDoRemMs == 0L

        val cooldownKeys = listOf(
            "aegis_private_shield", "aegis_escalating_suspend",
            "focus_yt_shorts", "focus_ig_reels",
            "dpc_${UserManager.DISALLOW_CONFIG_DATE_TIME}",
            "dpc_${UserManager.DISALLOW_SAFE_BOOT}",
            "dpc_${UserManager.DISALLOW_FACTORY_RESET}",
            "dpc_${UserManager.DISALLOW_INSTALL_APPS}"
        )
        val anyToggleCd = cooldownKeys.any { PolicyController.isToggleCooldownRunning(ctx, it) }

        val streakStart = prefs.getLong("clean_streak_start", now)
        val elapsedMs = (now - streakStart).coerceAtLeast(0L)
        val cal = Calendar.getInstance()
        val todayKey = "muhasabah_${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"

        // Merge Cloud daily_feed.json entries with built-in offline library
        val cloudItems = PolicyController.getCloudDailyReminders(ctx)
        val combinedReminders = (cloudItems + offlineReminders).distinctBy { it.title.lowercase() }

        _state.update { old ->
            old.copy(
                tickCounter = old.tickCounter + 1L,
                isOwner = isOwner,
                isSealed = isSealed,
                isAcc2Sealed = isAcc2Sealed,
                isDnsLocked = isDnsLocked,
                isVpnLocked = isVpnLocked,
                isAdbLocked = isAdbLocked,
                isMultiUserLocked = isMultiLocked,
                isAccEnabled = isAccOn,
                isUninstallBlocked = isUninstall,
                hasNotifPerm = hasNotif,
                isBgUnrestricted = isBgUnrestricted,
                hasWriteSecure = PolicyController.hasWriteSecureSettings(ctx),
                hasUsageStats = PolicyController.hasUsageStatsPermission(ctx),
                isShizukuReady = ShizukuHelper.isShizukuRunning(),
                completedLayers = layers,
                rotationLabel = PolicyController.getRotationStatusLabel(ctx),
                liveDnsEndpoint = PolicyController.getCurrentLiveDnsEndpoint(ctx),
                isAdBypassActive = adBypassActive,
                adBypassRemMin = adBypassRemMin,
                selectedBypassMin = prefs.getInt("selected_bypass_minutes", 10),
                aiLevel = prefs.getInt("ai_level", 1),
                aiTelemetry = prefs.getString("last_ai_telemetry", "Aegis Vision Standby") ?: "",
                privateWindowShield = PolicyController.isPrivateWindowShieldEnabled(ctx),
                escalatingSuspend = PolicyController.isEscalatingSuspendEnabled(ctx),
                excludedGamesCount = (prefs.getStringSet("excluded_games", emptySet()) ?: emptySet()).size,
                excludedBanksCount = (prefs.getStringSet("excluded_banks", emptySet()) ?: emptySet()).size,
                builtInRulesCount = PolicyController.getBuiltInManagedBlockRuleCount(),
                customDomainsCount = PolicyController.getCustomBlockedDomains(ctx).size,
                customKeywordsCount = PolicyController.getCustomBlockedKeywords(ctx).size,
                safeWhitelistCount = PolicyController.getCustomSafeWhitelist(ctx).size,
                appliedBrowsersCount = prefs.getInt("managed_browsers_applied_count", 0),
                isAutoSafePayEnabled = PolicyController.isAutoSafePayEnabled(ctx),
                autoSafePayCount = PolicyController.getAutoSafePayPackages(ctx).size,
                isSafePayActive = safePayActive,
                safePayRemSec = safePayRemSec,
                safePayCooldownSec = PolicyController.getSafePayCooldownRemainingSec(ctx),
                isDpiActive = prefs.getBoolean("dpi_splitter_active", false) || prefs.getBoolean("dpi_active", false),
                isCreativeVpnActive = prefs.getBoolean("creative_vpn_active", false),
                isDaylight = PolicyController.isDaylightWindow(ctx),
                networkTimeVerified = PolicyController.hasVerifiedNetworkTimeThisBoot(ctx),
                clockTampered = PolicyController.isLocalClockTampered(ctx),
                vpnReadyRemMs = (vpnReadyAt - trustedNow).coerceAtLeast(0L),
                vpnReadyNow = vpnReadyAt in 1..trustedNow,
                vpnActiveRemMin = ((vpnActiveUntil - now) / 60000L).coerceAtLeast(0L),
                vpnCountdownHours = prefs.getInt("full_vpn_countdown_hours", 6),
                multiReadyRemMs = (multiReadyAt - trustedNow).coerceAtLeast(0L),
                multiReadyNow = multiReadyAt in 1..trustedNow,
                multiActiveRemMin = ((multiActiveUntil - now) / 60000L).coerceAtLeast(0L),
                multiCountdownHours = prefs.getInt("multi_user_countdown_hours", 6),
                adbReadyRemMs = (adbReadyAt - trustedNow).coerceAtLeast(0L),
                adbReadyNow = adbReadyAt in 1..trustedNow,
                adbActiveRemMin = ((adbActiveUntil - now) / 60000L).coerceAtLeast(0L),
                adbCountdownHours = prefs.getInt("adb_countdown_hours", 6),
                removeDoPreferredHours = PolicyController.getPreferredRemovalCooldownHours(ctx),
                removeDoRemMs = removeDoRemMs,
                removeDoReadyNow = removeDoReadyNow,
                canRemoveDoNow = PolicyController.canRelinquishDeviceOwnerNow(ctx),
                blockYtShorts = prefs.getBoolean("focus_block_yt_shorts", false),
                blockIgReels = prefs.getBoolean("focus_block_ig_reels", false),
                focusAppsCount = PolicyController.getFocusBlockedApps(ctx).size,
                ironcladRemMs = PolicyController.getIroncladRemainingMs(ctx),
                hasActiveToggleCooldown = anyToggleCd,
                cleanDays = elapsedMs / (24 * 3600 * 1000L),
                cleanHours = (elapsedMs % (24 * 3600 * 1000L)) / (3600 * 1000L),
                cleanMins = (elapsedMs % (3600 * 1000L)) / 60000L,
                selectedFaith = prefs.getString("tradition_filter", "Universal") ?: "Universal",
                selectedLangCode = prefs.getString("app_lang_code", "system") ?: "system",
                dailyPushEnabled = prefs.getBoolean("daily_push_enabled", true),
                todayCompletedHabits = prefs.getStringSet(todayKey, emptySet()) ?: emptySet(),
                allReminders = combinedReminders,
                devDiagCapturing = NsfwAiScanner.isDiagnosticCaptureActive(),
                devDiagRemSec = NsfwAiScanner.getDiagnosticRemainingSec(),
                devDiagLines = NsfwAiScanner.getDiagnosticEntryCount()
            )
        }
    }

    fun toggleHabit(idx: Int) {
        val ctx = getApplication<Application>()
        val prefs = PolicyController.prefs(ctx)
        val cal = Calendar.getInstance()
        val todayKey = "muhasabah_${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        val set = (prefs.getStringSet(todayKey, emptySet()) ?: emptySet()).toMutableSet()
        val key = "h_$idx"
        if (set.contains(key)) set.remove(key) else set.add(key)
        prefs.edit().putStringSet(todayKey, set).commit()
        refreshState()
    }
}