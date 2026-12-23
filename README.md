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

Most Android blockers look strong on paper, until a real urge hits at 2 AM and you know your way around Android settings.

- Standard blockers rely on basic **Device Admin**, which Android lets you deactivate in ten seconds with a simple captcha.
- Local VPN blockers chew through battery, heat up your phone, and ruin gaming ping.
- Free DNS providers either break YouTube comments and download links or silently stop working mid-month after 300,000 queries.
- Strict lockdown apps break UPI payments, banking apps, and everyday tools until you give up and uninstall them.

**LockSight** takes a different approach. It closes technical loopholes at the Android Enterprise Device Owner level while keeping your phone fast and normal for gaming, UPI payments, banking, YouTube comments, and daily work.

---

## How LockSight Compares

| Daily Challenge / Bypass | Typical Blocker Apps | LockSight v1.4.0 |
| :--- | :--- | :--- |
| **Turning off Private DNS** | Cannot lock Android's DNS menu | Enterprise Device Owner permanently locks Private DNS |
| **Uninstalling at 2 AM** | Bypassed via Device Admin captcha | Uninstall and Force-Stop locked by Android OS; clock-safe **24h / 48h / 72h** Daytime removal cooldown |
| **Setup Hassle** | Factory reset or removing all accounts | **No-Account-Removal activation** via 1-click Windows script or on-device **Shizuku** |
| **Gaming Ping & Battery** | 24/7 local VPN adds lag and heat | Native Android Private DNS (**0ms ping impact**, 0% idle battery) |
| **NextDNS 300k Free Limit** | Filtering stops mid-month | Automatic **15-Day Dual-Account Rotation** (600,000 free queries/month) |
| **Strict UPI & Banking Apps** | Breaks GPay / Paytm or forces uninstall | **Auto Safe Pay** (pauses Accessibility while banking apps are open, restores instantly on exit) + **GPay Clean Launch** |
| **Offline Videos & Telegram** | DNS cannot see local files or encrypted chats | **Aegis Neural Core** (offline 16 KB-aligned NudeNet v3 ONNX AI) + private-window guard + escalating timed app pause |
| **Ad-Shorteners & ISP Blocks** | Forces permanent DNS unlock or 3rd-party VPN | **Ad-Wall Bypass** (10m / 30m / 1h) + **Always-On DPI Splitter** (never unlocks 3rd-party VPNs) |
| **Distraction & Doomscrolling** | Requires a separate app | Built-in **Focus Mode** (YouTube Shorts & Instagram Reels blocker + **Ironclad Focus Lock**) |

---

## Key Features

- **Modern Material 3 Design (4 Clean Tabs):** Organized across **Home**, **Shield**, **Vaults**, and **Zen**, with a guided first-launch Setup Wizard, rotation-safe state, and **10 built-in languages** (English, Hindi, Tamil, Arabic RTL, Urdu RTL, Spanish, Portuguese, Indonesian, French, and German).
- **Aegis Neural Core (100% Offline ONNX AI):** Runs NudeNet v3 (`320n.onnx`) entirely on-device with static-frame skipping (0% idle CPU), aspect-preserving Landscape dual-crop, multi-cue anatomical fusion, and separate exclusions for safe Games and Banking apps.
- **Whole-Word Guard, Safe Whitelist & Browser URLBlocklist:** Blocks explicit searches and mixed-content domains without false-triggering academic or medical terms, pushes 100+ native rules directly into Chrome, Edge, and Brave, and disables Incognito mode so private tabs cannot blind Aegis AI.
- **Escalating Timed App Cooldown & Watchdog Alerts:** Repeated explicit detections inside an app trigger an escalating pause (5m, 15m, then 30m). If an OEM battery killer ever stops Accessibility outside Safe Pay, LockSight sends an instant alert and self-heals automatically.
- **Auto Safe Pay & GPay Clean Launch:** Automatically pauses Accessibility while your selected UPI/banking apps are open (and snaps right back ON the instant you exit or open split-screen), with zero app suspension needed. Includes 1-tap Clean Launch to reset stale GPay popups without wiping login data.
- **Focus Mode, Ironclad Lock & Advanced OS Vault:** Block YouTube Shorts and Instagram Reels, pause distracting apps on demand, lock Date & Time, Safe Mode boot, or Factory Reset from Settings, and guard Full VPN, Creative Editors VPN, Multi-User/System Cloner, and optional ADB behind Daylight timers (7 AM - 6 PM).
- **Zen Sanctuary, Focus Arcade & Multi-Faith Discipline:** Fullscreen urge lockout with 4 offline nature soundscapes (Forest Birds, Gentle Rain, Ocean Waves, Mountain Wind), guided 4-4-4 breathing, 5 offline focus games (**2048, Snake, Neon Bricks, Memory Pulse, Flappy Pulse**), clean-streak tracking, and personalized daily reflections (Islamic, Hindu, Christian, Universal, or Minimal).
- **3 One-Tap Quick Settings Tiles:** Control **Safe Pay**, **Ad-Wall 15m**, and **DPI Splitter** straight from your notification shade.

---

## Installation & Setup Guide

> **Requirements:** Android 11.0 (API 30) or higher. Choose **Option A (Windows/Mac/Linux PC)** or **Option B (On-Device via Shizuku, No PC)**. You do **not** need to remove your Google, WhatsApp, or OEM accounts.

### Step 1: Set Up NextDNS (Before Sealing)
1. Create an account at [nextdns.io](https://nextdns.io).
    - **Strict solo lockout (Recommended):** Sign up with a temporary email (such as `temp-mail.org`).
    - **Single Pro vs. Free Dual Mode:** NextDNS Free gives **300,000 queries/month**.
        - *NextDNS Pro ($1.99/mo or $19.90/yr):* Unlimited queries on 1 account. If you plan to burn your login credentials, **cancel auto-renewal right after paying** (in NextDNS Billing or your card/PayPal/UPI Autopay settings) before burning the account so your paid period stays active without future renewals.
        - *100% Free Dual Mode:* Create 2 free NextDNS accounts. LockSight automatically rotates every 15 days for **600,000 free queries/month**.
2. Configure your **Main Profile** (tuned for clean adult-content blocking without breaking normal sites):
    - **Parental Control (Mandatory):** Add **Porn** under Categories, turn **Force SafeSearch** ON, turn **Block Bypass Methods** ON, and keep **YouTube Restricted Mode** OFF (keeps YouTube comments working).
    - **Security:** Turn **Cryptocurrency Mining** ON. Keep **AI-Driven Threat Detection**, **Newly Registered Domains**, **Dynamic DNS**, and **Threat Intelligence Feeds** OFF unless you want stricter filtering (they can false-block normal sites after your login is burned).
    - **Privacy:** Keep **NextDNS Ads & Trackers Blocklist** ON and turn **Allow Tracking Links** ON (prevents broken shopping links).
    - **Settings:** Turn **Block CSAM** ON, **Anonymized EDNS Client Subnet** ON, and **Cache Boost** ON (lowest gaming ping and cuts monthly query usage nearly in half).
3. **Create Your Ad-Bypass Profile:** At the bottom of NextDNS **Settings**, click **Duplicate**, and remove only **NextDNS Ads & Trackers Blocklist** under **Privacy** (keep Porn and Bypass blocking 100% ON). Copy both 6-character profile IDs.
4. *(Optional Free Dual Mode)* Repeat Steps 1 to 3 for **Account 2** (active Days 16 to 30).
5. **Burn the Login:** Once your profile IDs are noted down, change the NextDNS password to random characters, log out, and close the temp email tab.

---

### Step 2: Quick Pre-Check (Secondary Users & OEM Toggles)
1. **No Account Removal Needed:** Keep your Google, WhatsApp, and OEM accounts signed in on User 0.
2. **Delete Any Clone / Dual Apps or Guest Users Once:** Android strictly requires only 1 active user (`User 0`) during Device Owner activation. Back up any cloned WhatsApp chats and delete Dual/Clone Apps or Guest users first. *(If a hidden OnePlus/ColorOS `User 999` container lingers, remove it with `adb shell pm remove-user 999`.)*
3. **Enable Developer Options & Brand Toggle:** Tap **Build Number / OS Version** 7 times in **About Device**, turn ON **USB Debugging**, and flip your brand's security toggle temporarily:
    - **OnePlus / Oppo / Realme (ColorOS 16.1+ / 17+):** Turn ON **Disable system optimization** at the bottom of Developer Options *(older ColorOS 11-15: turn ON **Disable permission monitoring**)*.
    - **Xiaomi / POCO / Redmi (HyperOS / MIUI):** Turn ON **Install via USB** and **USB debugging (Security settings)**.
    - **Vivo / iQOO (Funtouch / OriginOS):** Turn ON **USB debugging** (and **USB debugging (Security settings)** if listed).
    - **Samsung (One UI):** Temporarily turn OFF **Settings -> Security and privacy -> Auto Blocker**.

---

### Step 3: Install & Activate LockSight

#### Option A: 1-Click Windows PC Installer (Recommended)
1. Download **`LockSight-v1.4.0-Full-Installer-Windows.zip`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest) and extract it.
2. Connect your phone via USB (keep the screen unlocked) and double-click **`Setup-LockSight.bat`**.
3. The script automatically installs LockSight with the Google Play Store installer flag (`-i com.android.vending`), activates Enterprise Device Owner **without removing your accounts**, grants Auto Safe Pay permissions (`WRITE_SECURE_SETTINGS` and `GET_USAGE_STATS`), and applies background battery exemptions.
4. Revert your brand's temporary Developer toggle from Step 2 and unplug your phone.

#### Option B: On-Device Setup via Shizuku (No PC Needed)
1. **Pause Play Protect / Approve OEM App Guard (First Install Only):** When installing a sideloaded APK directly on Android, Google Play Protect or your brand's App Guard (like OnePlus/OPPO/Realme) may show a warning popup. Tap **More details -> Install anyway** (or temporarily pause Play Protect scanning during setup, then turn it back ON afterward).
2. Download and install **`LockSight-v1.4.0-arm64-v8a.apk`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest).
3. Install **Shizuku** (Play Store or GitHub), pair it via **Wireless Debugging** from your notification shade, and tap **Start**.
4. Open **LockSight** -> Step 2 of the **Setup Wizard** -> tap **Grant Shizuku Permission** -> tap **Activate LockSight via Shizuku** (keep the screen unlocked for 3 seconds).
5. LockSight activates Device Owner without removing your User 0 accounts, grants Auto Safe Pay permissions (`WRITE_SECURE_SETTINGS` and `GET_USAGE_STATS`), and re-tags itself with the Google Play Store installer flag (`-i com.android.vending`).
6. **Quick OEM Battery Check:** Shizuku automatically adds LockSight to Android's Doze whitelist, so Step 4 shows Done. On **OnePlus / OPPO / Realme**, also open LockSight's **App Info -> Battery usage** and switch from *Smart mode* to **Allow background activity** (on Xiaomi/Vivo, enable **Autostart**). You can uninstall Shizuku after setup is complete.

> **Normal Android Enterprise Notes (What to Expect):**
> - **Google Backup & Quick Share:** Android turns off Google Backup by default when Device Owner is activated. LockSight turns Google Backup, Automatic Restore, and Quick Share back ON automatically and displays a clean "LockSight Personal Shield" label in Quick Settings.
> - **Built-In App Cloner / Dual Apps / Secure Folder:** Because Enterprise Device Owner is active, OEMs (OnePlus, Xiaomi, Samsung, Vivo) disable their built-in `User 999` App Cloner modules at the OS level. This is an Android system limitation shared by all Device Owner apps. **OnePlus Private Safe** continues working normally. For second accounts, use official built-in switchers like WhatsApp "Add account", WhatsApp Business, or Instagram's account switcher.

---

### Step 4: Seal Your Core Shield (8/8 Layers)
1. Open **LockSight** -> **Shield** tab -> enter your NextDNS profile ID(s) and tap **Seal & Lock NextDNS Permanently**.
2. Open **Menu -> Setup Checklist** and confirm all **8/8 core layers** are green (including Accessibility Guard and locking Full VPN on the **Vaults** tab).
3. *(Optional)* On the **Vaults** tab, configure **Auto Safe Pay**, **Focus Mode**, **Multi-User Vault**, **ADB Lock**, and your preferred **24h / 48h / 72h** Device Owner removal cooldown.

---

## Using UPI & Banking Apps (GPay, Paytm, PhonePe)

- **Paytm & Most UPI Apps:** Because LockSight installs with the Play Store installer flag, Paytm works normally even with Accessibility ON.
- **Auto Safe Pay (Hands-Free):** On the **Vaults** tab, enable **Automatic Safe Pay** and select your banking/UPI apps. LockSight pauses Accessibility while your payment app is open and flips it right back ON the instant you exit, press Home, or open split-screen.
- **Google Pay (GPay) Clean Launch:** If GPay ever caches an Accessibility warning in memory, tap **Clean Launch GPay** on the **Vaults** tab. LockSight pauses Accessibility first, cleanly resets GPay's stale background process without losing any data, and launches GPay ready to pay.

---

## Updating & Uninstalling (No Factory Reset Required)

- **Updating (Recommended via USB):** Download **`LockSight-v1.4.0-Updater-Windows.zip`** and run **`Update-LockSight.bat`** (keeps the Play Store flag and syncs new permissions with zero data loss).
- **Direct On-Phone Update:** Open **Menu -> About -> Check Updates** to view the clean What's New dialog and download the latest signed APK right over your existing install.
- **Uninstalling Cleanly (Built-In, No PC or Factory Reset Needed):** Signed Android release builds do not allow `adb shell dpm remove-active-admin`. Instead, open **Vaults -> Remove Device Owner & Uninstall**, start your clock-safe **24h / 48h / 72h** removal countdown, and confirm during Daylight (7 AM - 6 PM). LockSight automatically clears all OS locks, resets Private DNS to automatic, restores all apps, and releases Device Owner so you can uninstall it normally.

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
- **Credits:** Built by **Mohammed Irfan (@Techie-irfu)**. On-device vision powered by [NudeNet v3 (`320n.onnx`)](https://github.com/notAI-tech/NudeNet) (AGPL-3.0) and [Microsoft ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT). Optional on-device setup powered by [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (Apache-2.0).
- **License:** Licensed under **GNU AGPL-3.0** (see [LICENSE](./LICENSE)).