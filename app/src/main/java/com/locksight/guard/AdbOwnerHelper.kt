package com.locksight.guard

import android.os.IBinder
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Executed via `app_process` under shell (UID 2000) from Setup-LockSight.bat or Shizuku.
 * Temporarily flips `user_setup_complete` to 0, notifies DevicePolicyManagerService via Binder,
 * grants Device Owner WITHOUT removing User 0 accounts, and ALWAYS restores `user_setup_complete`
 * back to 1 inside a `finally` block so Home/Recents/Notifications immediately return to normal.
 */
object AdbOwnerHelper {

    private const val COMPONENT = "com.locksight.guard/.AdminReceiver"

    @JvmStatic
    fun main(args: Array<String>) {
        // 1. Check if secondary users (such as Clone Apps User 999 or Guest) exist
        val usersOut = runCmd("pm list users")
        val userLines = usersOut.lines().filter { it.trim().startsWith("UserInfo{") }
        if (userLines.size > 1) {
            println("LOCKSIGHT_EXTRA_USERS_DETECTED")
            userLines.forEach { println("  $it") }
            println("Please delete Clone/Dual Apps or extra users first (e.g. adb shell pm remove-user 999).")
            return
        }

        // 2. Try standard Device Owner first (instant if phone already has 0 accounts)
        val directOut = runCmd("dpm set-device-owner $COMPONENT")
        if (directOut.contains("Success", ignoreCase = true) ||
            directOut.contains("already set", ignoreCase = true)
        ) {
            println(directOut.trim())
            println("LOCKSIGHT_DO_SUCCESS")
            return
        }

        // 3. Apply Method A (user_setup_complete Binder trick) with guaranteed cleanup
        println("Accounts detected on User 0. Running automatic no-account-removal activation...")
        var flipped = false
        try {
            runCmd("settings --user 0 put secure user_setup_complete 0")
            flipped = true
            forceUpdateSetupComplete()
            Thread.sleep(250L)

            val bypassOut = runCmd("dpm set-device-owner $COMPONENT")
            println(bypassOut.trim())
            if (bypassOut.contains("Success", ignoreCase = true) ||
                bypassOut.contains("already set", ignoreCase = true)
            ) {
                println("LOCKSIGHT_DO_SUCCESS")
            } else {
                println("LOCKSIGHT_DO_FAILED")
            }
        } catch (e: Exception) {
            println("LOCKSIGHT_DO_ERROR: ${e.message}")
        } finally {
            if (flipped) {
                runCmd("settings --user 0 put secure user_setup_complete 1")
                forceUpdateSetupComplete()
            }
        }
    }

    private fun forceUpdateSetupComplete() {
        try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, "device_policy") as? IBinder ?: return

            val stubClass = Class.forName("android.app.admin.IDevicePolicyManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            val dpmService = asInterface.invoke(null, binder) ?: return

            // Try 1-arg signature (Android 12-17), fallback to 0-arg signature (Android 11)
            try {
                val m1 = dpmService.javaClass.getMethod("forceUpdateUserSetupComplete", Int::class.javaPrimitiveType)
                m1.invoke(dpmService, 0)
            } catch (_: NoSuchMethodException) {
                try {
                    val m0 = dpmService.javaClass.getMethod("forceUpdateUserSetupComplete")
                    m0.invoke(dpmService)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun runCmd(cmd: String): String {
        return try {
            val proc = Runtime.getRuntime().exec(arrayOf("sh", "-c", "$cmd 2>&1"))
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append('\n')
                }
            }
            proc.waitFor()
            sb.toString()
        } catch (e: Exception) {
            "CMD_ERROR: ${e.message}"
        }
    }
}