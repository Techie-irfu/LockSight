package com.locksight.guard

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.UserManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private fun formatDurationHm(ms: Long): String {
    val totalMin = (ms / 60000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return "${h}h ${m}m"
}

private data class DpcOption(
    val restriction: String,
    val title: String,
    val subtitle: String,
    val confirmMsg: String,
    val offDesc: String,
    val offDurations: List<Pair<Int, String>>
)

@Composable
fun VaultsTab(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onStartDpi: () -> Unit,
    onStopDpi: () -> Unit,
    onOpenAppPicker: (AppPickerRequest) -> Unit
) {
    val ctx = LocalContext.current
    val scrollState = rememberScrollState()
    val cardOffsets = remember { mutableStateMapOf<String, Int>() }

    var showLockVpnConfirm by remember { mutableStateOf(false) }
    var showLockMultiConfirm by remember { mutableStateOf(false) }
    var showLockAdbConfirm by remember { mutableStateOf(false) }
    var showRemoveDoConfirm by remember { mutableStateOf(false) }
    var showIroncladConfirm by remember { mutableStateOf(false) }
    var selectedIroncladMin by remember { mutableStateOf(30) }
    var dpcExpanded by remember { mutableStateOf(false) }

    var focusCooldownTarget by remember { mutableStateOf<String?>(null) }
    var pendingDpcEnable by remember { mutableStateOf<DpcOption?>(null) }
    var pendingDpcDisable by remember { mutableStateOf<DpcOption?>(null) }

    LaunchedEffect(state.pendingScrollTarget, cardOffsets.size) {
        val target = state.pendingScrollTarget ?: return@LaunchedEffect
        val y = cardOffsets[target]
        if (y != null) {
            if (target == "DPC") dpcExpanded = true
            scrollState.animateScrollTo(y)
            vm.clearScrollTarget()
        }
    }

    val installedTrustedPayApps = remember(state.autoSafePayCount, state.tickCounter / 10L) {
        val pm = ctx.packageManager
        PolicyController.getAutoSafePayPackages(ctx).mapNotNull { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() to pkg
            } catch (_: Exception) {
                null
            }
        }.sortedBy { it.first.lowercase() }
    }

    val widgetPayAppsCount = remember(state.tickCounter / 5L, state.autoSafePayCount) {
        PolicyController.getSafePayWidgetPackages(ctx).size.coerceAtMost(6)
    }

    val selectedFocusAppNames = remember(state.focusAppsCount, state.tickCounter / 10L) {
        val pm = ctx.packageManager
        PolicyController.getFocusBlockedApps(ctx).mapNotNull { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                null
            }
        }.sortedBy { it.lowercase() }
    }

    val dpcOptions = remember {
        listOf(
            DpcOption(
                restriction = UserManager.DISALLOW_CONFIG_DATE_TIME,
                title = "Lock Date & Time Settings",
                subtitle = "Stops moving the phone clock forward to cheat cooldowns",
                confirmMsg = "Android's Date & Time settings will stay locked to automatic network time. Turning this off later requires a 24h, 48h, or 72h countdown plus confirmation during Daylight (7 AM - 6 PM).",
                offDesc = "Protected with the same 24h / 48h / 72h Daylight + Network Time rule as Device Owner removal so nobody can unlock the clock early to skip cooldowns.",
                offDurations = listOf(1440 to "24h", 2880 to "48h", 4320 to "72h")
            ),
            DpcOption(
                restriction = UserManager.DISALLOW_SAFE_BOOT,
                title = "Block Android Safe Mode Boot",
                subtitle = "Prevents booting into Safe Mode to bypass Accessibility",
                confirmMsg = "Booting into Android Safe Mode will be disabled. Turning this off later requires a 12h, 24h, or 48h countdown plus confirmation during Daylight (7 AM - 6 PM).",
                offDesc = "Requires a 12h, 24h, or 48h countdown verified against network time, and can only be confirmed during Daylight (7 AM - 6 PM).",
                offDurations = listOf(720 to "12h", 1440 to "24h", 2880 to "48h")
            ),
            DpcOption(
                restriction = UserManager.DISALLOW_FACTORY_RESET,
                title = "Block Settings Factory Reset",
                subtitle = "Prevents impulsive wipes from Android Settings",
                confirmMsg = "Factory Reset from Android Settings will be disabled (hardware recovery remains available for real emergencies). Turning this off requires a 1h-3h cooldown.",
                offDesc = "To keep kernel restrictions tamper-resistant, turning this off requires a 1h, 2h, or 3h cooldown.",
                offDurations = listOf(60 to "1 Hour", 120 to "2 Hours", 180 to "3 Hours")
            ),
            DpcOption(
                restriction = UserManager.DISALLOW_INSTALL_APPS,
                title = "Strict Block: New App Installs",
                subtitle = "Blocks installing new browsers or APKs from Play Store or Files",
                confirmMsg = "Installing new apps from Play Store or APK files will be blocked until you wait out a 1h, 2h, or 3h cooldown.",
                offDesc = "To prevent impulsive new browser installs, turning this off requires a 1h, 2h, or 3h cooldown.",
                offDurations = listOf(60 to "1 Hour", 120 to "2 Hours", 180 to "3 Hours")
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. AUTO SAFE PAY & UPI CLEAN LAUNCHER
        GlassCard(
            modifier = Modifier.onGloballyPositioned { cardOffsets["SAFE_PAY"] = it.positionInParent().y.toInt() },
            borderColor = LSColors.Emerald.copy(alpha = 0.4f)
        ) {
            val sub = when {
                state.isSafePayActive -> String.format(Locale.US, "ACTIVE (%02d:%02d left)", state.safePayRemSec / 60, state.safePayRemSec % 60)
                state.isAutoSafePayEnabled && state.hasUsageStats && state.hasWriteSecure -> "Auto-Pause Ready (${state.autoSafePayCount} trusted apps)"
                else -> "Automatic Accessibility pause for strict UPI & banking apps"
            }
            CardHeaderRow(Icons.Rounded.CreditCard, LSColors.Emerald, "Auto Safe Pay & UPI Launcher", sub)

            ToggleSettingRow(
                title = "Automatic Background Pause",
                subtitle = if (state.isAutoSafePayEnabled)
                    "Enabled: pauses Accessibility while a selected payment app & UPI PIN screen are open, and restores it the instant you exit or open split-screen"
                else
                    "Disabled: only Clean Launch buttons or Home Screen Widgets will pause Accessibility",
                checked = state.isAutoSafePayEnabled,
                onCheckedChange = {
                    PolicyController.setAutoSafePayEnabled(ctx, it)
                    vm.refreshState()
                    onToast(if (it) "Automatic Safe Pay enabled." else "Automatic Safe Pay paused.")
                }
            )

            if (state.isAutoSafePayEnabled && !state.hasUsageStats) {
                PrimaryActionButton("Grant Usage Access (Required for Auto Safe Pay)", LSColors.Amber) {
                    try { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                }
            }

            OutlinedButton(
                onClick = {
                    PolicyController.getStrictPaymentAppsFastAsync(ctx) { apps ->
                        val saved = PolicyController.getAutoSafePayPackages(ctx)
                        onOpenAppPicker(AppPickerRequest("Select Trusted UPI & Bank Apps", apps, saved) { updated ->
                            PolicyController.setAutoSafePayPackages(ctx, updated)
                            vm.refreshState()
                        })
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Select Trusted Payment Apps (${state.autoSafePayCount})") }

            OutlinedButton(
                onClick = {
                    PolicyController.getStrictPaymentAppsFastAsync(ctx) { apps ->
                        val saved = PolicyController.getSafePayWidgetPackages(ctx)
                        onOpenAppPicker(AppPickerRequest("Choose Safe Pay Widget Apps (Max 6)", apps, saved) { updated ->
                            val trimmed = updated.take(6).toSet()
                            PolicyController.setSafePayWidgetPackages(ctx, trimmed)
                            onToast(
                                if (updated.size > 6) "Saved 6 apps for the Safe Pay Home Screen Widget."
                                else "Updated Safe Pay Widget (${trimmed.size} app(s))."
                            )
                            vm.refreshState()
                        })
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Safe Pay Widget Apps ($widgetPayAppsCount/6)", maxLines = 1) }

            if (installedTrustedPayApps.isNotEmpty()) {
                Text(
                    text = "1-Tap Clean Launch (also available on your Home Screen Widget & Quick Tile):",
                    color = LSColors.TextSecondary,
                    fontSize = 12.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    installedTrustedPayApps.forEach { (label, pkg) ->
                        PrimaryActionButton(
                            text = "Clean Launch $label",
                            containerColor = Color(0xFF0F766E),
                            icon = Icons.Rounded.PlayArrow
                        ) {
                            onToast(PolicyController.cleanLaunchPaymentApp(ctx, pkg))
                            vm.refreshState()
                        }
                    }
                }
            }

            if (state.isSafePayActive) {
                HorizontalDivider(color = LSColors.BorderSubtle)
                PrimaryActionButton("Exit Safe Pay & Restore Shield Now", LSColors.Blue) {
                    val res = PolicyController.setSafePaymentMode(ctx, false)
                    if (res == "NEEDS_ACCESSIBILITY") {
                        onToast("Turn LockSight ON in Accessibility to restore.")
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else onToast(res)
                    vm.refreshState()
                }
            }
        }

        // 2. FOCUS MODE & IRONCLAD LOCKDOWN (INDEPENDENT COOLDOWNS!)
        SectionTitle("Focus & Distraction Control")
        GlassCard(
            modifier = Modifier.onGloballyPositioned { cardOffsets["FOCUS"] = it.positionInParent().y.toInt() },
            borderColor = LSColors.Amber.copy(alpha = 0.35f)
        ) {
            val focusSub = if (state.ironcladRemMs > 0L) {
                "IRONCLAD LOCK ACTIVE (${(state.ironcladRemMs / 60000L) + 1}m left)"
            } else {
                "Block Reels, Shorts & distracting apps with Device Owner strength"
            }
            CardHeaderRow(Icons.Rounded.HourglassBottom, LSColors.Amber, "Focus Mode & Ironclad Lock", focusSub)

            val ytSuffix = formatToggleStatusSuffix(ctx, "focus_yt_shorts", state.tickCounter)
            ToggleSettingRow(
                title = "Block YouTube Shorts (All Variants)",
                subtitle = "Works on Stock, Morphe & ReVanced YouTube while keeping regular videos open$ytSuffix",
                checked = state.blockYtShorts,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        PolicyController.setYtShortsBlocked(ctx, true)
                        vm.refreshState()
                        onToast("YouTube Shorts blocking enabled.")
                    } else focusCooldownTarget = "yt"
                }
            )

            val igSuffix = formatToggleStatusSuffix(ctx, "focus_ig_reels", state.tickCounter)
            ToggleSettingRow(
                title = "Block Instagram Reels (Smart DM Safe)",
                subtitle = "Blocks the Reels tab and home-feed Reel scrolling while keeping DMs and settings usable$igSuffix",
                checked = state.blockIgReels,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        PolicyController.setIgReelsBlocked(ctx, true)
                        vm.refreshState()
                        onToast("Instagram Reels blocking enabled.")
                    } else focusCooldownTarget = "ig"
                }
            )

            HorizontalDivider(color = LSColors.BorderSubtle)
            OutlinedButton(
                onClick = {
                    PolicyController.getAllInstalledUserAppsAsync(ctx) { apps ->
                        val saved = PolicyController.getFocusBlockedApps(ctx)
                        onOpenAppPicker(AppPickerRequest("Select Distraction Apps for Focus Lock", apps, saved) { updated ->
                            PolicyController.setFocusBlockedApps(ctx, updated)
                            vm.refreshState()
                        })
                    }
                },
                enabled = state.ironcladRemMs == 0L,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Select Focus-Blocked Apps (${state.focusAppsCount})") }

            if (selectedFocusAppNames.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedFocusAppNames.forEach { appName ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LSColors.Amber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LSColors.Amber.copy(alpha = 0.35f))
                        ) {
                            Text(appName, color = LSColors.Amber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15 to "15m", 30 to "30m", 60 to "1h", 120 to "2h").forEach { (mins, lbl) ->
                    FilterChip(
                        selected = selectedIroncladMin == mins,
                        onClick = { if (state.ironcladRemMs == 0L) selectedIroncladMin = mins },
                        label = { Text(lbl, fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            PrimaryActionButton(
                text = if (state.ironcladRemMs > 0L) "Ironclad Lock Running (${(state.ironcladRemMs / 60000L) + 1}m left)"
                else "Start Ironclad Focus Lock (${selectedIroncladMin}m)",
                containerColor = LSColors.Amber,
                enabled = state.ironcladRemMs == 0L && state.focusAppsCount > 0,
                icon = Icons.Rounded.Lock
            ) { showIroncladConfirm = true }
        }

        // 3. NETWORK & VPN VAULTS
        SectionTitle("Network & System Vaults")
        GlassCard {
            CardHeaderRow(
                Icons.Rounded.Bolt,
                LSColors.Violet,
                "DPI Packet Fragmentation",
                if (state.isDpiActive) "Active (Always-On local SNI splitter)" else "Bypass ISP throttling without unlocking 3rd-party VPNs"
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartDpi,
                    enabled = !state.isDpiActive,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LSColors.Violet)
                ) { Text("Enable DPI") }

                OutlinedButton(
                    onClick = onStopDpi,
                    enabled = state.isDpiActive,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Stop DPI") }
            }
        }

        GlassCard {
            CardHeaderRow(
                Icons.Rounded.Movie,
                LSColors.Pink,
                "Creative Apps VPN Mode",
                when {
                    state.isCreativeVpnActive -> "ACTIVE (Browsers & loophole apps paused)"
                    state.isVpnLocked -> "Ready for CapCut, VN, Lightroom & Canva"
                    else -> "Lock Full VPN first to use Creative Mode"
                }
            )
            Text(
                text = "Temporarily opens VPN strictly for creative editors while pausing web browsers, Play Store installs, Telegram, Reddit, X, Discord, and torrent apps.",
                color = LSColors.TextSecondary,
                fontSize = 12.5.sp
            )
            if (state.isCreativeVpnActive) {
                PrimaryActionButton("Relock VPN & Restore All Browsers", LSColors.Emerald) {
                    onToast(PolicyController.setCreativeVpnMode(ctx, false))
                    vm.refreshState()
                }
            } else {
                PrimaryActionButton(
                    text = if (state.isVpnLocked) "Unlock VPN for Creative Editors" else "Lock Full VPN First",
                    containerColor = LSColors.Violet,
                    enabled = state.isVpnLocked
                ) {
                    onToast(PolicyController.setCreativeVpnMode(ctx, true))
                    vm.refreshState()
                }
            }
        }

        // FULL SYSTEM VPN ACCESS
        GlassCard(modifier = Modifier.onGloballyPositioned { cardOffsets["VPN"] = it.positionInParent().y.toInt() }) {
            val vpnSub = when {
                state.isCreativeVpnActive -> "Open via Creative VPN Mode"
                state.vpnActiveRemMin > 0L -> "UNLOCKED (${state.vpnActiveRemMin}m left)"
                state.vpnReadyRemMs > 0L -> "Countdown: ${formatDurationHm(state.vpnReadyRemMs)} left"
                state.vpnReadyNow && state.isDaylight -> "Ready to activate (7 AM - 6 PM)"
                state.vpnReadyNow -> "Countdown done • Waiting for Daylight (7 AM - 6 PM)"
                state.isVpnLocked -> "LOCKED (6h/12h Daylight timer)"
                else -> "UNLOCKED"
            }
            CardHeaderRow(Icons.Rounded.VpnKey, LSColors.Cyan, "Full System VPN Access", vpnSub)

            PrimaryActionButton(
                text = if (state.isVpnLocked && state.vpnActiveRemMin == 0L) "Full System VPN Locked" else "Lock Full VPN Immediately",
                containerColor = LSColors.Red,
                enabled = state.isOwner && (!state.isVpnLocked || state.vpnActiveRemMin > 0L)
            ) { showLockVpnConfirm = true }

            val vpnRunning = state.vpnReadyRemMs > 0L
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (vpnRunning && state.vpnCountdownHours == 6) onToast(PolicyController.cancelFullVpnCountdown(ctx))
                        else { PolicyController.startFullVpnCountdown(ctx, 6) { vm.refreshState() }; onToast("6-Hour Full VPN countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isVpnLocked && state.vpnActiveRemMin == 0L && (!vpnRunning || state.vpnCountdownHours == 6),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (vpnRunning && state.vpnCountdownHours == 6) LSColors.Red else LSColors.Blue)
                ) { Text(if (vpnRunning && state.vpnCountdownHours == 6) "Cancel 6h" else "Start 6h") }

                Button(
                    onClick = {
                        if (vpnRunning && state.vpnCountdownHours == 12) onToast(PolicyController.cancelFullVpnCountdown(ctx))
                        else { PolicyController.startFullVpnCountdown(ctx, 12) { vm.refreshState() }; onToast("12-Hour Full VPN countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isVpnLocked && state.vpnActiveRemMin == 0L && (!vpnRunning || state.vpnCountdownHours == 12),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (vpnRunning && state.vpnCountdownHours == 12) LSColors.Red else Color(0xFF1D4ED8))
                ) { Text(if (vpnRunning && state.vpnCountdownHours == 12) "Cancel 12h" else "Start 12h") }
            }

            PrimaryActionButton(
                text = if (state.vpnReadyNow && !state.isDaylight) "Waiting for Daylight (7 AM - 6 PM)" else "Activate 1-Hour Full VPN Window",
                containerColor = LSColors.Emerald,
                enabled = state.vpnReadyNow && state.isDaylight
            ) { onToast(PolicyController.activateFullVpnWindow(ctx, 60) { vm.refreshState() }) }
        }

        // MULTI-USER & SYSTEM CLONER VAULT
        GlassCard(modifier = Modifier.onGloballyPositioned { cardOffsets["MULTI_USER"] = it.positionInParent().y.toInt() }) {
            val mSub = when {
                state.multiActiveRemMin > 0L -> "UNLOCKED (${state.multiActiveRemMin}m left • Auto-relocks)"
                !state.isMultiUserLocked -> "Optional • Currently Unlocked"
                state.multiReadyRemMs > 0L -> "Countdown: ${formatDurationHm(state.multiReadyRemMs)} left"
                state.multiReadyNow && state.isDaylight -> "Ready to activate (7 AM - 6 PM)"
                state.multiReadyNow -> "Waiting for Daylight (7 AM - 6 PM)"
                else -> "LOCKED (Guest, System Cloner & Private Space blocked)"
            }
            CardHeaderRow(Icons.Rounded.Group, LSColors.Pink, "Multi-User & System Cloner Vault", mSub)
            Text(
                text = "Blocks creating Guest Mode, Multiple Users, and Private Space while built-in file vaults (Private Safe, Hidden Album, Files Safe Folder) remain usable. Unlocks 1 hour in Daylight then auto-relocks.",
                color = LSColors.TextSecondary,
                fontSize = 12.5.sp
            )

            PrimaryActionButton(
                text = if (state.isMultiUserLocked && state.multiActiveRemMin == 0L) "Multi-User Vault Locked" else "Lock Multi-User & System Cloner",
                containerColor = LSColors.Pink,
                enabled = state.isOwner && (!state.isMultiUserLocked || state.multiActiveRemMin > 0L)
            ) { showLockMultiConfirm = true }

            val mRun = state.multiReadyRemMs > 0L
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (mRun && state.multiCountdownHours == 6) onToast(PolicyController.cancelMultiUserCountdown(ctx))
                        else { PolicyController.startMultiUserUnlockCountdown(ctx, 6) { vm.refreshState() }; onToast("6-Hour Multi-User countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isMultiUserLocked && state.multiActiveRemMin == 0L && (!mRun || state.multiCountdownHours == 6),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (mRun && state.multiCountdownHours == 6) LSColors.Red else Color(0xFF334155))
                ) { Text(if (mRun && state.multiCountdownHours == 6) "Cancel 6h" else "Start 6h") }

                Button(
                    onClick = {
                        if (mRun && state.multiCountdownHours == 12) onToast(PolicyController.cancelMultiUserCountdown(ctx))
                        else { PolicyController.startMultiUserUnlockCountdown(ctx, 12) { vm.refreshState() }; onToast("12-Hour Multi-User countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isMultiUserLocked && state.multiActiveRemMin == 0L && (!mRun || state.multiCountdownHours == 12),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (mRun && state.multiCountdownHours == 12) LSColors.Red else Color(0xFF1E293B))
                ) { Text(if (mRun && state.multiCountdownHours == 12) "Cancel 12h" else "Start 12h") }
            }

            PrimaryActionButton(
                text = if (state.multiReadyNow && !state.isDaylight) "Waiting for Daylight (7 AM - 6 PM)" else "Activate 1-Hour Multi-User Window",
                containerColor = LSColors.Emerald,
                enabled = state.multiReadyNow && state.isDaylight
            ) { onToast(PolicyController.unlockMultiUserNow(ctx) { vm.refreshState() }) }
        }

        // OPTIONAL ADB & DEVELOPER OPTIONS VAULT
        GlassCard(modifier = Modifier.onGloballyPositioned { cardOffsets["ADB"] = it.positionInParent().y.toInt() }) {
            val aSub = when {
                state.adbActiveRemMin > 0L -> "ADB UNLOCKED (${state.adbActiveRemMin}m left)"
                state.adbReadyRemMs > 0L -> "Countdown: ${formatDurationHm(state.adbReadyRemMs)} left"
                state.adbReadyNow && state.isDaylight -> "Ready to activate (7 AM - 6 PM)"
                state.adbReadyNow -> "Waiting for Daylight (7 AM - 6 PM)"
                state.isAdbLocked -> "LOCKED (USB & Wireless ADB disabled)"
                else -> "Optional • Currently Unlocked"
            }
            CardHeaderRow(Icons.Rounded.Terminal, LSColors.Amber, "ADB & Developer Options (Optional)", aSub)
            Text(
                text = "Optional extra seal against local Wireless ADB (Shizuku/LADB) tampering. Keep unlocked if you regularly use USB debugging.",
                color = LSColors.TextSecondary,
                fontSize = 12.5.sp
            )

            PrimaryActionButton(
                text = if (state.isAdbLocked && state.adbActiveRemMin == 0L) "ADB & Developer Options Locked" else "Lock ADB & Developer Options",
                containerColor = LSColors.Red,
                enabled = state.isOwner && (!state.isAdbLocked || state.adbActiveRemMin > 0L)
            ) { showLockAdbConfirm = true }

            val aRun = state.adbReadyRemMs > 0L
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (aRun && state.adbCountdownHours == 6) onToast(PolicyController.cancelAdbCountdown(ctx))
                        else { PolicyController.startAdbCountdown(ctx, 6) { vm.refreshState() }; onToast("6-Hour ADB countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isAdbLocked && state.adbActiveRemMin == 0L && (!aRun || state.adbCountdownHours == 6),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (aRun && state.adbCountdownHours == 6) LSColors.Red else LSColors.Amber)
                ) { Text(if (aRun && state.adbCountdownHours == 6) "Cancel 6h" else "Start 6h") }

                Button(
                    onClick = {
                        if (aRun && state.adbCountdownHours == 12) onToast(PolicyController.cancelAdbCountdown(ctx))
                        else { PolicyController.startAdbCountdown(ctx, 12) { vm.refreshState() }; onToast("12-Hour ADB countdown started.") }
                        vm.refreshState()
                    },
                    enabled = state.isAdbLocked && state.adbActiveRemMin == 0L && (!aRun || state.adbCountdownHours == 12),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (aRun && state.adbCountdownHours == 12) LSColors.Red else Color(0xFFD97706))
                ) { Text(if (aRun && state.adbCountdownHours == 12) "Cancel 12h" else "Start 12h") }
            }

            PrimaryActionButton(
                text = if (state.adbReadyNow && !state.isDaylight) "Waiting for Daylight (7 AM - 6 PM)" else "Activate 1-Hour ADB Window",
                containerColor = LSColors.Emerald,
                enabled = state.adbReadyNow && state.isDaylight
            ) { onToast(PolicyController.activateAdbWindow1Hour(ctx) { vm.refreshState() }) }

            if (state.adbActiveRemMin > 0L) {
                OutlinedButton(
                    onClick = { onToast(PolicyController.extendAdb1Hour(ctx)); vm.refreshState() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Extend Active ADB by +1 Hour (Daytime)") }
            }
        }

        // 4. ADVANCED OS VAULT (HARDENED DPC RESTRICTIONS)
        GlassCard(modifier = Modifier.onGloballyPositioned { cardOffsets["DPC"] = it.positionInParent().y.toInt() }) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { dpcExpanded = !dpcExpanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    CardHeaderRow(
                        Icons.Rounded.AdminPanelSettings,
                        LSColors.Cyan,
                        "Advanced OS Vault (DPC)",
                        if (state.isOwner) "Kernel switches with Daylight + Network-Time cooldowns"
                        else "Requires Device Owner to toggle OS restrictions"
                    )
                }
                Icon(if (dpcExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = LSColors.TextSecondary)
            }

            AnimatedVisibility(visible = dpcExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dpcOptions.forEach { opt ->
                        val active = PolicyController.isDpcRestrictionActive(ctx, opt.restriction)
                        val suffix = formatToggleStatusSuffix(ctx, "dpc_${opt.restriction}", state.tickCounter)
                        ToggleSettingRow(
                            title = opt.title,
                            subtitle = opt.subtitle + suffix,
                            checked = active,
                            enabled = state.isOwner,
                            onCheckedChange = { wantOn ->
                                if (wantOn) pendingDpcEnable = opt else pendingDpcDisable = opt
                            }
                        )
                    }
                }
            }
        }

        // 5. NETWORK-TIME & CLOCK-SAFE REMOVE DEVICE OWNER (24H / 48H / 72H DAYLIGHT)
        if (state.isOwner) {
            SectionTitle("Device Owner Exit")
            GlassCard(
                modifier = Modifier.onGloballyPositioned { cardOffsets["REMOVE_DO"] = it.positionInParent().y.toInt() },
                borderColor = LSColors.Red.copy(alpha = 0.45f)
            ) {
                val rSub = when {
                    !state.isSealed -> "Setup not sealed yet • Ready to remove anytime"
                    state.removeDoRemMs > 0L -> "Removal Countdown: ${formatDurationHm(state.removeDoRemMs)} left"
                    state.removeDoReadyNow && !state.networkTimeVerified -> "Rebooted • Connect internet to verify real time"
                    state.removeDoReadyNow && state.isDaylight -> "Countdown complete • Tap below to confirm"
                    state.removeDoReadyNow -> "Countdown done • Waiting for Daylight (7 AM - 6 PM)"
                    else -> "Protected by network-time ${state.removeDoPreferredHours}h Daylight cooldown"
                }
                CardHeaderRow(Icons.Rounded.LockOpen, LSColors.Red, "Remove Device Owner & Uninstall", rSub)
                Text(
                    text = "Cleanly clears every OS lock, resets Private DNS to automatic, and releases Device Owner without a factory reset.",
                    color = LSColors.TextSecondary,
                    fontSize = 12.5.sp
                )

                Text("Removal Delay Strength:", color = LSColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(24 to "24h", 48 to "48h (Rec)", 72 to "72h").forEach { (hrs, lbl) ->
                        FilterChip(
                            selected = state.removeDoPreferredHours == hrs,
                            onClick = { onToast(PolicyController.setPreferredRemovalCooldownHours(ctx, hrs)); vm.refreshState() },
                            label = { Text(lbl, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (state.isSealed) {
                    val running = state.removeDoRemMs > 0L
                    PrimaryActionButton(
                        text = if (running) "Cancel Removal Countdown" else "Start ${state.removeDoPreferredHours}-Hour Removal Countdown",
                        containerColor = if (running) LSColors.Red else Color(0xFF334155)
                    ) {
                        if (running) onToast(PolicyController.cancelRemoveDeviceOwnerCountdown(ctx))
                        else {
                            PolicyController.startRemoveDeviceOwnerCountdown(ctx, state.removeDoPreferredHours) { vm.refreshState() }
                            onToast("${state.removeDoPreferredHours}-hour removal countdown started.")
                        }
                        vm.refreshState()
                    }
                }

                if (state.removeDoReadyNow && !state.networkTimeVerified && state.isSealed) {
                    PrimaryActionButton("Verify Internet Time Now", LSColors.Cyan) {
                        vm.syncNetworkTime { ok ->
                            onToast(if (ok) "Network time verified!" else "Connect to internet to verify real time.")
                        }
                    }
                } else {
                    PrimaryActionButton(
                        text = if (state.removeDoReadyNow && !state.isDaylight && state.isSealed) "Waiting for Daylight (7 AM - 6 PM)"
                        else "Remove Device Owner & Clear All Locks",
                        containerColor = Color(0xFFDC2626),
                        enabled = state.canRemoveDoNow
                    ) { showRemoveDoConfirm = true }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    // Focus Mode Cooldown Dialogs (10m / 30m / 1h)
    if (focusCooldownTarget == "yt") {
        ProtectedToggleCooldownDialog(
            title = "Block YouTube Shorts",
            description = "Choose a brief cooldown before turning off YouTube Shorts blocking so you don't disable it on impulse.",
            cooldownKey = "focus_yt_shorts",
            durationOptionsMinutes = listOf(10 to "10m", 30 to "30m", 60 to "1 Hour"),
            onDismiss = { focusCooldownTarget = null },
            onTurnOffConfirmed = {
                PolicyController.setYtShortsBlocked(ctx, false)
                vm.refreshState()
                onToast("YouTube Shorts blocking turned off.")
            },
            onChanged = { msg -> onToast(msg); vm.refreshState() }
        )
    }
    if (focusCooldownTarget == "ig") {
        ProtectedToggleCooldownDialog(
            title = "Block Instagram Reels",
            description = "Choose a brief cooldown before turning off Instagram Reels blocking so you don't disable it on impulse.",
            cooldownKey = "focus_ig_reels",
            durationOptionsMinutes = listOf(10 to "10m", 30 to "30m", 60 to "1 Hour"),
            onDismiss = { focusCooldownTarget = null },
            onTurnOffConfirmed = {
                PolicyController.setIgReelsBlocked(ctx, false)
                vm.refreshState()
                onToast("Instagram Reels blocking turned off.")
            },
            onChanged = { msg -> onToast(msg); vm.refreshState() }
        )
    }

    // DPC Confirmation ON Dialog
    pendingDpcEnable?.let { opt ->
        LockConfirmDialog(
            title = "Enable ${opt.title}?",
            message = opt.confirmMsg,
            checkboxLabel = "I understand and want to enable this kernel restriction.",
            confirmText = "Enable Lock",
            confirmColor = LSColors.Cyan,
            onDismiss = { pendingDpcEnable = null },
            onConfirm = {
                onToast(PolicyController.setDpcRestriction(ctx, opt.restriction, true))
                vm.refreshState()
            }
        )
    }

    // DPC Cooldown OFF Dialog (24h-72h Daylight for Date/Time, 12h-48h Daylight for Safe Boot, 1h-3h for others)
    pendingDpcDisable?.let { opt ->
        ProtectedToggleCooldownDialog(
            title = opt.title,
            description = opt.offDesc,
            cooldownKey = "dpc_${opt.restriction}",
            durationOptionsMinutes = opt.offDurations,
            onDismiss = { pendingDpcDisable = null },
            onTurnOffConfirmed = {
                onToast(PolicyController.setDpcRestriction(ctx, opt.restriction, false))
                vm.refreshState()
            },
            onChanged = { msg -> onToast(msg); vm.refreshState() }
        )
    }

    if (showLockVpnConfirm) {
        LockConfirmDialog(
            title = "Lock Full System VPN?",
            message = "Third-party VPN apps will be blocked so they cannot bypass NextDNS. Unlocking later requires a 6h/12h Daylight countdown (Creative VPN Mode stays available for editors).",
            checkboxLabel = "I understand and want to lock VPN now.",
            confirmText = "Lock VPN",
            onDismiss = { showLockVpnConfirm = false },
            onConfirm = { onToast(PolicyController.lockFullVpnNow(ctx)); vm.refreshState() }
        )
    }

    if (showLockMultiConfirm) {
        LockConfirmDialog(
            title = "Lock Multi-User & System Cloner?",
            message = "Blocks adding Multiple Users, Guest Mode, System Cloner, and Private Space behind a 6h/12h Daylight timer. OnePlus Private Safe stays usable.",
            checkboxLabel = "I understand and want to lock secondary spaces.",
            confirmText = "Lock Vault",
            confirmColor = LSColors.Pink,
            onDismiss = { showLockMultiConfirm = false },
            onConfirm = { onToast(PolicyController.lockMultiUserAndClonerNow(ctx)); vm.refreshState() }
        )
    }

    if (showLockAdbConfirm) {
        LockConfirmDialog(
            title = "Lock ADB & Developer Options?",
            message = "Disables USB Debugging and Wireless ADB behind a 6h/12h Daylight timer. Only lock this after verifying your setup works smoothly.",
            checkboxLabel = "My setup is working and I want to lock ADB.",
            confirmText = "Lock ADB",
            onDismiss = { showLockAdbConfirm = false },
            onConfirm = { onToast(PolicyController.lockAdbImmediately(ctx)); vm.refreshState() }
        )
    }

    if (showIroncladConfirm) {
        LockConfirmDialog(
            title = "Start Ironclad Focus Lock?",
            message = "Your ${state.focusAppsCount} selected distraction app(s) will be paused for $selectedIroncladMin minutes and cannot be opened early.",
            checkboxLabel = "Lock my selected distraction apps for $selectedIroncladMin minutes.",
            confirmText = "Start Focus Lock",
            confirmColor = LSColors.Amber,
            onDismiss = { showIroncladConfirm = false },
            onConfirm = { onToast(PolicyController.startIroncladLockdown(ctx, selectedIroncladMin)); vm.refreshState() }
        )
    }

    if (showRemoveDoConfirm) {
        LockConfirmDialog(
            title = "Remove Device Owner?",
            message = "This will clear every LockSight OS restriction, reset Private DNS to automatic, restore all paused apps, and release Device Owner so you can uninstall LockSight normally.",
            checkboxLabel = "I want to remove Device Owner and clear all locks.",
            confirmText = "Remove Now",
            onDismiss = { showRemoveDoConfirm = false },
            onConfirm = {
                val (_, msg) = PolicyController.relinquishDeviceOwnerCleanly(ctx)
                onToast(msg)
                vm.refreshState()
            }
        )
    }
}

@Composable
fun ZenTab(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onSetLockTask: (Boolean) -> Unit,
    onOpenArcade: () -> Unit
) {
    val ctx = LocalContext.current
    var showResetStreakDialog by remember { mutableStateOf(false) }
    var sanctuaryMinutes by remember { mutableStateOf(5) }
    var activeSanctuaryMin by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LSColors.SurfaceCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to "Sanctuary & Arcade", 1 to "Daily Reminders").forEach { (idx, label) ->
                val active = state.zenSubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) LSColors.Blue else Color.Transparent)
                        .clickable { vm.selectZenSubTab(idx) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (active) Color.White else LSColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.zenSubTab == 0) {
            val rank = when {
                state.cleanDays >= 90 -> "Master of the Self (90+ Days)"
                state.cleanDays >= 30 -> "Iron Discipline (30+ Days)"
                state.cleanDays >= 14 -> "Dopamine Rewired (14+ Days)"
                state.cleanDays >= 7 -> "First Week Conquered (7+ Days)"
                state.cleanDays >= 3 -> "Breaking the Loop (3+ Days)"
                else -> "Foundation Builder (Day ${state.cleanDays + 1})"
            }
            GlassCard(borderColor = LSColors.Amber.copy(alpha = 0.4f)) {
                CardHeaderRow(Icons.Rounded.LocalFireDepartment, LSColors.Amber, "${state.cleanDays}d • ${state.cleanHours}h • ${state.cleanMins}m", "Rank: $rank")
                Text("Every clean hour physically rewires your dopamine baseline and restores clarity. Guard your streak.", color = LSColors.TextSecondary, fontSize = 13.sp)
                OutlinedButton(onClick = { showResetStreakDialog = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Reset Clean Streak Pledge", color = LSColors.TextSecondary)
                }
            }

            GlassCard(borderColor = LSColors.Emerald.copy(alpha = 0.4f)) {
                CardHeaderRow(Icons.Rounded.SelfImprovement, LSColors.Emerald, "Zen Sanctuary Lockout", "Fullscreen urge lockout + nature audio & box breathing")
                Text(
                    text = "When a strong wave hits, lock your phone into a calm sanctuary for a few minutes with guided 4-4-4 breathing, nature soundscapes, and working emergency call access.",
                    color = LSColors.TextSecondary,
                    fontSize = 13.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = sanctuaryMinutes == mins,
                            onClick = { sanctuaryMinutes = mins },
                            label = { Text("${mins}m", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                PrimaryActionButton("Enter ${sanctuaryMinutes}-Min Zen Sanctuary", LSColors.Emerald, icon = Icons.Rounded.SelfImprovement) {
                    activeSanctuaryMin = sanctuaryMinutes
                }
            }

            GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.4f)) {
                CardHeaderRow(Icons.Rounded.SportsEsports, LSColors.Cyan, "Zen Focus Arcade", "5 polished offline mini-games to break urges & reset focus")
                Text(
                    text = "Play distraction-free offline arcade games (2048, Snake, Neon Bricks, Memory Pulse, and Flappy Pulse) whenever boredom or stress triggers an urge.",
                    color = LSColors.TextSecondary,
                    fontSize = 13.sp
                )
                PrimaryActionButton("Open Focus Arcade", LSColors.Blue, icon = Icons.Rounded.SportsEsports) { onOpenArcade() }
            }
        } else {
            GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.35f)) {
                ToggleSettingRow(
                    title = "Daily Morning Reminder Notifications",
                    subtitle = "Syncs fresh daily reflections & verses automatically from LockSight's free GitHub feed (zero tracking)",
                    checked = state.dailyPushEnabled,
                    onCheckedChange = {
                        vm.setDailyPushEnabled(it)
                        onToast(if (it) "Daily morning reminders enabled." else "Daily morning notifications paused.")
                    }
                )
            }

            val effectiveFaith = if (state.selectedFaith == "Hidden") "Universal" else state.selectedFaith
            val habits = when (effectiveFaith) {
                "Islamic" -> listOf(
                    "Guarded my gaze (Hifz al-Basar) on screens and in public today",
                    "Prayed obligatory Salah on time with focus (Khushu')",
                    "Recited Morning & Evening Adhkar / Istighfar",
                    "Read and reflected on at least 5 verses of the Quran",
                    "Kept my phone away from bed in the dark"
                )
                "Hindu" -> listOf(
                    "Practiced Indriya-Jaya (sense restraint) over digital triggers",
                    "Completed morning meditation, Japa, or Surya Namaskar",
                    "Read 2 verses of the Bhagavad Gita with reflection",
                    "Channeled vital energy (Ojas) into exercise or study",
                    "Avoided late-night mindless scrolling"
                )
                "Christian" -> listOf(
                    "Kept my covenant with my eyes (Job 31:1) today",
                    "Spent time in prayer and Scripture reading",
                    "Turned away from the first appearance of temptation immediately",
                    "Served family or work with integrity and focus",
                    "Kept screens out of the bedroom before sleep"
                )
                else -> listOf(
                    "Zero explicit searches or trigger-seeking today",
                    "Completed 30+ minutes of physical exercise or outdoor walk",
                    "Protected deep work or study hours from distractions",
                    "Practiced urge-surfing when stressed or bored",
                    "No screens in bed 30 minutes before sleep"
                )
            }

            GlassCard(borderColor = LSColors.Emerald.copy(alpha = 0.35f)) {
                CardHeaderRow(Icons.Rounded.CheckCircle, LSColors.Emerald, "Daily Fortress (${state.todayCompletedHabits.size}/${habits.size})", "Path: $effectiveFaith • Resets at midnight")
                habits.forEachIndexed { idx, habit ->
                    val checked = state.todayCompletedHabits.contains("h_$idx")
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.toggleHabit(idx) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { vm.toggleHabit(idx) }, colors = CheckboxDefaults.colors(checkedColor = LSColors.Emerald))
                        Text(habit, color = if (checked) LSColors.TextMuted else LSColors.TextPrimary, fontSize = 13.sp)
                    }
                }
            }

            val sourceList = state.allReminders.ifEmpty { vm.offlineReminders }
            val displayList = sourceList.filter { effectiveFaith == "All" || it.tradition == effectiveFaith }.ifEmpty { sourceList }
            displayList.forEach { item ->
                GlassCard {
                    Text(item.categoryBadge, color = LSColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Text(item.title, color = LSColors.TextPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF0A2126), border = BorderStroke(1.dp, Color(0xFF134E4A))) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.arabicOrOriginal.isNotBlank()) {
                                Text(item.arabicOrOriginal, color = Color(0xFF6EE7B7), fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                            Text(item.quote, color = Color(0xFFECFDF5), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text(item.source, color = LSColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(item.actionStep, color = LSColors.TextSecondary, fontSize = 13.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.tags.take(2).forEach { tag ->
                                Surface(shape = RoundedCornerShape(8.dp), color = LSColors.SurfaceInput) {
                                    Text(tag, color = LSColors.Cyan, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                        TextButton(onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${item.quote}\n- ${item.source}\n\nShared via LockSight")
                            }
                            ctx.startActivity(Intent.createChooser(shareIntent, "Share Reminder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showResetStreakDialog) {
        AlertDialog(
            onDismissRequest = { showResetStreakDialog = false },
            containerColor = LSColors.SurfaceElevated,
            title = { Text("Reset Clean Streak?", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Every sincere return is a fresh start. Reset your clean streak counter to Day 0 right now?", color = LSColors.TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        PolicyController.prefs(ctx).edit().putLong("clean_streak_start", System.currentTimeMillis()).commit()
                        showResetStreakDialog = false
                        vm.refreshState()
                        onToast("New pledge started. Stay steadfast.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LSColors.Emerald)
                ) { Text("Start Fresh") }
            },
            dismissButton = { TextButton(onClick = { showResetStreakDialog = false }) { Text("Cancel") } }
        )
    }

    activeSanctuaryMin?.let { mins ->
        ZenSanctuaryFullscreenDialog(
            minutes = mins,
            reminders = state.allReminders.ifEmpty { vm.offlineReminders },
            faith = state.selectedFaith,
            onSetLockTask = onSetLockTask,
            onFinish = {
                activeSanctuaryMin = null
                onToast("Zen Sanctuary complete! You conquered the urge.")
            }
        )
    }
}

@Composable
private fun ZenSanctuaryFullscreenDialog(
    minutes: Int,
    reminders: List<SpiritualReminder>,
    faith: String,
    onSetLockTask: (Boolean) -> Unit,
    onFinish: () -> Unit
) {
    val ctx = LocalContext.current
    val quotes = remember(faith, reminders) {
        reminders.filter { faith == "All" || faith == "Hidden" || it.tradition == faith }.ifEmpty { reminders }
    }
    var quoteIdx by remember { mutableStateOf(Random.nextInt(quotes.size)) }
    var remainingSec by remember { mutableStateOf(minutes * 60) }
    var soundMode by remember { mutableStateOf(0) }
    val soundLabels = listOf("Forest Birds", "Gentle Rain", "Ocean Waves", "Mountain Wind", "Muted")

    DisposableEffect(Unit) {
        onSetLockTask(true)
        onDispose { onSetLockTask(false) }
    }

    DisposableEffect(soundMode) {
        var player: MediaPlayer? = null
        var synthRunning = false
        var synthThread: Thread? = null

        if (soundMode != 4) {
            val rawNames = listOf("zen_birds", "zen_rain", "zen_ocean", "zen_wind")
            val resId = ctx.resources.getIdentifier(rawNames.getOrElse(soundMode) { "zen_birds" }, "raw", ctx.packageName)
            if (resId != 0) {
                try { player = MediaPlayer.create(ctx, resId)?.apply { isLooping = true; start() } } catch (_: Exception) {}
            } else {
                synthRunning = true
                synthThread = Thread {
                    val sr = 22050
                    val bufSize = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(2048)
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sr).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(bufSize).build()
                    val notes = doubleArrayOf(261.63, 293.66, 329.63, 392.0, 440.0, 528.0)
                    var freq = 528.0; var age = 0.0; var p1 = 0.0; var p2 = 0.0; var pc = 0.0
                    val dt = 1.0 / sr; val buf = ShortArray(1024)
                    try {
                        track.play()
                        while (synthRunning) {
                            for (i in buf.indices) {
                                age += dt
                                if (age >= 2.8) { age = 0.0; freq = notes[Random.nextInt(notes.size)] }
                                val v = (sin(pc) * exp(-2.2 * age) * 0.32) + (sin(p1) * 0.16) + (sin(p2) * 0.10)
                                p1 += 2.0 * Math.PI * 174.0 * dt
                                p2 += 2.0 * Math.PI * 261.63 * dt
                                pc += 2.0 * Math.PI * freq * dt
                                buf[i] = (v.coerceIn(-0.85, 0.85) * 14000).toInt().toShort()
                            }
                            track.write(buf, 0, buf.size)
                        }
                    } catch (_: Exception) {
                    } finally {
                        try { track.stop(); track.release() } catch (_: Exception) {}
                    }
                }.apply { start() }
            }
        }
        onDispose {
            synthRunning = false
            synthThread = null
            try { player?.stop(); player?.release() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        while (remainingSec > 0) {
            delay(1000L)
            remainingSec--
        }
        onFinish()
    }

    val cycle = remainingSec % 12
    val breathLabel = when {
        cycle >= 8 -> "INHALE SLOWLY (${cycle - 7}s)"
        cycle >= 4 -> "HOLD & CLEAR YOUR MIND (${cycle - 3}s)"
        else -> "EXHALE & LET GO (${cycle + 1}s)"
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xFF050811)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("ZEN SANCTUARY LOCK ACTIVE", color = LSColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(12.dp))
            Text(String.format(Locale.US, "%02d:%02d", remainingSec / 60, remainingSec % 60), color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(16.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = LSColors.Cyan.copy(alpha = 0.14f), border = BorderStroke(1.dp, LSColors.Cyan.copy(alpha = 0.4f))) {
                Text(breathLabel, color = LSColors.Cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            }
            Spacer(Modifier.height(22.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { quoteIdx = (quoteIdx + 1) % quotes.size },
                shape = RoundedCornerShape(16.dp),
                color = LSColors.SurfaceCard,
                border = BorderStroke(1.dp, LSColors.BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(quotes[quoteIdx].quote, color = LSColors.TextPrimary, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("${quotes[quoteIdx].source} • Tap for next", color = LSColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryActionButton(
                text = "Nature Audio: ${soundLabels[soundMode]} (Tap to Switch)",
                containerColor = LSColors.Blue,
                icon = if (soundMode == 4) Icons.Rounded.MusicOff else Icons.Rounded.MusicNote
            ) { soundMode = (soundMode + 1) % 5 }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val opened = PolicyController.launchEmergencyDialer(ctx)
                    if (!opened) {
                        Toast.makeText(ctx, "No phone dialer found on this device.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Call, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Emergency Call Dialer")
            }
        }
    }
}