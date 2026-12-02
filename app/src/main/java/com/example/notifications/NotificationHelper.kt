package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.InstallmentCalculator
import com.example.ui.lock.DeviceLockActivity

object NotificationHelper {

    const val CHANNEL_ADMIN_INSTALLMENTS = "admin_installments"
    const val CHANNEL_CUSTOMER_LOCK = "customer_lock_alerts"
    const val CHANNEL_GPS_SERVICE = "gps_protection_service"
    const val CHANNEL_CUSTOMER_REMINDERS = "customer_due_reminders"

    private fun pendingIntentImmutableFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val adminChannel = NotificationChannel(
            CHANNEL_ADMIN_INSTALLMENTS,
            "Admin Installment & Overdue Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for today's, upcoming, and overdue customer installments with phone numbers."
        }

        val lockChannel = NotificationChannel(
            CHANNEL_CUSTOMER_LOCK,
            "Device Protection & Lock Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Critical alerts when an installment is overdue or device lock is enforced."
        }

        val gpsChannel = NotificationChannel(
            CHANNEL_GPS_SERVICE,
            context.getString(R.string.gps_service_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status indicator while installment GPS recovery protection is active."
            setShowBadge(false)
        }

        val customerReminderChannel = NotificationChannel(
            CHANNEL_CUSTOMER_REMINDERS,
            "Installment Due Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Timely payment reminders before and on your monthly installment due date."
        }

        nm.createNotificationChannels(listOf(adminChannel, lockChannel, gpsChannel, customerReminderChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildLocationForegroundNotification(context: Context, shopName: String): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            1001,
            openIntent,
            pendingIntentImmutableFlag()
        )
        return NotificationCompat.Builder(context, CHANNEL_GPS_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(shopName.ifBlank { context.getString(R.string.gps_service_notification_title) })
            .setContentText(context.getString(R.string.gps_service_notification_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .build()
    }

    fun buildGatewayForegroundNotification(context: Context, sentCount: Int): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            1009,
            openIntent,
            pendingIntentImmutableFlag()
        )
        return NotificationCompat.Builder(context, CHANNEL_GPS_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle("Central OTP SMS Gateway Active")
            .setContentText("Dispatching verification OTP codes • $sentCount sent in this session")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPending)
            .build()
    }

    fun showAdminInstallmentNotification(
        context: Context,
        notificationId: Int,
        customerCode: String,
        customerName: String,
        customerPhone: String,
        statusLabel: String,
        amountPkr: Long,
        dueDateLabel: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            pendingIntentImmutableFlag()
        )

        val title = "$statusLabel: $customerName ($customerCode)"
        val body = "${InstallmentCalculator.formatPkr(amountPkr)} due $dueDateLabel • Phone: $customerPhone"

        val builder = NotificationCompat.Builder(context, CHANNEL_ADMIN_INSTALLMENTS)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)

        if (customerPhone.isNotBlank()) {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customerPhone.trim()}"))
            val dialPending = PendingIntent.getActivity(
                context,
                notificationId + 50_000,
                dialIntent,
                pendingIntentImmutableFlag()
            )
            builder.addAction(0, "Call $customerPhone", dialPending)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showCustomerDueReminderNotification(
        context: Context,
        shopName: String,
        amountPkr: Long,
        dueDateLabel: String,
        statusTitle: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            2005,
            openIntent,
            pendingIntentImmutableFlag()
        )

        val cleanShop = shopName.ifBlank { "Smart Mobile Finance" }
        val body = "Qist of ${InstallmentCalculator.formatPkr(amountPkr)} is $dueDateLabel. Pay on time to keep your phone unlocked ($cleanShop)."
        val notification = NotificationCompat.Builder(context, CHANNEL_CUSTOMER_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(statusTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(2005, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showCustomerLockNotification(
        context: Context,
        shopName: String,
        overdueAmountPkr: Long,
        adminPhone: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val lockIntent = Intent(context, DeviceLockActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            2002,
            lockIntent,
            pendingIntentImmutableFlag()
        )

        val body = "Installment overdue (${InstallmentCalculator.formatPkr(overdueAmountPkr)}). Contact $shopName at $adminPhone to unlock."
        val notification = NotificationCompat.Builder(context, CHANNEL_CUSTOMER_LOCK)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle("Device Locked — Overdue Installment")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(2002, notification)
        } catch (_: SecurityException) {
        }
    }
}
