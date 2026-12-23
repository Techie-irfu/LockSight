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
// 1. FIRST-LAUNCH ONBOARDING WIZARD (CLEAN DEVICE OWNER CELEBRATION + SHIZUKU)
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
                        // Clean celebratory view when Device Owner is already active (e.g., via Setup-LockSight.bat)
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
                            text = "LockSight activates Device Owner without removing your Google or WhatsApp accounts. Just delete any Clone/Dual Apps first.",
                            color = LSColors.TextSecondary,
                            fontSize = 13.sp
                        )

                        GlassCard(borderColor = LSColors.Cyan.copy(alpha = 0.4f)) {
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
                                PrimaryActionButton(
                                    text = if (state.shizukuBusy) "Activating... Keep Screen Unlocked" else "Activate LockSight via Shizuku",
                                    containerColor = LSColors.Emerald,
                                    enabled = !state.shizukuBusy
                                ) { vm.runShizukuActivation { msg -> onToast(msg) } }
                            }
                            if (state.shizukuStatusText.isNotBlank()) {
                                Text(state.shizukuStatusText, color = LSColors.Cyan, fontSize = 12.sp)
                            }
                        }

                        GlassCard {
                            CardHeaderRow(Icons.Rounded.Terminal, LSColors.Violet, "Option 2: 1-Click Windows PC Installer", "Fastest USB setup with Play Store flag")
                            Text(
                                text = "Extract LockSight-Full-Installer-Windows.zip on your PC, connect via USB Debugging, and double-click Setup-LockSight.bat. Your accounts stay signed in.",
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
                    OnboardingPermCard("Notifications Permission", state.hasNotifPerm, "Shows countdown completion alerts and Watchdog warnings.") {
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
                            text = "Open the Shield tab to seal your NextDNS ID, and visit Vaults to configure Auto Safe Pay, VPN Lock, Focus Mode, and your removal cooldown.",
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
            if (state.hasNotifPerm) "Timer alerts and Watchdog warnings are active." else "Allow notifications so countdowns and Watchdog alerts appear.",
            if (!state.hasNotifPerm) "Grant Permission" else null
        ) { onRequestNotifPerm() }

        ChecklistStepCard(4, "Unrestricted Background Battery", state.isBgUnrestricted,
            if (state.isBgUnrestricted) "Doze exemption active. On OnePlus/Xiaomi, also confirm 'Allow background activity' inside App Info."
            else "Open App Info -> Battery usage -> Allow background activity.",
            if (!state.isBgUnrestricted) "Open App Info" else null
        ) { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

        ChecklistStepCard(5, "NextDNS Profile Configured", hasCustomDns,
            if (hasCustomDns) "Saved: ${PolicyController.getActiveMainDns(ctx)}" else "Enter your NextDNS profile ID on the Shield tab.",
            if (!hasCustomDns) "Jump to NextDNS Setup" else null
        ) { vm.navigateToCard(MainTab.SHIELD, "DNS") }

        ChecklistStepCard(6, "Private DNS Menu Locked", state.isDnsLocked,
            if (state.isDnsLocked) "Android Private DNS menu is locked." else "Seal NextDNS on the Shield tab to lock Private DNS.",
            if (!state.isDnsLocked) "Jump to NextDNS Setup" else null
        ) { vm.navigateToCard(MainTab.SHIELD, "DNS") }

        ChecklistStepCard(7, "Third-Party VPN Bypass Locked", state.isVpnLocked,
            if (state.isVpnLocked) "Unauthorized VPN apps are blocked." else "Lock Full VPN on the Vaults tab so VPNs cannot bypass NextDNS.",
            if (state.isOwner && !state.isVpnLocked) "Jump to VPN Lock Card" else null
        ) { vm.navigateToCard(MainTab.VAULTS, "VPN") }

        ChecklistStepCard(8, "Uninstall & Force-Stop Protection", state.isUninstallBlocked,
            if (state.isUninstallBlocked) "Protected at the Android OS level." else "Activates automatically when NextDNS is sealed.",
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
// 3. UPDATED FEATURES & DAILY PLAYBOOK SCREEN (v1.4.0 COMPLETE)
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
            CardHeaderRow(Icons.Rounded.AutoAwesome, LSColors.Cyan, "LockSight v1.4.0 Architecture", "Zero subscriptions • Zero cloud tracking • Built for real life")
            Text(
                text = "LockSight closes technical loopholes at the Android Enterprise Device Owner level while keeping your phone fast and completely normal for gaming, UPI payments, banking, and daily focus.",
                color = LSColors.TextSecondary,
                fontSize = 13.sp
            )
        }

        SectionTitle("Quick Settings Tiles (Notification Shade)")
        GlassCard {
            FeatureItemRow(Icons.Rounded.CreditCard, LSColors.Emerald, "Safe Pay Clean Launcher Tile", "Opens a 1-tap popup showing all your selected UPI and banking apps. Pauses Accessibility first, resets stale GPay warnings without wiping data, and snaps protection right back ON when you exit.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Timer, LSColors.Cyan, "Ad-Wall 15m Tile", "Switches to your ad-bypass NextDNS profile for 15 minutes (or pick 10m / 30m / 1h on Home) so ad-gated links load while adult sites stay 100% blocked.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Bolt, LSColors.Violet, "DPI Splitter Tile", "Starts local SNI packet fragmentation via Device Owner Always-On VPN to bypass ISP throttling without ever unlocking third-party VPN apps.")
        }

        SectionTitle("8 Core Protection & Productivity Layers")
        GlassCard {
            FeatureItemRow(Icons.Rounded.RocketLaunch, LSColors.Blue, "1. No-Account-Removal Activation (PC & Shizuku)", "Activates Enterprise Device Owner without removing Google or WhatsApp accounts, and tags LockSight with the Google Play Store installer flag for smooth banking compatibility.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Public, LSColors.Cyan, "2. Kernel Private DNS & 15-Day Dual Rotation", "Locks Android's native Private DNS menu with 0ms gaming ping impact and rotates between two free NextDNS accounts for 600,000 free queries/month.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.Visibility, LSColors.Violet, "3. Aegis Neural Core (Offline ONNX AI)", "Runs 16 KB-aligned NudeNet v3 offline with 0% idle CPU, multi-cue anatomical fusion, smart landscape fullscreen exit, and 3-hour cooldown locks on Private Window Shield and Escalating Timed App Cooldowns (3 hits -> 5m -> 15m -> 30m).")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.GppGood, LSColors.Emerald, "4. Whole-Word Guard, Safe Whitelist & Browser Policy", "Blocks explicit searches and Telegram adult bots without false-triggering academic or medical words, rejects explicit terms in the Safe Whitelist, syncs 100+ native rules to Chrome/Edge/Brave, and disables browser Incognito.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.CreditCard, LSColors.Emerald, "5. Auto Safe Pay & UPI Launcher", "Automatically pauses Accessibility in the background when you open a trusted payment app and restores it the instant you exit or open split-screen, with zero app suspension needed.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.HourglassBottom, LSColors.Amber, "6. Focus Mode & Ironclad Lock", "Blocks YouTube Shorts across Stock, Morphe, and ReVanced YouTube, blocks Instagram Reels while keeping DMs open (10m-1h cooldown to disable), and pauses selected distraction apps on demand.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.AdminPanelSettings, LSColors.Pink, "7. OS Vaults, DPC Switches & Clock-Safe Exit", "Guards Full VPN, Creative Editors VPN, Multi-User/System Cloner, optional ADB, and DPC kernel switches (Date/Time, Safe Boot, Factory Reset, App Installs) behind cooldowns, plus a clean 24h / 48h / 72h Daytime removal path with zero factory reset.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            FeatureItemRow(Icons.Rounded.SelfImprovement, LSColors.Cyan, "8. Zen Sanctuary, 5-Game Arcade & 10 Languages", "Fullscreen urge lockout with offline nature audio, 4-4-4 breathing, 5 offline focus games (2048, Snake, Neon Bricks, Memory Pulse, Flappy Pulse), clean-streak tracking, multi-faith reflections, and 10 languages including Arabic & Urdu RTL.")
        }

        SectionTitle("Daily Usage Playbook")
        GlassCard {
            PlaybookRow("Paying With GPay, PhonePe or Banking Apps", "Select your UPI apps under Vaults -> Auto Safe Pay. Paytm works even with Accessibility ON; for strict apps like GPay, either open them normally or tap the Safe Pay Quick Settings tile for 1-tap Clean Launch.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Opening Ad-Gated Download Links", "Tap Ad-Wall on Home to choose 10m, 30m, or 1 Hour (or tap the Ad-Wall 15m Quick Tile). Tap again once your download starts to restore ad blocking right away.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Using CapCut or Creative Video Editors", "Tap Unlock VPN for Creative Editors on the Vaults tab, finish your edit, then tap Relock VPN & Restore All Browsers.")
            HorizontalDivider(color = LSColors.BorderSubtle)
            PlaybookRow("Handling a Strong Urge or Removing LockSight", "Open Zen Sanctuary for 5-15 minutes or launch the Zen Focus Arcade. If you ever genuinely need to uninstall LockSight, start your 24h-72h Daytime removal timer on the Vaults tab (no PC or factory reset needed).")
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
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.4.0" } catch (_: Exception) { "1.4.0" }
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
            AboutLinkRow(Icons.Rounded.Gavel, LSColors.Violet, "GNU AGPL-3.0 License & Credits") { showLicenseDialog = true }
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
            title = { Text("GNU AGPL-3.0 License", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Copyright © 2026 Mohammed Irfan (Techie-irfu).\n\n" +
                            "LockSight is free, open-source software licensed under GNU AGPL-3.0.\n\n" +
                            "• Offline vision powered by NudeNet v3 (320n.onnx - AGPL-3.0) and Microsoft ONNX Runtime (MIT).\n" +
                            "• Shizuku API (Apache-2.0) used for optional on-device setup.",
                    color = LSColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = { TextButton(onClick = { showLicenseDialog = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { onOpenUrl("https://github.com/Techie-irfu/LockSight/blob/main/LICENSE") }) { Text("View License", color = LSColors.Cyan) } }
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