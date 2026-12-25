package com.locksight.guard

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeTab(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onStartDpi: () -> Unit,
    onStopDpi: () -> Unit
) {
    val ctx = LocalContext.current
    var showAdWallPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clock tamper notice (only appears if user manually shifted their device clock!)
        if (state.clockTampered) {
            GlassCard(
                borderColor = LSColors.Amber.copy(alpha = 0.65f),
                containerColor = LSColors.Amber.copy(alpha = 0.12f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, tint = LSColors.Amber, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Manual clock offset detected. LockSight is using verified internet time for all cooldowns and Daylight checks.",
                        color = LSColors.TextPrimary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        // 1. HERO SHIELD STATUS RING (8/8 CORE LAYERS) + STREAK
        val progress = (state.completedLayers / 8f).coerceIn(0f, 1f)
        val ringColor = when {
            state.completedLayers >= 8 -> LSColors.Emerald
            state.completedLayers >= 5 -> LSColors.Cyan
            else -> LSColors.Amber
        }

        GlassCard(borderColor = ringColor.copy(alpha = 0.4f)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 8.dp.toPx()
                        drawArc(
                            color = Color(0xFF1E293B),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${state.completedLayers}/8", color = LSColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Layers", color = LSColors.TextMuted, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (state.completedLayers >= 8) "Shield Active" else "Setup In Progress",
                        color = LSColors.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Clean Streak: ${state.cleanDays}d ${state.cleanHours}h ${state.cleanMins}m",
                        color = LSColors.Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "DNS: ${state.liveDnsEndpoint}",
                        color = LSColors.TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }

            if (state.completedLayers < 8) {
                PrimaryActionButton(
                    text = "Open Setup Checklist (${state.completedLayers}/8)",
                    containerColor = LSColors.Blue,
                    icon = Icons.Rounded.Checklist
                ) { vm.openSubScreen(SubScreen.CHECKLIST) }
            }
        }

        // 2. THREE TACTILE QUICK ACTION TILES
        SectionTitle("Quick Controls")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val safePaySub = when {
                state.isSafePayActive -> String.format(Locale.US, "%02d:%02d left", state.safePayRemSec / 60, state.safePayRemSec % 60)
                state.autoSafePayCount > 0 -> "${state.autoSafePayCount} Pay Apps"
                else -> "Setup Pay"
            }
            QuickActionTile(
                icon = Icons.Rounded.CreditCard,
                title = "Safe Pay",
                subtitle = safePaySub,
                accent = LSColors.Emerald,
                active = state.isSafePayActive,
                modifier = Modifier.weight(1f)
            ) {
                if (state.isSafePayActive) {
                    val res = PolicyController.setSafePaymentMode(ctx, false)
                    if (res == "NEEDS_ACCESSIBILITY") {
                        onToast("Turn LockSight ON in Accessibility to restore.")
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    } else onToast(res)
                    vm.refreshState()
                } else {
                    vm.openSafePayLauncherOverlay()
                }
            }

            QuickActionTile(
                icon = Icons.Rounded.Timer,
                title = "Ad-Wall",
                subtitle = if (state.isAdBypassActive) "${state.adBypassRemMin + 1}m left" else "10m / 30m / 1h",
                accent = LSColors.Cyan,
                active = state.isAdBypassActive,
                modifier = Modifier.weight(1f)
            ) {
                if (!state.isOwner) {
                    onToast("Grant Device Owner first to switch DNS profiles.")
                    return@QuickActionTile
                }
                if (state.isAdBypassActive) {
                    onToast(PolicyController.cancelAdShortenerBypassImmediately(ctx))
                    vm.refreshState()
                } else {
                    showAdWallPicker = true
                }
            }

            QuickActionTile(
                icon = Icons.Rounded.Bolt,
                title = "DPI Split",
                subtitle = if (state.isDpiActive) "Running" else "Off",
                accent = LSColors.Violet,
                active = state.isDpiActive,
                modifier = Modifier.weight(1f)
            ) {
                if (state.isDpiActive) onStopDpi() else onStartDpi()
            }
        }

        // 3. ONE-TAP DAILY REMINDERS & FORTRESS SHORTCUT
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { vm.openDailyRemindersShortcut() },
            shape = RoundedCornerShape(18.dp),
            color = LSColors.SurfaceCard,
            border = BorderStroke(1.dp, LSColors.Emerald.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(LSColors.Emerald.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MenuBook, null, tint = LSColors.Emerald, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Reminders & Fortress", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    Text(
                        text = "${state.todayCompletedHabits.size}/5 habits done today • ${state.selectedFaith} path",
                        color = LSColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = LSColors.Cyan)
            }
        }

        // 4. SYSTEM HEALTH SNAPSHOT
        SectionTitle("Live System Health")
        GlassCard {
            KeyValueRow("Device Owner Core", if (state.isOwner) "ACTIVE" else "PENDING", state.isOwner)
            KeyValueRow("Accessibility Guard", if (state.isAccEnabled) "ACTIVE" else "OFF", state.isAccEnabled)
            KeyValueRow("Private DNS Lock", if (state.isDnsLocked) "LOCKED" else "OPEN", state.isDnsLocked)
            KeyValueRow("VPN Bypass Lock", if (state.isVpnLocked) "LOCKED" else "UNLOCKED", state.isVpnLocked)
            KeyValueRow(
                "Auto Safe Pay",
                if (state.isAutoSafePayEnabled && state.hasUsageStats && state.hasWriteSecure) "READY (${state.autoSafePayCount} apps)" else "SETUP NEEDED",
                state.hasWriteSecure && state.hasUsageStats
            )
            KeyValueRow(
                "Network Time Guard",
                if (state.networkTimeVerified) "VERIFIED (UTC)" else "OFFLINE",
                state.networkTimeVerified
            )
            KeyValueRow("DNS Rotation", state.rotationLabel, true)
            KeyValueRow("Live DNS Endpoint", state.liveDnsEndpoint, state.isSealed)
        }

        // 5. COMPACT DAILY REFLECTION CARD (CLOUD + OFFLINE MERGED)
        if (state.selectedFaith != "Hidden") {
            val sourceList = state.allReminders.ifEmpty { vm.offlineReminders }
            val filtered = sourceList.filter { state.selectedFaith == "All" || it.tradition == state.selectedFaith }
                .ifEmpty { sourceList }
            val todayIdx = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % filtered.size
            val today = filtered[todayIdx]

            GlassCard(
                modifier = Modifier.clickable { vm.openDailyRemindersShortcut() },
                borderColor = LSColors.Emerald.copy(alpha = 0.3f)
            ) {
                CardHeaderRow(
                    icon = Icons.Rounded.AutoAwesome,
                    accent = LSColors.Emerald,
                    title = "Daily Reflection • ${today.tradition}",
                    subtitle = today.title
                )
                Text(today.quote, color = LSColors.TextPrimary, fontSize = 13.5.sp, fontStyle = FontStyle.Italic, lineHeight = 20.sp)
                Text("${today.source} • Tap to open all reminders", color = LSColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showAdWallPicker) {
        AlertDialog(
            onDismissRequest = { showAdWallPicker = false },
            containerColor = LSColors.SurfaceElevated,
            title = { Text("Choose Ad-Wall Bypass Duration", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Temporarily switches to your ad-bypass NextDNS profile (adult sites stay 100% blocked) and restores automatically.",
                        color = LSColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                    listOf(10 to "10 Minutes", 30 to "30 Minutes", 60 to "1 Hour").forEach { (mins, label) ->
                        PrimaryActionButton("Allow Ad Links for $label", LSColors.Blue, icon = Icons.Rounded.Timer) {
                            showAdWallPicker = false
                            PolicyController.startAdShortenerBypass(ctx, mins) { vm.refreshState() }
                            onToast("Ad-Wall Bypass ON for $label.")
                            vm.refreshState()
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAdWallPicker = false }) { Text("Cancel", color = LSColors.TextSecondary) } }
        )
    }
}

@Composable
fun ShieldTab(
    state: LockSightUiState,
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onOpenAppPicker: (AppPickerRequest) -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { PolicyController.prefs(ctx) }
    val scrollState = rememberScrollState()

    var dnsExpanded by remember(state.isSealed) { mutableStateOf(!state.isSealed) }
    var acc1Main by remember { mutableStateOf(prefs.getString("acc1_main", "") ?: "") }
    var acc1Bypass by remember { mutableStateOf(prefs.getString("acc1_bypass", "") ?: "") }
    var useDual by remember { mutableStateOf(prefs.getBoolean("use_dual_accounts", false)) }
    var acc2Main by remember { mutableStateOf(prefs.getString("acc2_main", "") ?: "") }
    var acc2Bypass by remember { mutableStateOf(prefs.getString("acc2_bypass", "") ?: "") }
    var showSealDnsConfirm by remember { mutableStateOf(false) }

    var ruleInput by remember { mutableStateOf("") }
    var whitelistInput by remember { mutableStateOf("") }
    var activeCooldownDialog by remember { mutableStateOf<String?>(null) }
    var aegisCardOffset by remember { mutableStateOf(0) }

    LaunchedEffect(state.pendingScrollTarget, aegisCardOffset) {
        when (state.pendingScrollTarget) {
            "DNS" -> {
                dnsExpanded = true
                scrollState.animateScrollTo(0)
                vm.clearScrollTarget()
            }
            "AEGIS" -> if (aegisCardOffset > 0) {
                scrollState.animateScrollTo(aegisCardOffset)
                vm.clearScrollTarget()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. NEXTDNS ACCORDION CARD
        GlassCard(borderColor = if (state.isSealed) LSColors.Emerald.copy(alpha = 0.4f) else LSColors.Red.copy(alpha = 0.4f)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { dnsExpanded = !dnsExpanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    CardHeaderRow(
                        icon = Icons.Rounded.Public,
                        accent = if (state.isSealed) LSColors.Emerald else LSColors.Red,
                        title = "NextDNS & Rotation",
                        subtitle = if (state.isSealed) "Sealed • ${state.rotationLabel}" else "Tap to enter your NextDNS profile IDs"
                    )
                }
                Icon(if (dnsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = LSColors.TextSecondary)
            }

            AnimatedVisibility(visible = dnsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.isSealed) {
                        val saved2 = prefs.getString("acc2_main", "") ?: ""
                        val hasDual = state.isAcc2Sealed && saved2.isNotBlank()
                        val acc1Days = if (hasDual) "1-15" else "1-30"
                        KeyValueRow("Account 1 Main ($acc1Days)", prefs.getString("acc1_main", "") ?: "", true)
                        KeyValueRow("Account 1 Bypass ($acc1Days)", prefs.getString("acc1_bypass", "") ?: "", true)
                        if (hasDual) {
                            KeyValueRow("Account 2 Main (16-30)", saved2, true)
                            KeyValueRow("Account 2 Bypass (16-30)", prefs.getString("acc2_bypass", "") ?: "", true)
                        } else {
                            HorizontalDivider(color = LSColors.BorderSubtle)
                            Text("Optional: Link 2nd Free Account (600k queries/month)", color = LSColors.Cyan, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = acc2Main,
                                onValueChange = { acc2Main = it },
                                label = { Text("Account 2 Main ID (Days 16-30)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = acc2Bypass,
                                onValueChange = { acc2Bypass = it },
                                label = { Text("Account 2 Ad-Bypass ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            PrimaryActionButton("Seal Account 2 Permanently", LSColors.Red) {
                                val (ok, msg) = PolicyController.sealSecondAccountPostSeal(ctx, acc2Main, acc2Bypass)
                                onToast(msg)
                                if (ok) vm.refreshState()
                            }
                        }
                    } else {
                        Text(
                            text = "Enter your 6-character NextDNS ID. Sealing locks Android Private DNS and Uninstall protection.",
                            color = LSColors.TextSecondary,
                            fontSize = 12.5.sp
                        )
                        OutlinedTextField(
                            value = acc1Main,
                            onValueChange = { acc1Main = it },
                            label = { Text("Account 1 Main Profile ID (e.g. c4d9e2)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = acc1Bypass,
                            onValueChange = { acc1Bypass = it },
                            label = { Text("Account 1 Ad-Bypass ID (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth().clickable { useDual = !useDual }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useDual, onCheckedChange = { useDual = it })
                            Text("Enable 2nd NextDNS Account (600k/mo)", color = LSColors.TextPrimary, fontSize = 13.sp)
                        }
                        if (useDual) {
                            OutlinedTextField(
                                value = acc2Main,
                                onValueChange = { acc2Main = it },
                                label = { Text("Account 2 Main Profile ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = acc2Bypass,
                                onValueChange = { acc2Bypass = it },
                                label = { Text("Account 2 Ad-Bypass ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        PrimaryActionButton("Seal & Lock NextDNS Permanently", LSColors.Red, icon = Icons.Rounded.Lock) {
                            if (!state.isOwner) {
                                onToast("Grant Device Owner first via Setup Wizard or PC script.")
                                return@PrimaryActionButton
                            }
                            if (acc1Main.isNotBlank() && !PolicyController.isValidProtectedDnsInput(acc1Main)) {
                                onToast("Rejected: Enter a valid 6-char NextDNS ID or verified Family DNS.")
                                return@PrimaryActionButton
                            }
                            showSealDnsConfirm = true
                        }
                    }
                }
            }
        }

        // 2. AD-WALL BYPASS DURATION SELECTOR
        GlassCard {
            CardHeaderRow(
                icon = Icons.Rounded.Timer,
                accent = LSColors.Cyan,
                title = "Ad-Wall & Shortener Bypass",
                subtitle = if (state.isAdBypassActive) "Active (${state.adBypassRemMin + 1}m left)" else "Temporarily allow ads while adult content stays blocked"
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10 to "10m", 30 to "30m", 60 to "1 Hour").forEach { (mins, lbl) ->
                    FilterChip(
                        selected = state.selectedBypassMin == mins,
                        onClick = {
                            if (!state.isAdBypassActive) {
                                prefs.edit().putInt("selected_bypass_minutes", mins).commit()
                                vm.refreshState()
                            }
                        },
                        label = { Text(lbl, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (state.isAdBypassActive) {
                PrimaryActionButton("Cancel Bypass & Restore Ad-Block Now", LSColors.Red) {
                    onToast(PolicyController.cancelAdShortenerBypassImmediately(ctx))
                    vm.refreshState()
                }
            } else {
                PrimaryActionButton("Start ${state.selectedBypassMin}-Min Ad-Wall Bypass", LSColors.Blue, enabled = state.isOwner) {
                    PolicyController.startAdShortenerBypass(ctx, state.selectedBypassMin) { vm.refreshState() }
                    onToast("Ad-Wall Bypass started for ${state.selectedBypassMin} mins.")
                }
            }
        }

        // 3. AEGIS NEURAL CORE
        GlassCard(modifier = Modifier.onGloballyPositioned { aegisCardOffset = it.positionInParent().y.toInt() }) {
            CardHeaderRow(
                icon = Icons.Rounded.Visibility,
                accent = LSColors.Violet,
                title = "Aegis Neural Core (Offline AI)",
                subtitle = "Level ${state.aiLevel} Active • ${state.aiTelemetry}"
            )
            Text(
                text = "100% offline NudeNet v3 vision guard. Upgrading is instant; lowering requires a 6-hour cooldown.",
                color = LSColors.TextSecondary,
                fontSize = 12.5.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "L1 Core", 2 to "L2 Balanced", 3 to "L3 Strict").forEach { (lvl, label) ->
                    val active = state.aiLevel == lvl
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToast(PolicyController.requestAiLevelChange(ctx, lvl) { vm.refreshState() }) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) LSColors.Violet.copy(alpha = 0.25f) else LSColors.SurfaceInput,
                        border = BorderStroke(1.dp, if (active) LSColors.Violet else LSColors.BorderSubtle)
                    ) {
                        Box(modifier = Modifier.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (active) Color.White else LSColors.TextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            HorizontalDivider(color = LSColors.BorderSubtle)

            val privCdStatus = formatToggleStatusSuffix(ctx, "aegis_private_shield", state.tickCounter)
            ToggleSettingRow(
                title = "Private Window & Incognito Shield",
                subtitle = "Disables Chrome/Brave Incognito and guards Opera Private & Telegram protected media$privCdStatus",
                checked = state.privateWindowShield,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        PolicyController.setPrivateWindowShieldEnabled(ctx, true)
                        vm.refreshState()
                        onToast("Private Window & Incognito Shield enabled.")
                    } else {
                        activeCooldownDialog = "private"
                    }
                }
            )

            val escCdStatus = formatToggleStatusSuffix(ctx, "aegis_escalating_suspend", state.tickCounter)
            ToggleSettingRow(
                title = "Escalating Timed App Cooldown",
                subtitle = "3 confirmed explicit hits in an app pauses it for 5m, then 15m, then 30m$escCdStatus",
                checked = state.escalatingSuspend,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        PolicyController.setEscalatingSuspendEnabled(ctx, true)
                        vm.refreshState()
                        onToast("Escalating Timed App Cooldown enabled.")
                    } else {
                        activeCooldownDialog = "escalating"
                    }
                }
            )

            HorizontalDivider(color = LSColors.BorderSubtle)
            Text(
                text = "Excluded Apps (Aegis AI will not scan these):",
                color = LSColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        PolicyController.getEligibleAppsFastAsync(ctx, true) { apps ->
                            val saved = prefs.getStringSet("excluded_games", emptySet()) ?: emptySet()
                            onOpenAppPicker(AppPickerRequest("Exclude Safe Games & Emulators", apps, saved) { updated ->
                                prefs.edit().putStringSet("excluded_games", updated).commit()
                                vm.refreshState()
                            })
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Excluded Games (${state.excludedGamesCount})", fontSize = 11.5.sp) }

                OutlinedButton(
                    onClick = {
                        PolicyController.getEligibleAppsFastAsync(ctx, false) { apps ->
                            val saved = prefs.getStringSet("excluded_banks", emptySet()) ?: emptySet()
                            onOpenAppPicker(AppPickerRequest("Exclude Banking & KYC Apps", apps, saved) { updated ->
                                prefs.edit().putStringSet("excluded_banks", updated).commit()
                                vm.refreshState()
                            })
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Excluded Banks (${state.excludedBanksCount})", fontSize = 11.5.sp) }
            }
        }

        // 4. DOMAIN, KEYWORD & LOOPHOLE-PROOF SAFE WHITELIST SHIELD
        GlassCard {
            CardHeaderRow(
                icon = Icons.Rounded.GppGood,
                accent = LSColors.Cyan,
                title = "Domain & Keyword Shield",
                subtitle = "Built-in: ${state.builtInRulesCount} • Domains: ${state.customDomainsCount} • Keywords: ${state.customKeywordsCount}"
            )
            OutlinedTextField(
                value = ruleInput,
                onValueChange = { ruleInput = it },
                placeholder = { Text("Block domain (site.com) or search keyword...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            PrimaryActionButton(
                text = "Add & Sync (${state.appliedBrowsersCount} managed browsers)",
                containerColor = LSColors.Blue
            ) {
                if (ruleInput.isBlank()) {
                    val c = PolicyController.applyManagedBrowserBlocklist(ctx)
                    onToast("Synced blocklist across $c browser(s).")
                } else {
                    onToast(PolicyController.addCustomDomainOrKeyword(ctx, ruleInput))
                    ruleInput = ""
                }
                vm.refreshState()
            }

            HorizontalDivider(color = LSColors.BorderSubtle)
            Text(
                text = "Safe Study / Work Whitelist (${state.safeWhitelistCount} custom)",
                color = LSColors.Emerald,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Whole-word matching protects everyday academic, technical, and medical terms automatically. Add safe compound terms below (explicit terms are rejected):",
                color = LSColors.TextSecondary,
                fontSize = 12.sp
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = whitelistInput,
                    onValueChange = { whitelistInput = it },
                    placeholder = { Text("e.g. academic, medical, or work terms", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        onToast(PolicyController.addCustomSafeWhitelistWord(ctx, whitelistInput))
                        whitelistInput = ""
                        vm.refreshState()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LSColors.Emerald)
                ) { Text("Allow") }
            }
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showSealDnsConfirm) {
        LockConfirmDialog(
            title = "Seal NextDNS Permanently?",
            message = "This will lock Android's Private DNS settings and block LockSight uninstallation. Once sealed, removing Device Owner requires your ${state.removeDoPreferredHours}-hour Daylight cooldown.",
            checkboxLabel = "I verified my NextDNS profile IDs and want to seal DNS now.",
            confirmText = "Seal & Lock",
            onDismiss = { showSealDnsConfirm = false },
            onConfirm = {
                PolicyController.saveDnsProfiles(ctx, useDual, acc1Main, acc1Bypass, acc2Main, acc2Bypass)
                PolicyController.sealAndLockSystem(ctx)
                onToast("NextDNS & Uninstall Protection sealed.")
                vm.refreshState()
            }
        )
    }

    if (activeCooldownDialog == "private") {
        ProtectedToggleCooldownDialog(
            title = "Private Window & Incognito Shield",
            description = "To prevent impulsive bypasses in private browser tabs or protected Telegram channels, turning this shield off requires a 3-hour cooldown.",
            cooldownKey = "aegis_private_shield",
            durationOptionsMinutes = listOf(180 to "3 Hours"),
            onDismiss = { activeCooldownDialog = null },
            onTurnOffConfirmed = {
                PolicyController.setPrivateWindowShieldEnabled(ctx, false)
                vm.refreshState()
                onToast("Private Window & Incognito Shield turned off.")
            },
            onChanged = { msg -> onToast(msg); vm.refreshState() }
        )
    }

    if (activeCooldownDialog == "escalating") {
        ProtectedToggleCooldownDialog(
            title = "Escalating Timed App Cooldown",
            description = "To keep repeat-detection cooldowns tamper-resistant, turning this off requires a 3-hour cooldown.",
            cooldownKey = "aegis_escalating_suspend",
            durationOptionsMinutes = listOf(180 to "3 Hours"),
            onDismiss = { activeCooldownDialog = null },
            onTurnOffConfirmed = {
                PolicyController.setEscalatingSuspendEnabled(ctx, false)
                vm.refreshState()
                onToast("Escalating Timed App Cooldown turned off.")
            },
            onChanged = { msg -> onToast(msg); vm.refreshState() }
        )
    }
}

fun formatToggleStatusSuffix(ctx: Context, key: String, @Suppress("UNUSED_PARAMETER") tick: Long): String {
    val requiresDaylight = PolicyController.requiresDaylightForToggle(key)
    val isReady = PolicyController.isToggleCooldownReady(ctx, key)
    val canOff = PolicyController.canTurnOffToggleNow(ctx, key)
    return when {
        canOff -> " • Ready to turn off (tap switch)"
        isReady && requiresDaylight -> " • Done, waiting for Daylight (7 AM - 6 PM)"
        PolicyController.isToggleCooldownRunning(ctx, key) -> {
            val remSec = PolicyController.getToggleCooldownRemainingMs(ctx, key) / 1000L
            val h = remSec / 3600L
            val m = (remSec % 3600L) / 60L
            val s = remSec % 60L
            val t = if (h > 0) "${h}h ${m}m" else String.format(Locale.US, "%02d:%02d", m, s)
            " • Unlocking in $t"
        }
        else -> ""
    }
}

/**
 * Reusable tamper-resistant cooldown dialog for Aegis (3h), Focus (10m/30m/1h),
 * DPC Date & Time (24h/48h/72h + Daylight + Network Time), DPC Safe Mode (12h/24h/48h + Daylight),
 * and other DPC switches (1h/2h/3h).
 */
@Composable
fun ProtectedToggleCooldownDialog(
    title: String,
    description: String,
    cooldownKey: String,
    durationOptionsMinutes: List<Pair<Int, String>>,
    onDismiss: () -> Unit,
    onTurnOffConfirmed: () -> Unit,
    onChanged: (String) -> Unit
) {
    val ctx = LocalContext.current
    var liveTick by remember { mutableStateOf(0) }
    var selectedMin by remember { mutableStateOf(durationOptionsMinutes.first().first) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            liveTick++
        }
    }

    val p = remember { PolicyController.prefs(ctx) }
    val hasTimer = remember(liveTick) { p.getLong("cd_wall_$cooldownKey", 0L) > 0L }
    val isRunning = remember(liveTick) { PolicyController.isToggleCooldownRunning(ctx, cooldownKey) }
    val isReady = remember(liveTick) { PolicyController.isToggleCooldownReady(ctx, cooldownKey) }
    val canTurnOffNow = remember(liveTick) { PolicyController.canTurnOffToggleNow(ctx, cooldownKey) }
    val requiresDaylight = remember(cooldownKey) { PolicyController.requiresDaylightForToggle(cooldownKey) }
    val needsNetTime = remember(liveTick) {
        hasTimer && !isRunning && !isReady && !PolicyController.hasVerifiedNetworkTimeThisBoot(ctx)
    }
    val remMs = remember(liveTick) { PolicyController.getToggleCooldownRemainingMs(ctx, cooldownKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = { Text("Turn Off $title?", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.5.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(description, color = LSColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)

                when {
                    canTurnOffNow -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LSColors.Emerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LSColors.Emerald.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Cooldown complete! You can now turn this protection off.",
                                color = LSColors.Emerald,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    isReady && requiresDaylight -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LSColors.Cyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LSColors.Cyan.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Countdown finished! Waiting for Daylight window (7:00 AM - 6:00 PM) to confirm.",
                                color = LSColors.Cyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    needsNetTime -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LSColors.Amber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LSColors.Amber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Device rebooted during a long cooldown. Connect to internet and tap Sync Network Time to verify.",
                                color = LSColors.Amber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    isRunning -> {
                        val remSec = (remMs / 1000L).coerceAtLeast(0L)
                        val h = remSec / 3600L
                        val m = (remSec % 3600L) / 60L
                        val s = remSec % 60L
                        val timeStr = if (h > 0) String.format(Locale.US, "%dh %02dm %02ds", h, m, s)
                        else String.format(Locale.US, "%02d:%02d", m, s)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LSColors.Amber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, LSColors.Amber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Cooldown active: $timeStr remaining before this switch can be turned off.",
                                color = LSColors.Amber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    durationOptionsMinutes.size > 1 -> {
                        Text("Select unlock wait timer:", color = LSColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            durationOptionsMinutes.forEach { (mins, label) ->
                                FilterChip(
                                    selected = selectedMin == mins,
                                    onClick = { selectedMin = mins },
                                    label = { Text(label, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                canTurnOffNow -> {
                    Button(
                        onClick = {
                            PolicyController.clearToggleCooldown(ctx, cooldownKey)
                            onTurnOffConfirmed()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Red)
                    ) { Text("Turn Off Now") }
                }
                needsNetTime -> {
                    Button(
                        onClick = {
                            PolicyController.syncTrustedNetworkTimeAsync(ctx) { ok ->
                                onChanged(if (ok) "Network time verified!" else "Could not reach time server. Check internet.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Cyan)
                    ) { Text("Sync Time") }
                }
                isRunning || (isReady && requiresDaylight) -> {
                    Button(
                        onClick = {
                            val msg = PolicyController.cancelToggleCooldown(ctx, cooldownKey, title)
                            onChanged(msg)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)
                    ) { Text("Cancel Timer") }
                }
                else -> {
                    val lbl = durationOptionsMinutes.firstOrNull { it.first == selectedMin }?.second ?: "${selectedMin}m"
                    Button(
                        onClick = {
                            val msg = PolicyController.startToggleOffCooldown(ctx, cooldownKey, selectedMin, title)
                            onChanged(msg)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LSColors.Amber)
                    ) { Text("Start $lbl Timer") }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = LSColors.TextSecondary) } }
    )
}

@Composable
fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = LSColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = LSColors.TextSecondary, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LSColors.Cyan)
        )
    }
}