package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

enum class UserRole { ADMIN, CUSTOMER, UNLINKED_CUSTOMER, PORTAL_SUSPENDED }

enum class DeviceConditionType(val label: String) {
    NEW("New"),
    USED("Used");

    companion object {
        fun fromRaw(raw: String): DeviceConditionType =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class FinancingStatus(val label: String) {
    ACTIVE("Active"),
    OVERDUE("Overdue"),
    COMPLETED("Completed"),
    ARCHIVED("Archived");

    companion object {
        fun fromRaw(raw: String): FinancingStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class CompatibilityTier(val label: String) {
    FULLY_SUPPORTED("Fully Supported"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    NOT_SUPPORTED("Not Supported");

    companion object {
        fun fromRaw(raw: String): CompatibilityTier =
            entries.firstOrNull { it.name == raw } ?: PARTIALLY_SUPPORTED
    }
}

enum class EnrollmentMethod(val label: String) {
    ANDROID_ENTERPRISE_QR("Android Enterprise QR"),
    ZERO_TOUCH("Google Zero-Touch"),
    KNOX_GUARD("Samsung Knox Guard"),
    OEM_DPC("OEM / Managed DPC"),
    UNSUPPORTED("Unsupported");

    companion object {
        fun fromRaw(raw: String): EnrollmentMethod =
            entries.firstOrNull { it.name == raw } ?: ANDROID_ENTERPRISE_QR
    }
}

enum class EnrollmentStatus(val label: String) {
    PENDING("Pending Enrollment"),
    QR_GENERATED("QR Ready"),
    ENROLLED("Enrolled (DPC Active)"),
    RELEASED("Released");

    companion object {
        fun fromRaw(raw: String): EnrollmentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class DeviceLockStatus(val label: String) {
    UNLOCKED("Unlocked"),
    LOCKED("Locked"),
    PENDING_LOCK("Lock Pending"),
    PENDING_UNLOCK("Unlock Pending"),
    RELEASED("Released");

    companion object {
        fun fromRaw(raw: String): DeviceLockStatus =
            entries.firstOrNull { it.name == raw } ?: UNLOCKED
    }
}

enum class DcaProviderType(val label: String) {
    ANDROID_DPC_LOCAL("Android Enterprise Local DPC"),
    NUOVOPAY("NuovoPay (Promobi)"),
    TRUSTONIC("Trustonic TTP"),
    KNOX_GUARD("Samsung Knox Guard");

    companion object {
        fun fromRaw(raw: String): DcaProviderType =
            entries.firstOrNull { it.name == raw } ?: ANDROID_DPC_LOCAL
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer (IBFT)"),
    DIGITAL_WALLET("Digital Wallet (JazzCash/Easypaisa)");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class PaymentVerificationStatus(val label: String) {
    PENDING_VERIFICATION("Pending Verification"),
    VERIFIED("Verified"),
    CORRECTED("Corrected");

    companion object {
        fun fromRaw(raw: String): PaymentVerificationStatus =
            entries.firstOrNull { it.name == raw } ?: VERIFIED
    }
}

enum class CustomerDocType(val label: String) {
    CUSTOMER_PHOTO("Customer Photograph"),
    CNIC_FRONT("CNIC Front"),
    CNIC_BACK("CNIC Back");

    companion object {
        fun fromRaw(raw: String): CustomerDocType =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER_PHOTO
    }
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "OWNER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomerRecord(
    @DocumentId val id: String = "",
    val customerCode: String = "",
    val fullName: String = "",
    val fatherName: String = "",
    val primaryPhone: String = "",
    val secondaryPhone: String? = null,
    val cnicNumber: String = "",
    val address: String = "",
    val emergencyContact: String? = null,
    val customerEmail: String = "",
    val customerUid: String = "",
    val mobileBrand: String = "",
    val mobileModel: String = "",
    val imei1: String = "",
    val imei2: String? = null,
    val serialNumber: String = "",
    val deviceConditionType: String = DeviceConditionType.NEW.name,
    val conditionNotes: String? = null,
    val totalPricePkr: Long = 0L,
    val downPaymentPkr: Long = 0L,
    val remainingBalancePkr: Long = 0L,
    val totalPaidPkr: Long = 0L,
    val monthlyInstallmentPkr: Long = 0L,
    val totalInstallments: Long = 6L,
    val paidInstallments: Long = 0L,
    val dueDayOfMonth: Long = 5L,
    val gracePeriodDays: Long = 3L,
    val overdueAmountPkr: Long = 0L,
    val saleDateEpochMs: Long = 0L,
    val nextPaymentDateEpochMs: Long = 0L,
    val finalPaymentDateEpochMs: Long = 0L,
    val financingStatus: String = FinancingStatus.ACTIVE.name,
    val compatibilityTier: String = CompatibilityTier.PARTIALLY_SUPPORTED.name,
    val enrollmentMethod: String = EnrollmentMethod.ANDROID_ENTERPRISE_QR.name,
    val enrollmentStatus: String = EnrollmentStatus.PENDING.name,
    val deviceLockStatus: String = DeviceLockStatus.UNLOCKED.name,
    val dcaProvider: String = DcaProviderType.ANDROID_DPC_LOCAL.name,
    val externalDeviceId: String? = null,
    val lastOnlineEpochMs: Long = 0L,
    val uninstallProtected: Boolean = false,
    val agreementSigned: Boolean = false,
    val agreementVersion: String = "v1.0-PK",
    val agreementSignedEpochMs: Long = 0L,
    val gpsConsentGranted: Boolean = false,
    val gpsSharingActive: Boolean = false,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationAccuracyM: Double? = null,
    val lastLocationEpochMs: Long? = null,
    val hasPhoto: Boolean? = null,
    val hasCnicFront: Boolean? = null,
    val hasCnicBack: Boolean? = null,
    val portalAccessEnabled: Boolean = true,
    val archived: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun remainingInstallments(): Long = (totalInstallments - paidInstallments).coerceAtLeast(0L)

    fun toCreateMap(adminUid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "customerCode" to customerCode.trim(),
            "fullName" to fullName.trim(),
            "fatherName" to fatherName.trim(),
            "primaryPhone" to primaryPhone.trim(),
            "secondaryPhone" to secondaryPhone?.trim()?.takeIf { it.isNotEmpty() },
            "cnicNumber" to cnicNumber.trim(),
            "address" to address.trim(),
            "emergencyContact" to emergencyContact?.trim()?.takeIf { it.isNotEmpty() },
            "customerEmail" to customerEmail.trim().lowercase(Locale.ROOT),
            "customerUid" to customerUid.trim(),
            "mobileBrand" to mobileBrand.trim(),
            "mobileModel" to mobileModel.trim(),
            "imei1" to imei1.trim(),
            "imei2" to imei2?.trim()?.takeIf { it.isNotEmpty() },
            "serialNumber" to serialNumber.trim(),
            "deviceConditionType" to deviceConditionType,
            "conditionNotes" to conditionNotes?.trim()?.takeIf { it.isNotEmpty() },
            "totalPricePkr" to totalPricePkr,
            "downPaymentPkr" to downPaymentPkr,
            "remainingBalancePkr" to remainingBalancePkr,
            "totalPaidPkr" to totalPaidPkr,
            "monthlyInstallmentPkr" to monthlyInstallmentPkr,
            "totalInstallments" to totalInstallments,
            "paidInstallments" to paidInstallments,
            "dueDayOfMonth" to dueDayOfMonth,
            "gracePeriodDays" to gracePeriodDays,
            "overdueAmountPkr" to overdueAmountPkr,
            "saleDateEpochMs" to saleDateEpochMs,
            "nextPaymentDateEpochMs" to nextPaymentDateEpochMs,
            "finalPaymentDateEpochMs" to finalPaymentDateEpochMs,
            "financingStatus" to financingStatus,
            "compatibilityTier" to compatibilityTier,
            "enrollmentMethod" to enrollmentMethod,
            "enrollmentStatus" to enrollmentStatus,
            "deviceLockStatus" to deviceLockStatus,
            "dcaProvider" to dcaProvider,
            "externalDeviceId" to externalDeviceId?.takeIf { it.isNotBlank() },
            "lastOnlineEpochMs" to lastOnlineEpochMs,
            "uninstallProtected" to uninstallProtected,
            "agreementSigned" to agreementSigned,
            "agreementVersion" to agreementVersion,
            "agreementSignedEpochMs" to agreementSignedEpochMs,
            "gpsConsentGranted" to gpsConsentGranted,
            "gpsSharingActive" to gpsSharingActive,
            "lastLatitude" to lastLatitude,
            "lastLongitude" to lastLongitude,
            "lastLocationAccuracyM" to lastLocationAccuracyM,
            "lastLocationEpochMs" to lastLocationEpochMs,
            "hasPhoto" to hasPhoto,
            "hasCnicFront" to hasCnicFront,
            "hasCnicBack" to hasCnicBack,
            "portalAccessEnabled" to portalAccessEnabled,
            "archived" to archived,
            "createdByUid" to adminUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerDocument(
    @DocumentId val id: String = "",
    val customerUid: String = "",
    val customerEmail: String = "",
    val docType: String = CustomerDocType.CUSTOMER_PHOTO.name,
    val base64Data: String = "",
    val sizeBytes: Long = 0L,
    val protectedRecord: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerCode: String = "",
    val customerName: String = "",
    val customerUid: String = "",
    val customerEmail: String = "",
    val amountPkr: Long = 0L,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val referenceNumber: String = "",
    val receiptNumber: String = "",
    val installmentNumber: Long = 1L,
    val verificationStatus: String = PaymentVerificationStatus.VERIFIED.name,
    val notes: String = "",
    val recordedByUid: String = "",
    val verifiedByUid: String = "",
    val paidAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val action: String = "",
    val summary: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DcaLog(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerCode: String = "",
    val customerUid: String = "",
    val customerEmail: String = "",
    val imei1: String = "",
    val action: String = "",
    val provider: String = "",
    val status: String = "",
    val details: String = "",
    val performedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientRole: String = "ADMIN",
    val customerId: String = "",
    val customerUid: String = "",
    val customerEmail: String = "",
    val category: String = "",
    val title: String = "",
    val message: String = "",
    val readStatus: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DcaConfig(
    @DocumentId val id: String = "",
    val selectedProvider: String = DcaProviderType.ANDROID_DPC_LOCAL.name,
    val baseUrl: String = "",
    val webhookUrl: String = "",
    val defaultGracePeriodDays: Long = 3L,
    val autoLockAfterGraceDays: Long = 7L,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessContactConfig(
    @DocumentId val id: String = "contact",
    val shopName: String = "Malik Mobile Zone",
    val ownerName: String = "Shoaib Jameel",
    val ownerPhone: String = "03340727275",
    val jazzCashTitle: String = "Muhammad Jameel",
    val jazzCashNumber: String = "03017431791",
    val easyPaisaTitle: String = "Shoaib Jameel",
    val easyPaisaNumber: String = "03157947021",
    val supportNote: String = "After transferring an installment to JazzCash or Easypaisa, please share the transaction reference / TID with the shop owner for immediate receipt verification.",
    val masterPinHash: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class InstallmentCalculationResult(
    val totalPricePkr: Long,
    val downPaymentPkr: Long,
    val financedPrincipalPkr: Long,
    val monthlyInstallmentPkr: Long,
    val totalInstallments: Long,
    val nextPaymentDateEpochMs: Long,
    val finalPaymentDateEpochMs: Long
)

data class AdjustedPlanResult(
    val totalInstallments: Long,
    val monthlyInstallmentPkr: Long,
    val dueDayOfMonth: Long,
    val gracePeriodDays: Long,
    val nextPaymentDateEpochMs: Long,
    val finalPaymentDateEpochMs: Long
)

object InstallmentCalculator {
    fun calculatePlan(
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        dueDayOfMonth: Int,
        saleDateEpochMs: Long
    ): InstallmentCalculationResult {
        val safeTotal = totalPricePkr.coerceAtLeast(0L)
        val safeDown = downPaymentPkr.coerceIn(0L, safeTotal)
        val safeMonths = durationMonths.coerceIn(1, 60)
        val safeDueDay = dueDayOfMonth.coerceIn(1, 28)
        val remaining = (safeTotal - safeDown).coerceAtLeast(0L)
        val monthly = if (remaining == 0L) 0L else ceil(remaining.toDouble() / safeMonths.toDouble()).toLong()

        val cal = Calendar.getInstance().apply {
            timeInMillis = saleDateEpochMs
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, safeDueDay)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nextDate = cal.timeInMillis

        val finalCal = Calendar.getInstance().apply {
            timeInMillis = nextDate
            add(Calendar.MONTH, (safeMonths - 1).coerceAtLeast(0))
        }
        return InstallmentCalculationResult(
            totalPricePkr = safeTotal,
            downPaymentPkr = safeDown,
            financedPrincipalPkr = remaining,
            monthlyInstallmentPkr = monthly,
            totalInstallments = safeMonths.toLong(),
            nextPaymentDateEpochMs = nextDate,
            finalPaymentDateEpochMs = finalCal.timeInMillis
        )
    }

    fun recalculateAdjustedPlan(
        remainingBalancePkr: Long,
        paidInstallments: Long,
        requestedTotalInstallments: Long,
        overrideMonthlyInstallmentPkr: Long?,
        dueDayOfMonth: Long,
        gracePeriodDays: Long,
        baseNextDueDateEpochMs: Long
    ): AdjustedPlanResult {
        val minTotal = paidInstallments.coerceAtLeast(1L)
        val safeTotal = requestedTotalInstallments.coerceIn(minTotal, 60L)
        val remainingInstallmentCount = (safeTotal - paidInstallments).coerceAtLeast(1L)
        val safeRemaining = remainingBalancePkr.coerceAtLeast(0L)
        val computedMonthly = when {
            safeRemaining == 0L -> 0L
            overrideMonthlyInstallmentPkr != null && overrideMonthlyInstallmentPkr > 0L ->
                overrideMonthlyInstallmentPkr.coerceAtMost(safeRemaining)
            else -> ceil(safeRemaining.toDouble() / remainingInstallmentCount.toDouble()).toLong()
        }
        val safeDueDay = dueDayOfMonth.coerceIn(1L, 28L)
        val safeGrace = gracePeriodDays.coerceIn(0L, 30L)
        val nextCal = Calendar.getInstance().apply {
            timeInMillis = if (baseNextDueDateEpochMs > 0L) baseNextDueDateEpochMs else System.currentTimeMillis()
            set(Calendar.DAY_OF_MONTH, safeDueDay.toInt())
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val finalCal = Calendar.getInstance().apply {
            timeInMillis = nextCal.timeInMillis
            add(Calendar.MONTH, (remainingInstallmentCount - 1L).toInt().coerceAtLeast(0))
        }
        return AdjustedPlanResult(
            totalInstallments = safeTotal,
            monthlyInstallmentPkr = computedMonthly,
            dueDayOfMonth = safeDueDay,
            gracePeriodDays = safeGrace,
            nextPaymentDateEpochMs = nextCal.timeInMillis,
            finalPaymentDateEpochMs = finalCal.timeInMillis
        )
    }

    fun computeOverdueStatus(
        customer: CustomerRecord,
        nowEpochMs: Long
    ): Triple<FinancingStatus, Long, Boolean> {
        if (customer.archived) return Triple(FinancingStatus.ARCHIVED, 0L, false)
        if (customer.remainingBalancePkr <= 0L) return Triple(FinancingStatus.COMPLETED, 0L, false)

        val graceMs = customer.gracePeriodDays * 24L * 60L * 60L * 1000L
        val dueEpoch = customer.nextPaymentDateEpochMs
        return when {
            nowEpochMs > dueEpoch + graceMs -> {
                val overdue = customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
                Triple(FinancingStatus.OVERDUE, overdue, true)
            }
            nowEpochMs > dueEpoch -> {
                val overdue = customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
                Triple(FinancingStatus.ACTIVE, overdue, false)
            }
            else -> Triple(FinancingStatus.ACTIVE, 0L, false)
        }
    }

    fun applyVerifiedPaymentMath(
        totalPricePkr: Long,
        downPaymentPkr: Long,
        currentTotalPaidPkr: Long,
        currentRemainingBalancePkr: Long,
        currentPaidInstallments: Long,
        totalInstallments: Long,
        dueDayOfMonth: Long,
        currentNextPaymentDateEpochMs: Long,
        paymentAmountPkr: Long,
        nowEpochMs: Long
    ): Map<String, Any> {
        val safePayment = paymentAmountPkr.coerceAtLeast(0L)
        val newTotalPaid = (currentTotalPaidPkr + safePayment).coerceAtMost(totalPricePkr)
        val newRemaining = (currentRemainingBalancePkr - safePayment).coerceAtLeast(0L)
        val newPaidInstallments = (currentPaidInstallments + 1L).coerceAtMost(totalInstallments)
        val isCompleted = newRemaining == 0L

        val nextCal = Calendar.getInstance().apply {
            timeInMillis = maxOf(currentNextPaymentDateEpochMs, nowEpochMs)
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, dueDayOfMonth.toInt().coerceIn(1, 28))
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return mapOf(
            "totalPaidPkr" to newTotalPaid,
            "remainingBalancePkr" to newRemaining,
            "paidInstallments" to newPaidInstallments,
            "overdueAmountPkr" to 0L,
            "nextPaymentDateEpochMs" to if (isCompleted) currentNextPaymentDateEpochMs else nextCal.timeInMillis,
            "financingStatus" to if (isCompleted) FinancingStatus.COMPLETED.name else FinancingStatus.ACTIVE.name
        )
    }

    fun applyPaymentCorrectionMath(
        totalPricePkr: Long,
        downPaymentPkr: Long,
        currentTotalPaidPkr: Long,
        currentPaidInstallments: Long,
        totalInstallments: Long,
        previousStatusRaw: String,
        previousAmountPkr: Long,
        correctedAmountPkr: Long
    ): Map<String, Any> {
        val wasCredited = previousStatusRaw == PaymentVerificationStatus.VERIFIED.name ||
            previousStatusRaw == PaymentVerificationStatus.CORRECTED.name
        val delta = if (wasCredited) correctedAmountPkr - previousAmountPkr else correctedAmountPkr
        val paidInstDelta = if (wasCredited) 0L else 1L
        val newPaid = (currentTotalPaidPkr + delta).coerceIn(downPaymentPkr, totalPricePkr)
        val newRemaining = (totalPricePkr - newPaid).coerceAtLeast(0L)
        val newPaidInstallments = (currentPaidInstallments + paidInstDelta).coerceAtMost(totalInstallments)
        val newStatus = if (newRemaining == 0L) FinancingStatus.COMPLETED.name else FinancingStatus.ACTIVE.name
        val base = mutableMapOf<String, Any>(
            "totalPaidPkr" to newPaid,
            "remainingBalancePkr" to newRemaining,
            "paidInstallments" to newPaidInstallments,
            "financingStatus" to newStatus
        )
        if (newRemaining == 0L) {
            base["overdueAmountPkr"] = 0L
        }
        return base
    }

    fun isValidImeiFormat(imei: String): Boolean {
        val trimmed = imei.trim()
        return trimmed.length == 15 && trimmed.all { it.isDigit() }
    }

    fun isValidImeiLuhn(imei: String): Boolean {
        val trimmed = imei.trim()
        if (!isValidImeiFormat(trimmed)) return false
        var sum = 0
        for (i in 0 until 15) {
            val digit = trimmed[i] - '0'
            val weighted = if (i % 2 == 1) digit * 2 else digit
            sum += if (weighted > 9) weighted - 9 else weighted
        }
        return sum % 10 == 0
    }

    fun formatPkr(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US)
        return "PKR ${formatter.format(amount)}"
    }
}
