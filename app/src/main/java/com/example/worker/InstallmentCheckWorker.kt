package com.example.worker

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.FirebaseInitializer
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.UserRole
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceControlManager
import com.example.dca.DpcLocalPolicyStore
import com.example.location.LocationTrackingManager
import com.example.notifications.NotificationHelper
import com.example.ui.lock.DeviceLockActivity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class InstallmentCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val context = applicationContext
            val firebaseReady = FirebaseInitializer.ensureInitialized(context)
            val policyStore = DpcLocalPolicyStore(context)
            val locationManager = LocationTrackingManager(context)
            val currentUser = if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
            val repository = if (firebaseReady && currentUser != null) {
                runCatching { FinanceRepository(context) }.getOrNull()
            } else {
                null
            }

            val snapshot = policyStore.readSnapshot()
            val now = System.currentTimeMillis()

            when (snapshot.userRole) {
                UserRole.CUSTOMER.name -> {
                    var resolvedOwnerUid: String? = null
                    if (currentUser != null && repository != null) {
                        repository.fetchCustomerOnceByUid(currentUser.uid)
                            .onSuccess { customer ->
                                if (customer != null) {
                                    policyStore.syncCustomerRecord(customer)
                                    resolvedOwnerUid = customer.ownerUid
                                }
                            }
                        repository.fetchBusinessContactConfigOnce(resolvedOwnerUid)
                            .onSuccess { policyStore.syncBusinessContact(it) }
                    }
                    val updatedSnapshot = policyStore.readSnapshot()
                    com.example.dca.LockMonitorService.startIfNeeded(context)
                    if (!updatedSnapshot.gpsConsentGranted ||
                        updatedSnapshot.deviceLockStatus == DeviceLockStatus.RELEASED.name
                    ) {
                        locationManager.stopForegroundLocationService()
                    } else if (locationManager.hasForegroundLocationPermission()) {
                        locationManager.startForegroundLocationService(fromBackground = true)
                    }

                    if (updatedSnapshot.shouldEnforceLock(now)) {
                        val overdueAmount = updatedSnapshot.computeEffectiveOverdueAmount(now)
                        policyStore.setLocalAutoLocked(true, overdueAmount)

                        val dpcManager = DeviceControlManager(context)
                        if (dpcManager.isDeviceOwnerApp()) {
                            dpcManager.enforceStrictDeviceOwnerPolicies()
                        }
                        val effectiveShop = updatedSnapshot.shopName.ifBlank { "Smart Mobile Finance" }
                        dpcManager.applyLockNow(
                            "$effectiveShop: Overdue installment " +
                                "${InstallmentCalculator.formatPkr(overdueAmount)}. ${updatedSnapshot.adminPhone}"
                        )

                        NotificationHelper.showCustomerLockNotification(
                            context = context,
                            shopName = effectiveShop,
                            overdueAmountPkr = overdueAmount,
                            adminPhone = updatedSnapshot.adminPhone
                        )

                        val lockIntent = Intent(context, DeviceLockActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        try {
                            context.startActivity(lockIntent)
                        } catch (_: Exception) {
                            // On Android 10+ background activity launch restrictions may block startActivity when backgrounded;
                            // high-priority notification & next foreground transition handle displaying the lock screen.
                        }
                    } else if (updatedSnapshot.remainingBalancePkr > 0L && updatedSnapshot.nextPaymentDateEpochMs > 0L) {
                        val reminderPrefs = policyStore.readShopReminderSettings()
                        val daysAhead = reminderPrefs.remindDaysBeforeDue.coerceIn(0, 14)
                        val startToday = startOfDayEpochMs(now)
                        val dueDayStart = startOfDayEpochMs(updatedSnapshot.nextPaymentDateEpochMs)
                        val diffDays = ((dueDayStart - startToday) / (24L * 60L * 60L * 1000L)).toInt()
                        val shouldNotify = when {
                            diffDays < 0 && reminderPrefs.remindOnOverdue -> true
                            diffDays == 0 && reminderPrefs.remindOnDueDate -> true
                            diffDays in 1..daysAhead -> true
                            else -> false
                        }
                        if (shouldNotify && policyStore.markAlertSentToday("cust_due_reminder_${updatedSnapshot.customerId}_$diffDays")) {
                            val dueLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(updatedSnapshot.nextPaymentDateEpochMs))
                            val statusTitle = when {
                                diffDays < 0 -> "Installment Overdue Reminder"
                                diffDays == 0 -> "Installment Due Today"
                                else -> "Upcoming Installment in $diffDays Day(s)"
                            }
                            NotificationHelper.showCustomerDueReminderNotification(
                                context = context,
                                shopName = updatedSnapshot.shopName,
                                amountPkr = updatedSnapshot.monthlyInstallmentPkr.coerceAtMost(updatedSnapshot.remainingBalancePkr),
                                dueDateLabel = dueLabel,
                                statusTitle = statusTitle
                            )
                        }
                    }
                }

                UserRole.ADMIN.name -> {
                    if (currentUser != null && repository != null) {
                        repository.fetchBusinessContactConfigOnce()
                            .onSuccess { policyStore.syncBusinessContact(it) }
                        repository.fetchAllCustomersOnce().onSuccess { customers ->
                            processAdminInstallmentAlerts(
                                context = context,
                                repository = repository,
                                policyStore = policyStore,
                                customers = customers,
                                now = now
                            )
                        }
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "InstallmentCheckWorker failed safely: ${e.message}", e)
            Result.success()
        }
    }

    companion object {
        private const val TAG = "InstallmentCheckWorker"
        private const val PERIODIC_WORK_NAME = "smart_finance_daily_installment_check"
        private const val IMMEDIATE_WORK_NAME = "smart_finance_immediate_installment_check"

        fun scheduleDailyCheck(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<InstallmentCheckWorker>(24, TimeUnit.HOURS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "scheduleDailyCheck skipped safely: ${e.message}")
            }
        }

        fun triggerImmediateCheck(context: Context) {
            try {
                val request = OneTimeWorkRequestBuilder<InstallmentCheckWorker>().build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            } catch (e: Exception) {
                Log.w(TAG, "triggerImmediateCheck skipped safely: ${e.message}")
            }
        }

        suspend fun processAdminInstallmentAlerts(
            context: Context,
            repository: FinanceRepository?,
            policyStore: DpcLocalPolicyStore,
            customers: List<CustomerRecord>,
            now: Long = System.currentTimeMillis()
        ) {
            val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.US)
            val reminderSettings = policyStore.readShopReminderSettings()
            val shopName = policyStore.readSnapshot().shopName.ifBlank { "Smart Mobile Finance" }
            val startOfToday = startOfDayEpochMs(now)
            val endOfToday = startOfToday + 24L * 60L * 60L * 1000L - 1L
            val daysAheadWindow = reminderSettings.remindDaysBeforeDue.coerceIn(0, 14)
            val upcomingEnd = startOfToday + (daysAheadWindow.toLong() + 1L) * 24L * 60L * 60L * 1000L - 1L

            customers.forEach { customer ->
                if (customer.archived ||
                    customer.remainingBalancePkr <= 0L ||
                    customer.deviceLockStatus == DeviceLockStatus.RELEASED.name
                ) {
                    return@forEach
                }

                val (computedStatus, computedOverdue, isPastGrace) =
                    InstallmentCalculator.computeOverdueStatus(customer, now)
                val dueEpoch = customer.nextPaymentDateEpochMs
                if (dueEpoch <= 0L) return@forEach

                val amountDue = if (computedOverdue > 0L) {
                    computedOverdue
                } else {
                    customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
                }
                val dueLabel = dateFormatter.format(Date(dueEpoch))

                val alertStatus: String? = when {
                    (computedStatus == FinancingStatus.OVERDUE || isPastGrace) && reminderSettings.remindOnOverdue -> "OVERDUE"
                    dueEpoch in startOfToday..endOfToday && reminderSettings.remindOnDueDate -> "DUE TODAY"
                    daysAheadWindow > 0 && dueEpoch in (endOfToday + 1L)..upcomingEnd -> "UPCOMING"
                    else -> null
                }

                if (alertStatus != null) {
                    val dedupeKey = "${customer.id}_$alertStatus"
                    if (policyStore.markAlertSentToday(dedupeKey)) {
                        val notifId = (abs(customer.id.hashCode()) % 40_000) + 10_000
                        NotificationHelper.showAdminInstallmentNotification(
                            context = context,
                            notificationId = notifId,
                            customerCode = customer.customerCode,
                            customerName = customer.fullName,
                            customerPhone = customer.primaryPhone,
                            statusLabel = alertStatus,
                            amountPkr = amountDue,
                            dueDateLabel = dueLabel
                        )
                        val category = when (alertStatus) {
                            "OVERDUE" -> "ADMIN_OVERDUE_ALERT"
                            "DUE TODAY" -> "ADMIN_DUE_TODAY_ALERT"
                            else -> "ADMIN_UPCOMING_ALERT"
                        }
                        repository?.createAdminInstallmentAlertNotification(
                            customer = customer,
                            category = category,
                            title = "$alertStatus: ${customer.fullName} (${customer.customerCode})",
                            message = "${InstallmentCalculator.formatPkr(amountDue)} due $dueLabel • Phone: ${customer.primaryPhone}" +
                                (customer.secondaryPhone?.takeIf { it.isNotBlank() }?.let { " / $it" } ?: "")
                        )
                        // Tier 2 Per-Shop Isolation: auto-dispatch customer reminder strictly from Shop Owner's own device SIM
                        if (reminderSettings.autoSendSimReminders &&
                            com.example.util.SimSmsHelper.hasSendSmsPermission(context)
                        ) {
                            val smsMsg = com.example.util.SimSmsHelper.buildKhataReminderSms(
                                shopName = shopName,
                                customerName = customer.fullName,
                                remainingPkr = amountDue,
                                dueDateLabel = dueLabel
                            )
                            com.example.util.SimSmsHelper.sendDirectSimSms(
                                context = context,
                                rawPhone = customer.primaryPhone,
                                message = smsMsg
                            )
                        }
                    }
                }
            }
        }

        private fun startOfDayEpochMs(epochMs: Long): Long {
            return Calendar.getInstance().apply {
                timeInMillis = epochMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
    }
}
