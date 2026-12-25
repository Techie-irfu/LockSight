package com.locksight.guard

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * On-device No-PC activation & universal Extra-User cleaner (User 999, 10, 12, 95, 150, Private Space) via Shizuku.
 * Runs with ADB shell privileges (UID 2000) to:
 * 1. Detect, force-stop (`am stop-user -f`), and remove secondary/clone/Private Space users across all OEMs.
 * 2. Activate Enterprise Device Owner WITHOUT removing User 0 accounts (via AdbOwnerHelper Direct Binder IPC).
 * 3. Grant WRITE_SECURE_SETTINGS, GET_USAGE_STATS (Auto Safe Pay), and battery exemptions.
 * 4. Re-tag LockSight with the Google Play Store installer flag (-i com.android.vending).
 */
object ShizukuHelper {

    const val SHIZUKU_REQ_CODE = 7401
    private val USER_INFO_REGEX = Regex("""UserInfo\{(\d+):([^:}]+):""")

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

    /** Returns ALL non-zero Android users (e.g. 999 MultiApp/DualApp, 10/12 Private Space, 95 Dual Messenger, 150 Secure Folder). */
    fun listExtraUsersSync(): List<Pair<Int, String>> {
        if (!hasShizukuPermission()) return emptyList()
        return try {
            val out = runShell("pm list users")
            USER_INFO_REGEX.findAll(out)
                .mapNotNull { m ->
                    val id = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                    val name = m.groupValues[2].trim().ifEmpty { "Secondary Profile" }
                    if (id == 0) null else (id to name)
                }
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Force-stops and removes ALL extra/secondary profiles (999, 10, 12, 95, 150, Guest, Private Space). */
    fun removeExtraUsersAsync(
        onLog: (String) -> Unit,
        onComplete: (Boolean, String) -> Unit
    ) {
        Thread {
            if (!hasShizukuPermission()) {
                onComplete(false, "Shizuku is not running or permission was not granted.")
                return@Thread
            }
            try {
                val extras = listExtraUsersSync()
                if (extras.isEmpty()) {
                    onComplete(true, "Clean! Only primary User 0 exists. Ready to activate!")
                    return@Thread
                }

                for ((id, name) in extras) {
                    onLog("Stopping & removing User $id ($name)...")
                    // Force-stop first (critical for running Android 15+ Private Space / Dual Messenger profiles!)
                    runShell("am stop-user -f $id")
                    Thread.sleep(250L)
                    runShell("pm remove-user $id")
                    Thread.sleep(300L)
                    // Fallback via `cmd user remove` for Android 14-17 profile types
                    val stillThere = listExtraUsersSync().any { it.first == id }
                    if (stillThere) {
                        runShell("cmd user remove $id")
                        Thread.sleep(300L)
                    }
                }

                val remaining = listExtraUsersSync()
                if (remaining.isEmpty()) {
                    onComplete(true, "Removed all secondary/clone profile(s)! You can now tap Activate LockSight via Shizuku.")
                } else {
                    val leftStr = remaining.joinToString(", ") { "User ${it.first} (${it.second})" }
                    onComplete(
                        false,
                        "OS protected $leftStr from shell removal. Delete Private Space / Secure Folder / Guest in Android Settings (do NOT re-open it after deleting), then try again."
                    )
                }
            } catch (e: Exception) {
                onComplete(false, "Removal error: ${e.message}")
            }
        }.start()
    }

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
                // 0. Check for ANY non-zero secondary user up front
                val extras = listExtraUsersSync()
                if (extras.isNotEmpty()) {
                    val summary = extras.joinToString(", ") { "User ${it.first} (${it.second})" }
                    onComplete(false, "EXTRA_USERS:$summary")
                    return@Thread
                }

                onLog("Granting Auto Safe Pay & background exemptions...")
                runShell(
                    "pm grant com.locksight.guard android.permission.WRITE_SECURE_SETTINGS; " +
                            "cmd appops set com.locksight.guard GET_USAGE_STATS allow; " +
                            "dumpsys deviceidle whitelist +com.locksight.guard; " +
                            "cmd appops set com.locksight.guard RUN_IN_BACKGROUND allow; " +
                            "cmd appops set com.locksight.guard RUN_ANY_IN_BACKGROUND allow; " +
                            "am set-standby-bucket com.locksight.guard active"
                )

                if (!PolicyController.isDeviceOwner(appCtx)) {
                    onLog("Activating Enterprise Device Owner (no account removal)...")
                    val apkPath = appCtx.applicationInfo.sourceDir
                    val doOut = runShell(
                        "CLASSPATH=\"$apkPath\" app_process /system/bin com.locksight.guard.AdbOwnerHelper"
                    )
                    if (doOut.contains("LOCKSIGHT_EXTRA_USERS_DETECTED")) {
                        onComplete(false, "EXTRA_USERS:Extra Profile Detected")
                        return@Thread
                    }
                    if (!PolicyController.isDeviceOwner(appCtx) && !doOut.contains("LOCKSIGHT_DO_SUCCESS")) {
                        onComplete(false, "Device Owner failed: ${doOut.takeLast(280)}")
                        return@Thread
                    }
                }

                PolicyController.restoreConsumerDefaults(appCtx)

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