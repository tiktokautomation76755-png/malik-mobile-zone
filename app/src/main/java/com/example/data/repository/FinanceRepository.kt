package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.R
import com.example.data.model.AdminUser
import com.example.data.model.AppNotification
import com.example.data.model.AuditLog
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CompatibilityTier
import com.example.data.model.CustomerDocType
import com.example.data.model.CustomerDocument
import com.example.data.model.CustomerRecord
import com.example.data.model.DcaConfig
import com.example.data.model.DcaLog
import com.example.data.model.DcaProviderType
import com.example.data.model.DeviceConditionType
import com.example.data.model.DeviceLockStatus
import com.example.data.model.EnrollmentMethod
import com.example.data.model.EnrollmentStatus
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.UserRole
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.Locale

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "malikshaheen76755@gmail.com"
        const val AGREEMENT_VERSION = "v1.0-PK"

        suspend fun compressUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
                val original = input.use { BitmapFactory.decodeStream(it) } ?: return@withContext null

                val maxDim = 540
                val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        original,
                        (original.width * scale).toInt().coerceAtLeast(1),
                        (original.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else original

                var quality = 65
                var encoded: String? = null
                while (quality >= 25) {
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    val candidate = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (candidate.length <= 440_000) {
                        encoded = candidate
                        break
                    }
                    quality -= 15
                }
                if (scaled != original) {
                    scaled.recycle()
                }
                encoded
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    suspend fun resolveUserRole(): Result<Pair<UserRole, CustomerRecord?>> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val email = (user.email ?: "").trim().lowercase(Locale.ROOT)
        return try {
            if (user.isEmailVerified && email == BOOTSTRAPPED_ADMIN_EMAIL) {
                ensureAdminRecord(uid, email, user.displayName ?: "Business Owner")
                return Result.success(UserRole.ADMIN to null)
            }
            val adminDoc = db.collection("admins").document(uid).get().await()
            if (adminDoc.exists()) {
                return Result.success(UserRole.ADMIN to null)
            }
            // Query customer linked by UID first
            val byUid = db.collection("customers")
                .whereEqualTo("customerUid", uid)
                .get()
                .await()
                .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull()
            if (byUid != null) {
                if (byUid.archived || !byUid.portalAccessEnabled) {
                    return Result.success(UserRole.PORTAL_SUSPENDED to byUid)
                }
                return Result.success(UserRole.CUSTOMER to byUid)
            }
            // Query customer pre-registered by verified Google email
            if (user.isEmailVerified && email.isNotBlank()) {
                val byEmail = db.collection("customers")
                    .whereEqualTo("customerEmail", email)
                    .get()
                    .await()
                    .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
                if (byEmail != null) {
                    if (byEmail.archived || !byEmail.portalAccessEnabled) {
                        return Result.success(UserRole.PORTAL_SUSPENDED to byEmail)
                    }
                    if (byEmail.customerUid.isBlank()) {
                        bindCustomerUid(byEmail.id, uid)
                    }
                    return Result.success(UserRole.CUSTOMER to byEmail.copy(customerUid = uid))
                }
            }
            Result.success(UserRole.UNLINKED_CUSTOMER to null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/$uid")
            Result.failure(e)
        }
    }

    private suspend fun ensureAdminRecord(uid: String, email: String, name: String) {
        val docRef = db.collection("admins").document(uid)
        val existing = docRef.get().await()
        if (!existing.exists()) {
            docRef.set(
                mapOf(
                    "uid" to uid,
                    "email" to email,
                    "displayName" to name.ifBlank { "Business Owner" }.take(100),
                    "role" to "OWNER",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun bindCustomerUid(customerId: String, uid: String) {
        db.collection("customers").document(customerId).update(
            mapOf(
                "customerUid" to uid,
                "lastOnlineEpochMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    fun observeAllCustomers(): Flow<List<CustomerRecord>> = flow {
        requireUserId()
        emitAll(
            db.collection("customers")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.saleDateEpochMs }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "customers")
                    throw e
                }
        )
    }

    fun observeCustomerByUid(customerUid: String): Flow<CustomerRecord?> = flow {
        require(customerUid.isNotBlank())
        emitAll(
            db.collection("customers")
                .whereEqualTo("customerUid", customerUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "customers")
                    throw e
                }
        )
    }

    fun observeAllPayments(): Flow<List<PaymentRecord>> = flow {
        requireUserId()
        emitAll(
            db.collection("payments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.paidAtEpochMs }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "payments")
                    throw e
                }
        )
    }

    fun observeCustomerPayments(customerUid: String): Flow<List<PaymentRecord>> = flow {
        require(customerUid.isNotBlank())
        val user = auth.currentUser
        val verifiedEmail = if (user?.isEmailVerified == true) {
            user.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        } else null

        val query = if (verifiedEmail != null) {
            db.collection("payments").whereEqualTo("customerEmail", verifiedEmail)
        } else {
            db.collection("payments").whereEqualTo("customerUid", customerUid)
        }

        emitAll(
            query
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.paidAtEpochMs }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "payments")
                    throw e
                }
        )
    }

    fun observeCustomerDocuments(customerId: String): Flow<List<CustomerDocument>> = flow {
        requireUserId()
        emitAll(
            db.collection("customers").document(customerId).collection("documents")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomerDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "customers/$customerId/documents")
                    throw e
                }
        )
    }

    fun observeDcaLogs(): Flow<List<DcaLog>> = flow {
        requireUserId()
        emitAll(
            db.collection("dca_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DcaLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "dca_logs")
                    throw e
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        requireUserId()
        emitAll(
            db.collection("audit_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "audit_logs")
                    throw e
                }
        )
    }

    fun observeAdminNotifications(): Flow<List<AppNotification>> = flow {
        requireUserId()
        emitAll(
            db.collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "notifications")
                    throw e
                }
        )
    }

    fun observeCustomerNotifications(customerUid: String): Flow<List<AppNotification>> = flow {
        require(customerUid.isNotBlank())
        val user = auth.currentUser
        val verifiedEmail = if (user?.isEmailVerified == true) {
            user.email?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        } else null

        val query = if (verifiedEmail != null) {
            db.collection("notifications")
                .whereEqualTo("recipientRole", "CUSTOMER")
                .whereEqualTo("customerEmail", verifiedEmail)
        } else {
            db.collection("notifications")
                .whereEqualTo("recipientRole", "CUSTOMER")
                .whereEqualTo("customerUid", customerUid)
        }

        emitAll(
            query
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "notifications")
                    throw e
                }
        )
    }

    fun observeDcaConfig(): Flow<DcaConfig?> = flow {
        requireUserId()
        emitAll(
            db.collection("dca_config").document("default")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(DcaConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { e ->
                    handleFlowError(e, OperationType.GET, "dca_config/default")
                    throw e
                }
        )
    }

    fun observeAdmins(): Flow<List<AdminUser>> = flow {
        requireUserId()
        emitAll(
            db.collection("admins")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.role != "OWNER" }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.LIST, "admins")
                    throw e
                }
        )
    }

    fun observeBusinessContactConfig(): Flow<BusinessContactConfig> = flow {
        requireUserId()
        emitAll(
            db.collection("business_settings").document("contact")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(BusinessContactConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: BusinessContactConfig()
                    } else {
                        BusinessContactConfig()
                    }
                }
                .catch { e ->
                    handleFlowError(e, OperationType.GET, "business_settings/contact")
                    throw e
                }
        )
    }

    suspend fun registerCustomer(
        customer: CustomerRecord,
        compressedDocs: Map<CustomerDocType, String>
    ): Result<String> {
        var path = "customers"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("customers").document()
            path = docRef.path

            val enriched = customer.copy(
                hasPhoto = compressedDocs.containsKey(CustomerDocType.CUSTOMER_PHOTO),
                hasCnicFront = compressedDocs.containsKey(CustomerDocType.CNIC_FRONT),
                hasCnicBack = compressedDocs.containsKey(CustomerDocType.CNIC_BACK)
            )
            docRef.set(enriched.toCreateMap(adminUid)).await()

            compressedDocs.forEach { (docType, base64) ->
                val docId = docType.name
                db.collection("customers").document(docRef.id)
                    .collection("documents").document(docId)
                    .set(
                        mapOf(
                            "customerUid" to enriched.customerUid,
                            "customerEmail" to enriched.customerEmail.lowercase(Locale.ROOT),
                            "docType" to docType.name,
                            "base64Data" to base64,
                            "sizeBytes" to base64.length.toLong(),
                            "protectedRecord" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            logAuditInternal(
                entityType = "CUSTOMER",
                entityId = docRef.id,
                action = "CUSTOMER_REGISTERED",
                summary = "Registered ${enriched.fullName} (${enriched.customerCode}) - ${enriched.mobileBrand} ${enriched.mobileModel}",
                actorUid = adminUid
            )
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = docRef.id,
                customerUid = enriched.customerUid,
                customerEmail = enriched.customerEmail,
                category = "NEW_MOBILE_SALE",
                title = "New Customer & Sale: ${enriched.customerCode}",
                message = "${enriched.fullName} registered for ${enriched.mobileBrand} ${enriched.mobileModel} (PKR ${enriched.totalPricePkr})."
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerProfile(
        customerId: String,
        fullName: String,
        primaryPhone: String,
        secondaryPhone: String?,
        address: String,
        customerEmail: String,
        archived: Boolean
    ): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            val adminUid = requireUserId()
            val custRef = db.collection("customers").document(customerId)
            val now = System.currentTimeMillis()
            db.runTransaction { tx ->
                val snap = tx.get(custRef)
                val existingCust = snap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record $customerId not found.")
                val restoredStatus = if (archived) {
                    FinancingStatus.ARCHIVED.name
                } else {
                    InstallmentCalculator.computeOverdueStatus(
                        existingCust.copy(archived = false),
                        now
                    ).first.name
                }
                val payload = mutableMapOf<String, Any>(
                    "fullName" to fullName.trim(),
                    "primaryPhone" to primaryPhone.trim(),
                    "address" to address.trim(),
                    "customerEmail" to customerEmail.trim().lowercase(Locale.ROOT),
                    "archived" to archived,
                    "financingStatus" to restoredStatus,
                    "secondaryPhone" to secondaryPhone?.trim().orEmpty(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(custRef, payload)
            }.await()
            logAuditInternal("CUSTOMER", customerId, if (archived) "CUSTOMER_DEACTIVATED" else "CUSTOMER_ACTIVATED_UPDATED", "Updated profile for $fullName (archived=$archived)", adminUid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerDeviceAndImei(
        customerId: String,
        mobileBrand: String,
        mobileModel: String,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?,
        compatibilityTier: CompatibilityTier,
        enrollmentMethod: EnrollmentMethod
    ): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            val adminUid = requireUserId()
            val payload = mutableMapOf<String, Any>(
                "mobileBrand" to mobileBrand.trim(),
                "mobileModel" to mobileModel.trim(),
                "imei1" to imei1.trim(),
                "serialNumber" to serialNumber.trim(),
                "deviceConditionType" to conditionType.name,
                "compatibilityTier" to compatibilityTier.name,
                "enrollmentMethod" to enrollmentMethod.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanImei2 = imei2?.trim().orEmpty()
            payload["imei2"] = cleanImei2
            val cleanNotes = conditionNotes?.trim().orEmpty()
            payload["conditionNotes"] = cleanNotes

            db.collection("customers").document(customerId).update(payload).await()
            logAuditInternal(
                entityType = "DEVICE",
                entityId = customerId,
                action = "DEVICE_IMEI_UPDATED",
                summary = "Updated hardware to $mobileBrand $mobileModel (IMEI $imei1, Serial $serialNumber)",
                actorUid = adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerInstallmentPlan(
        customerId: String,
        requestedTotalInstallments: Long,
        overrideMonthlyInstallmentPkr: Long?,
        dueDayOfMonth: Long,
        gracePeriodDays: Long,
        newNextPaymentDateEpochMs: Long
    ): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            val adminUid = requireUserId()
            val custRef = db.collection("customers").document(customerId)
            val now = System.currentTimeMillis()
            val summary = db.runTransaction { tx ->
                val snap = tx.get(custRef)
                val live = snap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record $customerId not found.")
                if (requestedTotalInstallments < live.paidInstallments) {
                    throw IllegalStateException("Total installments cannot be less than paid installments (${live.paidInstallments}).")
                }
                val adjusted = InstallmentCalculator.recalculateAdjustedPlan(
                    remainingBalancePkr = live.remainingBalancePkr,
                    paidInstallments = live.paidInstallments,
                    requestedTotalInstallments = requestedTotalInstallments,
                    overrideMonthlyInstallmentPkr = overrideMonthlyInstallmentPkr,
                    dueDayOfMonth = dueDayOfMonth,
                    gracePeriodDays = gracePeriodDays,
                    baseNextDueDateEpochMs = newNextPaymentDateEpochMs
                )
                val updatedPreview = live.copy(
                    totalInstallments = adjusted.totalInstallments,
                    monthlyInstallmentPkr = adjusted.monthlyInstallmentPkr,
                    dueDayOfMonth = adjusted.dueDayOfMonth,
                    gracePeriodDays = adjusted.gracePeriodDays,
                    nextPaymentDateEpochMs = adjusted.nextPaymentDateEpochMs,
                    finalPaymentDateEpochMs = adjusted.finalPaymentDateEpochMs
                )
                val (status, overduePkr, _) = InstallmentCalculator.computeOverdueStatus(updatedPreview, now)
                tx.update(
                    custRef,
                    mapOf(
                        "totalInstallments" to adjusted.totalInstallments,
                        "monthlyInstallmentPkr" to adjusted.monthlyInstallmentPkr,
                        "dueDayOfMonth" to adjusted.dueDayOfMonth,
                        "gracePeriodDays" to adjusted.gracePeriodDays,
                        "nextPaymentDateEpochMs" to adjusted.nextPaymentDateEpochMs,
                        "finalPaymentDateEpochMs" to adjusted.finalPaymentDateEpochMs,
                        "financingStatus" to status.name,
                        "overdueAmountPkr" to overduePkr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                "Updated ${live.customerCode} plan to PKR ${adjusted.monthlyInstallmentPkr}/mo x ${adjusted.totalInstallments} months (due day ${adjusted.dueDayOfMonth}, grace ${adjusted.gracePeriodDays}d)"
            }.await()
            logAuditInternal("INSTALLMENT_PLAN", customerId, "INSTALLMENT_PLAN_UPDATED", summary, adminUid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun manageCustomerLoginAccount(
        customerId: String,
        newEmail: String,
        resetBoundUid: Boolean,
        portalAccessEnabled: Boolean
    ): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            val adminUid = requireUserId()
            val cleanEmail = newEmail.trim().lowercase(Locale.ROOT)
            val updates = mutableMapOf<String, Any>(
                "customerEmail" to cleanEmail,
                "portalAccessEnabled" to portalAccessEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resetBoundUid) {
                updates["customerUid"] = ""
            }
            db.collection("customers").document(customerId).update(updates).await()
            logAuditInternal(
                entityType = "CUSTOMER_LOGIN",
                entityId = customerId,
                action = "CUSTOMER_LOGIN_UPDATED",
                summary = "Updated login email=$cleanEmail, portalAccess=$portalAccessEnabled, resetBoundUid=$resetBoundUid",
                actorUid = adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncOverdueStatus(customer: CustomerRecord, overdueAmountPkr: Long): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            requireUserId()
            db.collection("customers").document(customer.id).update(
                mapOf(
                    "financingStatus" to FinancingStatus.OVERDUE.name,
                    "overdueAmountPkr" to overdueAmountPkr.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordInstallmentPayment(
        customer: CustomerRecord,
        amountPkr: Long,
        method: PaymentMethod,
        referenceNumber: String,
        notes: String,
        verifyImmediately: Boolean
    ): Result<String> {
        var path = "payments"
        return try {
            val adminUid = requireUserId()
            if (amountPkr <= 0L) {
                throw IllegalArgumentException("Payment amount must be greater than zero.")
            }
            val payRef = db.collection("payments").document()
            val custRef = db.collection("customers").document(customer.id)
            path = payRef.path
            val receiptNo = "RCPT-${System.currentTimeMillis().toString().takeLast(7)}"
            val status = if (verifyImmediately) PaymentVerificationStatus.VERIFIED else PaymentVerificationStatus.PENDING_VERIFICATION
            val now = System.currentTimeMillis()

            val outcome = if (verifyImmediately) {
                db.runTransaction { tx ->
                    val custSnap = tx.get(custRef)
                    val liveCust = custSnap.toObject(CustomerRecord::class.java)
                        ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                    if (amountPkr > liveCust.remainingBalancePkr) {
                        throw IllegalStateException("Payment PKR $amountPkr exceeds remaining balance PKR ${liveCust.remainingBalancePkr}.")
                    }
                    val nextInstNum = (liveCust.paidInstallments + 1).coerceAtMost(liveCust.totalInstallments)
                    val balanceUpdates = InstallmentCalculator.applyVerifiedPaymentMath(
                        totalPricePkr = liveCust.totalPricePkr,
                        downPaymentPkr = liveCust.downPaymentPkr,
                        currentTotalPaidPkr = liveCust.totalPaidPkr,
                        currentRemainingBalancePkr = liveCust.remainingBalancePkr,
                        currentPaidInstallments = liveCust.paidInstallments,
                        totalInstallments = liveCust.totalInstallments,
                        dueDayOfMonth = liveCust.dueDayOfMonth,
                        currentNextPaymentDateEpochMs = liveCust.nextPaymentDateEpochMs,
                        paymentAmountPkr = amountPkr,
                        nowEpochMs = now
                    )
                    tx.set(
                        payRef,
                        mapOf(
                            "customerId" to liveCust.id,
                            "customerCode" to liveCust.customerCode,
                            "customerName" to liveCust.fullName,
                            "customerUid" to liveCust.customerUid,
                            "customerEmail" to liveCust.customerEmail,
                            "amountPkr" to amountPkr,
                            "paymentMethod" to method.name,
                            "referenceNumber" to referenceNumber.trim(),
                            "receiptNumber" to receiptNo,
                            "installmentNumber" to nextInstNum,
                            "verificationStatus" to status.name,
                            "notes" to notes.trim(),
                            "recordedByUid" to adminUid,
                            "verifiedByUid" to adminUid,
                            "paidAtEpochMs" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(custRef, balanceUpdates + ("updatedAt" to FieldValue.serverTimestamp()))
                    liveCust to ((balanceUpdates["remainingBalancePkr"] as? Long) ?: 0L)
                }.await()
            } else {
                db.runTransaction { tx ->
                    val custSnap = tx.get(custRef)
                    val liveCust = custSnap.toObject(CustomerRecord::class.java)
                        ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                    if (amountPkr > liveCust.remainingBalancePkr) {
                        throw IllegalStateException("Payment PKR $amountPkr exceeds remaining balance PKR ${liveCust.remainingBalancePkr}.")
                    }
                    val nextInstNum = (liveCust.paidInstallments + 1).coerceAtMost(liveCust.totalInstallments)
                    tx.set(
                        payRef,
                        mapOf(
                            "customerId" to liveCust.id,
                            "customerCode" to liveCust.customerCode,
                            "customerName" to liveCust.fullName,
                            "customerUid" to liveCust.customerUid,
                            "customerEmail" to liveCust.customerEmail,
                            "amountPkr" to amountPkr,
                            "paymentMethod" to method.name,
                            "referenceNumber" to referenceNumber.trim(),
                            "receiptNumber" to receiptNo,
                            "installmentNumber" to nextInstNum,
                            "verificationStatus" to status.name,
                            "notes" to notes.trim(),
                            "recordedByUid" to adminUid,
                            "verifiedByUid" to "",
                            "paidAtEpochMs" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    liveCust to liveCust.remainingBalancePkr
                }.await()
            }

            if (verifyImmediately) {
                notifyAfterVerifiedPayment(outcome.first, amountPkr, outcome.second, adminUid)
            } else {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    customerEmail = customer.customerEmail,
                    category = "PAYMENT_RECEIVED",
                    title = "Payment Pending Verification",
                    message = "${customer.fullName} submitted PKR $amountPkr (${method.label}). Verify to update balance."
                )
            }

            logAuditInternal(
                "PAYMENT",
                payRef.id,
                "PAYMENT_RECORDED",
                "Recorded PKR $amountPkr (${method.label}) for ${customer.customerCode}, receipt $receiptNo",
                adminUid
            )
            Result.success(payRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyPendingPayment(payment: PaymentRecord, customer: CustomerRecord): Result<Unit> {
        val path = "payments/${payment.id}"
        return try {
            val adminUid = requireUserId()
            val payRef = db.collection("payments").document(payment.id)
            val custRef = db.collection("customers").document(customer.id)
            val now = System.currentTimeMillis()

            val (liveCust, liveAmount, newRemaining) = db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                val livePay = paySnap.toObject(PaymentRecord::class.java)
                    ?: throw IllegalStateException("Payment record ${payment.id} not found.")
                if (livePay.verificationStatus != PaymentVerificationStatus.PENDING_VERIFICATION.name) {
                    throw IllegalStateException("Payment ${livePay.receiptNumber} is already ${livePay.verificationStatus}.")
                }
                val custSnap = tx.get(custRef)
                val currentCust = custSnap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                if (livePay.amountPkr <= 0L) {
                    throw IllegalStateException("Payment amount must be greater than zero.")
                }
                if (livePay.amountPkr > currentCust.remainingBalancePkr) {
                    throw IllegalStateException("Payment PKR ${livePay.amountPkr} exceeds remaining balance PKR ${currentCust.remainingBalancePkr}. Use Correct Payment first.")
                }
                val balanceUpdates = InstallmentCalculator.applyVerifiedPaymentMath(
                    totalPricePkr = currentCust.totalPricePkr,
                    downPaymentPkr = currentCust.downPaymentPkr,
                    currentTotalPaidPkr = currentCust.totalPaidPkr,
                    currentRemainingBalancePkr = currentCust.remainingBalancePkr,
                    currentPaidInstallments = currentCust.paidInstallments,
                    totalInstallments = currentCust.totalInstallments,
                    dueDayOfMonth = currentCust.dueDayOfMonth,
                    currentNextPaymentDateEpochMs = currentCust.nextPaymentDateEpochMs,
                    paymentAmountPkr = livePay.amountPkr,
                    nowEpochMs = now
                )
                tx.update(
                    payRef,
                    mapOf(
                        "verificationStatus" to PaymentVerificationStatus.VERIFIED.name,
                        "verifiedByUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(custRef, balanceUpdates + ("updatedAt" to FieldValue.serverTimestamp()))
                Triple(currentCust, livePay.amountPkr, (balanceUpdates["remainingBalancePkr"] as? Long) ?: 0L)
            }.await()

            notifyAfterVerifiedPayment(liveCust, liveAmount, newRemaining, adminUid)
            logAuditInternal(
                "PAYMENT",
                payment.id,
                "PAYMENT_VERIFIED",
                "Verified payment ${payment.receiptNumber} of PKR $liveAmount",
                adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun correctPaymentEntry(
        payment: PaymentRecord,
        customer: CustomerRecord,
        correctedAmountPkr: Long,
        correctionReason: String
    ): Result<Unit> {
        val path = "payments/${payment.id}"
        return try {
            val adminUid = requireUserId()
            if (correctedAmountPkr <= 0L) {
                throw IllegalArgumentException("Corrected amount must be greater than zero.")
            }
            val payRef = db.collection("payments").document(payment.id)
            val custRef = db.collection("customers").document(customer.id)
            val now = System.currentTimeMillis()

            val previousAmount = db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                val livePay = paySnap.toObject(PaymentRecord::class.java)
                    ?: throw IllegalStateException("Payment record ${payment.id} not found.")
                val custSnap = tx.get(custRef)
                val liveCust = custSnap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record ${customer.id} not found.")

                val balanceUpdates = InstallmentCalculator.applyPaymentCorrectionMath(
                    totalPricePkr = liveCust.totalPricePkr,
                    downPaymentPkr = liveCust.downPaymentPkr,
                    currentTotalPaidPkr = liveCust.totalPaidPkr,
                    currentPaidInstallments = liveCust.paidInstallments,
                    totalInstallments = liveCust.totalInstallments,
                    previousStatusRaw = livePay.verificationStatus,
                    previousAmountPkr = livePay.amountPkr,
                    correctedAmountPkr = correctedAmountPkr
                )
                val newPaid = (balanceUpdates["totalPaidPkr"] as? Long) ?: liveCust.totalPaidPkr
                val newRemaining = (balanceUpdates["remainingBalancePkr"] as? Long) ?: liveCust.remainingBalancePkr
                val newPaidInst = (balanceUpdates["paidInstallments"] as? Long) ?: liveCust.paidInstallments
                val (recomputedStatus, recomputedOverdue, _) = InstallmentCalculator.computeOverdueStatus(
                    liveCust.copy(
                        totalPaidPkr = newPaid,
                        remainingBalancePkr = newRemaining,
                        paidInstallments = newPaidInst
                    ),
                    now
                )
                tx.update(
                    payRef,
                    mapOf(
                        "amountPkr" to correctedAmountPkr,
                        "verificationStatus" to PaymentVerificationStatus.CORRECTED.name,
                        "notes" to correctionReason.trim(),
                        "verifiedByUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    custRef,
                    balanceUpdates + mapOf(
                        "financingStatus" to recomputedStatus.name,
                        "overdueAmountPkr" to recomputedOverdue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                livePay.amountPkr
            }.await()

            logAuditInternal(
                "PAYMENT",
                payment.id,
                "PAYMENT_CORRECTED",
                "Corrected ${payment.receiptNumber} from PKR $previousAmount to PKR $correctedAmountPkr. Reason: $correctionReason",
                adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun notifyAfterVerifiedPayment(
        customer: CustomerRecord,
        amountPkr: Long,
        newRemaining: Long,
        adminUid: String
    ) {
        val isCompleted = newRemaining == 0L
        if (customer.customerUid.isNotBlank() || customer.customerEmail.isNotBlank()) {
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = if (isCompleted) "FINANCING_COMPLETED" else "PAYMENT_CONFIRMATION",
                title = if (isCompleted) "Financing Completed!" else "Payment Confirmed",
                message = if (isCompleted) {
                    "All installments for ${customer.mobileBrand} ${customer.mobileModel} are paid. Device ready for release."
                } else {
                    "Received PKR $amountPkr. Remaining balance: PKR $newRemaining."
                }
            )
        }
        if (isCompleted) {
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = "FINANCING_COMPLETED",
                title = "Ready to Release: ${customer.customerCode}",
                message = "${customer.fullName} completed all installments. You may now release the device from management."
            )
        }
        logAuditInternal(
            "CUSTOMER",
            customer.id,
            "BALANCE_UPDATED",
            "Balance updated to PKR $newRemaining after verified payment of PKR $amountPkr",
            adminUid
        )
    }

    suspend fun updateDeviceControlState(
        customer: CustomerRecord,
        newLockStatus: DeviceLockStatus,
        newEnrollmentStatus: EnrollmentStatus,
        uninstallProtected: Boolean,
        actionName: String,
        provider: DcaProviderType,
        logStatus: String,
        details: String,
        externalDeviceId: String? = null
    ): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            val actorUid = requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "deviceLockStatus" to newLockStatus.name,
                "enrollmentStatus" to newEnrollmentStatus.name,
                "uninstallProtected" to uninstallProtected,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!externalDeviceId.isNullOrBlank()) {
                updateMap["externalDeviceId"] = externalDeviceId
            }
            db.collection("customers").document(customer.id).update(updateMap).await()

            val logRef = db.collection("dca_logs").document()
            logRef.set(
                mapOf(
                    "customerId" to customer.id,
                    "customerCode" to customer.customerCode,
                    "customerUid" to customer.customerUid,
                    "customerEmail" to customer.customerEmail,
                    "imei1" to customer.imei1,
                    "action" to actionName,
                    "provider" to provider.name,
                    "status" to logStatus,
                    "details" to details.take(500),
                    "performedByUid" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val category = when (newLockStatus) {
                DeviceLockStatus.LOCKED -> "DEVICE_LOCKED"
                DeviceLockStatus.UNLOCKED -> "DEVICE_UNLOCKED"
                DeviceLockStatus.RELEASED -> "DEVICE_RELEASED"
                else -> "DEVICE_POLICY"
            }
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category,
                title = "Device Status: ${newLockStatus.label}",
                message = details.take(350)
            )
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category,
                title = "${customer.customerCode} — ${newLockStatus.label}",
                message = details.take(350)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptElectronicAgreement(customerId: String): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            requireUserId()
            db.collection("customers").document(customerId).update(
                mapOf(
                    "agreementSigned" to true,
                    "agreementVersion" to AGREEMENT_VERSION,
                    "agreementSignedEpochMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerGpsLocation(
        customer: CustomerRecord,
        consentGranted: Boolean,
        sharingActive: Boolean,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Float?
    ): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            requireUserId()
            val now = System.currentTimeMillis()
            val payload = mutableMapOf<String, Any>(
                "gpsConsentGranted" to consentGranted,
                "gpsSharingActive" to sharingActive,
                "lastOnlineEpochMs" to now,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (latitude != null && longitude != null) {
                payload["lastLatitude"] = latitude
                payload["lastLongitude"] = longitude
                payload["lastLocationEpochMs"] = now
            }
            if (accuracyMeters != null) {
                payload["lastLocationAccuracyM"] = accuracyMeters.toDouble()
            }
            db.collection("customers").document(customer.id).update(payload).await()

            if (latitude != null && longitude != null) {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    customerEmail = customer.customerEmail,
                    category = "DEVICE_LOCATION_UPDATE",
                    title = "Location Updated: ${customer.customerCode}",
                    message = "${customer.fullName}'s device shared GPS (${String.format(Locale.US, "%.4f, %.4f", latitude, longitude)})."
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDcaConfig(
        selectedProvider: DcaProviderType,
        baseUrl: String,
        webhookUrl: String,
        graceDays: Long,
        autoLockDays: Long
    ): Result<Unit> {
        val path = "dca_config/default"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("dca_config").document("default")
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "selectedProvider" to selectedProvider.name,
                        "baseUrl" to baseUrl.trim(),
                        "webhookUrl" to webhookUrl.trim(),
                        "defaultGracePeriodDays" to graceDays.coerceIn(0L, 30L),
                        "autoLockAfterGraceDays" to autoLockDays.coerceIn(0L, 60L),
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "selectedProvider" to selectedProvider.name,
                        "baseUrl" to baseUrl.trim(),
                        "webhookUrl" to webhookUrl.trim(),
                        "defaultGracePeriodDays" to graceDays.coerceIn(0L, 30L),
                        "autoLockAfterGraceDays" to autoLockDays.coerceIn(0L, 60L),
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendPaymentReminderNotification(customer: CustomerRecord): Result<Unit> {
        return try {
            requireUserId()
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = if (customer.financingStatus == FinancingStatus.OVERDUE.name) "OVERDUE_REMINDER" else "PAYMENT_REMINDER",
                title = "Installment Reminder (${customer.customerCode})",
                message = "Your monthly installment of PKR ${customer.monthlyInstallmentPkr} for ${customer.mobileBrand} ${customer.mobileModel} is due. Please clear dues to avoid device restrictions."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun submitCustomerDispute(
        customer: CustomerRecord,
        payment: PaymentRecord?,
        subject: String,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val safeSubject = subject.trim().ifBlank { "Manual Review Request" }
            val receiptPrefix = payment?.let { "[Receipt ${it.receiptNumber}] " } ?: ""
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = uid,
                customerEmail = customer.customerEmail,
                category = "DISPUTE_REVIEW",
                title = "${customer.customerCode}: $safeSubject".take(120),
                message = "$receiptPrefix${customer.fullName}: ${reason.trim()}".take(400)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun resolveCustomerDispute(
        notification: AppNotification,
        decisionLabel: String,
        resolutionNote: String
    ): Result<Unit> {
        val path = "notifications/${notification.id}"
        return try {
            val adminUid = requireUserId()
            val cleanDecision = decisionLabel.trim().ifBlank { "Reviewed" }
            val cleanNote = resolutionNote.trim()
            db.collection("notifications").document(notification.id).update(
                mapOf(
                    "readStatus" to true,
                    "category" to "DISPUTE_REVIEWED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = notification.customerId,
                customerUid = notification.customerUid,
                customerEmail = notification.customerEmail,
                category = "DISPUTE_RESOLVED",
                title = "Review Update: $cleanDecision".take(120),
                message = cleanNote.take(400)
            )
            logAuditInternal(
                entityType = "DISPUTE",
                entityId = notification.id,
                action = "DISPUTE_REVIEWED",
                summary = "$cleanDecision for ${notification.customerEmail}: $cleanNote",
                actorUid = adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "readStatus" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllAdminNotificationsRead(unreadIds: List<String>): Result<Int> {
        return try {
            requireUserId()
            var count = 0
            unreadIds.forEach { id ->
                db.collection("notifications").document(id).update(
                    mapOf(
                        "readStatus" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                count++
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun sendCustomNotificationToCustomer(
        customer: CustomerRecord,
        title: String,
        message: String,
        category: String = "ADMIN_NOTICE"
    ): Result<Unit> {
        return try {
            val adminUid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanMsg = message.trim().take(400)
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category.trim().ifBlank { "ADMIN_NOTICE" },
                title = cleanTitle,
                message = cleanMsg
            )
            logAuditInternal(
                entityType = "NOTIFICATION",
                entityId = customer.id,
                action = "NOTIFICATION_SENT",
                summary = "Sent notice '$cleanTitle' to ${customer.fullName} (${customer.customerCode})",
                actorUid = adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun saveBusinessContactConfig(config: BusinessContactConfig): Result<Unit> {
        val path = "business_settings/contact"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("business_settings").document("contact")
            val snap = docRef.get().await()
            val existingPinHash = snap.getString("masterPinHash").orEmpty()
            val shopName = config.shopName.trim().ifBlank { "Malik Mobile Zone" }
            val ownerName = config.ownerName.trim()
            val ownerPhone = config.ownerPhone.trim()
            val jazzCashTitle = config.jazzCashTitle.trim()
            val jazzCashNumber = config.jazzCashNumber.trim()
            val easyPaisaTitle = config.easyPaisaTitle.trim()
            val easyPaisaNumber = config.easyPaisaNumber.trim()
            val supportNote = config.supportNote.trim()
            val pinHashToSave = config.masterPinHash.trim().ifBlank { existingPinHash }

            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "shopName" to shopName,
                        "ownerName" to ownerName,
                        "ownerPhone" to ownerPhone,
                        "jazzCashTitle" to jazzCashTitle,
                        "jazzCashNumber" to jazzCashNumber,
                        "easyPaisaTitle" to easyPaisaTitle,
                        "easyPaisaNumber" to easyPaisaNumber,
                        "supportNote" to supportNote,
                        "masterPinHash" to pinHashToSave,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "shopName" to shopName,
                        "ownerName" to ownerName,
                        "ownerPhone" to ownerPhone,
                        "jazzCashTitle" to jazzCashTitle,
                        "jazzCashNumber" to jazzCashNumber,
                        "easyPaisaTitle" to easyPaisaTitle,
                        "easyPaisaNumber" to easyPaisaNumber,
                        "supportNote" to supportNote,
                        "masterPinHash" to pinHashToSave,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                entityType = "BUSINESS_SETTINGS",
                entityId = "contact",
                action = "CONTACT_SETTINGS_UPDATED",
                summary = "Updated official Contact Us ($shopName / $ownerName / $ownerPhone) & JazzCash/Easypaisa accounts",
                actorUid = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAdminMasterPinHash(pinHash: String): Result<Unit> {
        val path = "business_settings/contact"
        return try {
            val uid = requireUserId()
            val cleanHash = pinHash.trim()
            require(cleanHash.contains('$')) { "Invalid Master PIN hash format." }
            val docRef = db.collection("business_settings").document("contact")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "masterPinHash" to cleanHash,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val defaults = BusinessContactConfig(masterPinHash = cleanHash)
                docRef.set(
                    mapOf(
                        "shopName" to defaults.shopName,
                        "ownerName" to defaults.ownerName,
                        "ownerPhone" to defaults.ownerPhone,
                        "jazzCashTitle" to defaults.jazzCashTitle,
                        "jazzCashNumber" to defaults.jazzCashNumber,
                        "easyPaisaTitle" to defaults.easyPaisaTitle,
                        "easyPaisaNumber" to defaults.easyPaisaNumber,
                        "supportNote" to defaults.supportNote,
                        "masterPinHash" to cleanHash,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                entityType = "BUSINESS_SETTINGS",
                entityId = "contact",
                action = "MASTER_PIN_UPDATED",
                summary = "Admin updated DPC Master Security PIN hash",
                actorUid = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadCustomerKycDocument(
        customer: CustomerRecord,
        docType: CustomerDocType,
        base64Data: String
    ): Result<Unit> {
        val path = "customers/${customer.id}/documents/${docType.name}"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("customers")
                .document(customer.id)
                .collection("documents")
                .document(docType.name)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "customerUid" to customer.customerUid,
                        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                        "base64Data" to base64Data,
                        "sizeBytes" to base64Data.length.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "customerUid" to customer.customerUid,
                        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                        "docType" to docType.name,
                        "base64Data" to base64Data,
                        "sizeBytes" to base64Data.length.toLong(),
                        "protectedRecord" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val flagField = when (docType) {
                CustomerDocType.CUSTOMER_PHOTO -> "hasPhoto"
                CustomerDocType.CNIC_FRONT -> "hasCnicFront"
                CustomerDocType.CNIC_BACK -> "hasCnicBack"
            }
            db.collection("customers").document(customer.id).update(
                mapOf(
                    flagField to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(
                entityType = "KYC_DOCUMENT",
                entityId = customer.id,
                action = "KYC_DOCUMENT_UPLOADED",
                summary = "Uploaded ${docType.label} for ${customer.fullName} (${customer.customerCode})",
                actorUid = adminUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerGpsHeartbeat(
        customerId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float
    ): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            requireUserId()
            val now = System.currentTimeMillis()
            db.collection("customers").document(customerId).update(
                mapOf(
                    "lastLatitude" to latitude,
                    "lastLongitude" to longitude,
                    "lastLocationAccuracyM" to accuracyMeters.toDouble(),
                    "lastLocationEpochMs" to now,
                    "lastOnlineEpochMs" to now,
                    "gpsSharingActive" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllCustomersOnce(): Result<List<CustomerRecord>> {
        return try {
            requireUserId()
            val list = db.collection("customers").get().await()
                .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "customers")
            Result.failure(e)
        }
    }

    suspend fun fetchCustomerOnceByUid(uid: String): Result<CustomerRecord?> {
        return try {
            require(uid.isNotBlank())
            val list = db.collection("customers")
                .whereEqualTo("customerUid", uid)
                .get()
                .await()
                .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list.firstOrNull())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "customers")
            Result.failure(e)
        }
    }

    suspend fun fetchBusinessContactConfigOnce(): Result<BusinessContactConfig> {
        return try {
            requireUserId()
            val snap = db.collection("business_settings").document("contact").get().await()
            val cfg = if (snap.exists()) {
                snap.toObject(BusinessContactConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: BusinessContactConfig()
            } else {
                BusinessContactConfig()
            }
            Result.success(cfg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "business_settings/contact")
            Result.failure(e)
        }
    }

    suspend fun createAdminInstallmentAlertNotification(
        customer: CustomerRecord,
        category: String,
        title: String,
        message: String
    ): Result<Unit> {
        return try {
            requireUserId()
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category,
                title = title,
                message = message
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun updateOwnAdminProfile(targetUid: String, displayName: String, email: String): Result<Unit> {
        val path = "admins/$targetUid"
        return try {
            val actorUid = requireUserId()
            val docRef = db.collection("admins").document(targetUid)
            val snap = docRef.get().await()
            val cleanName = displayName.trim().take(100)
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to targetUid,
                        "email" to email.trim().lowercase(Locale.ROOT),
                        "displayName" to cleanName,
                        "role" to "OWNER",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                entityType = "ADMIN",
                entityId = targetUid,
                action = "ADMIN_PROFILE_UPDATED",
                summary = "Updated Admin profile display name to '$cleanName'",
                actorUid = actorUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStaffAdminAccount(
        targetUid: String,
        email: String,
        displayName: String,
        role: String
    ): Result<Unit> {
        val cleanUid = targetUid.trim()
        val path = "admins/$cleanUid"
        return try {
            val actorUid = requireUserId()
            val cleanEmail = email.trim().lowercase(Locale.ROOT)
            val cleanName = displayName.trim().take(100)
            val safeRole = if (role == "OWNER") "OWNER" else "STAFF"
            val docRef = db.collection("admins").document(cleanUid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "role" to safeRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to cleanUid,
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "role" to safeRole,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                entityType = "ADMIN_ACCESS",
                entityId = cleanUid,
                action = "ADMIN_ACCESS_UPDATED",
                summary = "Set admin permissions for $cleanEmail ($cleanUid) as $safeRole",
                actorUid = actorUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeStaffAdminAccount(targetAdmin: AdminUser): Result<Unit> {
        val path = "admins/${targetAdmin.uid}"
        return try {
            val actorUid = requireUserId()
            db.collection("admins").document(targetAdmin.uid).delete().await()
            logAuditInternal(
                entityType = "ADMIN_ACCESS",
                entityId = targetAdmin.uid,
                action = "ADMIN_ACCESS_REVOKED",
                summary = "Revoked Admin access for ${targetAdmin.email} (${targetAdmin.uid})",
                actorUid = actorUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun logAuditInternal(
        entityType: String,
        entityId: String,
        action: String,
        summary: String,
        actorUid: String
    ) {
        db.collection("audit_logs").document().set(
            mapOf(
                "entityType" to entityType,
                "entityId" to entityId,
                "action" to action,
                "summary" to summary.take(500),
                "actorUid" to actorUid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private suspend fun createNotificationInternal(
        recipientRole: String,
        customerId: String,
        customerUid: String,
        customerEmail: String,
        category: String,
        title: String,
        message: String
    ) {
        db.collection("notifications").document().set(
            mapOf(
                "recipientRole" to recipientRole,
                "customerId" to customerId,
                "customerUid" to customerUid,
                "customerEmail" to customerEmail.lowercase(Locale.ROOT),
                "category" to category,
                "title" to title.take(120),
                "message" to message.take(400),
                "readStatus" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun compressImageUriToBase64(context: Context, uri: Uri): String? =
        compressUriToBase64(context, uri)

    private fun handleFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception) ?: return
        handleFirestoreError(ex, op, path)
    }
}
