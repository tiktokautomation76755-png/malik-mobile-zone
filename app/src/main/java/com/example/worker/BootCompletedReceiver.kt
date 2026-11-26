package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.FirebaseInitializer
import com.example.data.model.DeviceLockStatus
import com.example.data.model.UserRole
import com.example.dca.DeviceControlManager
import com.example.dca.DpcLocalPolicyStore
import com.example.location.LocationTrackingManager
import com.example.notifications.NotificationHelper
import com.example.ui.lock.DeviceLockActivity

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        try {
            val appContext = context.applicationContext
            FirebaseInitializer.ensureInitialized(appContext)
            NotificationHelper.ensureChannels(appContext)
            InstallmentCheckWorker.scheduleDailyCheck(appContext)
            InstallmentCheckWorker.triggerImmediateCheck(appContext)

            val policyStore = DpcLocalPolicyStore(appContext)
            val snapshot = policyStore.readSnapshot()
            if (snapshot.userRole == UserRole.CUSTOMER.name) {
                com.example.dca.LockMonitorService.startIfNeeded(appContext)
                val locationManager = LocationTrackingManager(appContext)
                if (snapshot.gpsConsentGranted &&
                    snapshot.deviceLockStatus != DeviceLockStatus.RELEASED.name &&
                    locationManager.hasForegroundLocationPermission()
                ) {
                    locationManager.startForegroundLocationService(fromBackground = true)
                }

                val now = System.currentTimeMillis()
                if (snapshot.shouldEnforceLock(now)) {
                    val overdueAmount = snapshot.computeEffectiveOverdueAmount(now)
                    val effectiveShop = snapshot.shopName.ifBlank { "Smart Mobile Finance" }
                    policyStore.setLocalAutoLocked(true, overdueAmount)

                    val dpcManager = DeviceControlManager(appContext)
                    if (dpcManager.isDeviceOwnerApp()) {
                        dpcManager.enforceStrictDeviceOwnerPolicies()
                    }
                    val lockNotice = snapshot.lockMessage.ifBlank {
                        DpcLocalPolicyStore.buildOfflineLockMessage(
                            shopName = effectiveShop,
                            adminPhone = snapshot.adminPhone,
                            overdueAmountPkr = overdueAmount,
                            nextDueEpochMs = snapshot.nextPaymentDateEpochMs
                        )
                    }
                    dpcManager.applyLockNow(lockNotice)

                    NotificationHelper.showCustomerLockNotification(
                        context = appContext,
                        shopName = effectiveShop,
                        overdueAmountPkr = overdueAmount,
                        adminPhone = snapshot.adminPhone
                    )

                    val lockIntent = Intent(appContext, DeviceLockActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    try {
                        appContext.startActivity(lockIntent)
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("BootCompletedReceiver", "Boot receiver handled safely: ${e.message}", e)
        }
    }
}
