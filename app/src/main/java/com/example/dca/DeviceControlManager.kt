package com.example.dca

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import android.util.Log

data class LocalDpcStatus(
    val packageName: String,
    val manufacturer: String,
    val model: String,
    val androidSdk: Int,
    val androidRelease: String,
    val hasDeviceAdminFeature: Boolean,
    val hasManagedUsersFeature: Boolean,
    val isDeviceAdminActive: Boolean,
    val isDeviceOwner: Boolean,
    val isUninstallBlocked: Boolean
)

sealed interface DpcActionResult {
    data class Applied(val message: String) : DpcActionResult
    data class RequiresProvisioning(val message: String) : DpcActionResult
    data class Failed(val message: String) : DpcActionResult
}

class DeviceControlManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val dpm: DevicePolicyManager? =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val adminComponent = SmartFinanceDeviceAdminReceiver.getComponentName(appContext)

    fun inspectLocalDpcStatus(): LocalDpcStatus {
        val pm = appContext.packageManager
        val hasDeviceAdmin = pm.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)
        val hasManagedUsers = pm.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
        val isOwner = dpm?.isDeviceOwnerApp(appContext.packageName) == true
        val isAdmin = dpm?.isAdminActive(adminComponent) == true
        val uninstallBlocked = if (isOwner) {
            try {
                dpm.isUninstallBlocked(adminComponent, appContext.packageName)
            } catch (_: Exception) {
                false
            }
        } else false

        return LocalDpcStatus(
            packageName = appContext.packageName,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidSdk = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            hasDeviceAdminFeature = hasDeviceAdmin,
            hasManagedUsersFeature = hasManagedUsers,
            isDeviceAdminActive = isAdmin,
            isDeviceOwner = isOwner,
            isUninstallBlocked = uninstallBlocked
        )
    }

    fun buildActivateDeviceAdminIntent(): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Activate Smart Mobile Finance Device Management per your signed installment agreement."
            )
        }
    }

    fun applyLockNow(lockMessage: String): DpcActionResult {
        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable on this device.")
        return when {
            manager.isDeviceOwnerApp(appContext.packageName) -> {
                try {
                    manager.setDeviceOwnerLockScreenInfo(adminComponent, lockMessage)
                    manager.lockNow()
                    DpcActionResult.Applied("Device locked via Android Enterprise Device Owner API.")
                } catch (e: SecurityException) {
                    DpcActionResult.Failed("SecurityException enforcing Device Owner lock: ${e.message}")
                }
            }
            manager.isAdminActive(adminComponent) -> {
                try {
                    manager.lockNow()
                    DpcActionResult.Applied("Screen locked via active Device Admin policy.")
                } catch (e: SecurityException) {
                    DpcActionResult.Failed("SecurityException enforcing lockNow(): ${e.message}")
                }
            }
            else -> {
                DpcActionResult.RequiresProvisioning(
                    "This device is not yet provisioned as Device Owner or active Device Admin. " +
                        "Remote lock status is recorded in Cloud Firestore; enforce locally via Factory-Reset QR Provisioning or external DCA (Knox Guard / Trustonic / NuovoPay)."
                )
            }
        }
    }

    fun setUninstallProtection(enabled: Boolean): DpcActionResult {
        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable.")
        if (!manager.isDeviceOwnerApp(appContext.packageName)) {
            return DpcActionResult.RequiresProvisioning(
                "Uninstall blocking requires Android Enterprise Device Owner mode (Factory-Reset QR or Zero-Touch enrollment)."
            )
        }
        return try {
            manager.setUninstallBlocked(adminComponent, appContext.packageName, enabled)
            if (enabled) {
                manager.addUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
            } else {
                manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
            }
            DpcActionResult.Applied(
                if (enabled) "Authorized uninstall protection and safe-boot restriction enabled."
                else "Authorized uninstall protection removed."
            )
        } catch (e: SecurityException) {
            Log.e("DeviceControlManager", "Failed to toggle uninstall protection", e)
            DpcActionResult.Failed("Failed updating uninstall policy: ${e.message}")
        }
    }

    fun releaseDeviceOwnership(): DpcActionResult {
        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable.")
        if (!manager.isDeviceOwnerApp(appContext.packageName)) {
            return if (manager.isAdminActive(adminComponent)) {
                try {
                    manager.removeActiveAdmin(adminComponent)
                    DpcActionResult.Applied("Device Admin removed. App can now be uninstalled normally.")
                } catch (e: Exception) {
                    DpcActionResult.Failed("Could not remove Device Admin: ${e.message}")
                }
            } else {
                DpcActionResult.Applied("Device is already free of local DPC ownership; financing release recorded.")
            }
        }
        return try {
            manager.setUninstallBlocked(adminComponent, appContext.packageName, false)
            manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
            manager.setDeviceOwnerLockScreenInfo(adminComponent, null)
            @Suppress("DEPRECATION")
            manager.clearDeviceOwnerApp(appContext.packageName)
            DpcActionResult.Applied("Device Owner cleared and uninstall restrictions removed. Customer owns device outright.")
        } catch (e: Exception) {
            DpcActionResult.Failed("Error releasing Device Owner: ${e.message}")
        }
    }
}
