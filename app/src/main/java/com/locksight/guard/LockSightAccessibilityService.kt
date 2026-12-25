package com.locksight.guard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import java.util.concurrent.Executors

class LockSightAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var activeInstance: LockSightAccessibilityService? = null
        @Volatile private var lastFloatingWindowDetectedAt: Long = 0L

        fun requestSelfDisableForPaymentMode() {
            try {
                activeInstance?.disableSelf()
            } catch (_: Exception) {}
        }

        /**
         * Detects any floating window, Picture-in-Picture (PiP) player, or split-screen app
         * visible alongside [allowedPkg] so Auto Safe Pay cannot be abused to pause Aegis AI.
         */
        fun hasOtherVisibleAppWindow(allowedPkg: String): Boolean {
            val svc = activeInstance ?: return false
            val now = System.currentTimeMillis()
            return try {
                val winList = svc.windows ?: return false
                var nonSystemAppWindows = 0
                val dm = svc.resources.displayMetrics

                for (w in winList) {
                    val isAppOrOverlay = w.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                            w.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER ||
                            (w.type == AccessibilityWindowInfo.TYPE_SYSTEM && (w.root?.packageName?.toString()?.contains("settings") == true))
                    if (!isAppOrOverlay) continue
                    if (w.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) {
                        lastFloatingWindowDetectedAt = now
                        return true
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.isInPictureInPictureMode) {
                        lastFloatingWindowDetectedAt = now
                        return true
                    }

                    val rootPkg = w.root?.packageName?.toString()
                    if (rootPkg != null) {
                        val lower = rootPkg.lowercase()
                        if (rootPkg == svc.packageName ||
                            lower == "android" ||
                            lower == "com.android.systemui" ||
                            lower.contains("launcher") ||
                            lower.contains("trebuchet") ||
                            lower.contains("smartsidebar") ||
                            lower.contains("edgepanel") ||
                            lower.contains("inputmethod") ||
                            lower.contains("keyboard") ||
                            lower.contains("gboard") ||
                            lower.contains("npci") ||
                            lower.contains("biometric") ||
                            lower.contains("keyguard")
                        ) continue

                        nonSystemAppWindows++
                        if (rootPkg != allowedPkg) {
                            lastFloatingWindowDetectedAt = now
                            return true
                        }
                    } else {
                        val title = w.title?.toString()?.lowercase() ?: ""
                        val ignoredTitle = title.contains("system ui") || title.contains("navigation") ||
                                title.contains("status bar") || title.contains("keyboard") ||
                                title.contains("sidebar") || title.contains("locksight")
                        if (!ignoredTitle) {
                            val bounds = Rect()
                            w.getBoundsInScreen(bounds)
                            val isFloatingOrSplit = bounds.width() > 80 && bounds.height() > 80 &&
                                    (bounds.width() < (dm.widthPixels * 0.92f) || bounds.height() < (dm.heightPixels * 0.80f))
                            if (isFloatingOrSplit) {
                                lastFloatingWindowDetectedAt = now
                                return true
                            }
                            nonSystemAppWindows++
                        }
                    }
                }

                if (nonSystemAppWindows >= 2) {
                    lastFloatingWindowDetectedAt = now
                    return true
                }
                (now - lastFloatingWindowDetectedAt) < 1200L
            } catch (_: Exception) {
                false
            }
        }

        val BLOCKED_URL_DOMAINS = listOf(
            "1337x.", "1377x.", "1337xx.", "x1337x.", "thepiratebay.", "pirateproxy.",
            "torrentgalaxy.", "tgx.rs", "rargb.", "limetorrents.", "dirtytorrents.",
            "bunkr.", "erome.", "redgifs.", "coomer.su", "kemono.su", "celebmasta",
            "pornhub.", "xvideos.", "xnxx.", "xhamster.", "spankbang",
            "eporner.", "hqporner.", "chaturbate.", "stripchat.", "hanime."
        )

        val BLOCKED_SEARCH_KEYWORDS = listOf(
            "pornhub", "xvideos", "xnxx", "xhamster", "redgifs", "spankbang", "celebmasta",
            "brazzers", "naughtyamerica", "onlyfans leak", "chaturbate", "stripchat",
            "porn video", "porn videos", "porn pic", "porn images", "porn movies",
            "sex video", "sex videos", "sex movie", "sex movies", "sex pic", "sex images",
            "xxx video", "xxx videos", "xxx images", "xxx pic", "xxx movies",
            "nude video", "nude videos", "nude pic", "nude photos", "nude images", "nudes",
            "naked girls", "naked women", "naked video", "leaked nudes", "send nudes",
            "vagina images", "vagina pic", "vagina video", "real vagina",
            "fucking", "anal porn", "anal sex", "blowjob", "handjob", "cumshot",
            "creampie", "gangbang", "boobs pic", "boobs video", "pussy pic", "pussy video",
            "camgirl", "rule34", "hentai video", "hentai porn", "jav porn", "desipapa"
        )

        private val SAFE_WHITELIST_DEFAULT = setOf(
            "analysis", "analytics", "analyst", "analytical", "analog", "analogy", "canal",
            "essex", "sussex", "middlesex", "document", "circumstance", "scunthorpe", "classic",
            "celebration", "celebrate", "celebrity"
        )

        private val KEYWORD_EXEMPT_APP_TOKENS = listOf(
            "whatsapp", "signal", "mms", "messaging", "dialer", "contacts",
            "gmail", "outlook", "mail", "protonmail",
            "note", "notes", "keep", "notion", "obsidian", "evernote", "docs", "word", "office",
            "openai", "chatgpt", "anthropic", "claude", "perplexity", "deepseek", "copilot", "bard", "gemini"
        )

        private val TELEGRAM_PACKAGES = setOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
            "org.telegram.plus", "tw.nekomimi.nekogram", "nekox.messenger", "com.nicegram",
            "uz.unnarsx.cherrygram", "org.vidogram.messenger"
        )

        private val COMMENT_EXEMPT_SOCIAL_PKGS = setOf(
            "com.instagram.android", "com.google.android.youtube", "com.facebook.katana",
            "com.instagram.barcelona"
        )
    }

    @Volatile private var aiScanner: NsfwAiScanner? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastScanTime = 0L
    private var lastSettingsContentTime = 0L
    private var lastTreeCheckTime = 0L
    private var lastUserActivityTime = 0L
    private var lastSettingsToastTime = 0L
    private var lastSettingsBlockHitTime = 0L
    private var rapidSettingsTamperCount = 0
    private var lastKeywordBackTime = 0L
    private var lastFocusBackTime = 0L
    private var lastSecureBlockTime = 0L
    private var consecutiveSecureErrors = 0
    private var currentForegroundPkg: String = ""
    private var guardToast: Toast? = null
    @Volatile private var isScanInProgress = false

    private val videoHeartbeatRunnable = object : Runnable {
        override fun run() {
            val diagActive = NsfwAiScanner.isDiagnosticCaptureActive()
            var nextDelay = if (diagActive) 1000L else 3000L
            try {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!diagActive && pm.isPowerSaveMode) nextDelay = 4500L

                if (pm.isInteractive && aiScanner != null) {
                    val rootPkg = rootInActiveWindow?.packageName?.toString() ?: ""
                    val activePkg = if (rootPkg.isNotEmpty() && !isIgnoredSystemOrKeyboardPackage(rootPkg)) {
                        currentForegroundPkg = rootPkg
                        rootPkg
                    } else {
                        currentForegroundPkg
                    }
                    val recentlyActive = (System.currentTimeMillis() - lastUserActivityTime) < 12000L
                    if (shouldScanPackage(activePkg) && (diagActive || isContinuousMediaApp(activePkg) || recentlyActive)) {
                        runSilentAiScreenCheck(activePkg, forceImmediate = diagActive)
                    }
                }
            } catch (_: Exception) {}
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    private val scrollSettleScanRunnable = Runnable {
        if (shouldScanPackage(currentForegroundPkg)) {
            runSilentAiScreenCheck(currentForegroundPkg, forceImmediate = false)
        }
    }

    private val fastRecheckRunnable = Runnable {
        if (shouldScanPackage(currentForegroundPkg)) {
            runSilentAiScreenCheck(currentForegroundPkg, forceImmediate = true)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        lastUserActivityTime = System.currentTimeMillis()
        PolicyController.cancelAccessibilityWatchdogAlert(this)

        mainHandler.postDelayed({
            if (activeInstance == this) {
                executor.execute {
                    try {
                        PolicyController.refreshCachedBrowsers(applicationContext)
                        aiScanner = NsfwAiScanner(applicationContext)
                    } catch (_: Exception) {}
                }
            }
        }, 2500L)

        if (PolicyController.prefs(this).getBoolean("safe_payment_mode_active", false)) {
            PolicyController.restoreAfterAccessibilityReenabled(this)
            showSingleToast("Safe Payment Mode OFF. Protection restored.")
        }
        mainHandler.postDelayed(videoHeartbeatRunnable, 3500L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val now = System.currentTimeMillis()
        lastUserActivityTime = now
        val evType = event.eventType

        // 0. RELIABLE DIRECT-OPEN AUTO SAFE PAY HANDOFF (STRICTLY BLOCKED IF FLOATING/PIP WINDOW IS OPEN!)
        if (PolicyController.isAutoSafePayPackage(this, pkg)) {
            if (!hasOtherVisibleAppWindow(pkg)) {
                if (PolicyController.enterAutoSafePayForPackage(this, pkg)) return
            } else if (now - lastSettingsToastTime > 2500L) {
                lastSettingsToastTime = now
                showSingleToast("LockSight: Close floating, PiP, or split-screen windows to use Safe Pay.")
            }
        }
        if (evType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val rootPkgCheck = rootInActiveWindow?.packageName?.toString() ?: ""
            if (rootPkgCheck.isNotEmpty() && rootPkgCheck != pkg &&
                PolicyController.isAutoSafePayPackage(this, rootPkgCheck)
            ) {
                if (!hasOtherVisibleAppWindow(rootPkgCheck)) {
                    if (PolicyController.enterAutoSafePayForPackage(this, rootPkgCheck)) return
                }
            }
        }

        // 1. ZERO-LATENCY SETTINGS, PRIVACY CONTROLS & OEM PHONE MANAGER GUARD
        if (isSettingsOrPrivacyGuardPackage(pkg)) {
            if (evType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                if (isClickOnLockSightRemoveAccess(event)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    PolicyController.scheduleSelfHealAccessibility(this)
                    showDebouncedSettingsToast(now, "LockSight: Access is locked by System Administrator.")
                    return
                }
                if (isClickRemovingLockSightFromOemProtection(event)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    showDebouncedSettingsToast(now, "LockSight: Protected inside OEM Security Allowlist.")
                    return
                }
                if (isClickOpeningLockSightFromAccessibilityList(event)) {
                    triggerSettingsKickback(now)
                    return
                }
            }

            if (evType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && (now - lastSettingsContentTime) < 25L) return
            if (evType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) lastSettingsContentTime = now

            if (isLockSightTamperScreenActive(event)) {
                triggerSettingsKickback(now)
                return
            }
            return
        }

        // 2. BRAND-AGNOSTIC OEM SECURITY GUARD (CLICKS + ALLOWLIST REMOVAL SELECTION SCREEN)
        if (isPotentialUnknownOemSystemPkg(pkg)) {
            if (evType == AccessibilityEvent.TYPE_VIEW_CLICKED && isClickRemovingLockSightFromOemProtection(event)) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                showDebouncedSettingsToast(now, "LockSight: Protected inside OEM Security Allowlist.")
                return
            }
            if ((evType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || evType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) &&
                (now - lastSettingsContentTime) >= 25L
            ) {
                lastSettingsContentTime = now
                if (isOemAllowlistRemovalSelected(rootInActiveWindow)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    showDebouncedSettingsToast(now, "LockSight: Protected inside OEM Security Allowlist.")
                    return
                }
            }
        }

        // 3. FAST TYPED KEYWORD INTERCEPTOR (Whole-word matched + Comment-box exempt)
        if (evType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            val rootPkgNow = rootInActiveWindow?.packageName?.toString() ?: ""
            if (rootPkgNow == packageName) return
            val srcNode = event.source
            val activeApp = if (isIgnoredSystemOrKeyboardPackage(pkg)) currentForegroundPkg else pkg
            if (isCommentOrReplyNode(activeApp, srcNode)) return

            val typedText = event.text?.joinToString(" ")?.lowercase()?.trim() ?: ""
            if (typedText.isNotEmpty() && typedText.length <= 100) {
                if (shouldCheckKeywordsInApp(activeApp, rootInActiveWindow)) {
                    if (matchesBlockedKeywordOrDomain(typedText)) {
                        if (now - lastKeywordBackTime > 800L) {
                            lastKeywordBackTime = now
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            showSingleToast("LockSight: Explicit search query blocked.")
                        }
                        return
                    }
                }
            }
        }

        if (isIgnoredSystemOrKeyboardPackage(pkg)) return
        currentForegroundPkg = pkg
        if (pkg == packageName) return

        // 3B. FOCUS MODE & IRONCLAD LOCKDOWN APP ENFORCEMENT
        if (evType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val focusReason = PolicyController.getFocusBlockReasonForApp(this, pkg)
            if (focusReason != null && (now - lastFocusBackTime) > 1200L) {
                lastFocusBackTime = now
                performGlobalAction(GLOBAL_ACTION_HOME)
                showSingleToast("LockSight Focus: $focusReason")
                return
            }
        }

        // 4. THROTTLED NODE-TREE CHECKS (Max once every 200ms)
        if (now - lastTreeCheckTime >= 200L) {
            lastTreeCheckTime = now
            val root = rootInActiveWindow
            if (root != null) {
                val rootPkg = root.packageName?.toString() ?: ""
                if (rootPkg == packageName || isIgnoredSystemOrKeyboardPackage(rootPkg)) return

                // 4A. Focus Mode: All YouTube Variants (Stock/Morphe/ReVanced) Shorts & Smart Instagram Reels Blocker
                if (PolicyController.isShortFormBlockerActive(this, pkg) &&
                    isShortFormFeedOpen(pkg, root, evType == AccessibilityEvent.TYPE_VIEW_SCROLLED) &&
                    (now - lastFocusBackTime) > 1000L
                ) {
                    lastFocusBackTime = now
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    showSingleToast("LockSight Focus: Reels & Shorts blocked.")
                    return
                }

                // 4B. Reddit 18+ NSFW Gate Guard
                if (pkg == "com.reddit.frontpage") {
                    if (evType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                        val clickedText = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "")).lowercase()
                        if (clickedText.contains("mature content") || clickedText.contains("over 18") || clickedText.contains("blur nsfw")) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            showSingleToast("LockSight: Reddit 18+ Mature Content toggle is locked.")
                            return
                        }
                    }
                    val screenTxt = collectNodeTextFast(root, maxNodes = 80)
                    val isNsfwGatePopup = (screenTxt.contains("must be 18+") || screenTxt.contains("mature content") || screenTxt.contains("nsfw")) &&
                            (screenTxt.contains("continue") || screenTxt.contains("yes, i'm over 18") || screenTxt.contains("view community")) &&
                            !screenTxt.contains("account settings") && !screenTxt.contains("dark mode")
                    if (isNsfwGatePopup) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        showSingleToast("LockSight: 18+ NSFW Reddit community blocked.")
                        return
                    }
                }

                // 4C. Telegram Adult Bot Guard (Searchee & Explicit Bot Menus)
                if (TELEGRAM_PACKAGES.contains(pkg.lowercase())) {
                    val tgTxt = collectNodeTextFast(root, maxNodes = 65, maxDepth = 9)
                    val isAdultBot = (tgTxt.contains("searchee") && (tgTxt.contains("adult") || tgTxt.contains("18+") || tgTxt.contains("nsfw"))) ||
                            (tgTxt.contains("adult") && (tgTxt.contains("porn") || tgTxt.contains("xxx") || tgTxt.contains("onlyfans") || tgTxt.contains("18+ channels")))
                    if (isAdultBot && (now - lastKeywordBackTime) > 1100L) {
                        lastKeywordBackTime = now
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        showSingleToast("LockSight: Explicit Telegram bot blocked.")
                        return
                    }
                }

                // 4C-2. Opera Private Mode Guard
                if (pkg.lowercase().contains("opera") &&
                    PolicyController.isPrivateWindowShieldEnabled(this)
                ) {
                    val opTxt = collectNodeTextFast(root, maxNodes = 45, maxDepth = 7)
                    val isOperaPrivate = opTxt.contains("private mode") ||
                            opTxt.contains("you're browsing privately") ||
                            opTxt.contains("private browsing") ||
                            opTxt.contains("leave private mode")
                    if (isOperaPrivate && (now - lastSecureBlockTime) > 1500L) {
                        lastSecureBlockTime = now
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        showSingleToast("LockSight: Opera Private Mode is blocked by Private Window Shield.")
                        return
                    }
                }

                // 4D. Browser & Social Search/URL Bar Guard
                if (shouldCheckKeywordsInApp(pkg, root)) {
                    val isBrowser = isBrowserPackage(pkg)
                    if (checkSearchOrUrlBarForExplicitInput(pkg, root, isBrowser)) {
                        if (now - lastKeywordBackTime > 800L) {
                            lastKeywordBackTime = now
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            showSingleToast("LockSight: Restricted domain or explicit search blocked.")
                        }
                        return
                    }
                }
            }
        }

        // 5. EVENT-DRIVEN AI SCREEN SCAN
        if (aiScanner != null && shouldScanPackage(pkg)) {
            when (evType) {
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                    runSilentAiScreenCheck(pkg, forceImmediate = false)
                    mainHandler.removeCallbacks(scrollSettleScanRunnable)
                    mainHandler.postDelayed(scrollSettleScanRunnable, 500L)
                }
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                    mainHandler.removeCallbacks(scrollSettleScanRunnable)
                    mainHandler.postDelayed(scrollSettleScanRunnable, 440L)
                }
            }
        }
    }

    private fun matchesBlockedKeywordOrDomain(rawText: String): Boolean {
        val text = rawText.lowercase().trim()
        if (text.isEmpty()) return false

        val customDomains = PolicyController.getCustomBlockedDomains(this)
        if (BLOCKED_URL_DOMAINS.any { text.contains(it) } ||
            customDomains.any { text.contains(it) } ||
            text.contains("/xxx")
        ) return true

        val safeWords = SAFE_WHITELIST_DEFAULT + PolicyController.getCustomSafeWhitelist(this)
        var sanitized = text
        for (safe in safeWords) {
            if (safe.length >= 4 && sanitized.contains(safe)) {
                sanitized = sanitized.replace(safe, " ")
            }
        }

        val allKeywords = BLOCKED_SEARCH_KEYWORDS + PolicyController.getCustomBlockedKeywords(this)
        for (kw in allKeywords) {
            val cleanKw = kw.trim().lowercase()
            if (cleanKw.length < 3) continue
            if (containsWholeWordOrPhrase(sanitized, cleanKw)) return true
        }
        return false
    }

    private fun containsWholeWordOrPhrase(haystack: String, needle: String): Boolean {
        var idx = haystack.indexOf(needle)
        while (idx >= 0) {
            val startOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
            val endIdx = idx + needle.length
            val endOk = endIdx == haystack.length || !haystack[endIdx].isLetterOrDigit()
            if (startOk && endOk) return true
            idx = haystack.indexOf(needle, idx + 1)
        }
        return false
    }

    private fun isCommentOrReplyNode(pkg: String, node: AccessibilityNodeInfo?): Boolean {
        if (!COMMENT_EXEMPT_SOCIAL_PKGS.contains(pkg.lowercase()) && !PolicyController.isYouTubePackage(pkg)) return false
        if (node == null) return false
        val id = node.viewIdResourceName?.lowercase() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.lowercase() ?: ""
        } else ""
        val cd = node.contentDescription?.toString()?.lowercase() ?: ""
        return id.contains("comment") || id.contains("reply") || id.contains("caption") ||
                id.contains("composer") || hint.contains("comment") || hint.contains("reply") ||
                cd.contains("comment") || cd.contains("reply")
    }

    private fun isShortFormFeedOpen(pkg: String, root: AccessibilityNodeInfo, isScrolling: Boolean): Boolean {
        val isYt = PolicyController.isYouTubePackage(pkg)
        val isIg = pkg.equals("com.instagram.android", ignoreCase = true)
        if (!isYt && !isIg) return false

        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0
        var hasShortsRemixBtn = false
        var hasShortsTabSelected = false
        var isInstagramDmOrSettings = false
        var hasIgHomeReelCard = false

        while (queue.isNotEmpty() && visited < 65) {
            val (node, depth) = queue.removeFirst()
            visited++
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val cd = node.contentDescription?.toString()?.lowercase() ?: ""
            val txt = node.text?.toString()?.lowercase() ?: ""

            if (isYt) {
                if (id.contains("reel_recycler") ||
                    id.contains("reel_watch_fragment") ||
                    id.contains("shorts_player") ||
                    id.contains("reel_player_overlay") ||
                    id.contains("reel_progress_bar") ||
                    id.contains("reel_dyn_remix")
                ) return true
                if (cd == "shorts" && node.isSelected) hasShortsTabSelected = true
                if (txt == "remix" || cd.contains("remix this short")) hasShortsRemixBtn = true
            }

            if (isIg) {
                if (id.contains("direct_inbox") || id.contains("thread_fragment") ||
                    id.contains("message_composer") || id.contains("profile_header")
                ) isInstagramDmOrSettings = true
                if (id.contains("clips_viewer") || id.contains("clips_video_container") || id.contains("clips_swipe")) return true
                if (isScrolling && (id.contains("feed_video") || cd.contains("reel by"))) hasIgHomeReelCard = true
            }

            if (depth < 9) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it to (depth + 1)) }
                }
            }
        }

        if (isYt && (hasShortsTabSelected || hasShortsRemixBtn)) return true
        if (isIg && !isInstagramDmOrSettings && hasIgHomeReelCard) return true
        return false
    }

    private fun isBrowserPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return PolicyController.getCachedBrowserPackages(this).contains(pkg) ||
                lower.contains("opera") || lower.contains("chrome") || lower.contains("brave") ||
                lower.contains("firefox") || lower.contains("edge") || lower.contains("helium") ||
                lower.contains("vivaldi") || lower.contains("browser")
    }

    private fun triggerSettingsKickback(now: Long) {
        if (now - lastSettingsBlockHitTime < 3000L) rapidSettingsTamperCount++ else rapidSettingsTamperCount = 1
        lastSettingsBlockHitTime = now

        performGlobalAction(GLOBAL_ACTION_BACK)
        if (rapidSettingsTamperCount >= 2) {
            mainHandler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 80L)
        }
        showDebouncedSettingsToast(now, "LockSight: Protection is locked by System Administrator.")
    }

    private fun showDebouncedSettingsToast(now: Long, msg: String) {
        if (now - lastSettingsToastTime > 2000L) {
            lastSettingsToastTime = now
            showSingleToast(msg)
        }
    }

    private fun isSettingsOrPrivacyGuardPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "com.android.settings" ||
                lower.contains("oplus.settings") ||
                lower.contains("coloros.settings") ||
                lower.contains("vivo.settings") ||
                lower.contains("miui.settings") ||
                lower.contains("samsung.android.settings") ||
                lower.contains("accessibility") ||
                lower.contains("deviceadmin") ||
                lower.contains("safetycenter") ||
                lower.contains("permissioncontroller") ||
                lower.contains("phonemanager") ||
                lower.contains("securitypermission") ||
                lower.contains("securityguard") ||
                lower.contains("safecenter") ||
                lower.contains("securitycenter") ||
                lower.contains("oneplus.security") ||
                lower.contains("iqoo.secure") ||
                lower.contains("imanager") ||
                lower.contains("samsung.android.lool") ||
                lower.contains("samsung.android.sm") ||
                lower.contains("systemmanager")
    }

    private fun isPotentialUnknownOemSystemPkg(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.startsWith("com.oplus.") ||
                lower.startsWith("com.coloros.") ||
                lower.startsWith("com.heytap.") ||
                lower.startsWith("com.miui.") ||
                lower.startsWith("com.xiaomi.") ||
                lower.startsWith("com.vivo.") ||
                lower.startsWith("com.iqoo.") ||
                lower.startsWith("com.samsung.") ||
                lower.startsWith("com.huawei.") ||
                lower.startsWith("com.hihonor.")
    }

    private fun collectNodeTextFast(root: AccessibilityNodeInfo?, maxNodes: Int = 160, maxDepth: Int = 12): String {
        if (root == null) return ""
        val sb = StringBuilder(512)
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0

        while (queue.isNotEmpty() && visited < maxNodes) {
            val (node, depth) = queue.removeFirst()
            visited++
            val t = node.text
            if (!t.isNullOrEmpty()) sb.append(t).append(' ')
            val cd = node.contentDescription
            if (!cd.isNullOrEmpty()) sb.append(cd).append(' ')

            if (depth < maxDepth) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it to (depth + 1)) }
                }
            }
        }
        return sb.toString().lowercase()
    }

    /** Instantly catches OEM Phone Manager Allowlist Edit mode the moment LockSight is checked (defeats 2-finger fast tap!). */
    private fun isOemAllowlistRemovalSelected(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val txt = collectNodeTextFast(root, maxNodes = 120)
        if (txt.contains("add to allowlist") || !txt.contains("locksight")) return false
        val isRemoveUi = txt.contains("remove from exceptions") ||
                txt.contains("remove from allowlist") ||
                (txt.contains("suspicious activity by the following apps") && txt.contains("selected"))
        if (!isRemoveUi) return false
        return txt.contains("deselect all") || isLockSightCheckboxCheckedInTree(root)
    }

    private fun isClickOpeningLockSightFromAccessibilityList(event: AccessibilityEvent): Boolean {
        val clickedText = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "")).lowercase().trim()
        if (!clickedText.contains("locksight")) return false
        val screenText = collectNodeTextFast(rootInActiveWindow, maxNodes = 120)

        if (screenText.contains("other permissions") ||
            screenText.contains("search among") ||
            screenText.contains("storage usage") ||
            screenText.contains("battery usage")
        ) return false

        return screenText.contains("downloaded apps") ||
                screenText.contains("downloaded services") ||
                screenText.contains("installed apps") ||
                screenText.contains("installed services") ||
                screenText.contains("accessibility")
    }

    private fun isLockSightTamperScreenActive(event: AccessibilityEvent?): Boolean {
        val evText = ((event?.text?.joinToString(" ") ?: "") + " " + (event?.contentDescription ?: "")).lowercase()
        if (evText.contains("disable \"locksight\"") ||
            evText.contains("disable locksight") ||
            evText.contains("stop locksight") ||
            evText.contains("turn off locksight") ||
            evText.contains("use locksight") ||
            evText.contains("deactivate this device admin")
        ) return true

        val root = rootInActiveWindow
        if (root != null) {
            if (isOemAllowlistRemovalSelected(root)) return true
            val screenText = collectNodeTextFast(root)
            if (isLockSightDetailOrDialogText(screenText)) return true
        }

        try {
            val winList = windows
            if (winList != null) {
                for (w in winList) {
                    val wRoot = w.root ?: continue
                    if (wRoot == root) continue
                    val wText = collectNodeTextFast(wRoot, maxNodes = 50, maxDepth = 8)
                    if (isLockSightDetailOrDialogText(wText)) return true
                }
            }
        } catch (_: Exception) {}
        return false
    }

    private fun isLockSightDetailOrDialogText(screenText: String): Boolean {
        if (!screenText.contains("locksight")) return false
        if (screenText.contains("storage usage") ||
            screenText.contains("manage notifications") ||
            screenText.contains("battery usage") ||
            screenText.contains("data usage") ||
            screenText.contains("other permissions") ||
            screenText.contains("search among") ||
            screenText.contains("high-risk permissions")
        ) return false

        if (screenText.contains("talkback") ||
            screenText.contains("select to speak") ||
            screenText.contains("display size") ||
            screenText.contains("color and motion") ||
            screenText.contains("hearing enhancements") ||
            screenText.contains("vision enhancements") ||
            screenText.contains("downloaded apps") ||
            screenText.contains("downloaded services") ||
            screenText.contains("installed apps") ||
            screenText.contains("installed services") ||
            screenText.contains("switch access") ||
            screenText.contains("timing controls") ||
            screenText.contains("accessibility menu") ||
            screenText.contains("accessibility shortcuts") ||
            screenText.contains("interaction control") ||
            screenText.contains("accessibility on-screen keyboard")
        ) return false

        if (screenText.contains("shortcut") &&
            (screenText.contains("app info") ||
                    screenText.contains("about this function") ||
                    screenText.contains("after accessibility features"))
        ) return true

        return screenText.contains("disable \"locksight\"") ||
                screenText.contains("disable locksight") ||
                (screenText.contains("keep on") && screenText.contains("turn off")) ||
                screenText.contains("use locksight") ||
                screenText.contains("use service") ||
                screenText.contains("locksight shortcut") ||
                screenText.contains("stop locksight") ||
                screenText.contains("tapping stop") ||
                screenText.contains("turn off locksight") ||
                screenText.contains("about this function") ||
                screenText.contains("deactivate this device admin") ||
                screenText.contains("remove active admin") ||
                screenText.contains("options and permissions")
    }

    private fun isClickOnLockSightRemoveAccess(event: AccessibilityEvent): Boolean {
        val clickedText = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "")).lowercase().trim()
        if (clickedText.length > 35 || !clickedText.contains("remove access")) return false

        var node = event.source?.parent
        var depth = 0
        while (node != null && depth < 4) {
            val cls = node.className?.toString()?.lowercase() ?: ""
            if (cls.contains("scrollview") || cls.contains("recyclerview") || cls.contains("listview")) break
            if (collectNodeTextFast(node, maxNodes = 25, maxDepth = 5).contains("locksight")) return true
            node = node.parent
            depth++
        }

        if (event.source == null) {
            val txt = collectNodeTextFast(rootInActiveWindow, maxNodes = 90)
            return txt.contains("review app with full device access") && txt.contains("locksight")
        }
        return false
    }

    private fun isClickRemovingLockSightFromOemProtection(event: AccessibilityEvent): Boolean {
        val root = rootInActiveWindow ?: return false
        val screenText = collectNodeTextFast(root, maxNodes = 120)
        if (screenText.contains("add to allowlist") || !screenText.contains("locksight")) return false

        val isProtectionListScreen = screenText.contains("remove from exceptions") ||
                screenText.contains("suspicious activity by the following apps") ||
                screenText.contains("never auto sleeping") ||
                screenText.contains("autostart") ||
                screenText.contains("protected apps") ||
                screenText.contains("high background power consumption")
        if (!isProtectionListScreen) return false

        val clickedText = ((event.text?.joinToString(" ") ?: "") + " " + (event.contentDescription ?: "")).lowercase().trim()
        if (clickedText == "edit" || clickedText == "cancel" || clickedText == "add apps") return false
        if (clickedText == "select all" || clickedText == "all") return true

        if (clickedText.contains("remove from exceptions") || clickedText == "remove") {
            if (screenText.contains("deselect all") || isLockSightCheckboxCheckedInTree(root)) return true
        }
        if (clickedText.length <= 45 && clickedText.contains("locksight")) return true

        var node = event.source
        var depth = 0
        while (node != null && depth < 4) {
            val cls = node.className?.toString()?.lowercase() ?: ""
            if (cls.contains("recyclerview") || cls.contains("listview") || cls.contains("scrollview")) break
            if (collectNodeTextFast(node, maxNodes = 15, maxDepth = 4).contains("locksight")) return true
            node = node.parent
            depth++
        }
        return false
    }

    private fun isLockSightCheckboxCheckedInTree(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++
            val t = (node.text?.toString() ?: "").lowercase()
            if (t.contains("locksight")) {
                val row = node.parent?.parent ?: node.parent ?: node
                if (hasAnyCheckedBox(row)) return true
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun hasAnyCheckedBox(container: AccessibilityNodeInfo): Boolean {
        val q = ArrayDeque<AccessibilityNodeInfo>()
        q.add(container)
        var visited = 0
        while (q.isNotEmpty() && visited < 20) {
            val n = q.removeFirst()
            visited++
            if (n.isCheckable && n.isChecked) return true
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { q.add(it) }
            }
        }
        return false
    }

    private fun shouldCheckKeywordsInApp(pkg: String, root: AccessibilityNodeInfo?): Boolean {
        if (pkg.isEmpty() || pkg == packageName || isIgnoredSystemOrKeyboardPackage(pkg)) return false
        val lower = pkg.lowercase()
        if (KEYWORD_EXEMPT_APP_TOKENS.any { lower.contains(it) }) return false
        if (PolicyController.getFastExcludedAppsSet(this).contains(pkg)) return false

        if (lower.contains("googlequicksearchbox") && root != null) {
            val txt = collectNodeTextFast(root, maxNodes = 60, maxDepth = 8)
            if (txt.contains("ask gemini") || txt.contains("gemini") || txt.contains("talk live") || txt.contains("gems")) {
                return false
            }
        }
        return true
    }

    private fun isContinuousMediaApp(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return isBrowserPackage(pkg) ||
                PolicyController.isYouTubePackage(pkg) || lower.contains("instagram") ||
                lower.contains("telegram") || lower.contains("reddit") || lower.contains("twitter") ||
                lower.contains("substack") || lower.contains("upscrolled") || lower.contains("threads") ||
                lower.contains("gallery") || lower.contains("photos") || lower.contains("vlc") ||
                lower.contains("mxtech") || lower.contains("video") || lower.contains("player") ||
                lower.contains("torrent") || lower.contains("netmirror")
    }

    private fun showSingleToast(msg: String) {
        try {
            guardToast?.cancel()
            guardToast = Toast.makeText(this, msg, Toast.LENGTH_SHORT)
            guardToast?.show()
        } catch (_: Exception) {}
    }

    private fun isIgnoredSystemOrKeyboardPackage(pkg: String): Boolean {
        if (pkg.isEmpty()) return true
        val lower = pkg.lowercase()
        return lower == "android" ||
                lower == "com.android.systemui" ||
                lower == "com.android.settings" ||
                lower.contains("wirelesssettings") ||
                lower.contains("com.oplus.") ||
                lower.contains("com.coloros.") ||
                lower.contains("com.heytap.") ||
                lower.contains("com.qualcomm.") ||
                lower.contains("inputmethod") ||
                lower.contains("gboard") ||
                lower.contains("swiftkey") ||
                lower.contains("keyboard") ||
                lower.contains("permissioncontroller") ||
                lower.contains("screenshot") ||
                lower.contains("packageinstaller") ||
                lower.contains("launcher") ||
                lower.contains("trebuchet")
    }

    private fun shouldScanPackage(pkg: String): Boolean {
        if (pkg.isEmpty() || pkg == packageName || isIgnoredSystemOrKeyboardPackage(pkg)) return false
        return !PolicyController.getFastExcludedAppsSet(this).contains(pkg)
    }

    private fun checkSearchOrUrlBarForExplicitInput(
        pkg: String,
        root: AccessibilityNodeInfo?,
        isBrowser: Boolean
    ): Boolean {
        if (root == null) return false
        val isCommentHeavySocial = COMMENT_EXEMPT_SOCIAL_PKGS.contains(pkg.lowercase()) || PolicyController.isYouTubePackage(pkg)
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0

        while (queue.isNotEmpty() && visited < 85) {
            val (node, depth) = queue.removeFirst()
            visited++

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText) {
                if (depth < 10) {
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { queue.add(it to (depth + 1)) }
                    }
                }
                continue
            }

            if (isCommentHeavySocial && isCommentOrReplyNode(pkg, node)) continue

            val text = node.text?.toString()?.lowercase()?.trim() ?: ""
            if (text.isNotEmpty() && text.length <= 80) {
                val id = node.viewIdResourceName?.lowercase() ?: ""
                val className = node.className?.toString()?.lowercase() ?: ""

                val isRealSearchOrUrlBar = if (isCommentHeavySocial) {
                    id.contains("search") && (node.isEditable || node.isFocused || className.contains("edittext"))
                } else {
                    node.isEditable ||
                            node.isFocused ||
                            className.contains("edittext") ||
                            id.contains("url") ||
                            id.contains("address") ||
                            id.contains("search") ||
                            id.contains("omnibox")
                }

                if (isRealSearchOrUrlBar) {
                    if (matchesBlockedKeywordOrDomain(text)) return true
                } else if (isBrowser && (text.startsWith("http") || text.contains(".to/") || text.contains(".tw/") || text.contains("1337x"))) {
                    if (matchesBlockedKeywordOrDomain(text)) return true
                }
            }

            if (depth < 10) {
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it to (depth + 1)) }
                }
            }
        }
        return false
    }

    private fun stopVideoAndExitCleanly(scannedPkg: String, reason: String, isLandscape: Boolean) {
        val livePkg = rootInActiveWindow?.packageName?.toString() ?: currentForegroundPkg
        if (livePkg != scannedPkg || isIgnoredSystemOrKeyboardPackage(livePkg)) return

        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        } catch (_: Exception) {}

        val suspendMsg = PolicyController.recordExplicitStrikeAndMaybeSuspend(this, scannedPkg)
        if (suspendMsg != null) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            showSingleToast(suspendMsg)
            return
        }

        performGlobalAction(GLOBAL_ACTION_BACK)
        showSingleToast("LockSight Aegis: $reason")

        if (isLandscape && isBrowserPackage(scannedPkg)) {
            mainHandler.postDelayed({
                val stillPkg = rootInActiveWindow?.packageName?.toString() ?: currentForegroundPkg
                if (stillPkg == scannedPkg) performGlobalAction(GLOBAL_ACTION_BACK)
            }, 450L)
        }
    }

    private fun runSilentAiScreenCheck(currentPkg: String, forceImmediate: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val scanner = aiScanner ?: return
        val now = System.currentTimeMillis()

        if (isScanInProgress && (now - lastScanTime) > 2500L) isScanInProgress = false
        val minInterval = if (forceImmediate) 320L else 1500L
        if (isScanInProgress || (now - lastScanTime) < minInterval) return

        lastScanTime = now
        isScanInProgress = true

        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            executor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    consecutiveSecureErrors = 0
                    val hwBuffer = screenshot.hardwareBuffer
                    try {
                        val colorSpace = screenshot.colorSpace
                        val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                        if (hwBitmap != null) {
                            val minSide = minOf(hwBitmap.width, hwBitmap.height).coerceAtLeast(1)
                            val scaleFactor = 384f / minSide.toFloat()
                            val targetW = (hwBitmap.width * scaleFactor).toInt().coerceIn(160, 896)
                            val targetH = (hwBitmap.height * scaleFactor).toInt().coerceIn(160, 896)
                            val compactHw = Bitmap.createScaledBitmap(hwBitmap, targetW, targetH, true)
                            val softBitmap = compactHw.copy(Bitmap.Config.ARGB_8888, false)
                            if (compactHw != hwBitmap) compactHw.recycle()
                            hwBitmap.recycle()

                            if (softBitmap != null) {
                                val prefs = PolicyController.prefs(this@LockSightAccessibilityService)
                                val level = prefs.getInt("ai_level", 1)
                                val result = scanner.analyzeScreen(softBitmap, level, currentPkg)
                                softBitmap.recycle()

                                prefs.edit()
                                    .putString(
                                        "last_ai_telemetry",
                                        "App: ${currentPkg.substringAfterLast('.')} | Exp: ${(result.pornScore * 100).toInt()}% | Rev: ${(result.sexyScore * 100).toInt()}% | ${result.reason}"
                                    )
                                    .apply()

                                if (result.blocked) {
                                    mainHandler.post {
                                        stopVideoAndExitCleanly(currentPkg, result.reason, result.isLandscapeFrame)
                                    }
                                } else if (result.needsFastRecheck) {
                                    mainHandler.removeCallbacks(fastRecheckRunnable)
                                    mainHandler.postDelayed(fastRecheckRunnable, 350L)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        try { hwBuffer.close() } catch (_: Exception) {}
                        isScanInProgress = false
                    }
                }

                override fun onFailure(errorCode: Int) {
                    isScanInProgress = false
                    if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW &&
                        PolicyController.isPrivateWindowShieldEnabled(this@LockSightAccessibilityService) &&
                        (isBrowserPackage(currentPkg) || TELEGRAM_PACKAGES.contains(currentPkg.lowercase()))
                    ) {
                        consecutiveSecureErrors++
                        val tNow = System.currentTimeMillis()
                        if (consecutiveSecureErrors >= 1 && (tNow - lastSecureBlockTime) > 2000L) {
                            consecutiveSecureErrors = 0
                            lastSecureBlockTime = tNow
                            mainHandler.post {
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                showSingleToast("LockSight: Private/protected media blocked (cannot be scanned).")
                            }
                        }
                    } else {
                        consecutiveSecureErrors = 0
                    }
                }
            }
        )
    }

    override fun onUnbind(intent: Intent?): Boolean {
        PolicyController.scheduleSelfHealAccessibility(this)
        PolicyController.sendAccessibilityWatchdogAlert(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance == this) activeInstance = null
        mainHandler.removeCallbacks(videoHeartbeatRunnable)
        mainHandler.removeCallbacks(scrollSettleScanRunnable)
        mainHandler.removeCallbacks(fastRecheckRunnable)
        try { executor.shutdownNow() } catch (_: Exception) {}
        PolicyController.scheduleSelfHealAccessibility(this)
        PolicyController.sendAccessibilityWatchdogAlert(this)
        super.onDestroy()
    }

    override fun onInterrupt() {}
}