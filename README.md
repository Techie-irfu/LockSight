<div align="center">

# LockSight

**An unbreakable, open-source Android content shield built for real everyday life.**

[![Latest Release](https://img.shields.io/github/v/release/Techie-irfu/LockSight?style=flat-square&color=38BDF8)](https://github.com/Techie-irfu/LockSight/releases/latest)
[![Android 11+](https://img.shields.io/badge/Android-11%2B%20(API%2030%2B)-10B981?style=flat-square)](https://github.com/Techie-irfu/LockSight/releases)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL--3.0-F59E0B?style=flat-square)](./LICENSE)
[![Support on Ko-fi](https://img.shields.io/badge/Support-Ko--fi-FF5E5B?style=flat-square&logo=ko-fi)](https://ko-fi.com/techieirfu)
[![Add to Obtainium](https://img.shields.io/badge/Add_to-Obtainium-8B5CF6?style=flat-square&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.locksight.guard%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FTechie-irfu%2FLockSight%22%2C%22author%22%3A%22Techie-irfu%22%2C%22name%22%3A%22LockSight%22%7D)

Zero subscriptions. Zero cloud tracking. Zero VPN battery drain.

</div>

---

## Interface Preview

<p align="center">
  <img src="screenshots/home.jpg" width="19%" alt="Home Dashboard" />
  <img src="screenshots/shield.jpg" width="19%" alt="Shield & AI Core" />
  <img src="screenshots/vaults.jpg" width="19%" alt="Vaults & Focus" />
  <img src="screenshots/zen.jpg" width="19%" alt="Zen & Arcade" />
  <img src="screenshots/features.jpg" width="19%" alt="Architecture & Features" />
</p>

---

## Why LockSight Exists

Most Android blockers look strong on paper until a real urge hits at 2 AM and you actually know how Android works.

- Ordinary blockers rely on basic **Device Admin**, which Android lets you deactivate in ten seconds with a simple captcha.
- Always-on VPN blockers drain battery, heat up your phone, and ruin competitive gaming ping.
- Free DNS providers either break YouTube comments and download shorteners or silently hit a 300,000-query cap mid-month.
- Heavy lockdown apps break UPI payments, banking apps, and video editors until you give up and uninstall them.

**LockSight** seals every technical bypass route at the Android Enterprise Device Owner level while keeping your phone fast and completely normal for gaming, UPI payments, banking, YouTube comments, OS updates, and daily work.

---

## How LockSight Compares

| Daily Challenge / Bypass | Typical Play Store Blockers | LockSight v1.5.0 |
| :--- | :--- | :--- |
| **Turning off Private DNS** | Cannot lock Android's DNS menu | Enterprise Device Owner permanently locks Private DNS |
| **Uninstalling / Force-Stopping** | Bypassed via Device Admin captcha | Uninstall and Force-Stop locked by Android OS; network-time **24h / 48h / 72h** Daytime removal cooldown |
| **Setup Hassle** | Factory reset or removing all accounts | **No-Account-Removal activation** via Windows PC, on-device **Shizuku**, or manual ADB + **1-Tap User 999 Cleaner** |
| **Gaming Ping & Battery Drain** | 24/7 local VPN adds ping spikes & heat | Native Android Private DNS (**0ms ping impact**, 0% idle battery) |
| **NextDNS 300k Free Limit** | Filtering stops mid-month | Automatic **15-Day Dual-Account Rotation** (600,000 free queries/month) |
| **Ad-Shorteners Blocking Downloads** | Forces permanent DNS unlock | **10m / 30m / 1h Ad-Wall Bypass** + Home Widget & Quick Tile (adult sites stay 100% blocked) |
| **ISP Domain Throttling** | Requires third-party VPN | Built-in **Local DPI Packet Fragmentation** (Always-On local SNI splitter, never unlocks 3rd-party VPNs) |
| **Video Editors Needing a VPN (CapCut)** | Leaving VPN open exposes browsers | **Creative Apps VPN Mode** unlocks editors while suspending browsers, Play Store installs, and loophole apps |
| **Strict UPI & Banking Apps** | Breaks GPay / Paytm or forces uninstall | **Auto Safe Pay** (UPI PIN-safe, blocks floating/PiP abuse) + **Zero-Flash Home Widget** & **GPay Clean Launch** |
| **Offline Videos, Telegram & Browsers** | DNS cannot see local files or encrypted chats | **Aegis Neural Core** (offline 16 KB-aligned NudeNet v3 ONNX AI) + Private Window Shield + 3-strike timed app pause |
| **Doomscrolling & Distractions** | Requires a separate app | Built-in **Focus Mode** (YouTube Shorts across all variants & Smart Instagram Reels) + **Ironclad Focus Lock** |
| **Clock Tampering & OEM Killers** | Bypassed by changing date or toggling Phone Manager | Free **Internet Network Time Guard**, **OEM Allowlist Tamper Lock**, and **Accessibility Watchdog Alerts** |

---

## Key Features

- **Modern Material 3 Interface (4 Clean Tabs & 10 Languages):** Organized across **Home**, **Shield**, **Vaults**, and **Zen**, with a live 8/8 core protection ring, guided first-launch Setup Wizard, rotation-safe state, native back-gesture navigation, and 10 interface languages (English, Hindi, Tamil, Arabic RTL, Urdu RTL, Spanish, Portuguese, Indonesian, French, and German).
- **Home Screen Widgets & 3 Quick Settings Tiles:**
    - **LockSight Safe Pay Home Widget (Up to 6 Custom Apps):** Choose up to 6 specific UPI/banking apps under **Vaults -> Customize Safe Pay Widget Apps** and launch them silently straight from your Home Screen with zero dashboard flash.
    - **Zero-Launch Quick Controls Widget & 3 Quick Settings Tiles:** Toggle **Ad-Wall Bypass** and **DPI Splitter** directly from your Home Screen without opening the LockSight app, or launch **Safe Pay** from Quick Settings.
- **No-Account-Removal Activation & 1-Tap Hidden User 999 Cleaner:** Activate Enterprise Device Owner via Windows PC, on-device **Shizuku**, or Manual ADB without removing Google, WhatsApp, or OEM accounts on User 0. Includes a built-in **User 999 Cleaner** to clear leftover OEM clone containers (iQOO, Vivo, OnePlus, Xiaomi) in one tap.
- **Aegis Neural Core (100% Offline ONNX AI):** Runs 16 KB-aligned NudeNet v3 (`320n.onnx`) offline with 0% idle CPU, multi-cue anatomical fusion, smart landscape fullscreen exit, and separate exclusions for safe Games/Emulators and Banking/KYC apps. Includes 3-hour cooldown locks on **Private Window & Incognito Shield** (disables Chrome/Edge/Brave Incognito, blocks Opera Private Mode and Telegram protected `FLAG_SECURE` media) and **Escalating Timed App Cooldown** (3 confirmed explicit strikes pause an app for 5m, 15m, then 30m).
- **Whole-Word Guard, Safe Whitelist & Browser Policy:** Matches whole words with a loophole-proof Safe Whitelist (academic and medical terms stay safe; raw explicit terms are rejected), blocks Telegram explicit adult bots, and pushes 100+ native block rules directly into Chrome, Edge, and Brave.
- **Auto Safe Pay & UPI PIN Screen Protection:** Automatically pauses Accessibility for trusted UPI/banking apps (discovered dynamically via `upi://pay`), stays safely paused across NPCI UPI PIN pads and OEM secure keyboards, blocks floating-window / PiP / split-screen abuse, and snaps Accessibility back ON the instant you exit.
- **Focus Mode & Ironclad Focus Lock:** Blocks **YouTube Shorts** across Stock, Morphe, and ReVanced YouTube and blocks **Instagram Reels** while keeping DMs and settings usable (protected by a `10m / 30m / 1h` cooldown to disable), plus timed **Ironclad Focus Locks** for distracting apps.
- **OS Vaults, Daylight Timers (7 AM - 6 PM) & Network Time Guard:**
   - **Full System VPN Vault:** Blocks third-party VPN apps behind a **6h / 12h Daylight-only** countdown with 1-hour auto-relock.
   - **Creative Apps VPN Mode:** Temporarily unlocks VPN strictly for editors (CapCut, VN, Lightroom, Canva) while suspending browsers, Play Store installs, Telegram, Reddit, X, Discord, and torrent clients.
   - **Multi-User & System Cloner Vault:** Blocks Multiple Users, Guest Mode, System Cloner, Work Profiles, and Android 15+ Private Space behind a **6h / 12h Daylight-only** timer with 1-hour auto-relock while keeping OnePlus Private Safe usable.
   - **Optional ADB & Developer Options Vault:** Seals USB and Wireless Debugging (Shizuku/LADB) behind a **6h / 12h Daylight-only** timer.
   - **Advanced OS Vault (DPC) & Network Time Guard:** Optional kernel locks for **Lock Date & Time** (**24h / 48h / 72h Daylight** unlock), **Block Safe Mode Boot** (**12h / 24h / 48h Daylight** unlock), **Block Settings Factory Reset**, and **Block New App Installs** (`1h - 3h` cooldowns). Backed by a free UTC **Network Time Guard** so manual clock changes + reboots cannot cheat timers.
- **Zero-Backend Daily Push Notifications & In-App Updater:** Fetches fresh daily reflections and verses from GitHub (`daily_feed.json`) via Android `WorkManager` with zero backend servers or tracking, and checks GitHub Releases directly inside **Menu -> About** with a clean What's New dialog.
- **Zen Sanctuary, Polished 5-Game Focus Arcade & Multi-Faith Discipline:** Fullscreen urge lockout with an all-brand **Emergency Call Dialer**, 4 offline nature soundscapes (Forest Birds, Gentle Rain, Ocean Waves, Mountain Wind), 4-4-4 box breathing, 5 polished offline mini-games (**2048 with Undo, Snake, Neon Bricks with armored waves & combos, 9-Color Memory Pulse, and Flappy Pulse**), clean-streak tracking, and multi-faith daily checklists (Islamic, Hindu, Christian, Universal, or Minimal).

---

## Installation & Setup Guide

> **Requirements:** Android 11.0 (API 30) or higher. Choose **Option A (Windows PC)**, **Option B (On-Device Shizuku, No PC)**, or **Option C (Manual ADB for Mac/Linux/PC)**. You do **not** need to remove your Google, WhatsApp, or OEM accounts.

### Step 1: Set Up NextDNS (Before Sealing)
1. Create an account at [nextdns.io](https://nextdns.io).
   - **Strict solo lockout (Recommended):** Sign up with a temporary email (such as `temp-mail.org`).
   - **Single Pro vs. Free Dual Mode:** NextDNS Free gives **300,000 queries/month**.
      - *NextDNS Pro (\$1.99/mo or \$19.90/yr):* Unlimited queries on 1 account. If you plan to burn your login credentials, **cancel auto-renewal right after paying** (in NextDNS Billing or your card/PayPal/UPI Autopay settings) before burning the account so your paid period stays active without future renewals.
      - *100% Free Dual Mode:* Create 2 free NextDNS accounts. LockSight rotates every 15 days for **600,000 free queries/month**.
2. Configure your **Main Profile** (tuned for clean adult-content blocking without breaking normal sites):
   - **Parental Control (Mandatory):** Add **Porn** under Categories, turn **Force SafeSearch** ON, turn **Block Bypass Methods** ON, and keep **YouTube Restricted Mode** OFF (keeps YouTube comments working).
   - **Security:** Turn **Cryptocurrency Mining** ON. Keep **AI-Driven Threat Detection**, **Newly Registered Domains**, **Dynamic DNS**, and **Threat Intelligence Feeds** OFF unless you want stricter filtering (they can false-block normal sites after your login is burned).
   - **Privacy:** Keep **NextDNS Ads & Trackers Blocklist** ON and turn **Allow Tracking Links** ON (prevents broken shopping links).
   - **Settings:** Turn **Block CSAM** ON, **Anonymized EDNS Client Subnet** ON, and **Cache Boost** ON (lowest gaming ping and cuts monthly query usage nearly in half).
3. **Create Your Ad-Bypass Profile:** At the bottom of NextDNS **Settings**, click **Duplicate**, and remove only **NextDNS Ads & Trackers Blocklist** under **Privacy** (keep Porn and Bypass blocking 100% ON). Copy both 6-character profile IDs.
4. *(Optional Free Dual Mode)* Repeat Steps 1 to 3 for **Account 2** (active Days 16 to 30).
5. **Burn the Login:** Once your profile IDs are noted down, change the NextDNS password to random characters, log out, and close the temp email tab.

---

### Step 2: Quick Pre-Check (Secondary Users & Brand Developer Toggles)
1. **Keep Your Accounts Signed In:** Do **not** remove Google, WhatsApp, or OEM accounts from User 0.
2. **Understand & Clear Secondary / Hidden Users (Android Rule):**
   Android strictly requires **only 1 user (`User 0`)** on the device during Device Owner activation. Different phone brands create hidden secondary user profiles with different IDs:
    - **`User 999` (App Cloner / Dual Apps / MultiApp / XSpace):** Created by OnePlus, OPPO, Realme, Xiaomi, POCO, Redmi, Vivo, and iQOO.
    - **`User 10` / `User 12` (Private Space / Guest / Work Profile):** Created by Android 15/16+ Private Space (including Vivo/iQOO Private Space), Guest profiles, or Work profiles.
    - **`User 95` / `User 150` (Samsung):** Created by Samsung Dual Messenger (`95`) and Secure Folder (`150`).
    - **How to clear them safely:** Back up any chats/files inside cloned apps or Private Space first. Both **`Setup-LockSight.bat`** (PC) and LockSight's built-in **Clean Extra Profiles** button (Shizuku) automatically force-stop and remove leftover extra users while keeping your primary `User 0` data 100% untouched.
    - **Important Vivo / iQOO Private Space Tip:** If your phone blocks shell removal of `User 10` (Private Space), open Android **Settings -> Private Space -> Reset / Delete**, and **do not tap or open Private Space again afterward** (opening it again immediately creates a brand-new `User 12`). Once deleted, return straight to LockSight and activate.
3. **Enable Developer Options & Brand Toggle:** Tap **Build Number / OS Version** 7 times in **About Device**, turn ON **USB Debugging**, and flip your brand's temporary security toggle:
    - **OnePlus / OPPO / Realme (ColorOS 16.1+ / 17+):** Turn ON **Disable system optimization** at the bottom of Developer Options *(older ColorOS 11-15: turn ON **Disable permission monitoring**)*.
    - **Xiaomi / POCO / Redmi (HyperOS / MIUI):** Turn ON **Install via USB** and **USB debugging (Security settings)**.
    - **Vivo / iQOO (Funtouch / OriginOS):** Turn ON **USB debugging** *(and **USB debugging (Security settings)** if listed)*.
    - **Samsung (One UI):** Temporarily turn OFF **Settings -> Security and privacy -> Auto Blocker**.

---

### Step 3: Install & Activate LockSight

#### Option A: 1-Click Windows PC Installer (Recommended)
1. Download **`LockSight-v1.5.0-Full-Installer-Windows.zip`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest) and extract it.
2. Connect your phone via USB (keep the screen unlocked) and double-click **`Setup-LockSight.bat`**.
3. The script automatically checks for and offers to remove extra secondary profiles (`User 999 / 10 / 12 / 95 / 150`), installs LockSight with the Google Play Store installer flag (`-i com.android.vending`), activates Enterprise Device Owner **without removing User 0 accounts on most phones**, grants Auto Safe Pay permissions (`WRITE_SECURE_SETTINGS` and `GET_USAGE_STATS`), and applies background battery exemptions.
4. Revert your brand's temporary Developer toggle from Step 2 and unplug your phone.

#### Option B: On-Device Setup via Shizuku (No PC Needed)
1. **Pause Play Protect / Approve OEM App Guard (First Install Only):** When installing a sideloaded APK directly on Android, Google Play Protect or your phone's App Guard may warn you. Tap **More details -> Install anyway** (or pause Play Protect during setup, then turn it back ON afterward).
2. Download and install **`LockSight-v1.5.0-arm64-v8a.apk`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest).
3. Install **Shizuku** (Play Store or GitHub), pair it via **Wireless Debugging** from your notification shade, and tap **Start**.
4. Open **LockSight** -> Step 2 of the **Setup Wizard** -> tap **Grant Shizuku Permission**.
    - *If your phone has a leftover secondary profile (Clone Apps `User 999`, Private Space `User 10/12`, or Samsung Dual Messenger `95` / Secure Folder `150`):* tap **Clean Extra Profiles (User 999 / 10 / 12)** right inside the card.
5. Tap **Activate LockSight via Shizuku** (keep your screen unlocked for 3 seconds). LockSight grants Device Owner without removing User 0 accounts on supported phones, grants Auto Safe Pay permissions, and re-tags itself with the Google Play Store installer flag automatically.
6. **Quick OEM Battery Check:** On **OnePlus / OPPO / Realme**, open LockSight's **App Info -> Battery usage** and switch from *Smart mode* to **Allow background activity** (on Xiaomi/Vivo, enable **Autostart**). You can uninstall Shizuku after setup finishes.

> **Vivo / iQOO & Strict OEM Fallback Note:** Most brands (OnePlus, OPPO, Realme, Pixel, Nothing, Motorola, and most Samsung/Xiaomi models) activate cleanly **without removing accounts**. However, Vivo/iQOO (OriginOS/FuntouchOS) and some heavily patched regional builds block modifying `user_setup_complete` while accounts are signed in. If you see *"OEM blocked account-preserved setup"*, temporarily sign out of **all accounts on User 0** (Google + OEM account such as Vivo/Mi/Samsung + WhatsApp/work accounts) in Android **Settings -> Accounts**, re-run `Setup-LockSight.bat` or Shizuku (LockSight's Direct Binder IPC automatically bypasses Vivo's `dpm` shell block), and sign right back in once active.

#### Option C: Manual ADB Commands (Mac / Linux / Windows `platform-tools`)
```bash
# 1. Check for secondary/hidden profiles (MUST show ONLY UserInfo{0:...})
adb shell pm list users

# Common OEM extra user IDs you may see:
#   User 999      -> App Cloner / Dual Apps / MultiApp (OnePlus, OPPO, Realme, Xiaomi, Vivo, iQOO)
#   User 10 / 12  -> Private Space, Guest, or Work Profile (Android 15+, Pixel, Vivo/iQOO)
#   User 95 / 150 -> Samsung Dual Messenger (95) or Secure Folder (150)
# If any non-zero ID appears, stop & remove it (keeps primary User 0 100% safe):
#   adb shell am stop-user -f <USER_ID>
#   adb shell pm remove-user <USER_ID>
# (If the OS blocks shell removal of Private Space or Secure Folder, delete it in Android Settings
#  and do NOT reopen Private Space afterward.)

# 2. Install APK with Google Play Store installer flag (best UPI/Paytm compatibility)
adb install -i com.android.vending -r LockSight-v1.5.0-arm64-v8a.apk

# 3. Grant Enterprise Device Owner WITHOUT removing User 0 accounts (keep screen unlocked!)
adb shell 'APK=$(pm path com.locksight.guard | head -n1 | cut -d: -f2); CLASSPATH="$APK" app_process /system/bin com.locksight.guard.AdbOwnerHelper'

# --- ONLY IF Step 3 prints "OEM blocked account-preserved setup" (e.g. Vivo/iQOO) ---
# Temporarily sign out of all accounts in Android Settings -> Accounts, verify 0 accounts remain:
#   Windows CMD:  adb shell dumpsys account | findstr "Account {"
#   Mac / Linux:  adb shell dumpsys account | grep "Account {"
# (Output must be completely blank, then re-run Step 3 above and sign back into your accounts.)

# 4. Grant Hands-Free Auto Safe Pay & Self-Heal Permissions
adb shell pm grant com.locksight.guard android.permission.WRITE_SECURE_SETTINGS
adb shell cmd appops set com.locksight.guard GET_USAGE_STATS allow

# 5. Whitelist Background Battery Usage
adb shell dumpsys deviceidle whitelist +com.locksight.guard
adb shell cmd appops set com.locksight.guard RUN_IN_BACKGROUND allow
adb shell cmd appops set com.locksight.guard RUN_ANY_IN_BACKGROUND allow
adb shell am set-standby-bucket com.locksight.guard active
```

> **Normal Android Enterprise Notes (What to Expect):**
> - **Google Backup & Quick Share:** Android turns off Google Backup by default when Device Owner is activated. LockSight turns Google Backup, Automatic Restore, and Quick Share back ON automatically and displays a clean "LockSight Personal Shield" label in Quick Settings.
> - **Built-In App Cloner / Dual Apps / Secure Folder:** Because Enterprise Device Owner is active on User 0, OEMs (OnePlus, Xiaomi, Samsung, Vivo) disable their built-in `User 999` App Cloner modules at the OS level, and Work Profile cloners (like Shelter/Island) cannot create secondary profiles. **OnePlus Private Safe** continues working normally. For second accounts, use official built-in switchers like WhatsApp "Add account", WhatsApp Business, or Instagram's account switcher.

---

### Step 4: Seal Your Core Shield (8/8 Layers)
1. Open **LockSight** -> **Shield** tab -> enter your NextDNS profile ID(s) and tap **Seal & Lock NextDNS Permanently**.
2. Open **Menu -> Setup Checklist** and confirm all **8/8 core layers** are green (including Accessibility Guard and locking Full VPN on the **Vaults** tab).
3. *(Optional)* Add the **LockSight Safe Pay** and **Quick Controls** widgets to your Home Screen, and configure **Focus Mode**, **Multi-User Vault**, **Advanced OS Vault (DPC)**, and optional **ADB Lock** on the **Vaults** tab.

---

## OEM Security & Background Protection (Tamper-Proof Allowlist Lock)

Some brands run built-in security monitors that may interfere with Accessibility services until LockSight is allowlisted. **Once you add LockSight to your brand's allowlist, LockSight actively blocks anyone from removing it from that allowlist later**, sealing another major OEM bypass loophole across major Android skins:

- **OnePlus / OPPO / Realme (Phone Manager):** If you see *"Unauthorised device control blocked — LockSight"*, tap the notification -> **Allowlist** and add **LockSight** (and set *App Info -> Battery usage -> Allow background activity*). Once allowlisted, LockSight blocks removing itself from Phone Manager's exceptions.
- **Xiaomi / POCO / Redmi (Security App):** Enable **Autostart** and **No restrictions** for LockSight and lock it in Recent Apps. LockSight guards against disabling its Autostart/Protected App entry.
- **Vivo / iQOO (iManager):** Enable **Autostart** and **Allow high background power consumption**. LockSight guards against revoking background permissions in iManager.
- **Samsung (Device Care):** Add LockSight to **Battery -> Background usage limits -> Never auto sleeping apps**. LockSight guards against removing itself from the Never Auto Sleeping list.
- **Huawei / Honor (System Manager):** Enable manual launch / protected background management.

---

## Using UPI & Banking Apps (Paytm, PhonePe, BHIM, CRED, GPay)

- **Paytm & Most UPI / Bank Apps:** Because LockSight installs with the Play Store installer flag (`-i com.android.vending`), Paytm works normally even with Accessibility ON.
- **Auto Safe Pay & 6-App Home Widget:** Select your banking and UPI apps (PhonePe, BHIM, CRED, FedMobile, HDFC, SBI, ICICI, etc.) under **Vaults -> Auto Safe Pay** and add the **LockSight Safe Pay** widget to your Home Screen. LockSight pauses Accessibility automatically while they are open, blocks floating-window / PiP abuse, and restores protection immediately when you exit.
- **Google Pay (GPay India) Compatibility Note:** Since mid-November 2026, Google Pay India enforces an internal Accessibility allowlist that flags even Play Store-approved focus apps as *"unverified"* and caches a safety lock (*"Payments blocked for safety"*) that requires turning Accessibility off and **restarting the phone** to clear. Because LockSight keeps Accessibility active to protect your screen, we recommend using **Paytm, PhonePe, BHIM, CRED, or your bank's official UPI app** for seamless everyday UPI payments alongside LockSight.

---

## Updating & Uninstalling (Zero Factory Reset Required)

- **Updating (Recommended via USB):** Download **`LockSight-v1.5.0-Updater-Windows.zip`** and run **`Update-LockSight.bat`** (keeps the Play Store flag and syncs new permissions with zero data loss).
- **Direct On-Phone Update:** Open **Menu -> About -> Check Updates** to view the clean What's New dialog and download the latest signed APK right over your existing install.
- **Uninstalling Cleanly (Built-In, No PC or Factory Reset Needed):** Signed Android release builds do not allow `adb shell dpm remove-active-admin`. Instead, open **Vaults -> Remove Device Owner & Uninstall**, start your network-time verified **24h / 48h / 72h** countdown, and confirm during Daylight (7 AM - 6 PM). LockSight automatically clears every OS lock, resets Private DNS to automatic, restores all apps, and releases Device Owner so you can uninstall it normally.

---

## Support the Project

LockSight is 100% free, ad-free, and open-source. If it helped you take back your focus, you can support ongoing development:

- **International Supporters (Card / PayPal):** [Support on Ko-fi](https://ko-fi.com/techieirfu)
- **Indian Supporters (UPI, 0% Fee):** `md-irfu@ptyes` *(or scan QR below)*

<details>
<summary><strong>Click to reveal UPI QR Code (India, 0% Fee)</strong></summary>
<br>
<p align="center">
  <img src="screenshots/upi-qr.png" width="200" alt="UPI QR Code - md-irfu@ptyes" /><br>
  <sub>Scan with any UPI app (GPay, PhonePe, Paytm, BHIM) • UPI ID: <code>md-irfu@ptyes</code></sub>
</p>
</details>

---

## Feedback, Credits & License

- **Found a bug or want to help translate?** Open an issue on [GitHub Issues](https://github.com/Techie-irfu/LockSight/issues) or email `locksight.dev@gmail.com`.
- **Credits & Notices:** Built by **Mohammed Irfan (@Techie-irfu)**. On-device vision powered by [NudeNet v3 (`320n.onnx`)](https://github.com/notAI-tech/NudeNet) (AGPL-3.0) and [Microsoft ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT). Optional on-device setup powered by [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (Apache-2.0). See [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md).
- **License:** Licensed under **GNU AGPL-3.0** (see [LICENSE](./LICENSE)).