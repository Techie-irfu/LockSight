package com.locksight.guard

import android.content.ComponentName
import android.os.IBinder
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Executed via `app_process` under shell (UID 2000) from Setup-LockSight.bat or Shizuku.
 * 1. Verifies real Device Owner state via `getDeviceOwnerComponent(false)`.
 * 2. Checks that only primary User 0 exists.
 * 3. Temporarily flips BOTH `user_setup_complete` and `device_provisioned` to 0, waits for
 *    `SetupContentObserver` (and invokes `forceUpdateUserSetupComplete` if exposed), then calls
 *    `IDevicePolicyManager.setActiveAdmin` + `setDeviceOwner` directly over Binder IPC
 *    (bypassing Vivo/iQOO's `dpm` shell CLI block), with `dpm` shell fallback.
 * 4. ALWAYS restores both `user_setup_complete` and `device_provisioned` to 1 inside `finally`.
 */
object AdbOwnerHelper {

    private const val PKG = "com.locksight.guard"
    private const val RECEIVER = "com.locksight.guard.AdminReceiver"
    private const val COMPONENT = "$PKG/.AdminReceiver"

    @JvmStatic
    fun main(args: Array<String>) {
        if (isLockSightActuallyDeviceOwner()) {
            println("LockSight is already the active Device Owner.")
            println("LOCKSIGHT_DO_SUCCESS")
            return
        }

        val usersOut = runCmd("pm list users")
        val userLines = usersOut.lines().filter { it.trim().startsWith("UserInfo{") }
        if (userLines.size > 1) {
            println("LOCKSIGHT_EXTRA_USERS_DETECTED")
            userLines.forEach { println("  $it") }
            println("Remove extra users/Private Space/Clone Apps first, then run again.")
            return
        }

        // Silent pre-check: succeeds immediately if User 0 already has 0 accounts
        if (trySetDeviceOwnerDirectBinder(verbose = false) && isLockSightActuallyDeviceOwner()) {
            println("Success: Device owner set via Binder IPC (0 accounts).")
            println("LOCKSIGHT_DO_SUCCESS")
            return
        }

        // No-account-removal bypass (temporarily resets setup flags, always restored in finally)
        println("Accounts detected on User 0. Running automatic no-account-removal activation...")
        var flippedSetup = false
        var flippedProv = false
        try {
            runCmd("settings --user 0 put secure user_setup_complete 0")
            flippedSetup = true
            runCmd("settings put global device_provisioned 0")
            flippedProv = true

            val checkSetup = runCmd("settings --user 0 get secure user_setup_complete").trim()
            if (checkSetup != "0") {
                println("OEM blocked modifying user_setup_complete (still $checkSetup).")
            }

            forceUpdateSetupComplete()
            Thread.sleep(600L)

            // Attempt 3A: Direct Binder IPC (bypasses Vivo/iQOO `onCommand block shell`)
            trySetDeviceOwnerDirectBinder(verbose = true)
            if (isLockSightActuallyDeviceOwner()) {
                println("Success: Device owner verified via Binder IPC (accounts preserved).")
                println("LOCKSIGHT_DO_SUCCESS")
                return
            }

            // Retry once after an extra 400ms in case SetupContentObserver propagated asynchronously
            Thread.sleep(400L)
            trySetDeviceOwnerDirectBinder(verbose = false)
            if (isLockSightActuallyDeviceOwner()) {
                println("Success: Device owner verified via Binder IPC on retry.")
                println("LOCKSIGHT_DO_SUCCESS")
                return
            }

            // Attempt 3B: Standard `dpm` shell fallback
            val bypassOut = runCmd("dpm set-device-owner --user 0 $COMPONENT")
            if (bypassOut.isNotBlank()) println(bypassOut.trim())
            if (isLockSightActuallyDeviceOwner()) {
                println("Success: Device owner verified via dpm (accounts preserved).")
                println("LOCKSIGHT_DO_SUCCESS")
                return
            }

            println("OEM blocked account-preserved setup. Temporarily sign out of accounts (including Vivo/OEM account), run again, then sign back in.")
            println("LOCKSIGHT_DO_FAILED")
        } catch (e: Exception) {
            println("LOCKSIGHT_DO_ERROR: ${e.message}")
        } finally {
            if (flippedSetup) {
                runCmd("settings --user 0 put secure user_setup_complete 1")
            }
            if (flippedProv) {
                runCmd("settings put global device_provisioned 1")
            }
            if (flippedSetup || flippedProv) {
                forceUpdateSetupComplete()
            }
        }
    }

    private fun getDpmBinderInterface(): Any? {
        return try {
            val smClass = Class.forName("android.os.ServiceManager")
            val getService = smClass.getMethod("getService", String::class.java)
            val binder = getService.invoke(null, "device_policy") as? IBinder ?: return null
            val stubClass = Class.forName("android.app.admin.IDevicePolicyManager\$Stub")
            val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
            asInterface.invoke(null, binder)
        } catch (_: Exception) {
            null
        }
    }

    private fun isLockSightActuallyDeviceOwner(): Boolean {
        val dpmService = getDpmBinderInterface() ?: return false
        return try {
            val m = dpmService.javaClass.methods.firstOrNull {
                it.name == "getDeviceOwnerComponent" &&
                        it.parameterTypes.size == 1 &&
                        it.parameterTypes[0] == Boolean::class.javaPrimitiveType
            }
            val owner = m?.invoke(dpmService, false) as? ComponentName
            if (owner != null) return owner.packageName == PKG

            val mUser = dpmService.javaClass.methods.firstOrNull {
                it.name == "getDeviceOwnerComponentOnUser" &&
                        it.parameterTypes.size == 1 &&
                        it.parameterTypes[0] == Int::class.javaPrimitiveType
            }
            val ownerU0 = mUser?.invoke(dpmService, 0) as? ComponentName
            ownerU0?.packageName == PKG
        } catch (_: Exception) {
            runCmd("dumpsys device_policy").contains("package=$PKG", ignoreCase = true)
        }
    }

    private fun trySetDeviceOwnerDirectBinder(verbose: Boolean): Boolean {
        val dpmService = getDpmBinderInterface() ?: return false
        val comp = ComponentName(PKG, RECEIVER)
        val methods = dpmService.javaClass.methods

        try {
            val setAdmin3 = methods.firstOrNull { m ->
                m.name == "setActiveAdmin" && m.parameterTypes.size == 3 &&
                        m.parameterTypes[0] == ComponentName::class.java &&
                        m.parameterTypes[1] == Boolean::class.javaPrimitiveType &&
                        m.parameterTypes[2] == Int::class.javaPrimitiveType
            }
            setAdmin3?.invoke(dpmService, comp, true, 0)
        } catch (e: Exception) {
            val cause = e.cause?.message ?: e.message
            if (verbose && cause != null && !cause.contains("already", ignoreCase = true)) {
                println("setActiveAdmin: $cause")
            }
        }

        val setDoMethods = methods.filter { it.name == "setDeviceOwner" }
        var lastError = ""
        for (m in setDoMethods) {
            val p = m.parameterTypes
            try {
                val res: Any? = when {
                    p.size == 3 && p[0] == ComponentName::class.java && p[1] == Int::class.javaPrimitiveType && p[2] == Boolean::class.javaPrimitiveType ->
                        m.invoke(dpmService, comp, 0, false)
                    p.size == 3 && p[0] == ComponentName::class.java && p[1] == String::class.java && p[2] == Int::class.javaPrimitiveType ->
                        m.invoke(dpmService, comp, "LockSight", 0)
                    p.size == 2 && p[0] == ComponentName::class.java && p[1] == Int::class.javaPrimitiveType ->
                        m.invoke(dpmService, comp, 0)
                    p.size == 4 && p[0] == ComponentName::class.java && p[1] == String::class.java && p[2] == Int::class.javaPrimitiveType && p[3] == Boolean::class.javaPrimitiveType ->
                        m.invoke(dpmService, comp, "LockSight", 0, false)
                    else -> continue
                }
                if (res == true && isLockSightActuallyDeviceOwner()) return true
            } catch (e: Exception) {
                lastError = e.cause?.message ?: e.message ?: ""
            }
        }
        if (verbose && lastError.isNotBlank()) println("Binder setDeviceOwner: $lastError")
        return isLockSightActuallyDeviceOwner()
    }

    private fun forceUpdateSetupComplete() {
        val dpmService = getDpmBinderInterface() ?: return
        try {
            val m1 = dpmService.javaClass.getMethod("forceUpdateUserSetupComplete", Int::class.javaPrimitiveType)
            m1.invoke(dpmService, 0)
        } catch (_: NoSuchMethodException) {
            try {
                val m0 = dpmService.javaClass.getMethod("forceUpdateUserSetupComplete")
                m0.invoke(dpmService)
            } catch (_: Exception) {}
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