# LockSight

A free, open-source Android content shield built for people who are tired of bypassing their own blockers at 2 AM.

[![Latest Release](https://img.shields.io/github/v/release/Techie-irfu/LockSight?style=flat-square&color=38BDF8)](https://github.com/Techie-irfu/LockSight/releases/latest)
[![Android 11+](https://img.shields.io/badge/Android-11%2B%20(API%2030%2B)-10B981?style=flat-square)](https://github.com/Techie-irfu/LockSight/releases)
[![License: AGPL v3](https://img.shields.io/badge/License-AGPL--3.0-F59E0B?style=flat-square)](./LICENSE)
[![Support on Ko-fi](https://img.shields.io/badge/Support-Ko--fi-FF5E5B?style=flat-square&logo=ko-fi)](https://ko-fi.com/techieirfu)
[![Add to Obtainium](https://img.shields.io/badge/Add_to-Obtainium-8B5CF6?style=flat-square&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.locksight.guard%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FTechie-irfu%2FLockSight%22%2C%22author%22%3A%22Techie-irfu%22%2C%22name%22%3A%22LockSight%22%7D)

---

## Screenshots

<p align="center">
  <img src="screenshots/shield.jpg?v=2" width="19%" alt="Shield Dashboard" />
  <img src="screenshots/zen.jpg?v=2" width="19%" alt="Zen & Streak" />
  <img src="screenshots/reminders.jpg?v=2" width="19%" alt="Daily Reminders" />
  <img src="screenshots/features.jpg?v=2" width="19%" alt="Features & Tiles" />
  <img src="screenshots/faith.jpg?v=2" width="19%" alt="Faith Personalization" />
</p>

---

## Why I Built LockSight

I spent over a year testing almost every blocker available on Android — Bulldog, BlockerX, Lock Me Out, Stay Focused, CleanBrowsing, Control D, and NextDNS. Every single one failed the same real-world test: if you actually know how Android works, you can disable them in 10 seconds when an urge hits.

- Ordinary blockers rely on **Device Admin**, which Android lets you deactivate with a simple captcha.
- VPN-based blockers drain battery and spike gaming ping.
- Free DNS providers either break everyday apps (YouTube comments, ad-gated downloads) or hit a 300,000-query cap and silently turn off mid-month.
- Locking down your entire Settings app or Play Store turns your phone into a brick.

**LockSight** seals every technical bypass route at the Android OS level while keeping your phone 100% normal for gaming, banking, YouTube comments, OS updates, and daily life — completely free, with zero ads and zero cloud tracking.

---

## How LockSight Compares

| Bypass / Everyday Pain Point | Typical Play Store Blockers | LockSight |
| :--- | :--- | :--- |
| **Turning off Private DNS** | Cannot lock Android's DNS menu | Uses **Enterprise Device Owner** to permanently gray out Private DNS |
| **Uninstalling / Force Stopping** | Bypassed via Device Admin captcha | Uninstall & Force Stop grayed out by Android OS |
| **Gaming Ping & Battery Drain** | 24/7 local VPN adds ping & heat | Native Android Private DNS (**0ms ping impact**, 0% idle battery) |
| **NextDNS 300k Free Monthly Limit** | Filtering stops mid-month | **15-Day Dual-Account Auto-Rotation** (600,000 free queries/month) |
| **Ad-Shorteners Blocking Downloads** | Forces permanent DNS unlock | **10m / 30m / 1h Ad-Wall Bypass** + Quick Settings tile (adult sites stay 100% blocked) |
| **ISP Domain Throttling** | Requires third-party VPN | Built-in **Local DPI Packet Fragmentation** + Quick Settings tile |
| **Video Editors Needing a VPN (CapCut)** | Leaving VPN open exposes browsers | **Creative Apps VPN Mode** unlocks editors while suspending browsers & Play Store installs |
| **Offline Videos, Telegram & Browsers** | DNS cannot see local files or encrypted apps | **Aegis Neural Core** — offline 16 KB-aligned NudeNet v3 (`320n.onnx`) with 0.02ms static-frame skipping |
| **Strict UPI & Banking Apps** | Breaks payments or forces uninstall | **Safe Payment Mode** (5-min auto-restore + 5-min anti-abuse cooldown) + **Domain & Keyword Shield** |
| **Local Wireless ADB (`LADB`/`Termux`)** | Anyone can remove admin on-device | Separate **ADB Lock** behind a **6h/12h Daylight-only (7 AM – 6 PM)** timer |

---

## Core Features

- **3 One-Tap Quick Settings Tiles:** Control **Ad-Wall 15m**, **DPI Splitter**, and **Safe Pay** directly from your notification shade without opening the app.
- **Aegis Neural Core (3 Sensitivity Levels):** 100% offline anatomical vision guard running on Microsoft ONNX Runtime (`320n.onnx`). Includes face-overlap rejection, zero-CPU idle sleep, and separate exclusion lists for **Games/Emulators** and **Banking/KYC/Document apps**.
- **Universal Search & Mixed-Domain Guard:** Blocks explicit searches and mixed-content torrent sites across browsers and social apps while exempting AI chats (Gemini, ChatGPT, Claude), Notes, and WhatsApp.
- **Unified Domain & Keyword Shield (102+ Built-In Rules):** Uses Enterprise Device Owner policies to block mixed-content adult hosts, explicit `/xxx` paths, and adult search queries natively inside Chrome, Edge, and Brave—even while Accessibility is paused during Safe Payment Mode—and lets you permanently add rotated domains and search keywords inside LockSight without needing your burned NextDNS account.
- **Zen Sanctuary Mode & Clean Streak:** Full-screen urge lockout with 4 offline nature soundscapes (Forest Birds, Gentle Rain, Ocean Waves, Mountain Wind, 4-4-4 box breathing, and 2 focus arcade games (Neon Brick Breaker & Neural Pulse Memory.
- **Multi-Faith Personalization:** Tailor daily reflections and accountability checklists to **Islamic**, **Hindu**, **Christian**, **Universal (Neuroscience/Stoicism)**, or **Minimal** mode.
- **Zero-Backend In-App Updater:** Checks GitHub Releases directly from `Menu -> About`.
- **Optional Multi-User & System Cloner Vault:** Blocks secondary hidden OS spaces (Multiple Users, Guest Mode, OnePlus/ColorOS System Cloner, Work Profiles, and Android 15+ Private Space) behind a 6h/12h Daylight-only countdown with 1-hour auto-relock, while keeping regular Dual Apps (like Dual WhatsApp) and File Private Safe 100% usable.

---

## Complete Installation & Setup Guide

> **Requirements:** Android 11.0 (API 30) or higher, and a Windows/Mac/Linux PC with USB cable for the one-time 2-minute Device Owner activation.

### Step 1: Set Up NextDNS (Before Sealing)
1. Create an account at [nextdns.io](https://nextdns.io).
   - **For a strict solo lockout (Recommended):** Sign up with a disposable email (such as `temp-mail.org`).
   - **Query Limit Options (Single Pro vs. Free Dual Mode):** NextDNS Free includes **300,000 queries/month**.
     - *If you can afford NextDNS Pro ($1.99/mo or $19.90/yr):* Upgrade on **1 account** for unlimited queries—no rotation needed. **Auto-Renewal Cancel Trick:** If you plan to burn your NextDNS login credentials after setup, **cancel auto-renewal right after paying** (in NextDNS Billing or your card/PayPal/UPI Autopay settings) *before* burning the account. Your paid month or year stays 100% active without silently auto-charging you later!
     - *If you want 100% Free:* Use LockSight's **Dual Mode** with **2 free NextDNS accounts** (LockSight rotates automatically every 15 days for **600,000 free queries/month**).
2. Configure your **Main Profile** *(tuned strictly for adult-content blocking so normal websites, blogs, and streaming sites never get false-blocked after you burn your login)*:
   - **Parental Control (Mandatory):** Add **Porn** under Categories, turn **Force SafeSearch** ON, turn **Block Bypass Methods** ON, and keep **YouTube Restricted Mode** OFF (so YouTube comments keep working).
   - **Security:** Keep **Cryptocurrency Mining** ON and **Keep `AI-Driven Threat Detection`, `Newly Registered Domains`, `Dynamic DNS`, and `Threat Intelligence Feeds` OFF** unless you explicitly want stricter security filtering—they frequently false-block normal/streaming sites even when allowlisted.
   - **Privacy:** Keep **NextDNS Ads & Trackers Blocklist** ON and turn **Allow Tracking Links** ON (prevents broken shopping links).
   - **Settings:** Turn **Block CSAM** ON, **Anonymized EDNS Client Subnet** ON and **Cache Boost** ON (lowest gaming ping + cuts monthly query usage nearly in half).
3. **Create Your Ad-Bypass Profile:** Scroll to the bottom of NextDNS **Settings**, click **Duplicate**, and remove *only* the *NextDNS Ads & Trackers Blocklist* under the Privacy tab on the duplicate profile (keep Pornography & Bypass blocking 100% ON). Copy both 6-character profile IDs.
4. *(Optional — Free Dual Mode)*: Repeat Steps 1–3 with a second free NextDNS account for **Account 2** (active Days 16–30).
5. **Burn the Account Credentials:** Once your profile IDs are written down (and any Pro auto-renewal is cancelled if you don't want recurring billing), change your NextDNS password to random gibberish, log out, and close the temporary email tab so you cannot weaken your filter later.

---

### Step 2: Back Up Apps & Cloned Apps
Granting Enterprise Device Owner requires temporarily removing all accounts and secondary user profiles from your phone for about 60 seconds.

- **Back up your chats:** Back up **WhatsApp / Telegram** chats (including any cloned WhatsApp accounts) to cloud or local storage before starting.
- **Delete Dual / Clone Apps & Extra Profiles:** Disable or delete all **Dual / Clone Apps** (OnePlus/ColorOS App Cloner, Xiaomi Dual Apps, Samsung Dual Messenger) and any extra Guest or Work profiles. Otherwise, Android will block the Device Owner command with an *"already several users on the device"* error. *(Your primary photos, downloads, and installed apps are not touched.)*

---

### Step 3: Remove Accounts & Enable Brand Developer Options
1. Go to **Settings -> Passwords & accounts** (or **Users & accounts**) and temporarily remove every Google, WhatsApp, Work, and OEM account (such as OnePlus, Xiaomi, or Samsung accounts).
2. Enable **Developer Options** (tap **Build Number / OS Version** 7 times in **About Device**) and turn **ON** **USB Debugging**.
3. **Brand-Specific Required Toggles (Required for `WRITE_SECURE_SETTINGS`):**
   - **OnePlus / Oppo / Realme (OxygenOS 16.1+ / ColorOS 16.1 / 17+ / Realme UI 7+):** Scroll to the bottom of Developer Options and turn **ON** **Disable system optimization**. *(If hidden on a non-English phone, temporarily switch phone language to English, flip it ON, then switch back.)*
   - **OnePlus / Oppo / Realme (Older OxygenOS 11–15 / ColorOS 11–15):** Turn **ON** **Disable permission monitoring**.
   - **Xiaomi / POCO / Redmi (HyperOS / MIUI):** Turn **ON** **Install via USB** AND **USB debugging (Security settings)**. *(If `pm grant` still fails, turn **OFF** **Turn on system optimization** / **Turn on MIUI optimization** at the bottom of Developer Options.)*
   - **Vivo / iQOO (Funtouch / OriginOS):** Turn **ON** **USB debugging** (and **USB debugging (Security settings)** if listed).
   - **Samsung (One UI):** Go to **Settings -> Security and privacy -> Auto Blocker** and turn it **OFF** temporarily during USB setup.

#### Troubleshooting: "Not allowed to set the device owner" / Hidden Clone App Accounts

Android hides accounts created inside **App Cloner / Dual Apps** from your main **Settings -> Accounts** screen, and some OEMs (especially OnePlus/ColorOS) keep a hidden `User 999` (`MultiApp`) container alive in the background even after you disable cloned apps.

If Device Owner activation fails—or you want to verify your phone is clean before running the installer—plug your phone into your PC (or open Termux) and check your active accounts and users:

```bash
# 1. Check for any remaining hidden accounts (must return blank)
adb shell dumpsys account | findstr "Account {"
# (On Mac/Linux/Termux, use grep instead of findstr: adb shell dumpsys account | grep "Account {")

# 2. Check for hidden Clone App / secondary users (must show ONLY UserInfo{0:...})
adb shell pm list users
```

- **If `pm list users` shows `UserInfo{999:MultiApp:...}` (or another extra user ID):** Remove the hidden clone container via ADB *(make sure you already backed up your cloned app chats first, as this wipes data inside cloned apps while keeping your main `User 0` apps safe)*:
  ```bash
  adb shell pm remove-user 999
  ```
- Re-run `adb shell pm list users` and `adb shell dumpsys account | findstr "Account {"` to confirm only `User 0` remains and zero accounts are listed, then run the LockSight installer.
- **If `dumpsys account` still lists stubborn app accounts (such as Instagram, Threads, Opera, Zepto, or WhatsApp)** even after logging out or clearing app data: Android keeps those entries registered in its system AccountManager while the app is installed. Simply **temporarily uninstall those specific apps** (back up WhatsApp chats first), verify `adb shell dumpsys account | findstr "Account {"` returns blank, run the LockSight installer, and reinstall them from the Play Store right after.

---

### Step 4: Install & Activate LockSight

#### Option A: Full One-Click Windows Installer ZIP — **HIGHLY RECOMMENDED**
Download **`LockSight-vX.X.X-Full-Installer-Windows.zip`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest), extract it, plug in your phone via USB, and double-click **`Setup-LockSight.bat`**.

**Why Option A is strongly recommended over installing the raw APK:**
1. **No need to pause Google Play Protect** during installation.
2. **Bypasses Android's grayed-out "Allow restricted settings" hunt** in Accessibility automatically.
3. **Automatically whitelists Background Battery Usage** so OEM battery killers don't stop LockSight.
4. **Best UPI & Banking App Compatibility:** Installs LockSight with the Play Store installer flag (`-i com.android.vending`), allowing apps like Paytm to work seamlessly even with Accessibility ON!

> **Watch your phone screen during `[2/6] Installing LockSight`:** On **OnePlus, Oppo, Realme, Vivo, iQOO, and Xiaomi**, a pop-up will appear on your phone asking to confirm the USB installation — tap **Continue / Install** so the script completes.

#### Option B: Activator-Only ZIP (If You Already Installed `LockSight-vX.X.X-arm64-v8a.apk`)
Download **`LockSight-vX.X.X-ADB-Activator-Only.zip`**, extract it, connect via USB, and double-click **`Activate-LockSight.bat`**.
*(Note: If you installed the raw APK on your phone, tap LockSight once in Accessibility while grayed out, then open **App Info -> `⋮` -> Allow restricted settings** to enable Accessibility.)*

#### Option C: Manual ADB Commands (Mac / Linux / `platform-tools` Users)
```bash
# 1. Install APK with Play Store installer flag (replace vX.X.X with your downloaded version number)
adb install -i com.android.vending -r LockSight-vX.X.X-arm64-v8a.apk

# 2. Grant Enterprise Device Owner
adb shell dpm set-device-owner com.locksight.guard/.AdminReceiver

# 3. Grant Hands-Free Auto-Restore Permission (for Safe Payment Mode & Self-Heal)
adb shell pm grant com.locksight.guard android.permission.WRITE_SECURE_SETTINGS

# 4. Whitelist Background Battery Usage
adb shell dumpsys deviceidle whitelist +com.locksight.guard
adb shell cmd appops set com.locksight.guard RUN_IN_BACKGROUND allow
adb shell cmd appops set com.locksight.guard RUN_ANY_IN_BACKGROUND allow
adb shell am set-standby-bucket com.locksight.guard active
```

Once finished, you can revert your brand-specific Developer Options toggles from Step 3 (e.g., turn "Disable system optimization" back OFF or Samsung "Auto Blocker" back ON — permissions stay saved), **unplug your phone, and sign back into all your accounts.**

#### Option D: No-PC Setup Directly on Android (Using Termux + Wireless Debugging)
No Windows/Mac/Linux PC? You can complete the full installation directly on your Android 11+ phone over Wi-Fi:
1. Download **`LockSight-vX.X.X-No-PC-Setup-Termux.zip`** from [Releases](https://github.com/Techie-irfu/LockSight/releases/latest), and extract `setup-locksight-termux.sh` into your phone's main **`Download`** folder.
2. Install **Termux** from Google Play Store, [GitHub Releases](https://github.com/termux/termux-app/releases) or F-Droid.
3. Connect to Wi-Fi, complete Steps 2–3 above (remove accounts/Clone Apps & enable OEM Developer toggles), and turn ON **Wireless Debugging**.
4. Open **Termux** and **Wireless Debugging** in **Split Screen**, and run this inside Termux:
```bash
cp /sdcard/Download/setup-locksight-termux.sh ~ && sed -i 's/\r$//' ~/setup-locksight-termux.sh && chmod +x ~/setup-locksight-termux.sh && ~/setup-locksight-termux.sh
```
5. **Important Security Step:** After signing back into your accounts and locking ADB inside LockSight, **uninstall Termux** so local wireless ADB cannot be used as a bypass later.

> **What to Expect After Device Owner Setup (Normal Android Behavior):**
> - **"Sign in with your work account" (First Google Login Only):** When adding your first Google account back after setup, Android shows a "Work email" screen because Enterprise Device Owner is active. Just type your normal personal `@gmail.com`. Your Gmail, Play Store, Photos, and YouTube work normally as personal accounts, and any 2nd or 3rd Google account uses the standard login screen. LockSight has no cloud servers and never sees your data.
> - **Google Backup & Quick Share:** Android turns off Google Backup by default when Device Owner is activated. LockSight turns Google Backup (`setBackupServiceEnabled`) and Quick Share back on automatically on launch, and sets a clean "LockSight Personal Shield" label in your notification shade.
> - **One-Time Home Screen Layout Reset (OnePlus / ColorOS):** On the first reboot after Device Owner activation, some OnePlus phones switch once to Drawer Mode. Switching back to Standard Mode restores your exact icon layout permanently.
> - **Built-In App Cloner / Dual Apps / Secure Folder Limitation:** Because Android Enterprise Device Owner is active, OEMs (OnePlus/OPPO/Realme App Cloner, Xiaomi/POCO Dual Apps, Samsung Dual Messenger & Secure Folder, Vivo/iQOO App Clone) automatically disable their built-in `User 999` app cloning modules at the OS level. This is a strict Android limitation shared by every Device Owner app (like Andoff and Ice Box) and cannot be unlocked by app code. **OnePlus Private Safe** continues working normally. For second accounts, use official built-in switchers like WhatsApp's "Add account" option, WhatsApp Business, or Instagram's account switcher.

---

### Step 5: Seal DNS, Lock VPN & Lock ADB (Zero Loopholes)
1. Open **LockSight**, choose your **Faith Personalization**, and enter your NextDNS Account 1 (and optional Account 2) IDs.
2. Tap **SEAL & LOCK NEXTDNS PERMANENTLY** (locks Private DNS & Uninstall protection).
3. Open top-right **Menu -> Setup Checklist** and verify Steps 1–8 are green, including:
   - Turning **LockSight ON** in Accessibility.
   - Tapping **Lock VPN Now** (Step 7) so third-party VPNs cannot bypass NextDNS.
4. **Final Step:** Once everything is verified and working smoothly, tap **Lock ADB Now** (Step 9) to seal USB & Wireless ADB behind the 6h/12h Daylight-only timer.

---

## OEM Security & Background Protection (Important!)

Some phone brands include built-in security monitors that may block Accessibility actions until allowlisted:

- **OnePlus / Oppo / Realme (Phone Manager):** If you see *"Unauthorised device control blocked — LockSight"*, tap the notification -> **Allowlist** and add **LockSight** (or turn off *Phone Manager -> Viruses & risks -> Block suspicious app activities*).
- **Xiaomi / POCO / Redmi (Security App):** Enable **Autostart** for LockSight and lock LockSight in your Recent Apps view.
- **Vivo / iQOO (iManager):** Enable **Autostart** and **Allow high background power consumption** for LockSight.
- **Samsung (Device Care):** Add LockSight to **Battery -> Background usage limits -> Never auto sleeping apps**.

---

## Using UPI & Banking Apps (Don't Panic!)

Strict Indian UPI and banking apps monitor Accessibility Services for anti-fraud protection:
- If you installed via **Option A (`Setup-LockSight.bat`)**, apps like **Paytm** work normally even with Accessibility ON!
- For ultra-strict apps like **Google Pay (GPay)** — or if any banking app ever shows an Accessibility warning:
  1. Pull down Quick Settings and tap the **Safe Pay** tile **before** opening your payment app (or tap *Enter Safe Payment Mode* inside LockSight).
  2. Complete your payment normally — **Browsers and Shopping apps (Amazon, Flipkart) stay 100% open on locked NextDNS** so website checkouts never fail.
  3. After **5 minutes**, LockSight automatically turns Accessibility back ON and restores suspended media apps hands-free! *(Allows 2 Safe Pay sessions per 20 minutes, followed by a brief 5-minute cooldown; Chrome/Edge/Brave remain protected by NextDNS + Domain Shield throughout.)*

### Google Pay (GPay) Quick Fix
Always tap the **Safe Pay** Quick Settings tile (or enable it inside LockSight) **before** opening GPay.

- **If you opened GPay by mistake before turning on Safe Pay** and see the *"Turn off Accessibility / Uninstall / Restart your phone"* screen (usually happens only once after first install):
  1. Turn **ON** Safe Pay (via Quick Settings or inside LockSight).
  2. **Restart your phone** immediately.
  3. After rebooting, wait **5 minutes** for the Safe Pay timer to finish and auto-restore.
  4. Turn **ON** Safe Pay again, open GPay, and complete your payment normally.
  *(After this one-time reset, if you ever open GPay without Safe Pay again, just pull down Quick Settings, tap **Safe Pay**, and switch back to GPay.)*

- **If the warning screen still refuses to clear:**
  1. Make sure **Safe Pay is ON**.
  2. Open GPay's **App Info -> Force Stop -> Storage -> Clear Cache** *(Clear Cache only — do **not** tap Clear Data)*.
  3. Reopen GPay (if the prompt still flashes, tap the **Accessibility** link on it and wait a few seconds), then complete your payment.

---

## Updating & Uninstalling (Undo ADB Commands)

- **First-Time Users:** Always use **Option A (`LockSight-vX.X.X-Full-Installer-Windows.zip`)** for the smoothest setup and best UPI/Banking compatibility.
- **Existing Users Updating to a New Version (Recommended — Keeps Paytm/UPI Working):** Download **`LockSight-vX.X.X-Updater-Windows.zip`** (the latest `vX.X.X` APK is already included inside!), extract it, unlock your 1-hour Daytime ADB window if ADB is locked, plug in via USB, and double-click **`Update-LockSight.bat`** (no account removal or Device Owner reset needed!).
- **Quick On-Phone Update:** Open **Menu -> About -> Check for App Updates** to download the APK directly on your phone. All Device Owner policies, NextDNS settings, and OEM Allowlists remain preserved.
- **Uninstalling / Revoking LockSight Later:** First unlock ADB inside LockSight using the 6h/12h Daylight timer, connect to a PC, and run:
```bash
adb shell dpm remove-active-admin com.locksight.guard/.AdminReceiver
adb shell pm revoke com.locksight.guard android.permission.WRITE_SECURE_SETTINGS
adb shell dumpsys deviceidle whitelist -com.locksight.guard
adb shell cmd appops set com.locksight.guard RUN_IN_BACKGROUND default
adb shell cmd appops set com.locksight.guard RUN_ANY_IN_BACKGROUND default
adb shell am set-standby-bucket com.locksight.guard working_set
```
Once revoked, LockSight can be uninstalled normally like any standard app.

---

## Support the Project

LockSight is 100% free, ad-free, and open-source. If it helped you break free or reclaim your focus, you can support ongoing development:

- **International Supporters (Card / PayPal):** [Support on Ko-fi](https://ko-fi.com/techieirfu)
- **Indian Supporters (UPI — 0% Fee):** `md-irfu@ptyes` *(or scan QR below)*

<details>
<summary><strong>Click to reveal UPI QR Code (India — 0% Fee)</strong></summary>
<br>
<p align="center">
  <img src="screenshots/upi-qr.png" width="200" alt="UPI QR Code - md-irfu@ptyes" /><br>
  <sub>Scan with any UPI app (GPay, PhonePe, Paytm, BHIM) • UPI ID: <code>md-irfu@ptyes</code></sub>
</p>
</details>

---

## Feedback, Bugs & License

- **Found a bug or false positive?** Open an issue on [GitHub Issues](https://github.com/Techie-irfu/LockSight/issues) or email `locksight.dev@gmail.com`.
- **Credits:** Built by **Mohammed Irfan (@Techie-irfu)**. On-device anatomical vision powered by [NudeNet v3 (`320n.onnx`)](https://github.com/notAI-tech/NudeNet) (AGPL-3.0) and [Microsoft ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT).
- **License:** Licensed under **GNU AGPL-3.0** — see [LICENSE](./LICENSE).
