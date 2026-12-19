package com.example.dca

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.QrProvisioningConfig
import com.example.data.model.ShopReminderSettings
import com.example.data.model.UserRole
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalPolicySnapshot(
    val userRole: String = "",
    val customerId: String = "",
    val customerCode: String = "",
    val customerFullName: String = "",
    val customerPhone: String = "",
    val imei1: String = "",
    val totalPricePkr: Long = 0L,
    val remainingBalancePkr: Long = 0L,
    val monthlyInstallmentPkr: Long = 0L,
    val nextPaymentDateEpochMs: Long = 0L,
    val gracePeriodDays: Long = 3L,
    val overdueAmountPkr: Long = 0L,
    val deviceLockStatus: String = DeviceLockStatus.UNLOCKED.name,
    val isLocked: Boolean = false,
    val lockMessage: String = "",
    val financingStatus: String = FinancingStatus.ACTIVE.name,
    val uninstallProtected: Boolean = false,
    val gpsConsentGranted: Boolean = false,
    val gpsSharingActive: Boolean = false,
    val localAutoLocked: Boolean = false,
    val adminBypassUntilEpochMs: Long = 0L,
    val shopName: String = "",
    val adminOwnerName: String = "",
    val adminPhone: String = "",
    val masterPinHash: String = "",
    val lastTamperReason: String = "",
    val lastTamperEpochMs: Long = 0L,
    val shopLogoBase64: String = "",
    val jazzCashTitle: String = "",
    val jazzCashNumber: String = "",
    val easyPaisaTitle: String = "",
    val easyPaisaNumber: String = "",
    val bankName: String = "",
    val bankAccountTitle: String = "",
    val bankIban: String = "",
    val supportNote: String = ""
) {
    fun hasMasterPinConfigured(): Boolean = masterPinHash.isNotBlank() && masterPinHash.contains('$')

    fun isBypassActive(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        adminBypassUntilEpochMs > nowEpochMs

    fun computeEffectiveOverdueAmount(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (overdueAmountPkr > 0L) return overdueAmountPkr.coerceAtMost(remainingBalancePkr.coerceAtLeast(overdueAmountPkr))
        if (remainingBalancePkr <= 0L) return 0L
        return monthlyInstallmentPkr.coerceAtMost(remainingBalancePkr)
    }

    fun shouldEnforceLock(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (deviceLockStatus == DeviceLockStatus.RELEASED.name) return false
        if (financingStatus == FinancingStatus.COMPLETED.name) return false
        if (totalPricePkr > 0L && remainingBalancePkr <= 0L) return false
        if (isBypassActive(nowEpochMs)) return false
        if (isLocked || deviceLockStatus == DeviceLockStatus.LOCKED.name) return true
        if (localAutoLocked && remainingBalancePkr > 0L) return true
        if (customerId.isNotBlank() &&
            remainingBalancePkr > 0L &&
            nextPaymentDateEpochMs > 0L &&
            financingStatus != FinancingStatus.ARCHIVED.name
        ) {
            val graceMs = gracePeriodDays.coerceIn(0L, 30L) * 24L * 60L * 60L * 1000L
            if (nowEpochMs > nextPaymentDateEpochMs + graceMs) {
                return true
            }
        }
        return false
    }
}

object MasterPinCrypto {
    private val random = SecureRandom()

    fun hashPin(pin: String, fixedSaltHex: String? = null): String {
        val clean = pin.trim()
        require(clean.length in 4..12) { "Admin Master PIN must be 4 to 12 characters." }
        val saltHex = fixedSaltHex ?: ByteArray(16).also { random.nextBytes(it) }.toHexString()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$clean".toByteArray(Charsets.UTF_8))
        return "$saltHex$${digest.toHexString()}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        val clean = pin.trim()
        if (clean.isEmpty() || storedHash.isBlank()) return false
        val parts = storedHash.split('$', limit = 2)
        if (parts.size != 2) return false
        val expected = hashPin(clean, parts[0])
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02x".format(it) }
}

class DpcLocalPolicyStore(context: Context) {
    private val appContext = context.applicationContext
    val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readSnapshot(): LocalPolicySnapshot {
        return LocalPolicySnapshot(
            userRole = prefs.getString(KEY_USER_ROLE, "").orEmpty(),
            customerId = prefs.getString(KEY_CUSTOMER_ID, "").orEmpty(),
            customerCode = prefs.getString(KEY_CUSTOMER_CODE, "").orEmpty(),
            customerFullName = prefs.getString(KEY_CUSTOMER_NAME, "").orEmpty(),
            customerPhone = prefs.getString(KEY_CUSTOMER_PHONE, "").orEmpty(),
            imei1 = prefs.getString(KEY_IMEI1, "").orEmpty(),
            totalPricePkr = prefs.getLong(KEY_TOTAL_PRICE, 0L),
            remainingBalancePkr = prefs.getLong(KEY_REMAINING_BAL, 0L),
            monthlyInstallmentPkr = prefs.getLong(KEY_MONTHLY_INST, 0L),
            nextPaymentDateEpochMs = prefs.getLong(KEY_NEXT_DUE, 0L),
            gracePeriodDays = prefs.getLong(KEY_GRACE_DAYS, 3L),
            overdueAmountPkr = prefs.getLong(KEY_OVERDUE_AMT, 0L),
            deviceLockStatus = prefs.getString(KEY_LOCK_STATUS, DeviceLockStatus.UNLOCKED.name).orEmpty(),
            isLocked = prefs.getBoolean(KEY_IS_LOCKED, false),
            lockMessage = prefs.getString(KEY_LOCK_MESSAGE, "").orEmpty(),
            financingStatus = prefs.getString(KEY_FINANCING_STATUS, FinancingStatus.ACTIVE.name).orEmpty(),
            uninstallProtected = prefs.getBoolean(KEY_UNINSTALL_PROTECTED, false),
            gpsConsentGranted = prefs.getBoolean(KEY_GPS_CONSENT, false),
            gpsSharingActive = prefs.getBoolean(KEY_GPS_ACTIVE, false),
            localAutoLocked = prefs.getBoolean(KEY_LOCAL_AUTO_LOCKED, false),
            adminBypassUntilEpochMs = prefs.getLong(KEY_ADMIN_BYPASS_UNTIL, 0L),
            shopName = prefs.getString(KEY_SHOP_NAME, "").orEmpty(),
            adminOwnerName = prefs.getString(KEY_ADMIN_OWNER_NAME, "").orEmpty(),
            adminPhone = prefs.getString(KEY_ADMIN_PHONE, "").orEmpty(),
            masterPinHash = prefs.getString(KEY_MASTER_PIN_HASH, "").orEmpty(),
            lastTamperReason = prefs.getString(KEY_LAST_TAMPER_REASON, "").orEmpty(),
            lastTamperEpochMs = prefs.getLong(KEY_LAST_TAMPER_MS, 0L),
            shopLogoBase64 = prefs.getString(KEY_SHOP_LOGO_BASE64, "").orEmpty(),
            jazzCashTitle = prefs.getString(KEY_JAZZCASH_TITLE, "").orEmpty(),
            jazzCashNumber = prefs.getString(KEY_JAZZCASH_NUMBER, "").orEmpty(),
            easyPaisaTitle = prefs.getString(KEY_EASYPAISA_TITLE, "").orEmpty(),
            easyPaisaNumber = prefs.getString(KEY_EASYPAISA_NUMBER, "").orEmpty(),
            bankName = prefs.getString(KEY_BANK_NAME, "").orEmpty(),
            bankAccountTitle = prefs.getString(KEY_BANK_TITLE, "").orEmpty(),
            bankIban = prefs.getString(KEY_BANK_IBAN, "").orEmpty(),
            supportNote = prefs.getString(KEY_SUPPORT_NOTE, "").orEmpty()
        )
    }

    fun setUserRole(role: UserRole) {
        prefs.edit().putString(KEY_USER_ROLE, role.name).commit()
    }

    fun syncCustomerRecord(customer: CustomerRecord, lockMessageOverride: String? = null) {
        val now = System.currentTimeMillis()
        val (computedStatus, computedOverdue, isPastGrace) = InstallmentCalculator.computeOverdueStatus(customer, now)
        val shouldClearLocalAutoLock = customer.remainingBalancePkr <= 0L ||
            customer.deviceLockStatus == DeviceLockStatus.RELEASED.name ||
            (!isPastGrace && customer.deviceLockStatus == DeviceLockStatus.UNLOCKED.name && !customer.isLocked)
        val effectiveLocked = customer.isLocked || customer.deviceLockStatus == DeviceLockStatus.LOCKED.name
        val effectiveOverdue = maxOf(customer.overdueAmountPkr, computedOverdue)
            .takeIf { it > 0L }
            ?: if (effectiveLocked && customer.remainingBalancePkr > 0L) {
                customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
            } else 0L
        val currentSnapshot = readSnapshot()
        val resolvedMessage = when {
            !lockMessageOverride.isNullOrBlank() -> lockMessageOverride.trim()
            effectiveLocked || isPastGrace -> buildOfflineLockMessage(
                shopName = currentSnapshot.shopName,
                adminPhone = currentSnapshot.adminPhone,
                overdueAmountPkr = effectiveOverdue,
                nextDueEpochMs = customer.nextPaymentDateEpochMs
            )
            else -> ""
        }

        prefs.edit().apply {
            putString(KEY_USER_ROLE, UserRole.CUSTOMER.name)
            putString(KEY_CUSTOMER_ID, customer.id)
            putString(KEY_CUSTOMER_CODE, customer.customerCode)
            putString(KEY_CUSTOMER_NAME, customer.fullName)
            putString(KEY_CUSTOMER_PHONE, customer.primaryPhone)
            putString(KEY_IMEI1, customer.imei1)
            putLong(KEY_TOTAL_PRICE, customer.totalPricePkr)
            putLong(KEY_REMAINING_BAL, customer.remainingBalancePkr)
            putLong(KEY_MONTHLY_INST, customer.monthlyInstallmentPkr)
            putLong(KEY_NEXT_DUE, customer.nextPaymentDateEpochMs)
            putLong(KEY_GRACE_DAYS, customer.gracePeriodDays)
            putLong(KEY_OVERDUE_AMT, effectiveOverdue)
            putString(KEY_LOCK_STATUS, if (effectiveLocked) DeviceLockStatus.LOCKED.name else customer.deviceLockStatus)
            putBoolean(KEY_IS_LOCKED, effectiveLocked)
            putString(KEY_LOCK_MESSAGE, resolvedMessage)
            putString(KEY_FINANCING_STATUS, computedStatus.name)
            putBoolean(KEY_UNINSTALL_PROTECTED, customer.uninstallProtected)
            putBoolean(KEY_GPS_CONSENT, customer.gpsConsentGranted)
            putBoolean(KEY_GPS_ACTIVE, customer.gpsSharingActive)
            if (shouldClearLocalAutoLock && !effectiveLocked) {
                putBoolean(KEY_LOCAL_AUTO_LOCKED, false)
            }
            if (effectiveLocked) {
                // Admin lock overrides earlier temporary bypass
                putLong(KEY_ADMIN_BYPASS_UNTIL, 0L)
            }
        }.commit()
    }

    fun syncBusinessContact(config: BusinessContactConfig) {
        val current = readSnapshot()
        val updatedShop = config.shopName.trim()
        val updatedPhone = config.ownerPhone.trim()
        prefs.edit().apply {
            putString(KEY_SHOP_NAME, updatedShop)
            putString(KEY_ADMIN_OWNER_NAME, config.ownerName.trim())
            putString(KEY_ADMIN_PHONE, updatedPhone)
            putString(KEY_JAZZCASH_TITLE, config.jazzCashTitle.trim())
            putString(KEY_JAZZCASH_NUMBER, config.jazzCashNumber.trim())
            putString(KEY_EASYPAISA_TITLE, config.easyPaisaTitle.trim())
            putString(KEY_EASYPAISA_NUMBER, config.easyPaisaNumber.trim())
            putString(KEY_BANK_NAME, config.bankName.trim())
            putString(KEY_BANK_TITLE, config.bankAccountTitle.trim())
            putString(KEY_BANK_IBAN, config.bankIban.trim())
            putString(KEY_SUPPORT_NOTE, config.supportNote.trim())
            putBoolean(KEY_BIOMETRIC_OWNER_LOCK, config.biometricLockEnabled)
            if (config.shopLogoBase64.isNotBlank()) putString(KEY_SHOP_LOGO_BASE64, config.shopLogoBase64)
            if (config.masterPinHash.isNotBlank()) putString(KEY_MASTER_PIN_HASH, config.masterPinHash.trim())
            if (current.isLocked || current.localAutoLocked) {
                putString(
                    KEY_LOCK_MESSAGE,
                    buildOfflineLockMessage(
                        shopName = updatedShop,
                        adminPhone = updatedPhone,
                        overdueAmountPkr = current.computeEffectiveOverdueAmount(),
                        nextDueEpochMs = current.nextPaymentDateEpochMs
                    )
                )
            }
        }.commit()
        if (config.collectors.isNotEmpty()) {
            saveCollectors(config.collectors)
        }
    }

    fun saveShopLogoBase64(base64: String) {
        prefs.edit().putString(KEY_SHOP_LOGO_BASE64, base64.trim()).commit()
    }

    fun readShopLogoBase64(): String =
        prefs.getString(KEY_SHOP_LOGO_BASE64, "").orEmpty()

    fun saveDismissedAnnouncementVersion(version: String) {
        prefs.edit().putString(KEY_DISMISSED_ANNOUNCEMENT_VERSION, version.trim()).apply()
    }

    fun readDismissedAnnouncementVersion(): String =
        prefs.getString(KEY_DISMISSED_ANNOUNCEMENT_VERSION, "").orEmpty()

    fun saveCollectors(collectors: List<String>) {
        val clean = collectors.map { it.trim().replace("|", " ") }
            .filter { it.isNotEmpty() }
            .distinct()
        prefs.edit().putString(KEY_COLLECTORS_PIPE, clean.joinToString("|")).commit()
    }

    fun readCollectors(): List<String> {
        val raw = prefs.getString(KEY_COLLECTORS_PIPE, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("|").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun saveRecoveryFollowUp(followUp: com.example.data.model.RecoveryFollowUp) {
        val recoveryPrefs = appContext.getSharedPreferences(RECOVERY_PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = InstallmentCalculator.encodeRecoveryAuditSummary(
            collector = followUp.assignedCollector,
            promiseDateEpochMs = followUp.promiseDateEpochMs,
            updatedAtEpochMs = followUp.updatedAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            note = followUp.followUpNote
        )
        recoveryPrefs.edit().putString(followUp.customerId, encoded).commit()
    }

    fun readAllRecoveryFollowUps(): Map<String, com.example.data.model.RecoveryFollowUp> {
        val recoveryPrefs = appContext.getSharedPreferences(RECOVERY_PREFS_NAME, Context.MODE_PRIVATE)
        val result = mutableMapOf<String, com.example.data.model.RecoveryFollowUp>()
        recoveryPrefs.all.forEach { (customerId, value) ->
            val raw = value as? String ?: return@forEach
            InstallmentCalculator.parseRecoveryAuditSummary(customerId, raw)?.let { parsed ->
                result[customerId] = parsed
            }
        }
        return result
    }

    fun saveProvisioningExtras(
        customerId: String?,
        customerCode: String?,
        imei1: String?,
        masterPinHash: String?,
        shopName: String?,
        adminPhone: String?
    ) {
        prefs.edit().apply {
            putString(KEY_USER_ROLE, UserRole.CUSTOMER.name)
            if (!customerId.isNullOrBlank()) putString(KEY_CUSTOMER_ID, customerId)
            if (!customerCode.isNullOrBlank()) putString(KEY_CUSTOMER_CODE, customerCode)
            if (!imei1.isNullOrBlank()) putString(KEY_IMEI1, imei1)
            if (!masterPinHash.isNullOrBlank()) putString(KEY_MASTER_PIN_HASH, masterPinHash)
            if (!shopName.isNullOrBlank()) putString(KEY_SHOP_NAME, shopName)
            if (!adminPhone.isNullOrBlank()) putString(KEY_ADMIN_PHONE, adminPhone)
            putBoolean(KEY_UNINSTALL_PROTECTED, true)
        }.commit()
    }

    fun setLocalAutoLocked(
        locked: Boolean,
        overdueAmountPkr: Long? = null,
        lockMessageOverride: String? = null
    ) {
        val current = readSnapshot()
        val effectiveOverdue = overdueAmountPkr ?: current.computeEffectiveOverdueAmount()
        val msg = when {
            !locked -> ""
            !lockMessageOverride.isNullOrBlank() -> lockMessageOverride.trim()
            else -> buildOfflineLockMessage(
                shopName = current.shopName,
                adminPhone = current.adminPhone,
                overdueAmountPkr = effectiveOverdue,
                nextDueEpochMs = current.nextPaymentDateEpochMs
            )
        }
        prefs.edit().apply {
            putBoolean(KEY_LOCAL_AUTO_LOCKED, locked)
            if (overdueAmountPkr != null) putLong(KEY_OVERDUE_AMT, overdueAmountPkr)
            if (locked) {
                putString(KEY_LOCK_MESSAGE, msg)
            } else if (!current.isLocked) {
                putString(KEY_LOCK_MESSAGE, "")
            }
        }.commit()
    }

    fun setMasterPinHash(hash: String) {
        prefs.edit().putString(KEY_MASTER_PIN_HASH, hash.trim()).commit()
    }

    fun verifyStoredMasterPin(pin: String): Boolean {
        val hash = prefs.getString(KEY_MASTER_PIN_HASH, "").orEmpty()
        return MasterPinCrypto.verifyPin(pin, hash)
    }

    fun grantAdminBypass(durationMs: Long = 12L * 60L * 60L * 1000L) {
        prefs.edit()
            .putLong(KEY_ADMIN_BYPASS_UNTIL, System.currentTimeMillis() + durationMs)
            .putBoolean(KEY_LOCAL_AUTO_LOCKED, false)
            .commit()
    }

    fun recordTamperDetection(reason: String, epochMs: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_LAST_TAMPER_REASON, reason.take(180))
            .putLong(KEY_LAST_TAMPER_MS, epochMs)
            .commit()
    }

    fun isBiometricOwnerLockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_OWNER_LOCK, false)

    fun setBiometricOwnerLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_OWNER_LOCK, enabled).commit()
    }

    fun isCentralSmsGatewayActive(): Boolean = prefs.getBoolean(KEY_CENTRAL_SMS_GATEWAY_ACTIVE, false)

    fun setCentralSmsGatewayActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_CENTRAL_SMS_GATEWAY_ACTIVE, active).commit()
    }

    fun readShopReminderSettings(): ShopReminderSettings = ShopReminderSettings(
        shopContactPhone = prefs.getString(KEY_SHOP_REMINDER_PHONE, "").orEmpty(),
        autoSendSimReminders = prefs.getBoolean(KEY_AUTO_SIM_REMINDERS, false),
        whatsappRemindersEnabled = prefs.getBoolean(KEY_WA_REMINDERS_ENABLED, true),
        remindDaysBeforeDue = prefs.getInt(KEY_REMIND_DAYS_BEFORE, 2).coerceIn(0, 14),
        remindOnDueDate = prefs.getBoolean(KEY_REMIND_ON_DUE_DATE, true),
        remindOnOverdue = prefs.getBoolean(KEY_REMIND_ON_OVERDUE, true)
    )

    fun saveShopReminderSettings(settings: ShopReminderSettings) {
        prefs.edit()
            .putString(KEY_SHOP_REMINDER_PHONE, settings.shopContactPhone.trim())
            .putBoolean(KEY_AUTO_SIM_REMINDERS, settings.autoSendSimReminders)
            .putBoolean(KEY_WA_REMINDERS_ENABLED, settings.whatsappRemindersEnabled)
            .putInt(KEY_REMIND_DAYS_BEFORE, settings.remindDaysBeforeDue.coerceIn(0, 14))
            .putBoolean(KEY_REMIND_ON_DUE_DATE, settings.remindOnDueDate)
            .putBoolean(KEY_REMIND_ON_OVERDUE, settings.remindOnOverdue)
            .commit()
    }

    fun readQrProvisioningConfig(): QrProvisioningConfig {
        val savedUrl = prefs.getString(KEY_QR_APK_URL, "").orEmpty().trim()
        return QrProvisioningConfig(
            apkDownloadUrl = savedUrl.ifBlank { QrProvisioningConfig.DEFAULT_GITHUB_APK_URL },
            checksum = prefs.getString(KEY_QR_CHECKSUM, "").orEmpty(),
            usePackageChecksum = prefs.getBoolean(KEY_QR_USE_PACKAGE_CHECKSUM, false),
            wifiSsid = prefs.getString(KEY_QR_WIFI_SSID, "").orEmpty(),
            wifiPassword = prefs.getString(KEY_QR_WIFI_PASS, "").orEmpty(),
            supportPhone = prefs.getString(KEY_QR_SUPPORT_PHONE, "").orEmpty(),
            updatedByUid = prefs.getString(KEY_QR_UPDATED_BY_UID, "").orEmpty(),
            updatedAtEpochMs = prefs.getLong(KEY_QR_UPDATED_AT, 0L)
        )
    }

    fun saveQrProvisioningConfig(config: QrProvisioningConfig) {
        val cleanUrl = config.apkDownloadUrl.trim().ifBlank { QrProvisioningConfig.DEFAULT_GITHUB_APK_URL }
        val updatedAt = if (config.updatedAtEpochMs > 0L) config.updatedAtEpochMs else System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_QR_APK_URL, cleanUrl)
            .putString(KEY_QR_CHECKSUM, config.checksum.trim())
            .putBoolean(KEY_QR_USE_PACKAGE_CHECKSUM, config.usePackageChecksum)
            .putString(KEY_QR_WIFI_SSID, config.wifiSsid.trim())
            .putString(KEY_QR_WIFI_PASS, config.wifiPassword)
            .putString(KEY_QR_SUPPORT_PHONE, config.supportPhone.trim())
            .putString(KEY_QR_UPDATED_BY_UID, config.updatedByUid.trim())
            .putLong(KEY_QR_UPDATED_AT, updatedAt)
            .commit()
    }

    fun markAlertSentToday(dedupeKey: String): Boolean {
        val todayStamp = android.text.format.DateFormat.format("yyyyMMdd", System.currentTimeMillis()).toString()
        val storedDay = prefs.getString(KEY_NOTIF_DAY, "")
        val existingSet = if (storedDay == todayStamp) {
            prefs.getStringSet(KEY_NOTIF_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        } else {
            mutableSetOf()
        }
        if (existingSet.contains(dedupeKey)) return false
        existingSet.add(dedupeKey)
        prefs.edit()
            .putString(KEY_NOTIF_DAY, todayStamp)
            .putStringSet(KEY_NOTIF_KEYS, existingSet)
            .apply()
        return true
    }

    companion object {
        private const val PREFS_NAME = "smart_finance_dpc_policy"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_CUSTOMER_ID = "customer_id"
        private const val KEY_CUSTOMER_CODE = "customer_code"
        private const val KEY_CUSTOMER_NAME = "customer_name"
        private const val KEY_CUSTOMER_PHONE = "customer_phone"
        private const val KEY_IMEI1 = "imei1"
        private const val KEY_TOTAL_PRICE = "total_price_pkr"
        private const val KEY_REMAINING_BAL = "remaining_balance_pkr"
        private const val KEY_MONTHLY_INST = "monthly_installment_pkr"
        private const val KEY_NEXT_DUE = "next_payment_date_ms"
        private const val KEY_GRACE_DAYS = "grace_period_days"
        private const val KEY_OVERDUE_AMT = "overdue_amount_pkr"
        private const val KEY_LOCK_STATUS = "device_lock_status"
        private const val KEY_IS_LOCKED = "is_locked"
        private const val KEY_LOCK_MESSAGE = "lock_message"
        private const val KEY_FINANCING_STATUS = "financing_status"
        private const val KEY_UNINSTALL_PROTECTED = "uninstall_protected"
        private const val KEY_GPS_CONSENT = "gps_consent_granted"
        private const val KEY_GPS_ACTIVE = "gps_sharing_active"
        private const val KEY_LOCAL_AUTO_LOCKED = "local_auto_locked"
        private const val KEY_ADMIN_BYPASS_UNTIL = "admin_bypass_until_ms"
        private const val KEY_SHOP_NAME = "shop_name"
        private const val KEY_ADMIN_OWNER_NAME = "admin_owner_name"
        private const val KEY_ADMIN_PHONE = "admin_phone"
        private const val KEY_MASTER_PIN_HASH = "master_pin_hash"
        private const val KEY_NOTIF_DAY = "notif_day"
        private const val KEY_NOTIF_KEYS = "notif_keys"
        private const val KEY_LAST_TAMPER_REASON = "last_tamper_reason"
        private const val KEY_LAST_TAMPER_MS = "last_tamper_ms"
        private const val KEY_BIOMETRIC_OWNER_LOCK = "biometric_owner_lock"
        private const val KEY_CENTRAL_SMS_GATEWAY_ACTIVE = "central_sms_gateway_active"
        private const val KEY_SHOP_REMINDER_PHONE = "shop_reminder_phone"
        private const val KEY_AUTO_SIM_REMINDERS = "auto_sim_reminders"
        private const val KEY_WA_REMINDERS_ENABLED = "wa_reminders_enabled"
        private const val KEY_REMIND_DAYS_BEFORE = "remind_days_before"
        private const val KEY_REMIND_ON_DUE_DATE = "remind_on_due_date"
        private const val KEY_REMIND_ON_OVERDUE = "remind_on_overdue"
        private const val KEY_QR_APK_URL = "qr_apk_url"
        private const val KEY_QR_CHECKSUM = "qr_checksum"
        private const val KEY_QR_USE_PACKAGE_CHECKSUM = "qr_use_package_checksum"
        private const val KEY_QR_WIFI_SSID = "qr_wifi_ssid"
        private const val KEY_QR_WIFI_PASS = "qr_wifi_pass"
        private const val KEY_QR_SUPPORT_PHONE = "qr_support_phone"
        private const val KEY_QR_UPDATED_BY_UID = "qr_updated_by_uid"
        private const val KEY_QR_UPDATED_AT = "qr_updated_at_ms"
        private const val KEY_SHOP_LOGO_BASE64 = "shop_logo_base64"
        private const val KEY_JAZZCASH_TITLE = "jazzcash_title"
        private const val KEY_JAZZCASH_NUMBER = "jazzcash_number"
        private const val KEY_EASYPAISA_TITLE = "easypaisa_title"
        private const val KEY_EASYPAISA_NUMBER = "easypaisa_number"
        private const val KEY_BANK_NAME = "bank_name"
        private const val KEY_BANK_TITLE = "bank_title"
        private const val KEY_BANK_IBAN = "bank_iban"
        private const val KEY_SUPPORT_NOTE = "support_note"
        private const val KEY_COLLECTORS_PIPE = "collectors_pipe"
        private const val KEY_DISMISSED_ANNOUNCEMENT_VERSION = "dismissed_announcement_updated_at"
        private const val RECOVERY_PREFS_NAME = "smart_finance_recovery_store"

        fun buildOfflineLockMessage(
            shopName: String,
            adminPhone: String,
            overdueAmountPkr: Long,
            nextDueEpochMs: Long
        ): String {
            val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
            val dueText = if (nextDueEpochMs > 0L) {
                val formattedDate = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(nextDueEpochMs))
                " (Due date: $formattedDate)"
            } else {
                ""
            }
            val contactPart = if (adminPhone.isNotBlank()) " or contact $adminPhone" else ""
            return "$effectiveShop: Device restricted due to overdue installment of " +
                "${InstallmentCalculator.formatPkr(overdueAmountPkr)}$dueText. Please clear your dues$contactPart to unlock."
        }
    }
}
