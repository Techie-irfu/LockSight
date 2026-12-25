package com.locksight.guard

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        PolicyController.restoreConsumerDefaults(context)
        PolicyController.enforceAccessibilityService(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                PolicyController.restoreConsumerDefaults(context)
                PolicyController.revertToMainDnsIfExpired(context)
                PolicyController.checkAndRelockFullVpn(context)
                PolicyController.checkAndRelockAdb(context)
                PolicyController.checkAndRelockMultiUser(context)
                PolicyController.checkAndRestoreSafePayIfExpired(context)
                Thread { PolicyController.applyManagedBrowserBlocklist(context.applicationContext) }.start()
                PolicyController.enforceAccessibilityService(context)
                PolicyController.checkAndUnsuspendExpiredStrikeApps(context)
                PolicyController.checkAndEndIroncladLockdown(context)
                PolicyController.syncTrustedNetworkTimeAsync(context) {
                    PolicyController.reschedulePendingCooldownAlarmsAfterBoot(context)
                }
            }
            PolicyController.ACTION_SAFE_PAY_EXPIRED -> {
                PolicyController.handleSafePayTimerExpired(context)
            }
            PolicyController.ACTION_UNSUSPEND_STRIKE_APP -> {
                PolicyController.checkAndUnsuspendExpiredStrikeApps(context)
            }
            PolicyController.ACTION_SELF_HEAL_ACCESSIBILITY -> {
                PolicyController.handleSelfHealAccessibility(context)
            }
            PolicyController.ACTION_COOLDOWN_ALARM -> {
                PolicyController.handleCooldownAlarmFired(context, intent)
            }
        }
    }
}