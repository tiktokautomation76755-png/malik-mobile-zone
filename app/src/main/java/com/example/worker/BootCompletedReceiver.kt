package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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

        val appContext = context.applicationContext
        NotificationHelper.ensureChannels(appContext)
        InstallmentCheckWorker.scheduleDailyCheck(appContext)
        InstallmentCheckWorker.triggerImmediateCheck(appContext)

        val policyStore = DpcLocalPolicyStore(appContext)
        val snapshot = policyStore.readSnapshot()
        if (snapshot.userRole == UserRole.CUSTOMER.name) {
            val locationManager = LocationTrackingManager(appContext)
            if (snapshot.gpsConsentGranted &&
                snapshot.deviceLockStatus != DeviceLockStatus.RELEASED.name &&
                locationManager.hasForegroundLocationPermission()
            ) {
                locationManager.startForegroundLocationService(fromBackground = true)
            }

            if (snapshot.shouldEnforceLock()) {
                DeviceControlManager(appContext).enforceStrictDeviceOwnerPolicies()
                val lockIntent = Intent(appContext, DeviceLockActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                try {
                    appContext.startActivity(lockIntent)
                } catch (_: Exception) {
                }
            }
        }
    }
}
