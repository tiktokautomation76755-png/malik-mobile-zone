package com.example.dca

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.DeviceLockStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.FinanceRepository
import com.example.notifications.NotificationHelper
import com.example.ui.lock.DeviceLockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 6-Layer Anti-Tamper & Kiosk Guard Foreground Monitor.
 * Runs only while the customer device has an active unpaid installment contract or lock.
 * Detects Settings -> Device Admin / App Info / Uninstall tampering via UsageStatsManager,
 * re-enforces DeviceLockActivity overlay, and alerts the Shop Owner in Firestore.
 */
class LockMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var lastTamperReportEpochMs = 0L
    private var lastLockRelaunchEpochMs = 0L
    private var wasEnforcingLock = false
    private var lastUsageWindowEndMs = System.currentTimeMillis() - 3_000L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Device Protection Active")
            .setContentText("Installment security monitor & offline lock guard running.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startMonitorLoop()
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startMonitorLoop() {
        if (monitorJob?.isActive == true) return
        val policyStore = DpcLocalPolicyStore(applicationContext)
        val repository = FinanceRepository(applicationContext)
        val dpcManager = DeviceControlManager(applicationContext)

        monitorJob = serviceScope.launch {
            while (isActive) {
                try {
                    val snapshot = policyStore.readSnapshot()
                    val isReleased = snapshot.deviceLockStatus == DeviceLockStatus.RELEASED.name
                    val hasActiveFinance = snapshot.customerId.isNotBlank() &&
                        !isReleased &&
                        (snapshot.remainingBalancePkr > 0L || snapshot.shouldEnforceLock())

                    if (!hasActiveFinance) {
                        ServiceCompat.stopForeground(this@LockMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }

                    val now = System.currentTimeMillis()
                    val tamperTarget = detectTamperActivity(now)
                    if (tamperTarget != null) {
                        Log.w(TAG, "Tamper activity detected: $tamperTarget")
                        if (now - lastTamperReportEpochMs >= 10_000L) {
                            lastTamperReportEpochMs = now
                            policyStore.recordTamperDetection(tamperTarget, now)
                            if (snapshot.customerId.isNotBlank()) {
                                runCatching {
                                    repository.reportCustomerTamperAttempt(
                                        customerId = snapshot.customerId,
                                        reason = tamperTarget
                                    )
                                }
                            }
                        }
                        launchLockScreen(tamperTarget)
                    } else if (snapshot.shouldEnforceLock(now)) {
                        val overdueAmount = snapshot.computeEffectiveOverdueAmount(now)
                        val effectiveShop = snapshot.shopName.ifBlank { "Smart Mobile Finance" }
                        if (!snapshot.localAutoLocked || snapshot.lockMessage.isBlank()) {
                            policyStore.setLocalAutoLocked(true, overdueAmount)
                        }
                        if (!wasEnforcingLock) {
                            wasEnforcingLock = true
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
                                context = applicationContext,
                                shopName = effectiveShop,
                                overdueAmountPkr = overdueAmount,
                                adminPhone = snapshot.adminPhone
                            )
                        }
                        val currentForegroundPkg = latestForegroundPackage(now)
                        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                        val isScreenInteractive = pm?.isInteractive ?: true
                        val leftApp = currentForegroundPkg != null && currentForegroundPkg != packageName
                        val lockOverlayMissing = !DeviceLockActivity.isForegroundActive &&
                            isScreenInteractive &&
                            (now - lastLockRelaunchEpochMs >= 2_500L)
                        if (leftApp || lockOverlayMissing) {
                            lastLockRelaunchEpochMs = now
                            launchLockScreen("Installment overdue lock enforced")
                        }
                    } else {
                        wasEnforcingLock = false
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Monitor tick error: ${e.message}")
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun launchLockScreen(reason: String) {
        val lockIntent = Intent(applicationContext, DeviceLockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_TAMPER_REASON, reason)
        }
        runCatching { startActivity(lockIntent) }
    }

    private fun detectTamperActivity(nowMs: Long): String? {
        if (!hasUsageStatsPermission(applicationContext)) return null
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val start = (nowMs - 4_500L).coerceAtLeast(lastUsageWindowEndMs - 500L)
        val events = runCatching { usm.queryEvents(start, nowMs) }.getOrNull() ?: return null
        lastUsageWindowEndMs = nowMs

        val event = UsageEvents.Event()
        var matchedReason: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                val pkg = event.packageName.orEmpty()
                val cls = event.className.orEmpty()
                val isAdminOrAppInfo = (pkg == "com.android.settings" && (
                    cls.contains("DeviceAdminAdd", ignoreCase = true) ||
                        cls.contains("DeviceAdmin", ignoreCase = true) ||
                        cls.contains("InstalledAppDetails", ignoreCase = true) ||
                        cls.contains("AppInfoDashboardActivity", ignoreCase = true)
                    ))
                val isUninstaller = (pkg.contains("packageinstaller", ignoreCase = true) && (
                    cls.contains("Uninstall", ignoreCase = true)
                    ))
                if (isAdminOrAppInfo) {
                    matchedReason = "Attempted opening Settings Device Admin / App Info ($cls)"
                } else if (isUninstaller) {
                    matchedReason = "Attempted launching package uninstaller ($cls)"
                }
            }
        }
        return matchedReason
    }

    private fun latestForegroundPackage(nowMs: Long): String? {
        if (!hasUsageStatsPermission(applicationContext)) return null
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val events = runCatching { usm.queryEvents(nowMs - 6_000L, nowMs) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPkg = event.packageName
            }
        }
        return latestPkg
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Device Security Guard",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps financed device lock & anti-tamper guard active."
                }
            )
        }
    }

    companion object {
        private const val TAG = "LockMonitorService"
        private const val CHANNEL_ID = "lock_guard_channel"
        private const val NOTIFICATION_ID = 4108
        private const val POLL_INTERVAL_MS = 1_500L
        const val EXTRA_TAMPER_REASON = "extra_tamper_reason"

        fun hasOverlayPermission(context: Context): Boolean {
            return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        }

        fun hasUsageStatsPermission(context: Context): Boolean {
            return try {
                val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                    ?: return false
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName
                    )
                }
                mode == AppOpsManager.MODE_ALLOWED
            } catch (_: Exception) {
                false
            }
        }

        fun buildOverlaySettingsIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        }

        fun buildUsageAccessSettingsIntent(): Intent {
            return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }

        fun startIfNeeded(context: Context) {
            val appCtx = context.applicationContext
            val snapshot = DpcLocalPolicyStore(appCtx).readSnapshot()
            val isReleased = snapshot.deviceLockStatus == DeviceLockStatus.RELEASED.name
            val needed = snapshot.customerId.isNotBlank() &&
                !isReleased &&
                (snapshot.remainingBalancePkr > 0L || snapshot.shouldEnforceLock())
            if (!needed) {
                stop(appCtx)
                return
            }
            val intent = Intent(appCtx, LockMonitorService::class.java)
            runCatching { ContextCompat.startForegroundService(appCtx, intent) }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runCatching { appCtx.stopService(Intent(appCtx, LockMonitorService::class.java)) }
        }
    }
}
