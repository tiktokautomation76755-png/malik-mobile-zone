package com.example.dca

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log

class SmartFinanceDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.i(TAG, "Smart Mobile Finance Device Admin enabled")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val snapshot = runCatching { DpcLocalPolicyStore(context).readSnapshot() }.getOrNull()
        val effectiveShop = snapshot?.shopName?.ifBlank { "Smart Mobile Finance" } ?: "Smart Mobile Finance"
        if (snapshot != null && snapshot.remainingBalancePkr > 0L) {
            LockMonitorService.startIfNeeded(context)
        }
        return if (snapshot != null && snapshot.remainingBalancePkr > 0L) {
            "This phone is under active $effectiveShop installment protection (Remaining: ${com.example.data.model.InstallmentCalculator.formatPkr(snapshot.remainingBalancePkr)}). " +
                "Shopkeeper Master PIN and Rs. 0 balance release are required before disabling management."
        } else {
            "Shopkeeper release or Master PIN verification is required before disabling Smart Mobile Finance DPC."
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.w(TAG, "Smart Mobile Finance Device Admin disabled")
    }

    @Suppress("DEPRECATION")
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        try {
            val extras: PersistableBundle? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(
                    DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE,
                    PersistableBundle::class.java
                )
            } else {
                intent.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE)
            }
            val store = DpcLocalPolicyStore(context)
            if (extras != null) {
                store.saveProvisioningExtras(
                    customerId = extras.getString("customerId"),
                    customerCode = extras.getString("customerCode"),
                    imei1 = extras.getString("imei1"),
                    masterPinHash = extras.getString("masterPinHash"),
                    shopName = extras.getString("shopName"),
                    adminPhone = extras.getString("adminPhone")
                )
            }

            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
            val admin = getComponentName(context)
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                DeviceControlManager(context).enforceStrictDeviceOwnerPolicies()
                val shopName = store.readSnapshot().shopName
                try {
                    dpm.setShortSupportMessage(
                        admin,
                        "Managed under $shopName installment agreement. Admin PIN required to unenroll."
                    )
                    dpm.setDeviceOwnerLockScreenInfo(
                        admin,
                        "Financed by $shopName. Keep installments current."
                    )
                } catch (e: SecurityException) {
                    Log.e(TAG, "Failed setting Device Owner support info", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Provisioning complete handler failed safely: ${e.message}", e)
        }
    }

    companion object {
        private const val TAG = "SmartFinanceDPC"

        fun getComponentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, SmartFinanceDeviceAdminReceiver::class.java)
    }
}
