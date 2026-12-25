package com.locksight.guard

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

// =========================================================================
// 1. FIRST-LAUNCH ONBOARDING WIZARD (SHIZUKU + UNIVERSAL EXTRA-USER CLEANER)
// =========================================================================
@Composable
fun OnboardingScreen(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onRequestNotifPerm: () -> Unit,
    onOpenLanguagePicker: () -> Unit
) {
    val ctx = LocalContext.current
    var step by remember(state.onboardingStartStep) { mutableStateOf(state.onboardingStartStep) }
    var showRemoveExtraUsersConfirm by remember { mutableStateOf(false) }
    val totalSteps = 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LSColors.BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(totalSteps) { i ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (i == step) 26.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) LSColors.Cyan else LSColors.BorderSubtle)
                    )
                }
            }
            TextButton(onClick = { vm.completeOnboarding() }) {
                Text("Skip Setup", color = LSColors.TextSecondary, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (step) {
                0 -> {
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        LockSightLogoBadge(modifier = Modifier.size(72.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Welcome to LockSight", color = LSColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Zero subscriptions, zero cloud tracking, and built to stay strong at 2 AM while keeping your phone fast for everyday life.",
                            color = LSColors.TextSecondary,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    GlassCard {
                        CardHeaderRow(Icons.Rounded.Language, LSColors.Amber, "App Language", "Choose your preferred display language")
                        OutlinedButton(onClick = onOpenLanguagePicker, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Text("Change Language (${state.selectedLangCode.uppercase()})")
                        }
                    }

                    GlassCard {
                        CardHeaderRow(Icons.Rounded.Favorite, LSColors.Emerald, "Daily Reflection Path", "Personalize Home reflections & daily checklist")
                        val paths = listOf("Islamic", "Hindu", "Christian", "Universal", "All", "Hidden")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            paths.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { faith ->
                                        FilterChip(
                                            selected = state.selectedFaith == faith,
                                            onClick = {
                                                PolicyController.prefs(ctx).edit()
                                                    .putString("tradition_filter", faith)
                                                    .putBoolean("faith_chosen_once", true)
                                                    .commit()
                                                vm.refreshState()
                                            },
                                            label = { Text(faith) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (state.isOwner) {
                        GlassCard(borderColor = LSColors.Emerald.copy(alpha = 0.55f)) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(68.dp).clip(CircleShape).background(LSColors.Emerald.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.VerifiedUser, null, tint = LSColors.Emerald, modifier = Modifier.size(40.dp))
                                }
                                Text("Device Owner Core Active!", color = LSColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = "LockSight successfully received Enterprise Device Owner privileges while keeping your accounts intact. Google Backup and Quick Share have been restored automatically.",
                                    color = LSColors.TextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp
                                )
                                StatusBadge("ENTERPRISE SHIELD READY", true)
                            }
                        }
                    } else {
                        Text("Activate Enterprise Shield", color = LSColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "LockSight activates Device Owner without removing your Google or WhatsApp accounts. Only extra secondary profiles (Clone Apps User 999, Private Space User 10/12, Guest, or Secure Folder) need to be cleared first.",
                            color = LSColors.TextSecondary,
                            fontSize = 13.sp
                        )

                        GlassCard(borderColor = if (state.shizukuExtraUsersDetected != null) LSColors.Amber.copy(alpha = 0.65f) else LSColors.Cyan.copy(alpha = 0.4f)) {
                            CardHeaderRow(Icons.Rounded.RocketLaunch, LSColors.Cyan, "Option 1: On-Device via Shizuku (No PC)", "Pair Shizuku once from your notification shade")
                            val shizukuInstalled = ShizukuHelper.isShizukuInstalled(ctx)
                            val shizukuRunning = state.isShizukuReady
                            val hasPerm = ShizukuHelper.hasShizukuPermission()

                            if (!shizukuInstalled) {
                                Text("Install Shizuku from Play Store or GitHub, pair via Wireless Debugging, then return here.", color = LSColors.TextSecondary, fontSize = 12.5.sp)
                            } else if (!shizukuRunning) {
                                Text("Open Shizuku and tap Start via Wireless Debugging, then tap Refresh below.", color = LSColors.Amber, fontSize = 12.5.sp)
                                OutlinedButton(onClick = { vm.refreshState() }, modifier = Modifier.fillMaxWidth()) { Text("Refresh Shizuku Status") }
                            } else if (!hasPerm) {
                                PrimaryActionButton("Grant Shizuku Permission", LSColors.Blue) { ShizukuHelper.requestPermission() }
                            } else {
                                if (state.shizukuExtraUsersDetected != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = LSColors.Amber.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, LSColors.Amber.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "Extra profile detected: ${state.shizukuExtraUsersDetected}. Tap below to stop & remove it cleanly, then tap Activate again.",
                                            color = LSColors.Amber,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    PrimaryActionButton(
                                        text = if (state.shizukuCleaningUsers) "Stopping & Removing Extra Users..." else "Remove Extra Users (999 / 10 / Private Space)",
                                        containerColor = LSColors.Amber,
                                        enabled = !state.shizukuCleaningUsers && !state.shizukuBusy,
                                        icon = Icons.Rounded.CleaningServices
                                    ) { showRemoveExtraUsersConfirm = true }
                                }

                                PrimaryActionButton(
                                    text = if (state.shizukuBusy) "Activating... Keep Screen Unlocked" else "Activate LockSight via Shizuku",
                                    containerColor = LSColors.Emerald,
                                    enabled = !state.shizukuBusy && !state.shizukuCleaningUsers
                                ) { vm.runShizukuActivation { msg -> onToast(msg) } }

                                if (state.shizukuExtraUsersDetected == null) {
                                    OutlinedButton(
                                        onClick = { showRemoveExtraUsersConfirm = true },
                                        enabled = !state.shizukuCleaningUsers && !state.shizukuBusy,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.CleaningServices, null, modifier = Modifier.size(16.dp), tint = LSColors.Amber)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (state.shizukuCleaningUsers) "Checking & Cleaning..." else "Clean Extra Profiles (User 999 / 10 / 12)",
                                            fontSize = 12.sp,
                                            color = LSColors.Amber
                                        )
                                    }
                                }
                            }
                            if (state.shizukuStatusText.isNotBlank()) {
                                Text(state.shizukuStatusText, color = LSColors.Cyan, fontSize = 12.sp)
                            }
                        }

                        GlassCard {
                            CardHeaderRow(Icons.Rounded.Terminal, LSColors.Violet, "Option 2: 1-Click Windows PC Installer", "Auto-cleans extra users & sets Play Store flag")
                            Text(
                                text = "Extract LockSight-Full-Installer-Windows.zip on your PC, connect via USB Debugging, and double-click Setup-LockSight.bat. It checks for leftover extra users (User 999/10/12) automatically and keeps your User 0 accounts signed in.",
                                color = LSColors.TextSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }

                2 -> {
                    Text("Core Permissions", color = LSColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = "Verify these permissions so real-time vision protection and Auto Safe Pay work seamlessly.",
                        color = LSColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    OnboardingPermCard("Accessibility Guard (Aegis AI & URL)", state.isAccEnabled, "Required for offline vision protection and keyword blocking.") {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    OnboardingPermCard("Notifications Permission", state.hasNotifPerm, "Shows countdown completion alerts, daily reminders, and Watchdog warnings.") {
                        onRequestNotifPerm()
                    }
                    OnboardingPermCard("Usage Access (Auto Safe Pay)", state.hasUsageStats, "Lets LockSight pause Accessibility automatically for UPI apps and restore it instantly when you exit.") {
                        try { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                    }
                    OnboardingPermCard("Unrestricted Background Battery", state.isBgUnrestricted, "Prevents OEM battery killers from stopping LockSight. On OnePlus/ColorOS, also choose 'Allow background activity' inside Battery usage.") {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = LSColors.Emerald, modifier = Modifier.size(72.dp))
                        Text("You Are Ready!", color = LSColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Open the Shield tab to seal your NextDNS ID, visit Vaults to configure Auto Safe Pay, VPN Lock, and Focus Mode, and add LockSight's Safe Pay Widget to your Home Screen.",
                            color = LSColors.TextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) { Text("Back") }
            }
            Button(
                onClick = { if (step < totalSteps - 1) step++ else vm.completeOnboarding() },
                modifier = Modifier.weight(1.4f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (step == totalSteps - 1) LSColors.Emerald else LSColors.Blue)
            ) {
                Text(if (step == totalSteps - 1) "Enter Dashboard" else "Continue", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showRemoveExtraUsersConfirm) {
        LockConfirmDialog(
            title = "Remove All Secondary / Clone Profiles?",
            message = "Android blocks Device Owner whenever any extra user exists: Clone/Dual Apps (User 999), Private Space or Guest (User 10/12), or Samsung Dual Messenger/Secure Folder (User 95/150).\n\nRemoving them clears data ONLY inside those secondary profiles while your primary User 0 apps, photos, chats, and Google accounts stay 100% safe.\n\nVivo/iQOO tip: If your phone blocks shell removal of Private Space, reset/delete Private Space in Android Settings and do NOT open Private Space again before activating.",
            checkboxLabel = "I backed up any cloned/private profile data and want to remove extra users.",
            confirmText = "Remove Now",
            confirmColor = LSColors.Amber,
            onDismiss = { showRemoveExtraUsersConfirm = false },
            onConfirm = { vm.runShizukuRemoveExtraUsers { msg -> onToast(msg) } }
        )
    }
}

@Composable
private fun OnboardingPermCard(title: String, granted: Boolean, desc: String, onGrant: () -> Unit) {
    GlassCard(borderColor = if (granted) LSColors.Emerald.copy(alpha = 0.45f) else LSColors.BorderSubtle) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(desc, color = LSColors.TextSecondary, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) StatusBadge("ACTIVE", true)
            else Button(onClick = onGrant, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)) {
                Text("Enable", fontSize = 12.sp)
            }
        }
    }
}

// =========================================================================
// 2. SETUP CHECKLIST SCREEN (8 CORE LAYERS + DIRECT CARD JUMP NAVIGATION)
// =========================================================================
@Composable
fun ChecklistScreen(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onRequestNotifPerm: () -> Unit
) {
    val ctx = LocalContext.current
    val hasCustomDns = PolicyController.isCustomDnsSaved(ctx)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard(borderColor = if (state.completedLayers >= 8) LSColors.Emerald.copy(alpha = 0.45f) else LSColors.Cyan.copy(alpha = 0.4f)) {
            CardHeaderRow(
                Icons.Rounded.VerifiedUser,
                if (state.completedLayers >= 8) LSColors.Emerald else LSColors.Cyan,
                "Protection Score: ${state.completedLayers} / 8",
                "Complete all 8 core layers. Optional ADB & DPC Vaults are inside the Vaults tab."
            )
        }

        ChecklistStepCard(1, "Device Owner Privilege (Shizuku or PC)", state.isOwner,
            if (state.isOwner) "Enterprise Device Owner is active." else "Activate via Shizuku (no PC) or Setup-LockSight.bat without removing accounts.",
            if (!state.isOwner) "Open Activation Guide" else null
        ) { vm.openOnboardingAtStep(1) }

        ChecklistStepCard(2, "Accessibility Service (Aegis AI & URL Guard)", state.isAccEnabled,
            if (state.isAccEnabled) "Real-time URL guard and Aegis Neural Core are active." else "Enable LockSight inside Android Accessibility Settings.",
            if (!state.isAccEnabled) "Open Accessibility" else null
        ) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

        ChecklistStepCard(3, "Notifications Permission", state.hasNotifPerm,
            if (state.hasNotifPerm) "Timer alerts, daily reminders, and Watchdog warnings are active." else "Allow notifications so countdowns and Watchdog alerts appear.",
            if (!state.hasNotifPerm) "Grant Permission" else null
        ) { onRequestNotifPerm() }

        ChecklistStepCard(4, "Unrestricted Background Battery", state.isBgUnrestricted,
            if (state.isBgUnrestricted) "Doze exemption active. On OnePlus/Xiaomi, also confirm 'Allow background activity' inside App Info."
            else "Open App Info -> Battery usage -> Allow background activity.",
            if (!state.isBgUnrestricted) "Open App Info" else null
        ) { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

        ChecklistStepCard(5, "Auto Safe Pay (Usage Access)", state.hasUsageStats,
            if (state.hasUsageStats) "Usage Access active for hands-free UPI & banking Safe Pay." else "Grant Usage Access so Safe Pay pauses Accessibility while trusted payment apps are open.",
            if (!state.hasUsageStats) "Grant Usage Access" else null
        ) {
            try { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }

        val dnsSealedAndLocked = hasCustomDns && state.isDnsLocked
        ChecklistStepCard(6, "NextDNS Sealed & Private DNS Locked", dnsSealedAndLocked,
            if (dnsSealedAndLocked) "Sealed & Locked: ${PolicyController.getActiveMainDns(ctx)}" else "Enter your NextDNS profile ID and seal Private DNS on the Shield tab.",
            if (!dnsSealedAndLocked) "Jump to NextDNS Setup" else null
        ) { vm.navigateToCard(MainTab.SHIELD, "DNS") }

        ChecklistStepCard(7, "Third-Party VPN Bypass Locked", state.isVpnLocked,
            if (state.isVpnLocked) "Unauthorized VPN apps are blocked." else "Lock Full VPN on the Vaults tab so VPNs cannot bypass NextDNS.",
            if (state.isOwner && !state.isVpnLocked) "Jump to VPN Lock Card" else null
        ) { vm.navigateToCard(MainTab.VAULTS, "VPN") }

        val removalLocked = state.isSealed && state.isUninstallBlocked
        ChecklistStepCard(8, "Removal Cooldown & Uninstall Sealed", removalLocked,
            if (removalLocked) "Device Owner removal is locked behind your ${state.removeDoPreferredHours}h Daytime cooldown."
            else "Sealing NextDNS locks Device Owner removal behind your ${state.removeDoPreferredHours}h Daytime timer.",
            null
        ) {}

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ChecklistStepCard(num: Int, title: String, passed: Boolean, desc: String, btnText: String?, onClick: () -> Unit) {
    GlassCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Step $num: $title", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(desc, color = LSColors.TextSecondary, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            StatusBadge(if (passed) "DONE" else "TODO", passed)
        }
        if (btnText != null) PrimaryActionButton(btnText, LSColors.Blue, onClick = onClick)
    }
}

// =========================================================================
// 3. COMPLETE v1.5.0 FEATURES & DAILY PLAYBOOK SCREEN (HUMAN-WRITTEN)
// =========================================================================
@Composable
fun FeaturesScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.4f)) {
            CardHeaderRow(Icons.Rounded.AutoAwesome, LSColors.Cyan, "LockSight Architecture", "Zero subscriptions • Zero cloud tracking • Built for real life")
            Text(
                text = "LockSight seals Android bypass loopholes at the Enterprise Device Owner level while keeping your phone fast and completely usable for gaming, UPI payments, banking, and daily focus.",
                color = LSColors.TextSecondary,
                fontSize = 13.sp
            )
        }

        SectionTitle("Home Screen Widgets & Quick Settings Tiles")
        GlassCard {
            FeatureItemRow(Icons.Rounded.Widgets, LSColors.Emerald, "Customizable 6-App Safe Pay Home Widget", "Long-press your Home Screen -> Widgets -> LockSight Safe Pay. Choose up to 6 UPI or banking apps under Vaults -> Safe Pay Widget Apps and launch them silently with zero UI flash.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Widgets, LSColors.Cyan, "Zero-Launch Quick Controls Home Widget", "Toggle Ad-Wall 15m Bypass and DPI Packet Splitter straight from your Home Screen without ever opening LockSight's main dashboard.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.CreditCard, LSColors.Emerald, "3 Quick Settings Tiles (Notification Shade)", "Pull down Quick Settings to toggle Ad-Wall 15m, DPI Splitter, or open the Safe Pay Clean Launcher popup from anywhere.")
        }

        SectionTitle("9 Core Protection & Discipline Layers")
        GlassCard {
            FeatureItemRow(Icons.Rounded.RocketLaunch, LSColors.Blue, "1. No-Account-Removal Setup & Universal Extra-User Cleaner", "Activates Enterprise Device Owner via Direct Binder IPC (Windows PC, on-device Shizuku, or Manual ADB) without removing User 0 accounts, cleans leftover extra profiles (User 999, 10, 12, 95, 150), and applies the Google Play Store installer flag.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Public, LSColors.Cyan, "2. Kernel Private DNS, Dual Rotation & DPI Splitter", "Locks native Private DNS with 0ms gaming ping, rotates two free NextDNS accounts every 15 days (600,000 free queries/month), offers 10m/30m/1h Ad-Wall Bypass, and runs local Always-On DPI Splitting without unlocking 3rd-party VPNs.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Visibility, LSColors.Violet, "3. Aegis Neural Core (Offline NudeNet v3 ONNX AI)", "Runs 16 KB-aligned anatomical vision protection offline with 0% idle CPU, smart landscape exit, and 3-hour cooldown locks on Private Window Shield and Escalating Timed App Cooldowns (3 explicit strikes pause an app for 5m, 15m, then 30m).")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.GppGood, LSColors.Emerald, "4. Whole-Word Guard, Safe Whitelist & Browser Policy", "Matches whole words with a loophole-proof Safe Whitelist, blocks Telegram explicit bots and protected FLAG_SECURE media, blocks Opera Private Mode, pushes 100+ native rules to Chrome/Edge/Brave, and disables browser Incognito.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.CreditCard, LSColors.Emerald, "5. Auto Safe Pay, Cold-Kill Clean Launch & Floating-Window Guard", "Pauses Accessibility for trusted UPI/banking apps, stays safely paused across NPCI UPI PIN screens and OEM secure keyboards, blocks floating-window / PiP / split-screen abuse, and restores protection immediately when you exit.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.HourglassBottom, LSColors.Amber, "6. Focus Mode & Ironclad Focus Lock", "Blocks YouTube Shorts across Stock, Morphe, and ReVanced YouTube, blocks Instagram Reels while keeping DMs open (independent 10m-1h cooldowns to disable), and pauses selected distraction apps on demand.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.AdminPanelSettings, LSColors.Pink, "7. Network-Time OS Vaults, DPC & OEM Allowlist Lock", "Verifies real UTC time from the internet to defeat clock-jump + reboot bypasses. Guards Full VPN, Creative Editors VPN, Multi-User/System Cloner, optional ADB, Lock Date & Time (24h-72h Daylight), Safe Mode Boot (12h-48h Daylight), and blocks removal from OEM Phone Manager allowlists.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.NotificationsActive, LSColors.Cyan, "8. Zero-Backend Daily Feed, Smart Alerts & In-App Updater", "Fetches fresh daily reflections from GitHub with zero servers or tracking, jumps straight to the target card when tapping any cooldown notification, and checks GitHub Releases cleanly inside About.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.SelfImprovement, LSColors.Amber, "9. Zen Sanctuary, Polished 5-Game Arcade & 10 Languages", "Fullscreen urge lockout with working all-brand Emergency Call Dialer, offline nature audio, 4-4-4 breathing, 5 upgraded offline mini-games (2048 with Undo, Snake, Neon Bricks, 9-Color Memory Pulse, Flappy Pulse), and 10 languages including Arabic & Urdu RTL.")
        }

        SectionTitle("Daily Usage Playbook")
        GlassCard {
            PlaybookRow("Paying With GPay, PhonePe or Banking Apps", "Add the 6-app LockSight Safe Pay Widget to your Home Screen for silent 1-tap Clean Launch, and make sure no floating window or PiP video is open over your payment app. Paytm works normally even with Accessibility ON.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Opening Ad-Gated Download Links", "Tap Ad-Wall on Home (10m / 30m / 1h), the Quick Controls Widget, or the Quick Settings tile. Tap again once your download starts to restore ad blocking immediately.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Using CapCut or Creative Video Editors", "Tap Unlock VPN for Creative Editors on the Vaults tab, finish your edit, then tap Relock VPN & Restore All Browsers.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Removing LockSight Later (Zero Factory Reset)", "Signed Android release builds use LockSight's built-in Remove Device Owner card under Vaults. Start your 24h-72h network-time verified countdown and confirm during Daylight (7 AM - 6 PM) to clear every lock cleanly.")
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FeatureItemRow(icon: ImageVector, accent: Color, title: String, desc: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(desc, color = LSColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun PlaybookRow(title: String, body: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(title, color = LSColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        Spacer(Modifier.height(2.dp))
        Text(body, color = LSColors.TextSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
    }
}

// =========================================================================
// 4. ABOUT SCREEN (WHAT'S NEW + UPDATER + ROTATION-SAFE DEV AI LOGGER)
// =========================================================================
@Composable
fun AboutScreen(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val ctx = LocalContext.current
    var versionTaps by remember { mutableStateOf(0) }
    var showLicenseDialog by remember { mutableStateOf(false) }

    val actManager = remember { ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager }
    val totalRamGb = remember {
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)
        String.format(Locale.US, "%.1f GB", memInfo.totalMem / (1024.0 * 1024.0 * 1024.0))
    }
    val socName = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE }
    val deviceName = remember { "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}" }
    val androidVer = remember { "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" }
    val appVer = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.5.0" } catch (_: Exception) { "1.5.0" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("App & Updates")
        GlassCard {
            AboutInfoRow("App Name", "LockSight")
            HorizontalDivider(color = LSColors.BorderSubtle)
            Box(
                modifier = Modifier.fillMaxWidth().clickable {
                    versionTaps++
                    if (versionTaps >= 7) {
                        versionTaps = 0
                        val unlocked = vm.toggleDevDiagUnlocked()
                        onToast(if (unlocked) "Developer AI Diagnostic Logger unlocked." else "Developer AI Logger hidden.")
                    }
                }
            ) { AboutInfoRow("App Version", "v$appVer") }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutInfoRow("Developer & Architect", "Mohammed Irfan (Techie-irfu)")
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutInfoRow("Device & OS", "$deviceName • $androidVer")

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.openLocalWhatsNewDialog() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Icon(Icons.Rounded.NewReleases, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("What's New", fontSize = 12.5.sp)
                }
                Button(
                    onClick = { vm.checkForGithubUpdates(onToast) },
                    enabled = !state.checkingUpdates,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)
                ) {
                    Icon(Icons.Rounded.Update, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.checkingUpdates) "Checking..." else "Check Updates", fontSize = 12.5.sp)
                }
            }
        }

        SectionTitle("Hardware & AI Engine")
        GlassCard {
            AboutInfoRow("Chipset / SoC", socName)
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutInfoRow("Total RAM", totalRamGb)
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutInfoRow("Aegis Neural Core", "Offline ONNX Runtime (320n.onnx • 16 KB Aligned)")
        }

        SectionTitle("Links & Community")
        GlassCard {
            AboutLinkRow(Icons.Rounded.Code, LSColors.Cyan, "GitHub Repository (Techie-irfu/LockSight)") { onOpenUrl("https://github.com/Techie-irfu/LockSight") }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutLinkRow(Icons.Rounded.BugReport, LSColors.Amber, "Report a Bug / Request Feature (GitHub Issues)") { onOpenUrl("https://github.com/Techie-irfu/LockSight/issues/new") }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutLinkRow(Icons.Rounded.Email, LSColors.Emerald, "Contact Developer (locksight.dev@gmail.com)") {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:locksight.dev@gmail.com?subject=LockSight%20Feedback")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { onToast("Email: locksight.dev@gmail.com") }
            }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutLinkRow(Icons.Rounded.Favorite, LSColors.Pink, "Support on Ko-fi (techieirfu)") { onOpenUrl("https://ko-fi.com/techieirfu") }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutLinkRow(Icons.Rounded.ContentCopy, LSColors.Blue, "Copy System & Diagnostic Info") {
                val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clip.setPrimaryClip(ClipData.newPlainText("LockSight Info", "LockSight v$appVer | Device: $deviceName | OS: $androidVer | SoC: $socName | RAM: $totalRamGb"))
                onToast("System info copied to clipboard.")
            }
            HorizontalDivider(color = LSColors.BorderSubtle)
            AboutLinkRow(Icons.Rounded.Gavel, LSColors.Violet, "GNU AGPL-3.0 License & Third-Party Notices") { showLicenseDialog = true }
        }

        if (state.devDiagUnlocked) {
            SectionTitle("Developer Tools")
            GlassCard(borderColor = LSColors.Violet.copy(alpha = 0.55f)) {
                CardHeaderRow(
                    Icons.Rounded.Science,
                    LSColors.Violet,
                    "Dev AI Diagnostic Logger",
                    if (state.devDiagCapturing) "RECORDING LIVE (${state.devDiagRemSec}s left • ${state.devDiagLines} lines)"
                    else "Buffer: ${state.devDiagLines} lines (Auto-stops after 30s)"
                )
                Text(
                    text = "Logs all 18 NudeNet scores (>=12%) with spatial coordinates, skin ratios, amber/white ratios, and filter decisions.",
                    color = LSColors.TextSecondary,
                    fontSize = 12.5.sp
                )
                PrimaryActionButton(
                    text = if (state.devDiagCapturing) "Stop Capture Early (${state.devDiagRemSec}s left)" else "Start 30-Second Live AI Capture",
                    containerColor = if (state.devDiagCapturing) LSColors.Red else LSColors.Violet
                ) {
                    if (NsfwAiScanner.isDiagnosticCaptureActive()) {
                        NsfwAiScanner.stopDiagnosticCapture()
                        onToast("AI capture stopped (${NsfwAiScanner.getDiagnosticEntryCount()} lines saved).")
                    } else {
                        NsfwAiScanner.startDiagnosticCapture(30)
                        onToast("30-second AI capture started! Switch to your test video now.")
                    }
                    vm.refreshState()
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clip.setPrimaryClip(ClipData.newPlainText("LockSight_AI_Trace", NsfwAiScanner.exportDiagnosticLog()))
                            onToast("Copied ${state.devDiagLines} lines to clipboard.")
                        },
                        enabled = state.devDiagLines > 0,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)
                    ) { Text("Copy Trace") }

                    Button(
                        onClick = { onToast(NsfwAiScanner.saveDiagnosticLogToDownloads(ctx)) },
                        enabled = state.devDiagLines > 0,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Emerald)
                    ) { Text("Save .txt") }
                }
                OutlinedButton(
                    onClick = {
                        NsfwAiScanner.stopDiagnosticCapture()
                        NsfwAiScanner.clearDiagnosticLog()
                        vm.toggleDevDiagUnlocked()
                        onToast("Diagnostic buffer cleared and hidden.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Clear Buffer & Hide Dev Mode") }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            containerColor = LSColors.SurfaceElevated,
            title = { Text("GNU AGPL-3.0 & Notices", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Copyright © 2026 Mohammed Irfan (Techie-irfu).\n\n" +
                            "LockSight is free, open-source software licensed under GNU AGPL-3.0.\n\n" +
                            "• Offline vision powered by NudeNet v3 (320n.onnx - AGPL-3.0) and Microsoft ONNX Runtime (MIT).\n" +
                            "• Optional on-device setup powered by Shizuku API (Apache-2.0, compatible with AGPL-3.0).\n" +
                            "• See THIRD_PARTY_NOTICES.md in the repository for full attributions.",
                    color = LSColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = { TextButton(onClick = { showLicenseDialog = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { onOpenUrl("https://github.com/Techie-irfu/LockSight/blob/main/THIRD_PARTY_NOTICES.md") }) { Text("View Notices", color = LSColors.Cyan) } }
        )
    }
}

@Composable
private fun AboutInfoRow(title: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(title, color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(value, color = LSColors.TextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun AboutLinkRow(icon: ImageVector, accent: Color, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = LSColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}