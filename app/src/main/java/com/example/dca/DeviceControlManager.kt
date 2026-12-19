package com.example.dca

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import android.util.Log
import com.example.data.model.InstallmentCalculator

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
    val isUninstallBlocked: Boolean,
    val isFactoryResetBlocked: Boolean = false,
    val isSafeBootBlocked: Boolean = false,
    val isConfigLocationBlocked: Boolean = false,
    val isDebuggingBlocked: Boolean = false,
    val isLockTaskPermitted: Boolean = false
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
    private val userManager: UserManager? =
        appContext.getSystemService(Context.USER_SERVICE) as? UserManager
    private val adminComponent = SmartFinanceDeviceAdminReceiver.getComponentName(appContext)
    private val policyStore = DpcLocalPolicyStore(appContext)

    fun isDeviceOwnerApp(): Boolean {
        return try {
            dpm?.isDeviceOwnerApp(appContext.packageName) == true
        } catch (_: Exception) {
            false
        }
    }

    fun inspectLocalDpcStatus(): LocalDpcStatus {
        val pm = appContext.packageManager
        val hasDeviceAdmin = pm.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)
        val hasManagedUsers = pm.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
        val isOwner = isDeviceOwnerApp()
        val isAdmin = try {
            dpm?.isAdminActive(adminComponent) == true
        } catch (_: Exception) {
            false
        }
        val uninstallBlocked = if (isOwner) {
            try {
                dpm?.isUninstallBlocked(adminComponent, appContext.packageName) == true
            } catch (_: Exception) {
                false
            }
        } else false

        val restrictions = if (isOwner) {
            try {
                dpm?.getUserRestrictions(adminComponent)
            } catch (_: Exception) {
                null
            }
        } else null

        fun hasRestriction(key: String): Boolean {
            return restrictions?.getBoolean(key, false) == true ||
                (userManager?.hasUserRestriction(key) == true)
        }

        val lockTaskPermitted = try {
            dpm?.isLockTaskPermitted(appContext.packageName) == true
        } catch (_: Exception) {
            false
        }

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
            isUninstallBlocked = uninstallBlocked,
            isFactoryResetBlocked = isOwner && hasRestriction(UserManager.DISALLOW_FACTORY_RESET),
            isSafeBootBlocked = isOwner && hasRestriction(UserManager.DISALLOW_SAFE_BOOT),
            isConfigLocationBlocked = isOwner && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                hasRestriction(UserManager.DISALLOW_CONFIG_LOCATION),
            isDebuggingBlocked = isOwner && hasRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES),
            isLockTaskPermitted = lockTaskPermitted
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

    fun enforceStrictDeviceOwnerPolicies(): DpcActionResult {
        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable.")
        if (!manager.isDeviceOwnerApp(appContext.packageName)) {
            return DpcActionResult.RequiresProvisioning(
                "Strict anti-tamper restrictions (factory-reset block, uninstall block, safe-boot block, location lock, lock-task kiosk) require Android Enterprise Device Owner provisioning."
            )
        }
        return try {
            manager.setUninstallBlocked(adminComponent, appContext.packageName, true)
            manager.addUserRestriction(adminComponent, UserManager.DISALLOW_FACTORY_RESET)
            manager.addUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
            manager.addUserRestriction(adminComponent, UserManager.DISALLOW_DEBUGGING_FEATURES)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.addUserRestriction(adminComponent, UserManager.DISALLOW_CONFIG_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    manager.setLocationEnabled(adminComponent, true)
                } catch (e: SecurityException) {
                    Log.w(TAG, "setLocationEnabled skipped: ${e.message}")
                }
            }
            manager.setLockTaskPackages(adminComponent, arrayOf(appContext.packageName))
            DpcActionResult.Applied("Strict Device Owner security policies enforced (Uninstall, Factory Reset, Safe Boot, Debugging & Location Config blocked).")
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed enforcing strict Device Owner policies", e)
            DpcActionResult.Failed("SecurityException enforcing policies: ${e.message}")
        }
    }

    fun applyLockNow(lockMessage: String): DpcActionResult {
        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable on this device.")
        return when {
            manager.isDeviceOwnerApp(appContext.packageName) -> {
                try {
                    enforceStrictDeviceOwnerPolicies()
                    manager.setDeviceOwnerLockScreenInfo(adminComponent, lockMessage)
                    manager.lockNow()
                    DpcActionResult.Applied("Device locked via Android Enterprise Device Owner & LockTask Kiosk API.")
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
                        "Remote lock overlay is enforced in-app; full hardware/factory-reset lock requires Factory-Reset QR Provisioning."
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
            if (enabled) {
                enforceStrictDeviceOwnerPolicies()
            } else {
                manager.setUninstallBlocked(adminComponent, appContext.packageName, false)
                manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_FACTORY_RESET)
                manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
                manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_DEBUGGING_FEATURES)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_CONFIG_LOCATION)
                }
                manager.setLockTaskPackages(adminComponent, emptyArray())
            }
            DpcActionResult.Applied(
                if (enabled) "Authorized uninstall protection and anti-tamper policies enabled."
                else "Authorized uninstall protection and anti-tamper restrictions removed."
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed to toggle uninstall protection", e)
            DpcActionResult.Failed("Failed updating uninstall policy: ${e.message}")
        }
    }

    fun verifyMasterPinAndBypass(pin: String): DpcActionResult {
        val snapshot = policyStore.readSnapshot()
        if (!snapshot.hasMasterPinConfigured()) {
            return DpcActionResult.Failed("No Admin Master PIN has been configured yet. Unlock by recording payment or setting an Admin Master PIN in Admin Settings.")
        }
        if (!policyStore.verifyStoredMasterPin(pin)) {
            return DpcActionResult.Failed("Invalid Shopkeeper Master PIN.")
        }
        policyStore.grantAdminBypass()
        val manager = dpm
        if (manager != null && manager.isDeviceOwnerApp(appContext.packageName)) {
            try {
                manager.setDeviceOwnerLockScreenInfo(
                    adminComponent,
                    "${snapshot.shopName.ifBlank { "Smart Mobile Finance" }}: Managed installment device."
                )
            } catch (_: Exception) {
            }
        }
        return DpcActionResult.Applied("Shopkeeper Master PIN verified. Device temporarily unlocked.")
    }

    fun releaseDeviceOwnership(
        remainingBalancePkr: Long = policyStore.readSnapshot().remainingBalancePkr,
        adminAuthorized: Boolean = false,
        masterPin: String? = null
    ): DpcActionResult {
        if (remainingBalancePkr > 0L) {
            return DpcActionResult.Failed(
                "Cannot unenroll or release device while remaining balance is ${InstallmentCalculator.formatPkr(remainingBalancePkr)}. Balance must be Rs. 0."
            )
        }
        val snapshot = policyStore.readSnapshot()
        if (!adminAuthorized) {
            if (!snapshot.hasMasterPinConfigured() || masterPin.isNullOrBlank() || !policyStore.verifyStoredMasterPin(masterPin)) {
                return DpcActionResult.Failed("Valid Shopkeeper Master PIN is required to unenroll and release this device.")
            }
        }

        val manager = dpm ?: return DpcActionResult.Failed("DevicePolicyManager unavailable.")
        if (!manager.isDeviceOwnerApp(appContext.packageName)) {
            return if (manager.isAdminActive(adminComponent)) {
                try {
                    manager.removeActiveAdmin(adminComponent)
                    policyStore.setLocalAutoLocked(false, 0L)
                    DpcActionResult.Applied("Device Admin removed. App can now be uninstalled normally.")
                } catch (e: Exception) {
                    DpcActionResult.Failed("Could not remove Device Admin: ${e.message}")
                }
            } else {
                policyStore.setLocalAutoLocked(false, 0L)
                DpcActionResult.Applied("Device is already free of local DPC ownership; financing release recorded.")
            }
        }
        return try {
            manager.setUninstallBlocked(adminComponent, appContext.packageName, false)
            manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_FACTORY_RESET)
            manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
            manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_DEBUGGING_FEATURES)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.clearUserRestriction(adminComponent, UserManager.DISALLOW_CONFIG_LOCATION)
            }
            manager.setLockTaskPackages(adminComponent, emptyArray())
            manager.setDeviceOwnerLockScreenInfo(adminComponent, null)
            @Suppress("DEPRECATION")
            manager.clearDeviceOwnerApp(appContext.packageName)
            policyStore.setLocalAutoLocked(false, 0L)
            DpcActionResult.Applied("Device Owner cleared and all anti-tamper & uninstall restrictions removed. Customer owns device outright.")
        } catch (e: Exception) {
            DpcActionResult.Failed("Error releasing Device Owner: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "DeviceControlManager"
    }
}
