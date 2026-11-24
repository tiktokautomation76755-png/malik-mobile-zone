package com.example.dca

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.util.Log

class SmartFinanceDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.i(TAG, "Smart Mobile Finance Device Admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.w(TAG, "Smart Mobile Finance Device Admin disabled")
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
        val admin = getComponentName(context)
        if (dpm.isDeviceOwnerApp(context.packageName)) {
            try {
                dpm.setUninstallBlocked(admin, context.packageName, true)
                dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
                dpm.setShortSupportMessage(
                    admin,
                    "Managed under Smart Mobile Finance installment agreement."
                )
                dpm.setDeviceOwnerLockScreenInfo(
                    admin,
                    "Financed by Smart Mobile Finance. Keep installments current."
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "Failed to apply initial Device Owner policies", e)
            }
        }
    }

    companion object {
        private const val TAG = "SmartFinanceDPC"

        fun getComponentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, SmartFinanceDeviceAdminReceiver::class.java)
    }
}
