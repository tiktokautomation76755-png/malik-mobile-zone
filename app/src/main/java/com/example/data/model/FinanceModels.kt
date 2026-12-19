package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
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
    ANDROID_ENTERPRISE_QR("Quick QR Protection"),
    ZERO_TOUCH("Google Zero-Touch"),
    KNOX_GUARD("Samsung Protection"),
    OEM_DPC("Built-In Protection"),
    UNSUPPORTED("Standard Mode");

    companion object {
        fun fromRaw(raw: String): EnrollmentMethod =
            entries.firstOrNull { it.name == raw } ?: ANDROID_ENTERPRISE_QR
    }
}

enum class EnrollmentStatus(val label: String) {
    PENDING("Pending Setup"),
    QR_GENERATED("QR Ready"),
    ENROLLED("Protected (Active)"),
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
    ANDROID_DPC_LOCAL("Built-In Device Protection"),
    NUOVOPAY("NuovoPay Protection"),
    TRUSTONIC("Trustonic Protection"),
    KNOX_GUARD("Samsung Guard");

    companion object {
        fun fromRaw(raw: String): DcaProviderType =
            entries.firstOrNull { it.name == raw } ?: ANDROID_DPC_LOCAL
    }
}

enum class PaymentMethod(
    val label: String,
    val shortLabel: String,
    val firestoreValue: String
) {
    CASH("Cash", "Cash", "CASH"),
    JAZZCASH("JazzCash", "JazzCash", "DIGITAL_WALLET"),
    EASYPAISA("Easypaisa", "Easypaisa", "DIGITAL_WALLET"),
    BANK_TRANSFER("Bank / Online", "Bank/Online", "BANK_TRANSFER");

    companion object {
        fun fromRaw(
            raw: String,
            notes: String = "",
            referenceNumber: String = ""
        ): PaymentMethod {
            val clean = raw.trim().uppercase(Locale.ROOT)
            return when (clean) {
                "CASH" -> CASH
                "JAZZCASH" -> JAZZCASH
                "EASYPAISA" -> EASYPAISA
                "BANK_TRANSFER" -> BANK_TRANSFER
                "DIGITAL_WALLET" -> {
                    val combined = "$notes $referenceNumber".lowercase(Locale.ROOT)
                    if (combined.contains("easypaisa") || combined.contains("[easypaisa]")) {
                        EASYPAISA
                    } else {
                        JAZZCASH
                    }
                }
                else -> entries.firstOrNull { it.name == clean } ?: CASH
            }
        }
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
    CNIC_BACK("CNIC Back"),
    GUARANTOR_PHOTO("Guarantor (Zamin) Photo"),
    CUSTOMER_SIGNATURE("Customer Digital Signature"),
    PAYMENT_PROOF("Payment Receipt Proof");

    companion object {
        fun fromRaw(raw: String): CustomerDocType =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER_PHOTO
    }
}

enum class InventoryStatus(val label: String) {
    IN_STOCK("In Stock"),
    SOLD("Sold");

    companion object {
        fun fromRaw(raw: String): InventoryStatus =
            entries.firstOrNull { it.name == raw } ?: IN_STOCK
    }
}

enum class WhatsAppReminderTemplate(val label: String) {
    UPCOMING_DUE("Upcoming Due"),
    OVERDUE_WARNING("Overdue Warning"),
    LOCK_NOTICE("Lock Notice")
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val ownerUid: String = "",
    val email: String = "",
    val displayName: String = "",
    val shopName: String = "",
    val role: String = "OWNER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopkeeperProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val phone: String = "",
    val shopName: String = "",
    val displayName: String = "",
    val billingMode: String = BILLING_MODE_TOKENS,
    val tokens: Long = 0L,
    val monthlyExpiryEpochMs: Long = 0L,
    val monthlyExpiryLabel: String = "",
    val status: String = STATUS_ACTIVE
) {
    val isBlocked: Boolean
        get() = status.trim().equals(STATUS_BLOCKED, ignoreCase = true)

    val isMonthlyMode: Boolean
        get() = billingMode.trim().equals(BILLING_MODE_MONTHLY, ignoreCase = true)

    val formattedPhone: String
        get() = InstallmentCalculator.formatPakistanPhoneDisplay(phone)

    fun isMonthlyExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!isMonthlyMode) return false
        return monthlyExpiryEpochMs > 0L && nowEpochMs > monthlyExpiryEpochMs
    }

    fun hasRemainingQuota(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (isBlocked) return false
        return if (isMonthlyMode) {
            monthlyExpiryEpochMs <= 0L || nowEpochMs <= monthlyExpiryEpochMs
        } else {
            tokens > 0L
        }
    }

    fun canLockNewDevice(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        hasRemainingQuota(nowEpochMs)

    fun formattedMonthlyExpiry(): String {
        if (monthlyExpiryLabel.isNotBlank()) return monthlyExpiryLabel
        if (monthlyExpiryEpochMs <= 0L) return ""
        return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(monthlyExpiryEpochMs))
    }

    fun billingSummaryText(nowEpochMs: Long = System.currentTimeMillis()): String {
        return if (isMonthlyMode) {
            val expiry = formattedMonthlyExpiry()
            when {
                isMonthlyExpired(nowEpochMs) && expiry.isNotBlank() -> "Monthly Plan Expired ($expiry)"
                isMonthlyExpired(nowEpochMs) -> "Monthly Plan Expired"
                expiry.isNotBlank() -> "Monthly Plan • Valid until $expiry"
                else -> "Monthly Plan • Active"
            }
        } else {
            "$tokens Token(s) Remaining"
        }
    }

    companion object {
        const val BILLING_MODE_TOKENS = "tokens"
        const val BILLING_MODE_MONTHLY = "monthly"
        const val STATUS_ACTIVE = "active"
        const val STATUS_BLOCKED = "blocked"

        fun parseExpiryEpochMs(raw: Any?): Long = when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            is String -> {
                val trimmed = raw.trim()
                trimmed.toLongOrNull() ?: runCatching {
                    Instant.parse(trimmed).toEpochMilli()
                }.recoverCatching {
                    LocalDate.parse(trimmed.take(10))
                        .atTime(23, 59, 59)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                }.getOrDefault(0L)
            }
            else -> 0L
        }

        fun fromSnapshot(doc: DocumentSnapshot): ShopkeeperProfile? {
            if (!doc.exists()) return null
            val rawExpiry = doc.get("monthlyExpiry") ?: doc.get("monthlyExpiryEpochMs")
            val expiryEpochMs = parseExpiryEpochMs(rawExpiry)
            val expiryLabel = (doc.getString("monthlyExpiryLabel")
                ?: (rawExpiry as? String)?.takeIf { it.contains("-") })
                .orEmpty().trim()
            val mode = doc.getString("billingMode")?.trim()?.lowercase(Locale.ROOT)
                ?.takeIf { it == BILLING_MODE_TOKENS || it == BILLING_MODE_MONTHLY }
                ?: BILLING_MODE_TOKENS
            val rawTokens = (doc.get("tokens") as? Number)?.toLong() ?: 0L
            val rawStatus = doc.getString("status")?.trim()?.lowercase(Locale.ROOT)
                ?.takeIf { it == STATUS_ACTIVE || it == STATUS_BLOCKED }
                ?: STATUS_ACTIVE
            return ShopkeeperProfile(
                id = doc.id,
                uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
                email = doc.getString("email").orEmpty().trim(),
                phone = doc.getString("phone").orEmpty().trim(),
                shopName = doc.getString("shopName").orEmpty().trim(),
                displayName = doc.getString("displayName").orEmpty().trim(),
                billingMode = mode,
                tokens = rawTokens.coerceAtLeast(0L),
                monthlyExpiryEpochMs = expiryEpochMs,
                monthlyExpiryLabel = expiryLabel,
                status = rawStatus
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerRecord(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val customerCode: String = "",
    val fullName: String = "",
    val fatherName: String = "",
    val primaryPhone: String = "",
    val secondaryPhone: String? = null,
    val phoneVerified: Boolean = false,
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
    val purchaseCostPkr: Long = 0L,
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
    @get:PropertyName("isLocked")
    @PropertyName("isLocked")
    val isLocked: Boolean = false,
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
    val hasGuarantorPhoto: Boolean? = null,
    val hasSignature: Boolean? = null,
    val tamperAlert: Boolean = false,
    val tamperReason: String = "",
    val tamperEpochMs: Long = 0L,
    val portalAccessEnabled: Boolean = true,
    val archived: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val assignedCollector: String = "",
    @get:Exclude val promiseDateEpochMs: Long = 0L,
    @get:Exclude val lastFollowUpNote: String = "",
    @get:Exclude val lastFollowUpEpochMs: Long = 0L
) {
    fun remainingInstallments(): Long = (totalInstallments - paidInstallments).coerceAtLeast(0L)

    fun signatureVerificationType(): String =
        if (agreementVersion.contains("THUMB", ignoreCase = true)) "THUMBPRINT" else "SIGNATURE"

    fun signatureVerificationLabel(): String =
        if (signatureVerificationType() == "THUMBPRINT") {
            "Thumb Impression (Angootha)"
        } else {
            "Digital Signature"
        }

    fun toCreateMap(adminUid: String, resolvedOwnerUid: String = adminUid): Map<String, Any> {
        val effectiveOwner = ownerUid.ifBlank { resolvedOwnerUid }.ifBlank { adminUid }
        val lockedFlag = isLocked || deviceLockStatus == DeviceLockStatus.LOCKED.name
        val raw = mutableMapOf<String, Any?>(
            "ownerUid" to effectiveOwner,
            "customerCode" to customerCode.trim(),
            "fullName" to fullName.trim(),
            "fatherName" to fatherName.trim(),
            "primaryPhone" to primaryPhone.trim(),
            "secondaryPhone" to secondaryPhone?.trim()?.takeIf { it.isNotEmpty() },
            "phoneVerified" to phoneVerified,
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
            "purchaseCostPkr" to purchaseCostPkr.coerceAtLeast(0L),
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
            "isLocked" to lockedFlag,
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
            "hasGuarantorPhoto" to hasGuarantorPhoto,
            "hasSignature" to hasSignature,
            "tamperAlert" to tamperAlert,
            "tamperReason" to tamperReason.trim(),
            "tamperEpochMs" to tamperEpochMs,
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
data class ContractRecord(
    @DocumentId val id: String = "",
    val contractId: String = "",
    val ownerUid: String = "",
    val customerId: String = "",
    val customerUid: String = "",
    val customerCode: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val primaryPhone: String = "",
    val phoneVerified: Boolean = false,
    val mobileBrand: String = "",
    val mobileModel: String = "",
    val imei1: String = "",
    val totalPricePkr: Long = 0L,
    val downPaymentPkr: Long = 0L,
    val remainingBalancePkr: Long = 0L,
    val totalPaidPkr: Long = 0L,
    val monthlyInstallmentPkr: Long = 0L,
    val totalInstallments: Long = 6L,
    val paidInstallments: Long = 0L,
    val dueDayOfMonth: Long = 5L,
    val gracePeriodDays: Long = 3L,
    val saleDateEpochMs: Long = 0L,
    val nextPaymentDateEpochMs: Long = 0L,
    val finalPaymentDateEpochMs: Long = 0L,
    val financingStatus: String = FinancingStatus.ACTIVE.name,
    val deviceLockStatus: String = DeviceLockStatus.UNLOCKED.name,
    @get:PropertyName("isLocked")
    @PropertyName("isLocked")
    val isLocked: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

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
    val ownerUid: String = "",
    val customerId: String = "",
    val customerCode: String = "",
    val customerName: String = "",
    val customerUid: String = "",
    val customerEmail: String = "",
    val amountPkr: Long = 0L,
    val lateFeePkr: Long = 0L,
    @get:PropertyName("isPartialPayment")
    @PropertyName("isPartialPayment")
    val isPartialPayment: Boolean = false,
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
) {
    fun resolvedMethod(): PaymentMethod =
        PaymentMethod.fromRaw(paymentMethod, notes, referenceNumber)

    fun displayNotes(): String =
        InstallmentCalculator.stripMethodTagPrefix(notes)
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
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
    val ownerUid: String = "",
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
    val ownerUid: String = "",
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
    val ownerUid: String = "",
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
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val shopName: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val jazzCashTitle: String = "",
    val jazzCashNumber: String = "",
    val easyPaisaTitle: String = "",
    val easyPaisaNumber: String = "",
    val bankName: String = "",
    val bankAccountTitle: String = "",
    val bankIban: String = "",
    val biometricLockEnabled: Boolean = false,
    val supportNote: String = "Transfer your monthly installment to your shop owner's verified wallet or bank account and upload the receipt screenshot for quick verification.",
    val masterPinHash: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val shopLogoBase64: String = "",
    @get:Exclude val collectors: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val brand: String = "",
    val model: String = "",
    val imei1: String = "",
    val purchaseCostPkr: Long = 0L,
    val sellingPricePkr: Long = 0L,
    val conditionType: String = DeviceConditionType.NEW.name,
    val status: String = InventoryStatus.IN_STOCK.name,
    val soldCustomerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val title: String = "",
    val category: String = "Misc",
    val amountPkr: Long = 0L,
    val notes: String = "",
    val spentAtEpochMs: Long = 0L,
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ShopFinancialSummary(
    val grossSalesPkr: Long = 0L,
    val totalPurchaseCostPkr: Long = 0L,
    val totalExpensesPkr: Long = 0L,
    val grossProfitBeforeExpensesPkr: Long = 0L,
    val netProfitPkr: Long = 0L,
    val totalCollectedPkr: Long = 0L,
    val totalOutstandingPkr: Long = 0L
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

@Keep
@IgnoreExtraProperties
data class AppReleaseInfo(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkUrl: String = "",
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val playStoreUrl: String = "",
    val apkChecksum: String = ""
) {
    fun hasValidApkUrl(): Boolean {
        val url = apkUrl.trim()
        return url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)
    }

    fun hasValidPlayStoreUrl(): Boolean {
        val url = playStoreUrl.trim()
        return url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("market://", ignoreCase = true)
    }

    fun isUpdateAvailable(currentVersionCode: Int): Boolean {
        return versionCode > currentVersionCode && (hasValidApkUrl() || hasValidPlayStoreUrl())
    }
}

@Keep
@IgnoreExtraProperties
data class QrProvisioningConfig(
    val apkDownloadUrl: String = DEFAULT_GITHUB_APK_URL,
    val checksum: String = "",
    val usePackageChecksum: Boolean = false,
    val wifiSsid: String = "",
    val wifiPassword: String = "",
    val supportPhone: String = "",
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L
) {
    companion object {
        const val DEFAULT_GITHUB_APK_URL =
            "https://github.com/tiktokautomation76755-png/malik-mobile-zone/releases/download/v1.0.0/app-release.apk"
    }
}

@Keep
@IgnoreExtraProperties
data class AdminAnnouncementConfig(
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
    val updatedAt: String = ""
) {
    val shouldDisplay: Boolean
        get() = enabled && message.isNotBlank()

    val dismissKey: String
        get() = updatedAt.trim().ifBlank { "${title.trim()}|${message.trim()}" }
}

data class PaymentReceiptSummary(
    val shopName: String,
    val customerName: String,
    val customerPhone: String,
    val mobileDevice: String,
    val paidAmountPkr: Long,
    val remainingBalancePkr: Long,
    val nextDueEpochMs: Long,
    val receiptNumber: String,
    val methodLabel: String = "Cash",
    val paidAtEpochMs: Long = 0L
)

enum class PaymentPeriodFilter(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    ALL_TIME("All Time")
}

data class PaymentMethodSummary(
    val method: PaymentMethod,
    val totalAmountPkr: Long,
    val count: Int
)

data class RecoveryFollowUp(
    val customerId: String,
    val assignedCollector: String = "",
    val promiseDateEpochMs: Long = 0L,
    val followUpNote: String = "",
    val updatedAtEpochMs: Long = 0L
)

enum class KhataEntryType {
    SALE_OPENING,
    JAMA,
    UDHAAR
}

data class ParsedUdhaarCharge(
    val amountPkr: Long,
    val chargeDateEpochMs: Long,
    val reason: String
)

data class KhataLedgerRow(
    val id: String,
    val type: KhataEntryType,
    val title: String,
    val subtitle: String,
    val amountPkr: Long,
    val runningBalancePkr: Long,
    val timestampEpochMs: Long,
    val paymentRecord: PaymentRecord? = null,
    val reference: String = ""
)

data class ShopReminderSettings(
    val shopContactPhone: String = "",
    val autoSendSimReminders: Boolean = false,
    val whatsappRemindersEnabled: Boolean = true,
    val remindDaysBeforeDue: Int = 2,
    val remindOnDueDate: Boolean = true,
    val remindOnOverdue: Boolean = true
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

    fun defaultFinalInstallmentDate(firstStartDate: LocalDate, durationMonths: Int): LocalDate {
        val safeMonths = durationMonths.coerceIn(1, 60)
        return firstStartDate.plusMonths((safeMonths - 1).toLong().coerceAtLeast(0L))
    }

    fun calculatePlanWithExplicitDates(
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        firstStartDate: LocalDate,
        finalEndDate: LocalDate? = null,
        dueTime: LocalTime = LocalTime.of(10, 0),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): InstallmentCalculationResult {
        val safeTotal = totalPricePkr.coerceAtLeast(0L)
        val safeDown = downPaymentPkr.coerceIn(0L, safeTotal)
        val safeMonths = durationMonths.coerceIn(1, 60)
        val remaining = (safeTotal - safeDown).coerceAtLeast(0L)
        val monthly = if (remaining == 0L) 0L else ceil(remaining.toDouble() / safeMonths.toDouble()).toLong()
        val resolvedEndDate = (finalEndDate ?: defaultFinalInstallmentDate(firstStartDate, safeMonths))
            .let { candidate -> if (candidate.isBefore(firstStartDate)) firstStartDate else candidate }
        val nextDateMs = firstStartDate.atTime(dueTime).atZone(zoneId).toInstant().toEpochMilli()
        val finalDateMs = resolvedEndDate.atTime(dueTime).atZone(zoneId).toInstant().toEpochMilli()
        return InstallmentCalculationResult(
            totalPricePkr = safeTotal,
            downPaymentPkr = safeDown,
            financedPrincipalPkr = remaining,
            monthlyInstallmentPkr = monthly,
            totalInstallments = safeMonths.toLong(),
            nextPaymentDateEpochMs = nextDateMs,
            finalPaymentDateEpochMs = finalDateMs
        )
    }

    fun epochMsToLocalDate(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        val safeMs = if (epochMs > 0L) epochMs else System.currentTimeMillis()
        return Instant.ofEpochMilli(safeMs).atZone(zoneId).toLocalDate()
    }

    fun epochMsToLocalTime(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalTime {
        val safeMs = if (epochMs > 0L) epochMs else System.currentTimeMillis()
        return Instant.ofEpochMilli(safeMs).atZone(zoneId).toLocalTime()
    }

    fun combineDateAndTimeEpochMs(
        date: LocalDate,
        time: LocalTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()

    fun formatLocalDate(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))

    fun formatLocalTime(time: LocalTime): String =
        time.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.US))

    fun formatCnicAuto(raw: String): String {
        val digits = raw.filter(Char::isDigit).take(13)
        return buildString {
            digits.forEachIndexed { idx, ch ->
                if (idx == 5 || idx == 12) append('-')
                append(ch)
            }
        }
    }

    fun isValidCnic(raw: String): Boolean = raw.filter(Char::isDigit).length == 13

    fun buildPhonePortalEmail(rawPhone: String): String {
        val e164 = normalizePakistanE164Phone(rawPhone)
        val digits = e164.filter(Char::isDigit).ifBlank { rawPhone.filter(Char::isDigit) }
        return "smf.$digits@portal.smartmobilefinance.pk"
    }

    fun derivePortalAuthSecret(sixDigitPin: String): String {
        val clean = sixDigitPin.trim()
        return "SmfPin#$clean"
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
        nowEpochMs: Long,
        isPartialPayment: Boolean = false
    ): Map<String, Any> {
        val safePayment = paymentAmountPkr.coerceAtLeast(0L)
        val newTotalPaid = (currentTotalPaidPkr + safePayment).coerceAtMost(totalPricePkr)
        val newRemaining = (currentRemainingBalancePkr - safePayment).coerceAtLeast(0L)
        val isCompleted = newRemaining == 0L
        val countsAsFullInstallment = isCompleted || !isPartialPayment
        val newPaidInstallments = if (countsAsFullInstallment) {
            (currentPaidInstallments + 1L).coerceAtMost(totalInstallments)
        } else {
            currentPaidInstallments.coerceAtMost(totalInstallments)
        }

        val nextCal = Calendar.getInstance().apply {
            timeInMillis = maxOf(currentNextPaymentDateEpochMs, nowEpochMs)
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, dueDayOfMonth.toInt().coerceIn(1, 28))
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val resolvedNextDue = if (isCompleted || !countsAsFullInstallment) {
            currentNextPaymentDateEpochMs
        } else {
            nextCal.timeInMillis
        }

        return if (isCompleted) {
            mapOf(
                "totalPaidPkr" to newTotalPaid,
                "remainingBalancePkr" to newRemaining,
                "paidInstallments" to newPaidInstallments,
                "overdueAmountPkr" to 0L,
                "nextPaymentDateEpochMs" to resolvedNextDue,
                "financingStatus" to FinancingStatus.COMPLETED.name,
                "deviceLockStatus" to DeviceLockStatus.RELEASED.name,
                "isLocked" to false,
                "uninstallProtected" to false,
                "enrollmentStatus" to EnrollmentStatus.RELEASED.name
            )
        } else {
            mapOf(
                "totalPaidPkr" to newTotalPaid,
                "remainingBalancePkr" to newRemaining,
                "paidInstallments" to newPaidInstallments,
                "overdueAmountPkr" to 0L,
                "nextPaymentDateEpochMs" to resolvedNextDue,
                "financingStatus" to FinancingStatus.ACTIVE.name
            )
        }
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
            base["deviceLockStatus"] = DeviceLockStatus.RELEASED.name
            base["isLocked"] = false
            base["uninstallProtected"] = false
            base["enrollmentStatus"] = EnrollmentStatus.RELEASED.name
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
        return "Rs. ${formatter.format(amount)}"
    }

    fun formatPakistanPhoneDisplay(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val normalized = normalizePakistanE164Phone(trimmed)
        return if (normalized.isNotBlank()) normalized else trimmed
    }

    fun normalizePakistanE164Phone(raw: String): String {
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("00920") && digits.length == 15 -> "+92${digits.drop(5)}"
            digits.startsWith("0092") && digits.length >= 14 -> "+92${digits.drop(4)}"
            digits.startsWith("920") && digits.length == 13 -> "+92${digits.drop(3)}"
            digits.startsWith("92") && digits.length == 12 -> "+$digits"
            digits.startsWith("0") && digits.length == 11 -> "+92${digits.drop(1)}"
            digits.startsWith("3") && digits.length == 10 -> "+92$digits"
            hasPlus -> "+$digits"
            else -> "+$digits"
        }
    }

    fun isValidPakistanMobile(raw: String): Boolean {
        val e164 = normalizePakistanE164Phone(raw)
        return Regex("^\\+923\\d{9}$").matches(e164)
    }

    fun toLocal03Phone(raw: String): String {
        val e164 = normalizePakistanE164Phone(raw)
        return if (e164.startsWith("+92") && e164.length == 13) {
            "0${e164.drop(3)}"
        } else {
            raw.trim()
        }
    }

    fun formatGuarantorContact(name: String, phone: String): String? {
        val cleanName = name.trim().replace("|", " ").replace(Regex("\\s+"), " ").trim()
        val cleanPhone = phone.trim().replace("|", " ").replace(Regex("\\s+"), " ").trim()
        return when {
            cleanName.isNotEmpty() && cleanPhone.isNotEmpty() -> "$cleanName | $cleanPhone"
            cleanName.isNotEmpty() -> cleanName
            cleanPhone.isNotEmpty() -> cleanPhone
            else -> null
        }
    }

    fun parseGuarantorContact(raw: String?): Pair<String, String> {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return "" to ""
        val parts = clean.split("|", limit = 2)
        return if (parts.size == 2) {
            parts[0].trim() to parts[1].trim()
        } else {
            clean to ""
        }
    }

    fun isInstallmentDueToday(
        customer: CustomerRecord,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (customer.archived ||
            customer.remainingBalancePkr <= 0L ||
            customer.financingStatus == FinancingStatus.COMPLETED.name ||
            customer.nextPaymentDateEpochMs <= 0L
        ) {
            return false
        }
        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = startCal.timeInMillis
        val endOfDay = startOfDay + 24L * 60L * 60L * 1000L - 1L
        return customer.nextPaymentDateEpochMs in startOfDay..endOfDay
    }

    fun stripMethodTagPrefix(notes: String): String {
        return notes.trim()
            .removePrefix("[JazzCash]")
            .removePrefix("[Easypaisa]")
            .removePrefix("[Bank/Online]")
            .removePrefix("[Cash]")
            .trim()
    }

    fun encodeMethodTaggedNotes(method: PaymentMethod, rawNotes: String): String {
        val clean = stripMethodTagPrefix(rawNotes)
        return when (method) {
            PaymentMethod.JAZZCASH -> if (clean.isEmpty()) "[JazzCash]" else "[JazzCash] $clean"
            PaymentMethod.EASYPAISA -> if (clean.isEmpty()) "[Easypaisa]" else "[Easypaisa] $clean"
            else -> clean
        }
    }

    fun formatWhatsAppPaymentReceipt(receipt: PaymentReceiptSummary): String {
        val effectiveShop = receipt.shopName.ifBlank { "Smart Mobile Finance" }
        val effectiveMethod = receipt.methodLabel.ifBlank { "Cash" }
        val paidDateLabel = SimpleDateFormat("dd MMM yyyy", Locale.US).format(
            Date(if (receipt.paidAtEpochMs > 0L) receipt.paidAtEpochMs else System.currentTimeMillis())
        )
        val nextDueLabel = if (receipt.remainingBalancePkr <= 0L) {
            "Paid in Full (Settled)"
        } else if (receipt.nextDueEpochMs > 0L) {
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(receipt.nextDueEpochMs))
        } else {
            "As per Schedule"
        }
        return buildString {
            appendLine("*$effectiveShop — Payment Receipt*")
            appendLine("Receipt #: ${receipt.receiptNumber}")
            appendLine("Date: $paidDateLabel")
            appendLine("Method: $effectiveMethod")
            appendLine("Customer: ${receipt.customerName}")
            appendLine("Mobile: ${receipt.mobileDevice}")
            appendLine("Paid Amount: ${formatPkr(receipt.paidAmountPkr)}")
            appendLine("Remaining Balance: ${formatPkr(receipt.remainingBalancePkr)}")
            appendLine("Next Due Date: $nextDueLabel")
            append("Thank you for your timely payment.")
        }
    }

    fun formatWhatsAppReminder(
        template: WhatsAppReminderTemplate,
        shopName: String,
        customer: CustomerRecord
    ): String {
        val effectiveShop = shopName.ifBlank { "Smart Mobile Finance" }
        val dueLabel = if (customer.nextPaymentDateEpochMs > 0L) {
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(customer.nextPaymentDateEpochMs))
        } else {
            "As per schedule"
        }
        val installmentPkr = customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
        val device = "${customer.mobileBrand} ${customer.mobileModel}".trim()
        return when (template) {
            WhatsAppReminderTemplate.UPCOMING_DUE ->
                "Assalam-o-Alaikum ${customer.fullName}, gentle reminder from $effectiveShop: Your installment of ${formatPkr(installmentPkr)} for $device (${customer.customerCode}) is due on $dueLabel. Remaining Balance: ${formatPkr(customer.remainingBalancePkr)}. Please share payment proof in the app after transfer."
            WhatsAppReminderTemplate.OVERDUE_WARNING ->
                "OVERDUE REMINDER — $effectiveShop: Dear ${customer.fullName} (${customer.customerCode}), your installment of ${formatPkr(installmentPkr)} for $device (due $dueLabel) is overdue. Please pay immediately to avoid late charges and automatic device restriction."
            WhatsAppReminderTemplate.LOCK_NOTICE ->
                "FINAL LOCK NOTICE — $effectiveShop: Dear ${customer.fullName}, your $device (${customer.customerCode}) is scheduled for remote installment lock due to overdue balance of ${formatPkr(customer.remainingBalancePkr)}. Pay ${formatPkr(installmentPkr)} now and upload the receipt screenshot to keep your device unlocked."
        }
    }

    fun parseUdhaarPayload(raw: String): ParsedUdhaarCharge? {
        if (!raw.startsWith("UDHAAR|")) return null
        val parts = raw.split("|", limit = 4)
        if (parts.size < 4) return null
        val amount = parts[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
        val epoch = parts[2].toLongOrNull()?.takeIf { it > 0L } ?: System.currentTimeMillis()
        val reason = parts[3].trim().ifBlank { "Extra Charge / Udhaar" }
        return ParsedUdhaarCharge(amountPkr = amount, chargeDateEpochMs = epoch, reason = reason)
    }

    fun buildKhataTimeline(
        customer: CustomerRecord,
        payments: List<PaymentRecord>,
        udhaarCharges: List<ParsedUdhaarCharge>
    ): List<KhataLedgerRow> {
        data class RawEvent(
            val id: String,
            val type: KhataEntryType,
            val title: String,
            val subtitle: String,
            val amountPkr: Long,
            val timestampEpochMs: Long,
            val creditsBalance: Boolean,
            val sortOrder: Int,
            val paymentRecord: PaymentRecord? = null,
            val reference: String = ""
        )

        val saleBaseTime = customer.saleDateEpochMs.takeIf { it > 0L }
            ?: customer.createdAt?.toDate()?.time
            ?: System.currentTimeMillis()
        val totalUdhaarSum = udhaarCharges.sumOf { it.amountPkr.coerceAtLeast(0L) }
        val openingSalePrice = (customer.totalPricePkr - totalUdhaarSum).coerceAtLeast(0L)

        val rawEvents = mutableListOf<RawEvent>()
        rawEvents += RawEvent(
            id = "opening_${customer.id}",
            type = KhataEntryType.SALE_OPENING,
            title = "Mobile Sale (${customer.mobileBrand} ${customer.mobileModel})".trim(),
            subtitle = "Opening Khata Total • ${customer.totalInstallments} monthly installments",
            amountPkr = openingSalePrice,
            timestampEpochMs = saleBaseTime,
            creditsBalance = true,
            sortOrder = 0,
            reference = customer.customerCode
        )

        if (customer.downPaymentPkr > 0L) {
            rawEvents += RawEvent(
                id = "down_${customer.id}",
                type = KhataEntryType.JAMA,
                title = "Down Payment (Jama)",
                subtitle = "Cash at sale counter • Verified",
                amountPkr = customer.downPaymentPkr,
                timestampEpochMs = saleBaseTime + 1L,
                creditsBalance = true,
                sortOrder = 1,
                reference = "${customer.customerCode}-DP"
            )
        }

        payments.forEach { payment ->
            val isCredited = payment.verificationStatus == PaymentVerificationStatus.VERIFIED.name ||
                payment.verificationStatus == PaymentVerificationStatus.CORRECTED.name
            val methodLabel = payment.resolvedMethod().label
            val cleanNote = payment.displayNotes()
            val statusSuffix = when (payment.verificationStatus) {
                PaymentVerificationStatus.PENDING_VERIFICATION.name -> "Pending Verification"
                PaymentVerificationStatus.CORRECTED.name -> "Corrected"
                else -> "Verified"
            }
            val detailParts = buildList {
                add(methodLabel)
                add(statusSuffix)
                if (payment.referenceNumber.isNotBlank()) add("Ref: ${payment.referenceNumber}")
                if (cleanNote.isNotBlank()) add(cleanNote)
            }
            val effectiveTs = payment.paidAtEpochMs.takeIf { it > 0L }
                ?: payment.createdAt?.toDate()?.time
                ?: saleBaseTime + 2L
            rawEvents += RawEvent(
                id = "pay_${payment.id.ifBlank { payment.receiptNumber }}",
                type = KhataEntryType.JAMA,
                title = "Jama • ${payment.receiptNumber.ifBlank { "Payment" }}",
                subtitle = detailParts.joinToString(" • "),
                amountPkr = payment.amountPkr,
                timestampEpochMs = effectiveTs,
                creditsBalance = isCredited,
                sortOrder = 2,
                paymentRecord = payment,
                reference = payment.receiptNumber
            )
        }

        udhaarCharges.forEachIndexed { index, charge ->
            rawEvents += RawEvent(
                id = "udhaar_${index}_${charge.chargeDateEpochMs}",
                type = KhataEntryType.UDHAAR,
                title = "Udhaar / Extra Charge",
                subtitle = charge.reason,
                amountPkr = charge.amountPkr,
                timestampEpochMs = charge.chargeDateEpochMs,
                creditsBalance = true,
                sortOrder = 3,
                reference = "UDHAAR-${index + 1}"
            )
        }

        val sorted = rawEvents.sortedWith(
            compareBy<RawEvent> { it.timestampEpochMs }.thenBy { it.sortOrder }
        )

        var running = 0L
        val chronological = sorted.map { ev ->
            if (ev.creditsBalance) {
                running = when (ev.type) {
                    KhataEntryType.SALE_OPENING -> running + ev.amountPkr
                    KhataEntryType.UDHAAR -> running + ev.amountPkr
                    KhataEntryType.JAMA -> (running - ev.amountPkr).coerceAtLeast(0L)
                }
            }
            KhataLedgerRow(
                id = ev.id,
                type = ev.type,
                title = ev.title,
                subtitle = ev.subtitle,
                amountPkr = ev.amountPkr,
                runningBalancePkr = running,
                timestampEpochMs = ev.timestampEpochMs,
                paymentRecord = ev.paymentRecord,
                reference = ev.reference
            )
        }
        return chronological.asReversed()
    }

    fun computeShopFinancialSummary(
        customers: List<CustomerRecord>,
        expenses: List<ExpenseRecord>
    ): ShopFinancialSummary {
        val grossSales = customers.sumOf { it.totalPricePkr }
        val purchaseCost = customers.sumOf { it.purchaseCostPkr.coerceAtLeast(0L) }
        val totalExpenses = expenses.sumOf { it.amountPkr.coerceAtLeast(0L) }
        val grossBeforeExp = grossSales - purchaseCost
        val netProfit = grossBeforeExp - totalExpenses
        val totalCollected = customers.sumOf { it.totalPaidPkr }
        val totalOutstanding = customers.sumOf { it.remainingBalancePkr }
        return ShopFinancialSummary(
            grossSalesPkr = grossSales,
            totalPurchaseCostPkr = purchaseCost,
            totalExpensesPkr = totalExpenses,
            grossProfitBeforeExpensesPkr = grossBeforeExp,
            netProfitPkr = netProfit,
            totalCollectedPkr = totalCollected,
            totalOutstandingPkr = totalOutstanding
        )
    }

    fun encodeRecoveryAuditSummary(
        collector: String,
        promiseDateEpochMs: Long,
        updatedAtEpochMs: Long,
        note: String
    ): String {
        val cleanCollector = collector.trim().replace("|", " ").take(60)
        val cleanNote = note.trim().replace("|", " ").take(320)
        return "RECOVERY|$cleanCollector|${promiseDateEpochMs.coerceAtLeast(0L)}|${updatedAtEpochMs.coerceAtLeast(0L)}|$cleanNote"
            .take(500)
    }

    fun parseRecoveryAuditSummary(customerId: String, raw: String): RecoveryFollowUp? {
        if (!raw.startsWith("RECOVERY|")) return null
        val parts = raw.split("|", limit = 5)
        if (parts.size < 5) return null
        return RecoveryFollowUp(
            customerId = customerId,
            assignedCollector = parts[1].trim(),
            promiseDateEpochMs = parts[2].toLongOrNull() ?: 0L,
            updatedAtEpochMs = parts[3].toLongOrNull() ?: 0L,
            followUpNote = parts[4].trim()
        )
    }

    fun encodeCollectorsAuditSummary(collectors: List<String>): String {
        val clean = collectors.map { it.trim().replace("|", " ") }
            .filter { it.isNotEmpty() }
            .distinct()
        return ("COLLECTORS|" + clean.joinToString("|")).take(500)
    }

    fun parseCollectorsAuditSummary(raw: String): List<String>? {
        if (!raw.startsWith("COLLECTORS|")) return null
        return raw.removePrefix("COLLECTORS|")
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun filterPaymentsByPeriod(
        payments: List<PaymentRecord>,
        period: PaymentPeriodFilter,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<PaymentRecord> {
        if (period == PaymentPeriodFilter.ALL_TIME) return payments
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowEpochMs }
        val thisYear = nowCal.get(Calendar.YEAR)
        val thisMonth = nowCal.get(Calendar.MONTH)
        val lastCal = Calendar.getInstance().apply {
            timeInMillis = nowEpochMs
            add(Calendar.MONTH, -1)
        }
        val lastYear = lastCal.get(Calendar.YEAR)
        val lastMonth = lastCal.get(Calendar.MONTH)
        return payments.filter { p ->
            val ts = p.paidAtEpochMs.takeIf { it > 0L } ?: p.createdAt?.toDate()?.time ?: return@filter false
            val cal = Calendar.getInstance().apply { timeInMillis = ts }
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH)
            when (period) {
                PaymentPeriodFilter.THIS_MONTH -> y == thisYear && m == thisMonth
                PaymentPeriodFilter.LAST_MONTH -> y == lastYear && m == lastMonth
                PaymentPeriodFilter.ALL_TIME -> true
            }
        }
    }

    fun computePaymentMethodBreakdown(
        payments: List<PaymentRecord>,
        period: PaymentPeriodFilter = PaymentPeriodFilter.THIS_MONTH,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<PaymentMethodSummary> {
        val scoped = filterPaymentsByPeriod(payments, period, nowEpochMs)
            .filter {
                it.verificationStatus == PaymentVerificationStatus.VERIFIED.name ||
                    it.verificationStatus == PaymentVerificationStatus.CORRECTED.name
            }
        return PaymentMethod.entries.map { method ->
            val matching = scoped.filter { it.resolvedMethod() == method }
            PaymentMethodSummary(
                method = method,
                totalAmountPkr = matching.sumOf { it.amountPkr },
                count = matching.size
            )
        }
    }
}
