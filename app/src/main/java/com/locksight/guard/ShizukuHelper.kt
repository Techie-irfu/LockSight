package com.locksight.guard

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * On-device No-PC activation using Shizuku (replaces Termux split-screen setup).
 * Runs with ADB shell privileges (UID 2000) to:
 * 1. Re-tag LockSight with the Google Play Store installer flag (-i com.android.vending).
 * 2. Activate Device Owner WITHOUT removing User 0 accounts (via AdbOwnerHelper).
 * 3. Grant WRITE_SECURE_SETTINGS, GET_USAGE_STATS (for Auto Safe Pay), and battery exemptions.
 */
object ShizukuHelper {

    const val SHIZUKU_REQ_CODE = 7401

    fun isShizukuInstalled(ctx: Context): Boolean {
        return try {
            ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isShizukuRunning(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
    }

    fun hasShizukuPermission(): Boolean {
        return try {
            isShizukuRunning() &&
                    !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    fun requestPermission() {
        try {
            if (isShizukuRunning() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(SHIZUKU_REQ_CODE)
            }
        } catch (_: Exception) {}
    }

    /**
     * Runs the complete LockSight activation sequence on a background thread.
     * Keep phone unlocked for 2 seconds while Device Owner is granted.
     */
    fun runFullShizukuActivationAsync(
        ctx: Context,
        onLog: (String) -> Unit,
        onComplete: (Boolean, String) -> Unit
    ) {
        val appCtx = ctx.applicationContext
        Thread {
            if (!hasShizukuPermission()) {
                onComplete(false, "Shizuku is not running or permission was not granted.")
                return@Thread
            }

            try {
                // Step 1: Grant WRITE_SECURE_SETTINGS, Usage Access (Auto Safe Pay) & Battery Exemptions first
                onLog("Granting Auto Safe Pay & background exemptions...")
                runShell(
                    "pm grant com.locksight.guard android.permission.WRITE_SECURE_SETTINGS; " +
                            "cmd appops set com.locksight.guard GET_USAGE_STATS allow; " +
                            "dumpsys deviceidle whitelist +com.locksight.guard; " +
                            "cmd appops set com.locksight.guard RUN_IN_BACKGROUND allow; " +
                            "cmd appops set com.locksight.guard RUN_ANY_IN_BACKGROUND allow; " +
                            "am set-standby-bucket com.locksight.guard active"
                )

                // Step 2: Grant Enterprise Device Owner without removing User 0 accounts
                if (!PolicyController.isDeviceOwner(appCtx)) {
                    onLog("Activating Enterprise Device Owner (no account removal)...")
                    val apkPath = appCtx.applicationInfo.sourceDir
                    val doOut = runShell(
                        "CLASSPATH=\"$apkPath\" app_process /system/bin com.locksight.guard.AdbOwnerHelper"
                    )
                    if (doOut.contains("LOCKSIGHT_EXTRA_USERS_DETECTED")) {
                        onComplete(
                            false,
                            "Extra user or Clone Apps (User 999) detected. Delete Clone Apps in Settings first, then tap Activate again."
                        )
                        return@Thread
                    }
                    if (!PolicyController.isDeviceOwner(appCtx) && !doOut.contains("LOCKSIGHT_DO_SUCCESS")) {
                        onComplete(false, "Device Owner failed: ${doOut.take(180)}")
                        return@Thread
                    }
                }

                // Step 3: Restore Google Backup & Quick Share defaults immediately
                PolicyController.restoreConsumerDefaults(appCtx)

                // Step 4: Re-tag LockSight with Google Play Store installer flag (best UPI/Paytm compatibility)
                onLog("Applying Play Store installer flag for UPI compatibility...")
                val apkPath = appCtx.applicationInfo.sourceDir
                runShell("pm install -i com.android.vending -r \"$apkPath\"")

                onComplete(true, "LockSight activated! Device Owner, Auto Safe Pay, and battery exemptions are active.")
            } catch (e: Exception) {
                onComplete(false, "Shizuku error: ${e.message}")
            }
        }.start()
    }

    private fun runShell(command: String): String {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        )
        method.isAccessible = true
        val proc = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(proc.inputStream)).use { r ->
            var line: String?
            while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
        }
        BufferedReader(InputStreamReader(proc.errorStream)).use { r ->
            var line: String?
            while (r.readLine().also { line = it } != null) sb.append(line).append('\n')
        }
        proc.waitFor()
        return sb.toString()
    }
}