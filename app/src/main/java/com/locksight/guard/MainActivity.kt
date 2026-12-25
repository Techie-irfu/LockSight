package com.locksight.guard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import rikka.shizuku.Shizuku

data class AppPickerRequest(
    val title: String,
    val items: List<Pair<String, String>>,
    val preSelected: Set<String>,
    val onSave: (Set<String>) -> Unit
)

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OPEN_SAFE_PAY_LAUNCHER = "open_safe_pay_launcher"
        const val EXTRA_NAV_TAB = "extra_nav_tab"
        const val EXTRA_NAV_CARD = "extra_nav_card"
    }

    private val vm: LockSightViewModel by viewModels()
    private var activeToast: Toast? = null

    private val shizukuPermListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuHelper.SHIZUKU_REQ_CODE) {
            vm.refreshState()
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                showToast("Shizuku permission granted. Tap Activate to continue.")
            } else {
                showToast("Shizuku permission denied.")
            }
        }
    }

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) activateDpiServiceAndNotify()
        else showToast("VPN permission cancelled.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val savedLang = PolicyController.prefs(this).getString("app_lang_code", "system") ?: "system"
        if (savedLang != "system") {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(savedLang))
        }

        requestNotificationPermissionIfNeeded()
        Thread {
            try {
                PolicyController.restoreConsumerDefaults(applicationContext)
                PolicyController.syncSealStateWithDeviceOwner(applicationContext)
                PolicyController.revertToMainDnsIfExpired(applicationContext)
                PolicyController.checkAndRelockFullVpn(applicationContext)
                PolicyController.checkAndRelockAdb(applicationContext)
                PolicyController.checkAndRelockMultiUser(applicationContext)
                PolicyController.checkAndUnsuspendExpiredStrikeApps(applicationContext)
                PolicyController.checkAndEndIroncladLockdown(applicationContext)
                PolicyController.prewarmExcludedAppCachesAsync(applicationContext)
                PolicyController.syncTrustedNetworkTimeAsync(applicationContext)
                DailyFeedWorker.scheduleDailyFeed(applicationContext)
                SafePayWidgetProvider.refreshAll(applicationContext)
                QuickControlsWidgetProvider.refreshAll(applicationContext)
            } catch (_: Exception) {}
        }.start()

        try { Shizuku.addRequestPermissionResultListener(shizukuPermListener) } catch (_: Exception) {}

        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.parseColor("#070B14")
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.parseColor("#0B1120")

        handleLaunchIntent(intent)

        setContent {
            LockSightTheme {
                LockSightRootApp(
                    vm = vm,
                    onToast = ::showToast,
                    onStartDpi = ::startDpiSplitter,
                    onStopDpi = ::stopDpiSplitter,
                    onRequestNotifPerm = ::requestNotificationPermissionIfNeeded,
                    onApplyLanguage = ::applyAppLanguage,
                    onOpenUrl = ::openUrl,
                    onSetLockTask = { enable ->
                        try {
                            if (enable) {
                                PolicyController.enableZenLockTaskPermission(this)
                                startLockTask()
                            } else {
                                stopLockTask()
                            }
                        } catch (_: Exception) {}
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_SAFE_PAY_LAUNCHER, false)) {
            intent.removeExtra(EXTRA_OPEN_SAFE_PAY_LAUNCHER)
            vm.openSafePayLauncherOverlay()
            return
        }
        val tabStr = intent.getStringExtra(EXTRA_NAV_TAB)
        val cardStr = intent.getStringExtra(EXTRA_NAV_CARD)
        if (!tabStr.isNullOrBlank()) {
            intent.removeExtra(EXTRA_NAV_TAB)
            intent.removeExtra(EXTRA_NAV_CARD)
            val tab = try { MainTab.valueOf(tabStr) } catch (_: Exception) { MainTab.HOME }
            if (!cardStr.isNullOrBlank()) {
                vm.navigateToCard(tab, cardStr)
            } else {
                vm.selectTab(tab)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Thread {
            try {
                PolicyController.syncSealStateWithDeviceOwner(applicationContext)
                PolicyController.revertToMainDnsIfExpired(applicationContext)
                PolicyController.checkAndRestoreSafePayIfExpired(applicationContext)
                PolicyController.handleSelfHealAccessibility(applicationContext)
                PolicyController.checkAndRelockMultiUser(applicationContext)
                PolicyController.checkAndUnsuspendExpiredStrikeApps(applicationContext)
                PolicyController.checkAndEndIroncladLockdown(applicationContext)
                if (!PolicyController.hasVerifiedNetworkTimeThisBoot(applicationContext)) {
                    PolicyController.syncTrustedNetworkTimeAsync(applicationContext) { vm.refreshState() }
                }
                SafePayWidgetProvider.refreshAll(applicationContext)
                QuickControlsWidgetProvider.refreshAll(applicationContext)
            } catch (_: Exception) {}
        }.start()
        vm.refreshState()
    }

    override fun onDestroy() {
        try { Shizuku.removeRequestPermissionResultListener(shizukuPermListener) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 200)
            }
        }
    }

    private fun startDpiSplitter() {
        if (PolicyController.isDeviceOwner(this) && PolicyController.setAlwaysOnDpiVpn(this, true)) {
            activateDpiServiceAndNotify()
            return
        }
        val prep = try { VpnService.prepare(this) } catch (_: Exception) { null }
        if (prep != null) vpnPrepareLauncher.launch(prep) else activateDpiServiceAndNotify()
    }

    private fun activateDpiServiceAndNotify() {
        PolicyController.prefs(this).edit()
            .putBoolean("dpi_splitter_active", true)
            .putBoolean("dpi_active", true)
            .commit()
        startService(Intent(this, LocalPacketVpnService::class.java).putExtra("mode", "BYEDPI"))
        PolicyController.sendTimerNotification(
            this,
            "DPI Packet Fragmentation Active",
            "Local SNI packet splitter is running with 0ms ping loss. NextDNS stays enforced.",
            1007
        )
        try { QuickControlsWidgetProvider.refreshAll(this) } catch (_: Exception) {}
        showToast("Local Packet Fragmentation enabled.")
        vm.refreshState()
    }

    private fun stopDpiSplitter() {
        PolicyController.setAlwaysOnDpiVpn(this, false)
        startService(Intent(this, LocalPacketVpnService::class.java).putExtra("mode", "STOP"))
        PolicyController.prefs(this).edit()
            .putBoolean("dpi_splitter_active", false)
            .putBoolean("dpi_active", false)
            .commit()
        PolicyController.sendTimerNotification(
            this,
            "DPI Packet Fragmentation Stopped",
            "Local SNI packet splitter has been turned off.",
            1007
        )
        try { QuickControlsWidgetProvider.refreshAll(this) } catch (_: Exception) {}
        showToast("Local Packet Fragmentation stopped.")
        vm.refreshState()
    }

    private fun applyAppLanguage(code: String) {
        PolicyController.prefs(this).edit().putString("app_lang_code", code).apply()
        val locales = if (code == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(code)
        AppCompatDelegate.setApplicationLocales(locales)
        vm.refreshState()
    }

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
    }

    private fun showToast(msg: String) {
        runOnUiThread {
            try {
                activeToast?.cancel()
                val dur = if (msg.length > 65) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                activeToast = Toast.makeText(this, msg, dur)
                activeToast?.show()
            } catch (_: Exception) {}
        }
    }
}

@Composable
private fun LockSightRootApp(
    vm: LockSightViewModel,
    onToast: (String) -> Unit,
    onStartDpi: () -> Unit,
    onStopDpi: () -> Unit,
    onRequestNotifPerm: () -> Unit,
    onApplyLanguage: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSetLockTask: (Boolean) -> Unit
) {
    val state by vm.state.collectAsState()
    var showMenuDialog by remember { mutableStateOf(false) }
    var showFaithDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var appPickerRequest by remember { mutableStateOf<AppPickerRequest?>(null) }

    val shouldInterceptBack = state.showSafePayOverlay ||
            state.subScreen != SubScreen.NONE ||
            state.currentTab != MainTab.HOME
    BackHandler(enabled = shouldInterceptBack) {
        vm.handleBackPress()
    }

    if (state.subScreen == SubScreen.ONBOARDING) {
        OnboardingScreen(
            state = state,
            vm = vm,
            onToast = onToast,
            onRequestNotifPerm = onRequestNotifPerm,
            onOpenLanguagePicker = { showLanguageDialog = true }
        )
        if (showLanguageDialog) {
            LanguagePickerDialog(
                currentCode = state.selectedLangCode,
                onDismiss = { showLanguageDialog = false },
                onSelect = { code -> showLanguageDialog = false; onApplyLanguage(code) }
            )
        }
        return
    }

    Scaffold(
        containerColor = LSColors.BgDark,
        topBar = {
            LockSightTopBar(
                subScreen = state.subScreen,
                activeArcadeGame = state.activeArcadeGame,
                onBack = { vm.handleBackPress() },
                onMenuClick = { showMenuDialog = true }
            )
        },
        bottomBar = {
            if (state.subScreen == SubScreen.NONE) {
                NavigationBar(containerColor = Color(0xFF0B1120), tonalElevation = 0.dp) {
                    val items = listOf(
                        Triple(MainTab.HOME, stringResource(R.string.tab_home), Icons.Rounded.Home),
                        Triple(MainTab.SHIELD, stringResource(R.string.tab_shield), Icons.Rounded.Shield),
                        Triple(MainTab.VAULTS, stringResource(R.string.tab_vaults), Icons.Rounded.Lock),
                        Triple(MainTab.ZEN, stringResource(R.string.tab_zen), Icons.Rounded.SelfImprovement)
                    )
                    items.forEach { (tab, label, icon) ->
                        val selected = state.currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { vm.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = LSColors.Cyan,
                                selectedTextColor = LSColors.Cyan,
                                unselectedIconColor = LSColors.TextMuted,
                                unselectedTextColor = LSColors.TextMuted,
                                indicatorColor = LSColors.Cyan.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (state.subScreen != SubScreen.NONE) {
                when (state.subScreen) {
                    SubScreen.CHECKLIST -> ChecklistScreen(
                        state = state,
                        vm = vm,
                        onToast = onToast,
                        onRequestNotifPerm = onRequestNotifPerm
                    )
                    SubScreen.FEATURES -> FeaturesScreen()
                    SubScreen.ABOUT -> AboutScreen(
                        state = state,
                        vm = vm,
                        onToast = onToast,
                        onOpenUrl = onOpenUrl
                    )
                    SubScreen.ARCADE -> ZenArcadeScreen(
                        state = state,
                        vm = vm,
                        onBack = { vm.handleBackPress() }
                    )
                    else -> {}
                }
            } else {
                AnimatedContent(
                    targetState = state.currentTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        MainTab.HOME -> HomeTab(
                            state = state,
                            vm = vm,
                            onToast = onToast,
                            onStartDpi = onStartDpi,
                            onStopDpi = onStopDpi
                        )
                        MainTab.SHIELD -> ShieldTab(
                            state = state,
                            vm = vm,
                            onToast = onToast,
                            onOpenAppPicker = { appPickerRequest = it }
                        )
                        MainTab.VAULTS -> VaultsTab(
                            state = state,
                            vm = vm,
                            onToast = onToast,
                            onStartDpi = onStartDpi,
                            onStopDpi = onStopDpi,
                            onOpenAppPicker = { appPickerRequest = it }
                        )
                        MainTab.ZEN -> ZenTab(
                            state = state,
                            vm = vm,
                            onToast = onToast,
                            onSetLockTask = onSetLockTask,
                            onOpenArcade = { vm.openSubScreen(SubScreen.ARCADE) }
                        )
                    }
                }
            }
        }
    }

    if (showMenuDialog) {
        ExecutiveMenuDialog(
            state = state,
            onDismiss = { showMenuDialog = false },
            onChecklist = { showMenuDialog = false; vm.openSubScreen(SubScreen.CHECKLIST) },
            onFeatures = { showMenuDialog = false; vm.openSubScreen(SubScreen.FEATURES) },
            onFaith = { showMenuDialog = false; showFaithDialog = true },
            onLanguage = { showMenuDialog = false; showLanguageDialog = true },
            onOnboarding = { showMenuDialog = false; vm.openOnboardingAtStep(1) },
            onAbout = { showMenuDialog = false; vm.openSubScreen(SubScreen.ABOUT) }
        )
    }

    if (showFaithDialog) {
        FaithPickerDialog(
            currentFaith = state.selectedFaith,
            onDismiss = { showFaithDialog = false },
            onSelect = { faith ->
                PolicyController.prefs(vm.getApplication()).edit()
                    .putString("tradition_filter", faith)
                    .putBoolean("faith_chosen_once", true)
                    .commit()
                showFaithDialog = false
                vm.refreshState()
                onToast("Reflection path set to: $faith")
            }
        )
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentCode = state.selectedLangCode,
            onDismiss = { showLanguageDialog = false },
            onSelect = { code -> showLanguageDialog = false; onApplyLanguage(code) }
        )
    }

    if (state.showSafePayOverlay) {
        SafePayQuickLauncherDialog(
            onDismiss = { vm.dismissSafePayLauncherOverlay() },
            onConfigure = {
                vm.dismissSafePayLauncherOverlay()
                vm.navigateToCard(MainTab.VAULTS, "SAFE_PAY")
            },
            onLaunch = { pkg ->
                vm.dismissSafePayLauncherOverlay()
                onToast(PolicyController.cleanLaunchPaymentApp(vm.getApplication(), pkg))
                vm.refreshState()
            }
        )
    }

    appPickerRequest?.let { req ->
        MultiSelectAppPickerDialog(
            request = req,
            onDismiss = { appPickerRequest = null }
        )
    }

    state.updateDialog?.let { data ->
        WhatsNewUpdateDialog(
            data = data,
            onDismiss = { vm.dismissUpdateDialog() },
            onOpenRelease = { onOpenUrl(data.htmlUrl) },
            onDirectApk = { onOpenUrl(data.directApkUrl) }
        )
    }
}

@Composable
private fun LockSightTopBar(
    subScreen: SubScreen,
    activeArcadeGame: String?,
    onBack: () -> Unit,
    onMenuClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (subScreen != SubScreen.NONE) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LSColors.SurfaceCard)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = LSColors.Cyan)
            }
            Spacer(Modifier.width(12.dp))
            val title = when (subScreen) {
                SubScreen.CHECKLIST -> stringResource(R.string.screen_checklist)
                SubScreen.FEATURES -> stringResource(R.string.screen_features)
                SubScreen.ABOUT -> stringResource(R.string.screen_about)
                SubScreen.ARCADE -> activeArcadeGame ?: stringResource(R.string.screen_arcade)
                else -> stringResource(R.string.app_name)
            }
            Text(
                text = title,
                color = LSColors.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        } else {
            LockSightLogoBadge(modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = LSColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    color = LSColors.TextMuted,
                    fontSize = 11.5.sp
                )
            }
            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(onClick = onMenuClick),
                shape = RoundedCornerShape(13.dp),
                color = LSColors.SurfaceCard,
                border = BorderStroke(1.dp, LSColors.BorderSubtle)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Menu", tint = LSColors.Cyan)
                }
            }
        }
    }
}

/** Borderless, crisp, slightly scaled LockSight shield emblem matching home-screen proportions. */
@Composable
fun LockSightLogoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_locksight_logo),
            contentDescription = "LockSight Logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = 1.24f, scaleY = 1.24f)
        )
    }
}

@Composable
private fun SafePayQuickLauncherDialog(
    onDismiss: () -> Unit,
    onConfigure: () -> Unit,
    onLaunch: (String) -> Unit
) {
    val ctx = LocalContext.current
    val installedApps = remember {
        val pm = ctx.packageManager
        PolicyController.getAutoSafePayPackages(ctx).mapNotNull { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() to pkg
            } catch (_: Exception) { null }
        }.sortedBy { it.first.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CreditCard, null, tint = LSColors.Emerald)
                Spacer(Modifier.width(8.dp))
                Text("Safe Pay Clean Launcher", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pauses Accessibility first, resets any stale cached warning, and automatically restores protection the instant you exit. Tip: Add the LockSight Safe Pay Home Screen Widget for zero-popup 1-tap launches!",
                    color = LSColors.TextSecondary,
                    fontSize = 12.5.sp
                )
                if (installedApps.isEmpty()) {
                    Text(
                        text = "No trusted UPI or banking apps selected yet. Tap Manage Apps to choose your payment apps.",
                        color = LSColors.Amber,
                        fontSize = 13.sp
                    )
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        installedApps.forEach { (label, pkg) ->
                            PrimaryActionButton(
                                text = "Clean Launch $label",
                                containerColor = Color(0xFF0F766E),
                                icon = Icons.Rounded.PlayArrow
                            ) { onLaunch(pkg) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfigure) { Text("Manage Apps", color = LSColors.Cyan) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = LSColors.TextSecondary) } }
    )
}

@Composable
private fun ExecutiveMenuDialog(
    state: LockSightUiState,
    onDismiss: () -> Unit,
    onChecklist: () -> Unit,
    onFeatures: () -> Unit,
    onFaith: () -> Unit,
    onLanguage: () -> Unit,
    onOnboarding: () -> Unit,
    onAbout: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = { Text(stringResource(R.string.menu_title), color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuRowItem(Icons.Rounded.VerifiedUser, LSColors.Emerald, "Setup Checklist", "${state.completedLayers}/8 core protection layers verified", onChecklist)
                MenuRowItem(Icons.Rounded.AutoAwesome, LSColors.Cyan, "Features & Playbook", "Widgets, Quick tiles, Vaults & daily guide", onFeatures)
                MenuRowItem(Icons.Rounded.Favorite, LSColors.Pink, "Faith Personalization", "Active: ${state.selectedFaith}", onFaith)
                MenuRowItem(Icons.Rounded.Language, LSColors.Amber, "App Language", "Global multi-language support", onLanguage)
                if (!state.isOwner) {
                    MenuRowItem(Icons.Rounded.RocketLaunch, LSColors.Blue, "Activate Shield (Shizuku / PC)", "Grant Device Owner & clean extra users", onOnboarding)
                }
                MenuRowItem(Icons.Rounded.Info, LSColors.Violet, "About & Updates", "Hardware info, What's New & AGPL-3.0", onAbout)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = LSColors.Cyan) } }
    )
}

@Composable
private fun MenuRowItem(icon: ImageVector, accent: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LSColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = LSColors.TextSecondary, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun FaithPickerDialog(currentFaith: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val options = listOf(
        Triple("Islamic", "Islamic • Quran & Sunnah", "Hifz al-Basar, Taqwa & daily Muhasabah"),
        Triple("Hindu", "Hindu • Bhagavad Gita", "Indriya-Jaya, Buddhi & inner Ojas"),
        Triple("Christian", "Christian • Bible Scripture", "Covenant with the eyes & endurance"),
        Triple("Universal", "Universal • Science & Stoicism", "Dopamine regulation & self-command"),
        Triple("All", "All Traditions", "Rotates daily across every tradition"),
        Triple("Hidden", "Minimal Mode", "Hides the daily reflection banner on Home")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = { Text("Choose Reflection Path", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (key, title, desc) ->
                    val selected = currentFaith == key
                    Surface(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(key) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) LSColors.Cyan.copy(alpha = 0.15f) else LSColors.SurfaceCard,
                        border = BorderStroke(1.dp, if (selected) LSColors.Cyan else LSColors.BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(title, color = if (selected) LSColors.Cyan else LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(desc, color = LSColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = LSColors.TextSecondary) } }
    )
}

@Composable
fun LanguagePickerDialog(currentCode: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val languages = listOf(
        "system" to "System Default",
        "en" to "English",
        "hi" to "हिन्दी (Hindi)",
        "ta" to "தமிழ் (Tamil)",
        "ar" to "العربية (Arabic - RTL)",
        "es" to "Español (Spanish)",
        "pt" to "Português (Portuguese)",
        "in" to "Bahasa Indonesia",
        "ur" to "اردو (Urdu)",
        "fr" to "Français (French)",
        "de" to "Deutsch (German)"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = { Text("Select Language", color = LSColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(languages) { (code, name) ->
                    val selected = currentCode == code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) LSColors.Cyan.copy(alpha = 0.15f) else LSColors.SurfaceCard)
                            .clickable { onSelect(code) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = name,
                            color = if (selected) LSColors.Cyan else LSColors.TextPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) Icon(Icons.Rounded.Check, null, tint = LSColors.Cyan, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = LSColors.TextSecondary) } }
    )
}

@Composable
private fun MultiSelectAppPickerDialog(request: AppPickerRequest, onDismiss: () -> Unit) {
    var selected by remember(request) { mutableStateOf(request.preSelected) }
    var search by remember { mutableStateOf("") }

    val orderedItems = remember(request.items, request.preSelected, search) {
        val matching = if (search.isBlank()) request.items
        else request.items.filter { it.first.contains(search, ignoreCase = true) || it.second.contains(search, ignoreCase = true) }
        val pinned = matching.filter { request.preSelected.contains(it.second) }.sortedBy { it.first.lowercase() }
        val others = matching.filterNot { request.preSelected.contains(it.second) }.sortedBy { it.first.lowercase() }
        pinned to others
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = { Text(request.title, color = LSColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search apps...", color = LSColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                LazyColumn(modifier = Modifier.heightIn(max = 330.dp)) {
                    if (orderedItems.first.isNotEmpty()) {
                        item(key = "hdr_selected") {
                            Text(
                                text = "SELECTED (${orderedItems.first.size})",
                                color = LSColors.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp, start = 4.dp)
                            )
                        }
                        items(orderedItems.first, key = { "sel_${it.second}" }) { (label, pkg) ->
                            val isChecked = selected.contains(pkg)
                            AppPickerRow(label, pkg, isChecked) {
                                selected = if (isChecked) selected - pkg else selected + pkg
                            }
                        }
                        if (orderedItems.second.isNotEmpty()) {
                            item(key = "hdr_other") {
                                HorizontalDivider(color = LSColors.BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                                Text(
                                    text = "OTHER APPS",
                                    color = LSColors.TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 4.dp, start = 4.dp)
                                )
                            }
                        }
                    }
                    items(orderedItems.second, key = { "oth_${it.second}" }) { (label, pkg) ->
                        val isChecked = selected.contains(pkg)
                        AppPickerRow(label, pkg, isChecked) {
                            selected = if (isChecked) selected - pkg else selected + pkg
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { request.onSave(selected); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)
            ) { Text("Save (${selected.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = LSColors.TextSecondary) } }
    )
}

@Composable
private fun AppPickerRow(label: String, pkg: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = LSColors.Cyan)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = LSColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(pkg, color = LSColors.TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun WhatsNewUpdateDialog(
    data: UpdateDialogData,
    onDismiss: () -> Unit,
    onOpenRelease: () -> Unit,
    onDirectApk: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LSColors.SurfaceElevated,
        title = {
            Column {
                Text(
                    text = if (data.isNewer) "Update Available: v${data.latestVersion}" else "What's New in v${data.installedVersion}",
                    color = LSColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp
                )
                Text(
                    text = if (data.isNewer) "Installed: v${data.installedVersion} • New release ready" else "You are running the latest version",
                    color = LSColors.Cyan,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (data.isNewer) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LSColors.Emerald.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, LSColors.Emerald.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "Tip: Update with LockSight-Updater-Windows.zip via USB (or Shizuku) to keep the Play Store installer flag for smooth UPI support.",
                            color = LSColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (data.highlights.isNotEmpty()) {
                    Text("HIGHLIGHTS", color = LSColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    data.highlights.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("•  ", color = LSColors.Cyan, fontWeight = FontWeight.Bold)
                            Text(item, color = LSColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
                if (data.fixes.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("FIXES & CALIBRATION", color = LSColors.Emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    data.fixes.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("•  ", color = LSColors.Emerald, fontWeight = FontWeight.Bold)
                            Text(item, color = LSColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (data.isNewer) {
                Button(onClick = onOpenRelease, colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)) { Text("Open Release") }
            } else {
                Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = LSColors.Blue)) { Text("Got It") }
            }
        },
        dismissButton = {
            if (data.isNewer) {
                Row {
                    TextButton(onClick = onDirectApk) { Text("Direct APK", color = LSColors.Cyan) }
                    TextButton(onClick = onDismiss) { Text("Later", color = LSColors.TextSecondary) }
                }
            }
        }
    )
}