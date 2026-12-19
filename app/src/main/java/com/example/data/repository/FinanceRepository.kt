package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.data.model.AdminAnnouncementConfig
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
import com.example.data.model.ExpenseRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.InventoryItem
import com.example.data.model.InventoryStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.QrProvisioningConfig
import com.example.data.model.RecoveryFollowUp
import com.example.data.model.ShopkeeperProfile
import com.example.data.model.UserRole
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.util.ImageCompressor
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.Locale

data class CustomerAccountCreationResult(
    val customerId: String,
    val customerUid: String,
    val customerCode: String,
    val email: String,
    val password: String,
    val phone: String = "",
    val portalPin: String = "",
    val phoneVerified: Boolean = false,
    val record: CustomerRecord
)

sealed interface OtpDispatchResult {
    data class GatewaySent(
        val phoneE164: String,
        val otpCode: String,
        val messageText: String
    ) : OtpDispatchResult

    data class FallbackRequired(
        val phoneE164: String,
        val otpCode: String,
        val messageText: String,
        val reason: String
    ) : OtpDispatchResult
}

class FinanceRepository(
    primaryDb: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val fallbackDb: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
) {
    @Volatile
    private var db: FirebaseFirestore = primaryDb

    @Volatile
    private var cachedOwnerScopeAdminUid: String? = null

    @Volatile
    private var cachedOwnerScopeValue: String? = null

    constructor(context: Context) : this(
        primaryDb = createPrimaryFirestore(context.applicationContext),
        auth = Firebase.auth,
        fallbackDb = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    )

    companion object {
        const val PRIMARY_FIRESTORE_DB_ID = "ai-studio-android-malikmob-a950c929-dbb9-4892-ba21-542442acbb55"
        const val DEFAULT_ADMIN_DISPLAY_NAME = "Shopkeeper"
        const val CUSTOMER_CREATOR_APP_NAME = "CustomerCreator"
        const val AGREEMENT_VERSION = "v1.0-PK"

        fun createPrimaryFirestore(context: Context): FirebaseFirestore {
            val configuredId = runCatching {
                context.applicationContext.getString(R.string.firestore_database_id).trim()
            }.getOrNull().orEmpty().ifBlank { PRIMARY_FIRESTORE_DB_ID }
            return runCatching {
                FirebaseFirestore.getInstance(configuredId)
            }.recoverCatching {
                FirebaseFirestore.getInstance(PRIMARY_FIRESTORE_DB_ID)
            }.getOrElse {
                FirebaseFirestore.getInstance()
            }
        }

        suspend fun compressUriToBase64(context: Context, uri: Uri): String? =
            ImageCompressor.compressUriToBase64(context, uri).getOrNull()
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    private fun canFallback(error: Throwable): Boolean {
        val fb = fallbackDb ?: return false
        if (db === fb) return false
        val fsEx = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsEx != null) {
            return fsEx.code in setOf(
                FirebaseFirestoreException.Code.NOT_FOUND,
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION,
                FirebaseFirestoreException.Code.INVALID_ARGUMENT
            )
        }
        return error is IllegalStateException || error is IllegalArgumentException
    }

    private suspend fun <T> withDbFallback(block: suspend (FirebaseFirestore) -> T): T {
        val current = db
        return try {
            block(current)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fb = fallbackDb
            if (fb != null && current !== fb && canFallback(e)) {
                Log.w("FinanceRepository", "Primary Firestore DB unavailable (${e.message}); falling back to default Firestore DB.")
                db = fb
                block(fb)
            } else {
                throw e
            }
        }
    }

    private fun <T> observeWithFallback(buildFlow: (FirebaseFirestore) -> Flow<T>): Flow<T> = flow {
        val current = db
        try {
            emitAll(buildFlow(current))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fb = fallbackDb
            if (fb != null && current !== fb && canFallback(e)) {
                Log.w("FinanceRepository", "Primary Firestore listener failed (${e.message}); switching to default Firestore DB.")
                db = fb
                emitAll(buildFlow(fb))
            } else {
                throw e
            }
        }
    }

    private suspend fun resolveAdminOwnerScopeUid(targetDb: FirebaseFirestore = db): String {
        val uid = requireUserId()
        if (cachedOwnerScopeAdminUid == uid && !cachedOwnerScopeValue.isNullOrBlank()) {
            return cachedOwnerScopeValue!!
        }
        val snap = runCatching { targetDb.collection("admins").document(uid).get().await() }.getOrNull()
        val resolved = snap?.getString("ownerUid")?.takeIf { it.isNotBlank() } ?: uid
        cachedOwnerScopeAdminUid = uid
        cachedOwnerScopeValue = resolved
        return resolved
    }

    private fun getOrCreateCustomerCreatorAuth(context: Context): FirebaseAuth {
        val appContext = context.applicationContext
        val primaryApp = FirebaseApp.getInstance()
        val secondaryApp = FirebaseApp.getApps(appContext).firstOrNull { it.name == CUSTOMER_CREATOR_APP_NAME }
            ?: FirebaseApp.initializeApp(appContext, primaryApp.options, CUSTOMER_CREATOR_APP_NAME)
        return FirebaseAuth.getInstance(secondaryApp)
    }

    private fun buildContractCreateMap(
        customer: CustomerRecord,
        customerId: String,
        createdByUid: String,
        ownerUid: String
    ): Map<String, Any> = mapOf(
        "ownerUid" to ownerUid,
        "customerId" to customerId,
        "customerCode" to customer.customerCode,
        "customerUid" to customer.customerUid,
        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
        "primaryPhone" to customer.primaryPhone.trim(),
        "fullName" to customer.fullName.trim(),
        "mobileBrand" to customer.mobileBrand.trim(),
        "mobileModel" to customer.mobileModel.trim(),
        "imei1" to customer.imei1.trim(),
        "totalPricePkr" to customer.totalPricePkr,
        "downPaymentPkr" to customer.downPaymentPkr,
        "remainingBalancePkr" to customer.remainingBalancePkr,
        "totalPaidPkr" to customer.totalPaidPkr,
        "monthlyInstallmentPkr" to customer.monthlyInstallmentPkr,
        "totalInstallments" to customer.totalInstallments,
        "paidInstallments" to customer.paidInstallments,
        "financingStatus" to customer.financingStatus,
        "deviceLockStatus" to customer.deviceLockStatus,
        "isLocked" to (customer.isLocked || customer.deviceLockStatus == DeviceLockStatus.LOCKED.name),
        "phoneVerified" to customer.phoneVerified,
        "createdByUid" to createdByUid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private suspend fun syncContractFields(customerId: String, updates: Map<String, Any>) {
        if (customerId.isBlank() || updates.isEmpty()) return
        runCatching {
            db.collection("contracts").document(customerId).update(updates).await()
        }
    }

    suspend fun upsertOwnerAdmin(
        uid: String,
        email: String,
        displayName: String = DEFAULT_ADMIN_DISPLAY_NAME,
        shopName: String = ""
    ): Result<Unit> {
        return try {
            val cleanEmail = email.trim().lowercase(Locale.ROOT)
            val cleanShop = shopName.trim().take(100)
            val cleanName = displayName.trim().ifBlank { cleanShop.ifBlank { DEFAULT_ADMIN_DISPLAY_NAME } }.take(100)
            withDbFallback { targetDb ->
                val docRef = targetDb.collection("admins").document(uid)
                val existing = runCatching { docRef.get().await() }.getOrNull()
                if (existing != null && existing.exists()) {
                    val resolvedShop = cleanShop.ifBlank {
                        existing.getString("shopName")?.takeIf { it.isNotBlank() } ?: cleanName
                    }
                    docRef.set(
                        mapOf(
                            "uid" to uid,
                            "ownerUid" to (existing.getString("ownerUid")?.takeIf { it.isNotBlank() } ?: uid),
                            "email" to cleanEmail,
                            "displayName" to (existing.getString("displayName")?.takeIf { it.isNotBlank() } ?: cleanName),
                            "shopName" to resolvedShop,
                            "role" to (existing.getString("role")?.takeIf { it.isNotBlank() } ?: "OWNER"),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                    cachedOwnerScopeAdminUid = uid
                    cachedOwnerScopeValue = existing.getString("ownerUid")?.takeIf { it.isNotBlank() } ?: uid
                } else {
                    val resolvedShop = cleanShop.ifBlank { cleanName }
                    docRef.set(
                        mapOf(
                            "uid" to uid,
                            "ownerUid" to uid,
                            "email" to cleanEmail,
                            "displayName" to cleanName,
                            "shopName" to resolvedShop,
                            "role" to "OWNER",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                    cachedOwnerScopeAdminUid = uid
                    cachedOwnerScopeValue = uid

                    val settingsRef = targetDb.collection("business_settings").document(uid)
                    val settingsSnap = runCatching { settingsRef.get().await() }.getOrNull()
                    if (settingsSnap == null || !settingsSnap.exists()) {
                        val defaults = BusinessContactConfig(
                            ownerUid = uid,
                            shopName = resolvedShop,
                            ownerName = cleanName
                        )
                        runCatching {
                            settingsRef.set(
                                mapOf(
                                    "ownerUid" to uid,
                                    "shopName" to defaults.shopName,
                                    "ownerName" to defaults.ownerName,
                                    "ownerPhone" to defaults.ownerPhone,
                                    "jazzCashTitle" to defaults.jazzCashTitle,
                                    "jazzCashNumber" to defaults.jazzCashNumber,
                                    "easyPaisaTitle" to defaults.easyPaisaTitle,
                                    "easyPaisaNumber" to defaults.easyPaisaNumber,
                                    "bankName" to defaults.bankName,
                                    "bankAccountTitle" to defaults.bankAccountTitle,
                                    "bankIban" to defaults.bankIban,
                                    "biometricLockEnabled" to defaults.biometricLockEnabled,
                                    "supportNote" to defaults.supportNote,
                                    "updatedByUid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FinanceRepository", "Non-blocking admin upsert warning for $uid: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun resolveUserRole(
        preferAdminPortal: Boolean = false,
        shopNameOverride: String = ""
    ): Result<Pair<UserRole, CustomerRecord?>> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val email = (user.email ?: "").trim().lowercase(Locale.ROOT)
        val rawPhone = (user.phoneNumber ?: "").trim()
        return try {
            if (preferAdminPortal) {
                val resolvedName = shopNameOverride.trim().ifBlank {
                    user.displayName?.takeIf { it.isNotBlank() } ?: DEFAULT_ADMIN_DISPLAY_NAME
                }
                upsertOwnerAdmin(uid, email, resolvedName, shopNameOverride)
                return Result.success(UserRole.ADMIN to null)
            }

            val shopkeeperDoc = runCatching { fetchShopkeeperProfile(uid, email) }.getOrNull()
            if (shopkeeperDoc != null) {
                cachedOwnerScopeAdminUid = uid
                cachedOwnerScopeValue = uid
                return Result.success(UserRole.ADMIN to null)
            }

            val adminDoc = withDbFallback { targetDb ->
                targetDb.collection("admins").document(uid).get().await()
            }
            if (adminDoc.exists()) {
                cachedOwnerScopeAdminUid = uid
                cachedOwnerScopeValue = adminDoc.getString("ownerUid")?.takeIf { it.isNotBlank() } ?: uid
                return Result.success(UserRole.ADMIN to null)
            }

            // 1. Lookup by customerUid
            val byUid = withDbFallback { targetDb ->
                targetDb.collection("customers")
                    .whereEqualTo("customerUid", uid)
                    .get()
                    .await()
                    .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
            }
            if (byUid != null) {
                if (byUid.archived || !byUid.portalAccessEnabled) {
                    return Result.success(UserRole.PORTAL_SUSPENDED to byUid)
                }
                return Result.success(UserRole.CUSTOMER to byUid)
            }

            // 2. Lookup by customerEmail
            if (email.isNotBlank()) {
                val byEmail = withDbFallback { targetDb ->
                    targetDb.collection("customers")
                        .whereEqualTo("customerEmail", email)
                        .get()
                        .await()
                        .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                if (byEmail != null) {
                    if (byEmail.archived || !byEmail.portalAccessEnabled) {
                        return Result.success(UserRole.PORTAL_SUSPENDED to byEmail)
                    }
                    if (byEmail.customerUid.isBlank()) {
                        runCatching { bindCustomerUid(byEmail.id, uid) }
                    }
                    return Result.success(UserRole.CUSTOMER to byEmail.copy(customerUid = uid))
                }
            }

            // 3. Lookup by primaryPhone (for +92 Mobile & Portal PIN Customer Login)
            val derivedPhoneFromPortalEmail = if (email.startsWith("smf.") && email.endsWith("@portal.smartmobilefinance.pk")) {
                "+" + email.removePrefix("smf.").substringBefore("@")
            } else {
                ""
            }
            val effectiveLookupPhone = rawPhone.ifBlank { derivedPhoneFromPortalEmail }
            if (effectiveLookupPhone.isNotBlank()) {
                val e164Phone = InstallmentCalculator.normalizePakistanE164Phone(effectiveLookupPhone)
                val local03Phone = InstallmentCalculator.toLocal03Phone(effectiveLookupPhone)
                val local10Phone = e164Phone.removePrefix("+92")
                val phoneCandidates = listOf(
                    e164Phone,
                    local03Phone,
                    local10Phone
                ).filter { it.isNotBlank() }.distinct()
                for (candidatePhone in phoneCandidates) {
                    val byPhone = withDbFallback { targetDb ->
                        targetDb.collection("customers")
                            .whereEqualTo("primaryPhone", candidatePhone)
                            .get()
                            .await()
                            .toObjects(CustomerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .firstOrNull()
                    }
                    if (byPhone != null) {
                        if (byPhone.archived || !byPhone.portalAccessEnabled) {
                            return Result.success(UserRole.PORTAL_SUSPENDED to byPhone)
                        }
                        if (byPhone.customerUid.isBlank()) {
                            runCatching { bindCustomerUid(byPhone.id, uid) }
                        }
                        return Result.success(UserRole.CUSTOMER to byPhone.copy(customerUid = uid))
                    }
                }
            }

            Result.success(UserRole.UNLINKED_CUSTOMER to null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (preferAdminPortal) {
                return Result.success(UserRole.ADMIN to null)
            }
            handleFirestoreError(e, OperationType.GET, "admins/$uid")
            Result.failure(e)
        }
    }

    private suspend fun bindCustomerUid(customerId: String, uid: String) {
        withDbFallback { targetDb ->
            targetDb.collection("customers").document(customerId).update(
                mapOf(
                    "customerUid" to uid,
                    "lastOnlineEpochMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /**
     * Tier 1 Central SMS Gateway OTP dispatch with automatic 10-second fallback (zero Firebase billing).
     */
    suspend fun dispatchTier1OtpWithFallback(
        rawPhone: String,
        shopName: String,
        timeoutMs: Long = 10_000L
    ): OtpDispatchResult {
        val phoneE164 = InstallmentCalculator.normalizePakistanE164Phone(rawPhone)
        val otpCode = com.example.util.SimSmsHelper.generateSixDigitOtp()
        val messageText = com.example.util.SimSmsHelper.buildOtpVerificationSms(shopName, otpCode)
        if (!InstallmentCalculator.isValidPakistanMobile(phoneE164)) {
            return OtpDispatchResult.FallbackRequired(
                phoneE164 = phoneE164,
                otpCode = otpCode,
                messageText = messageText,
                reason = "Enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
            )
        }
        return try {
            val docRef = db.collection("sms_queue").document()
            docRef.set(
                mapOf(
                    "toPhone" to phoneE164,
                    "message" to messageText,
                    "shopName" to shopName.ifBlank { "Smart Mobile Finance" },
                    "purpose" to "CUSTOMER_OTP",
                    "status" to "PENDING",
                    "createdByUid" to (auth.currentUser?.uid ?: ""),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val gatewayDone = CompletableDeferred<String>()
            var listener: ListenerRegistration? = null
            try {
                listener = docRef.addSnapshotListener { snap, err ->
                    if (err != null) {
                        gatewayDone.complete("ERROR")
                        return@addSnapshotListener
                    }
                    val status = snap?.getString("status").orEmpty()
                    if (status == "SENT" || status == "FAILED") {
                        gatewayDone.complete(status)
                    }
                }
                val resolvedStatus = withTimeoutOrNull(timeoutMs) { gatewayDone.await() }
                if (resolvedStatus == "SENT") {
                    OtpDispatchResult.GatewaySent(phoneE164, otpCode, messageText)
                } else {
                    runCatching { docRef.update("status", "CLIENT_FALLBACK") }
                    OtpDispatchResult.FallbackRequired(
                        phoneE164 = phoneE164,
                        otpCode = otpCode,
                        messageText = messageText,
                        reason = if (resolvedStatus == "FAILED") {
                            "Central Gateway SIM could not send. Use My SIM, WhatsApp, or direct PIN below."
                        } else {
                            "Central SMS Gateway is offline. Use My SIM, WhatsApp, or share the 6-digit code directly."
                        }
                    )
                }
            } finally {
                listener?.remove()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            OtpDispatchResult.FallbackRequired(
                phoneE164 = phoneE164,
                otpCode = otpCode,
                messageText = messageText,
                reason = "Central SMS Gateway unavailable right now. Send via My SIM, WhatsApp, or share the 6-digit PIN directly."
            )
        }
    }

    fun observeAllCustomers(): Flow<List<CustomerRecord>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("customers")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeCustomerByUid(customerUid: String): Flow<CustomerRecord?> = observeWithFallback { targetDb ->
        flow {
            require(customerUid.isNotBlank())
            emitAll(
                targetDb.collection("customers")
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
    }

    fun observeAllPayments(): Flow<List<PaymentRecord>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("payments")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeCustomerPayments(customerUid: String): Flow<List<PaymentRecord>> = observeWithFallback { targetDb ->
        flow {
            require(customerUid.isNotBlank())
            emitAll(
                targetDb.collection("payments")
                    .whereEqualTo("customerUid", customerUid)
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
    }

    fun observeCustomerDocuments(customerId: String): Flow<List<CustomerDocument>> = observeWithFallback { targetDb ->
        flow {
            requireUserId()
            emitAll(
                targetDb.collection("customers").document(customerId).collection("documents")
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
    }

    fun observeDcaLogs(): Flow<List<DcaLog>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("dca_logs")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("audit_logs")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeAdminNotifications(): Flow<List<AppNotification>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("notifications")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeCustomerNotifications(customerUid: String): Flow<List<AppNotification>> = observeWithFallback { targetDb ->
        flow {
            require(customerUid.isNotBlank())
            emitAll(
                targetDb.collection("notifications")
                    .whereEqualTo("recipientRole", "CUSTOMER")
                    .whereEqualTo("customerUid", customerUid)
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
    }

    fun observeDcaConfig(): Flow<DcaConfig?> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("dca_config").document(scopeUid)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(DcaConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .catch { e ->
                        handleFlowError(e, OperationType.GET, "dca_config/$scopeUid")
                        throw e
                    }
            )
        }
    }

    fun observeAdmins(): Flow<List<AdminUser>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("admins")
                    .whereEqualTo("ownerUid", scopeUid)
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
    }

    fun observeBusinessContactConfig(): Flow<BusinessContactConfig> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("business_settings").document(scopeUid)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(BusinessContactConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?: BusinessContactConfig(ownerUid = scopeUid)
                        } else {
                            BusinessContactConfig(ownerUid = scopeUid)
                        }
                    }
                    .catch { e ->
                        handleFlowError(e, OperationType.GET, "business_settings/$scopeUid")
                        throw e
                    }
            )
        }
    }

    fun observeCustomerShopContact(ownerUid: String): Flow<BusinessContactConfig> = observeWithFallback { targetDb ->
        flow {
            requireUserId()
            val docId = ownerUid.trim().ifBlank { "contact" }
            emitAll(
                targetDb.collection("business_settings").document(docId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(BusinessContactConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?: BusinessContactConfig(ownerUid = docId)
                        } else {
                            BusinessContactConfig(ownerUid = docId)
                        }
                    }
                    .catch { e ->
                        handleFlowError(e, OperationType.GET, "business_settings/$docId")
                        throw e
                    }
            )
        }
    }

    suspend fun createVerifiedCustomerAccount(
        context: Context,
        record: CustomerRecord,
        loginPassword: String,
        portalPin: String,
        compressedDocs: Map<CustomerDocType, String> = emptyMap()
    ): Result<CustomerAccountCreationResult> {
        var path = "customers"
        return try {
            val adminUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            val cleanEmail = record.customerEmail.trim().lowercase(Locale.ROOT)
            val phoneE164 = InstallmentCalculator.normalizePakistanE164Phone(record.primaryPhone)
            require(InstallmentCalculator.isValidPakistanMobile(phoneE164)) {
                "Enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
            }
            val cleanPin = portalPin.filter(Char::isDigit).take(6).ifBlank {
                com.example.util.SimSmsHelper.generateSixDigitOtp()
            }
            val secondaryAuth = getOrCreateCustomerCreatorAuth(context)

            val usesExplicitEmail = cleanEmail.contains("@") && loginPassword.length >= 6
            val authEmail = if (usesExplicitEmail) cleanEmail else InstallmentCalculator.buildPhonePortalEmail(phoneE164)
            val authSecret = if (usesExplicitEmail) loginPassword else InstallmentCalculator.derivePortalAuthSecret(cleanPin)

            val newCustomerUid = try {
                val created = try {
                    secondaryAuth.createUserWithEmailAndPassword(authEmail, authSecret).await()
                } catch (collision: FirebaseAuthUserCollisionException) {
                    if (!usesExplicitEmail) {
                        // Reuse unique alias with customer code if same phone was previously registered
                        val aliasEmail = "smf.${phoneE164.filter(Char::isDigit)}.${record.customerCode.lowercase(Locale.ROOT)}@portal.smartmobilefinance.pk"
                        secondaryAuth.createUserWithEmailAndPassword(aliasEmail, authSecret).await()
                    } else {
                        throw collision
                    }
                }
                created.user?.uid ?: throw IllegalStateException("Customer login creation succeeded without a UID.")
            } finally {
                runCatching { secondaryAuth.signOut() }
            }

            val hasSig = compressedDocs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE)
            val nowMs = System.currentTimeMillis()
            val enriched = record.copy(
                id = newCustomerUid,
                ownerUid = ownerUid,
                customerUid = newCustomerUid,
                customerEmail = cleanEmail.ifBlank { authEmail },
                primaryPhone = phoneE164,
                phoneVerified = true,
                deviceLockStatus = DeviceLockStatus.UNLOCKED.name,
                isLocked = false,
                portalAccessEnabled = true,
                hasPhoto = compressedDocs.containsKey(CustomerDocType.CUSTOMER_PHOTO),
                hasCnicFront = compressedDocs.containsKey(CustomerDocType.CNIC_FRONT),
                hasCnicBack = compressedDocs.containsKey(CustomerDocType.CNIC_BACK),
                hasGuarantorPhoto = compressedDocs.containsKey(CustomerDocType.GUARANTOR_PHOTO),
                hasSignature = hasSig,
                agreementSigned = record.agreementSigned || hasSig,
                agreementSignedEpochMs = if (hasSig && record.agreementSignedEpochMs == 0L) nowMs else record.agreementSignedEpochMs,
                createdByUid = adminUid
            )

            path = "customers/$newCustomerUid"
            withDbFallback { targetDb ->
                targetDb.collection("customers").document(newCustomerUid)
                    .set(enriched.toCreateMap(adminUid, ownerUid))
                    .await()
                targetDb.collection("contracts").document(newCustomerUid)
                    .set(buildContractCreateMap(enriched, newCustomerUid, adminUid, ownerUid))
                    .await()
                saveCustomerDocumentsInternal(targetDb, newCustomerUid, enriched, compressedDocs)
            }

            runCatching {
                logAuditInternal(
                    entityType = "CUSTOMER",
                    entityId = newCustomerUid,
                    action = "CUSTOMER_ACCOUNT_CREATED",
                    summary = "Verified ($phoneE164) & created customer ${enriched.customerCode} (${enriched.fullName}) • ${enriched.mobileBrand} ${enriched.mobileModel}",
                    actorUid = adminUid,
                    ownerUid = ownerUid
                )
            }
            runCatching {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = newCustomerUid,
                    customerUid = newCustomerUid,
                    customerEmail = enriched.customerEmail,
                    category = "NEW_MOBILE_SALE",
                    title = "Verified Account & Contract: ${enriched.customerCode}",
                    message = "${enriched.fullName} ($phoneE164) • ${enriched.mobileBrand} ${enriched.mobileModel} • EMI ${InstallmentCalculator.formatPkr(enriched.monthlyInstallmentPkr)}",
                    ownerUid = ownerUid
                )
            }

            Result.success(
                CustomerAccountCreationResult(
                    customerId = newCustomerUid,
                    customerUid = newCustomerUid,
                    customerCode = enriched.customerCode,
                    email = cleanEmail,
                    password = if (usesExplicitEmail) loginPassword else "",
                    phone = phoneE164,
                    portalPin = cleanPin,
                    phoneVerified = true,
                    record = enriched
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomerWithAuthAndContract(
        context: Context,
        record: CustomerRecord,
        loginPassword: String,
        compressedDocs: Map<CustomerDocType, String> = emptyMap()
    ): Result<CustomerAccountCreationResult> {
        var path = "customers"
        return try {
            val adminUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            val cleanEmail = record.customerEmail.trim().lowercase(Locale.ROOT)
            val secondaryAuth = getOrCreateCustomerCreatorAuth(context)

            val newCustomerUid = try {
                val created = secondaryAuth
                    .createUserWithEmailAndPassword(cleanEmail, loginPassword)
                    .await()
                created.user?.uid ?: throw IllegalStateException("Customer login creation succeeded without a UID.")
            } finally {
                runCatching { secondaryAuth.signOut() }
            }

            val hasSig = compressedDocs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE)
            val nowMs = System.currentTimeMillis()
            val normalizedPhone = if (InstallmentCalculator.isValidPakistanMobile(record.primaryPhone)) {
                InstallmentCalculator.normalizePakistanE164Phone(record.primaryPhone)
            } else {
                record.primaryPhone.trim()
            }
            val enriched = record.copy(
                id = newCustomerUid,
                ownerUid = ownerUid,
                customerUid = newCustomerUid,
                customerEmail = cleanEmail,
                primaryPhone = normalizedPhone,
                isLocked = false,
                hasPhoto = compressedDocs.containsKey(CustomerDocType.CUSTOMER_PHOTO),
                hasCnicFront = compressedDocs.containsKey(CustomerDocType.CNIC_FRONT),
                hasCnicBack = compressedDocs.containsKey(CustomerDocType.CNIC_BACK),
                hasGuarantorPhoto = compressedDocs.containsKey(CustomerDocType.GUARANTOR_PHOTO),
                hasSignature = hasSig,
                agreementSigned = record.agreementSigned || hasSig,
                agreementSignedEpochMs = if (hasSig && record.agreementSignedEpochMs == 0L) nowMs else record.agreementSignedEpochMs,
                createdByUid = adminUid
            )

            path = "customers/$newCustomerUid"
            withDbFallback { targetDb ->
                targetDb.collection("customers").document(newCustomerUid)
                    .set(enriched.toCreateMap(adminUid, ownerUid))
                    .await()
                targetDb.collection("contracts").document(newCustomerUid)
                    .set(buildContractCreateMap(enriched, newCustomerUid, adminUid, ownerUid))
                    .await()
                saveCustomerDocumentsInternal(targetDb, newCustomerUid, enriched, compressedDocs)
            }

            runCatching {
                logAuditInternal(
                    entityType = "CUSTOMER",
                    entityId = newCustomerUid,
                    action = "CUSTOMER_ACCOUNT_CREATED",
                    summary = "Created customer login & contract ${enriched.customerCode} for ${enriched.fullName} ($cleanEmail) • ${enriched.mobileBrand} ${enriched.mobileModel}",
                    actorUid = adminUid,
                    ownerUid = ownerUid
                )
            }
            runCatching {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = newCustomerUid,
                    customerUid = newCustomerUid,
                    customerEmail = cleanEmail,
                    category = "NEW_MOBILE_SALE",
                    title = "New Account & Contract: ${enriched.customerCode}",
                    message = "${enriched.fullName} • ${enriched.mobileBrand} ${enriched.mobileModel} • EMI ${InstallmentCalculator.formatPkr(enriched.monthlyInstallmentPkr)}",
                    ownerUid = ownerUid
                )
            }

            Result.success(
                CustomerAccountCreationResult(
                    customerId = newCustomerUid,
                    customerUid = newCustomerUid,
                    customerCode = enriched.customerCode,
                    email = cleanEmail,
                    password = loginPassword,
                    phone = enriched.primaryPhone,
                    phoneVerified = enriched.phoneVerified,
                    record = enriched
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun saveCustomerDocumentsInternal(
        targetDb: FirebaseFirestore,
        customerId: String,
        customer: CustomerRecord,
        compressedDocs: Map<CustomerDocType, String>
    ) {
        compressedDocs.forEach { (docType, base64) ->
            targetDb.collection("customers").document(customerId)
                .collection("documents").document(docType.name)
                .set(
                    mapOf(
                        "customerUid" to customer.customerUid,
                        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                        "docType" to docType.name,
                        "base64Data" to base64,
                        "sizeBytes" to base64.length.toLong(),
                        "protectedRecord" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun registerCustomer(
        customer: CustomerRecord,
        compressedDocs: Map<CustomerDocType, String>
    ): Result<String> {
        var path = "customers"
        return try {
            val adminUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            val docRef = db.collection("customers").document()
            path = docRef.path

            val hasSig = compressedDocs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE)
            val nowMs = System.currentTimeMillis()
            val normalizedPhone = if (InstallmentCalculator.isValidPakistanMobile(customer.primaryPhone)) {
                InstallmentCalculator.normalizePakistanE164Phone(customer.primaryPhone)
            } else {
                customer.primaryPhone.trim()
            }
            val normalizedSecondary = customer.secondaryPhone?.trim()?.takeIf { it.isNotEmpty() }?.let { rawSec ->
                if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                    InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                } else rawSec
            }
            val enriched = customer.copy(
                id = docRef.id,
                ownerUid = ownerUid,
                primaryPhone = normalizedPhone,
                secondaryPhone = normalizedSecondary,
                hasPhoto = compressedDocs.containsKey(CustomerDocType.CUSTOMER_PHOTO),
                hasCnicFront = compressedDocs.containsKey(CustomerDocType.CNIC_FRONT),
                hasCnicBack = compressedDocs.containsKey(CustomerDocType.CNIC_BACK),
                hasGuarantorPhoto = compressedDocs.containsKey(CustomerDocType.GUARANTOR_PHOTO),
                hasSignature = hasSig,
                agreementSigned = customer.agreementSigned || hasSig,
                agreementSignedEpochMs = if (hasSig && customer.agreementSignedEpochMs == 0L) nowMs else customer.agreementSignedEpochMs
            )
            docRef.set(enriched.toCreateMap(adminUid, ownerUid)).await()
            db.collection("contracts").document(docRef.id)
                .set(buildContractCreateMap(enriched, docRef.id, adminUid, ownerUid))
                .await()

            saveCustomerDocumentsInternal(db, docRef.id, enriched, compressedDocs)

            logAuditInternal(
                entityType = "CUSTOMER",
                entityId = docRef.id,
                action = "CUSTOMER_REGISTERED",
                summary = "Registered ${enriched.fullName} (${enriched.customerCode}) - ${enriched.mobileBrand} ${enriched.mobileModel}",
                actorUid = adminUid,
                ownerUid = ownerUid
            )
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = docRef.id,
                customerUid = enriched.customerUid,
                customerEmail = enriched.customerEmail,
                category = "NEW_MOBILE_SALE",
                title = "New Customer & Sale: ${enriched.customerCode}",
                message = "${enriched.fullName} registered for ${enriched.mobileBrand} ${enriched.mobileModel} (${InstallmentCalculator.formatPkr(enriched.totalPricePkr)}).",
                ownerUid = ownerUid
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
            val ownerUid = resolveAdminOwnerScopeUid()
            val custRef = db.collection("customers").document(customerId)
            val now = System.currentTimeMillis()
            val restoredStatus = db.runTransaction { tx ->
                val snap = tx.get(custRef)
                val existingCust = snap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record $customerId not found.")
                val statusStr = if (archived) {
                    FinancingStatus.ARCHIVED.name
                } else {
                    InstallmentCalculator.computeOverdueStatus(
                        existingCust.copy(archived = false),
                        now
                    ).first.name
                }
                val normalizedPrimary = if (InstallmentCalculator.isValidPakistanMobile(primaryPhone)) {
                    InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
                } else {
                    primaryPhone.trim()
                }
                val normalizedSecondary = secondaryPhone?.trim()?.takeIf { it.isNotEmpty() }?.let { rawSec ->
                    if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                        InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                    } else rawSec
                }.orEmpty()
                val payload = mutableMapOf<String, Any>(
                    "fullName" to fullName.trim(),
                    "primaryPhone" to normalizedPrimary,
                    "address" to address.trim(),
                    "customerEmail" to customerEmail.trim().lowercase(Locale.ROOT),
                    "archived" to archived,
                    "financingStatus" to statusStr,
                    "secondaryPhone" to normalizedSecondary,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(custRef, payload)
                statusStr to normalizedPrimary
            }.await()
            val (resolvedStatus, resolvedPrimaryPhone) = restoredStatus
            syncContractFields(
                customerId,
                mapOf(
                    "fullName" to fullName.trim(),
                    "primaryPhone" to resolvedPrimaryPhone,
                    "customerEmail" to customerEmail.trim().lowercase(Locale.ROOT),
                    "financingStatus" to resolvedStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            logAuditInternal(
                "CUSTOMER",
                customerId,
                if (archived) "CUSTOMER_DEACTIVATED" else "CUSTOMER_ACTIVATED_UPDATED",
                "Updated profile for $fullName (archived=$archived)",
                adminUid,
                ownerUid
            )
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
            val ownerUid = resolveAdminOwnerScopeUid()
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
            syncContractFields(
                customerId,
                mapOf(
                    "mobileBrand" to mobileBrand.trim(),
                    "mobileModel" to mobileModel.trim(),
                    "imei1" to imei1.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            logAuditInternal(
                entityType = "DEVICE",
                entityId = customerId,
                action = "DEVICE_IMEI_UPDATED",
                summary = "Updated hardware to $mobileBrand $mobileModel (IMEI $imei1, Serial $serialNumber)",
                actorUid = adminUid,
                ownerUid = ownerUid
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
            val ownerUid = resolveAdminOwnerScopeUid()
            val custRef = db.collection("customers").document(customerId)
            val now = System.currentTimeMillis()
            val txOutcome = db.runTransaction { tx ->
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
                Triple(
                    adjusted.totalInstallments,
                    adjusted.monthlyInstallmentPkr,
                    status.name to "Updated ${live.customerCode} plan to ${InstallmentCalculator.formatPkr(adjusted.monthlyInstallmentPkr)}/mo x ${adjusted.totalInstallments} months (due day ${adjusted.dueDayOfMonth}, grace ${adjusted.gracePeriodDays}d)"
                )
            }.await()
            syncContractFields(
                customerId,
                mapOf(
                    "totalInstallments" to txOutcome.first,
                    "monthlyInstallmentPkr" to txOutcome.second,
                    "financingStatus" to txOutcome.third.first,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            logAuditInternal("INSTALLMENT_PLAN", customerId, "INSTALLMENT_PLAN_UPDATED", txOutcome.third.second, adminUid, ownerUid)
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
            val ownerUid = resolveAdminOwnerScopeUid()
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
            val contractUpdates = mutableMapOf<String, Any>(
                "customerEmail" to cleanEmail,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resetBoundUid) {
                contractUpdates["customerUid"] = ""
            }
            syncContractFields(customerId, contractUpdates)
            logAuditInternal(
                entityType = "CUSTOMER_LOGIN",
                entityId = customerId,
                action = "CUSTOMER_LOGIN_UPDATED",
                summary = "Updated login email=$cleanEmail, portalAccess=$portalAccessEnabled, resetBoundUid=$resetBoundUid",
                actorUid = adminUid,
                ownerUid = ownerUid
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
            syncContractFields(
                customer.id,
                mapOf(
                    "financingStatus" to FinancingStatus.OVERDUE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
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
        verifyImmediately: Boolean,
        receiptNoOverride: String? = null,
        lateFeePkr: Long = 0L,
        isPartialPayment: Boolean = false,
        paidAtEpochMs: Long = 0L,
        receiptProofBase64: String? = null
    ): Result<String> {
        var path = "payments"
        return try {
            val adminUid = requireUserId()
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            if (amountPkr <= 0L) {
                throw IllegalArgumentException("Payment amount must be greater than zero.")
            }
            val safeLateFee = lateFeePkr.coerceAtLeast(0L)
            val payRef = db.collection("payments").document()
            val custRef = db.collection("customers").document(customer.id)
            path = payRef.path
            val receiptNo = receiptNoOverride?.trim()?.takeIf { it.isNotEmpty() }
                ?: "RCPT-${System.currentTimeMillis().toString().takeLast(7)}"
            val status = if (verifyImmediately) PaymentVerificationStatus.VERIFIED else PaymentVerificationStatus.PENDING_VERIFICATION
            val now = System.currentTimeMillis()
            val effectivePaidAt = paidAtEpochMs.takeIf { it > 0L } ?: now

            val outcome = if (verifyImmediately) {
                db.runTransaction { tx ->
                    val custSnap = tx.get(custRef)
                    val liveCust = custSnap.toObject(CustomerRecord::class.java)
                        ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                    if (amountPkr > liveCust.remainingBalancePkr) {
                        throw IllegalStateException("Payment ${InstallmentCalculator.formatPkr(amountPkr)} exceeds remaining balance ${InstallmentCalculator.formatPkr(liveCust.remainingBalancePkr)}.")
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
                        nowEpochMs = effectivePaidAt,
                        isPartialPayment = isPartialPayment
                    )
                    val taggedNotes = InstallmentCalculator.encodeMethodTaggedNotes(method, notes)
                    tx.set(
                        payRef,
                        mapOf(
                            "ownerUid" to ownerUid,
                            "customerId" to liveCust.id,
                            "customerCode" to liveCust.customerCode,
                            "customerName" to liveCust.fullName,
                            "customerUid" to liveCust.customerUid,
                            "customerEmail" to liveCust.customerEmail,
                            "amountPkr" to amountPkr,
                            "lateFeePkr" to safeLateFee,
                            "isPartialPayment" to isPartialPayment,
                            "paymentMethod" to method.firestoreValue,
                            "referenceNumber" to referenceNumber.trim(),
                            "receiptNumber" to receiptNo,
                            "installmentNumber" to nextInstNum,
                            "verificationStatus" to status.name,
                            "notes" to taggedNotes,
                            "recordedByUid" to adminUid,
                            "verifiedByUid" to adminUid,
                            "paidAtEpochMs" to effectivePaidAt,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(custRef, balanceUpdates + ("updatedAt" to FieldValue.serverTimestamp()))
                    Triple(liveCust, ((balanceUpdates["remainingBalancePkr"] as? Long) ?: 0L), balanceUpdates)
                }.await()
            } else {
                db.runTransaction { tx ->
                    val custSnap = tx.get(custRef)
                    val liveCust = custSnap.toObject(CustomerRecord::class.java)
                        ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                    if (amountPkr > liveCust.remainingBalancePkr) {
                        throw IllegalStateException("Payment ${InstallmentCalculator.formatPkr(amountPkr)} exceeds remaining balance ${InstallmentCalculator.formatPkr(liveCust.remainingBalancePkr)}.")
                    }
                    val nextInstNum = (liveCust.paidInstallments + 1).coerceAtMost(liveCust.totalInstallments)
                    val taggedNotes = InstallmentCalculator.encodeMethodTaggedNotes(method, notes)
                    tx.set(
                        payRef,
                        mapOf(
                            "ownerUid" to ownerUid,
                            "customerId" to liveCust.id,
                            "customerCode" to liveCust.customerCode,
                            "customerName" to liveCust.fullName,
                            "customerUid" to liveCust.customerUid,
                            "customerEmail" to liveCust.customerEmail,
                            "amountPkr" to amountPkr,
                            "lateFeePkr" to safeLateFee,
                            "isPartialPayment" to isPartialPayment,
                            "paymentMethod" to method.firestoreValue,
                            "referenceNumber" to referenceNumber.trim(),
                            "receiptNumber" to receiptNo,
                            "installmentNumber" to nextInstNum,
                            "verificationStatus" to status.name,
                            "notes" to taggedNotes,
                            "recordedByUid" to adminUid,
                            "verifiedByUid" to "",
                            "paidAtEpochMs" to effectivePaidAt,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    Triple(liveCust, liveCust.remainingBalancePkr, emptyMap<String, Any>())
                }.await()
            }

            if (!receiptProofBase64.isNullOrBlank()) {
                runCatching {
                    uploadCustomerKycDocument(
                        customer = outcome.first,
                        docType = CustomerDocType.PAYMENT_PROOF,
                        base64Data = receiptProofBase64
                    )
                }
            }

            if (verifyImmediately) {
                val updates = outcome.third
                val contractUpdates = mutableMapOf<String, Any>(
                    "totalPaidPkr" to (updates["totalPaidPkr"] ?: outcome.first.totalPaidPkr),
                    "remainingBalancePkr" to outcome.second,
                    "paidInstallments" to (updates["paidInstallments"] ?: outcome.first.paidInstallments),
                    "financingStatus" to (updates["financingStatus"] ?: outcome.first.financingStatus),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updates["deviceLockStatus"]?.let { contractUpdates["deviceLockStatus"] = it }
                updates["isLocked"]?.let { contractUpdates["isLocked"] = it }
                syncContractFields(customer.id, contractUpdates)
                notifyAfterVerifiedPayment(outcome.first, amountPkr, outcome.second, adminUid, ownerUid)
            } else {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    customerEmail = customer.customerEmail,
                    category = "PAYMENT_RECEIVED",
                    title = "Payment Pending Verification",
                    message = "${customer.fullName} submitted ${InstallmentCalculator.formatPkr(amountPkr)} (${method.label}). Verify to update balance.",
                    ownerUid = ownerUid
                )
            }

            logAuditInternal(
                "PAYMENT",
                payRef.id,
                "PAYMENT_RECORDED",
                "Recorded ${InstallmentCalculator.formatPkr(amountPkr)} (${method.label}) for ${customer.customerCode}, receipt $receiptNo",
                adminUid,
                ownerUid
            )
            Result.success(payRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addCustomerUdhaarCharge(
        customer: CustomerRecord,
        amountPkr: Long,
        chargeDateEpochMs: Long,
        reason: String
    ): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            val adminUid = requireUserId()
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            if (amountPkr <= 0L) {
                throw IllegalArgumentException("Charge amount must be greater than zero.")
            }
            val cleanReason = reason.trim().ifBlank { "Extra Charge / Udhaar" }
            val effectiveDate = chargeDateEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            val custRef = db.collection("customers").document(customer.id)
            val now = System.currentTimeMillis()

            val (newTotal, newRemaining, newStatus) = db.runTransaction { tx ->
                val snap = tx.get(custRef)
                val live = snap.toObject(CustomerRecord::class.java)
                    ?: throw IllegalStateException("Customer record ${customer.id} not found.")
                val updatedTotal = live.totalPricePkr + amountPkr
                val updatedRemaining = live.remainingBalancePkr + amountPkr
                val (status, overduePkr, _) = InstallmentCalculator.computeOverdueStatus(
                    live.copy(
                        totalPricePkr = updatedTotal,
                        remainingBalancePkr = updatedRemaining
                    ),
                    now
                )
                tx.update(
                    custRef,
                    mapOf(
                        "totalPricePkr" to updatedTotal,
                        "remainingBalancePkr" to updatedRemaining,
                        "financingStatus" to status.name,
                        "overdueAmountPkr" to overduePkr,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Triple(updatedTotal, updatedRemaining, status.name)
            }.await()

            syncContractFields(
                customer.id,
                mapOf(
                    "totalPricePkr" to newTotal,
                    "remainingBalancePkr" to newRemaining,
                    "financingStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            logAuditInternal(
                entityType = "KHATA_UDHAAR",
                entityId = customer.id,
                action = "UDHAAR_ADDED",
                summary = "UDHAAR|$amountPkr|$effectiveDate|${cleanReason.take(400)}",
                actorUid = adminUid,
                ownerUid = ownerUid
            )
            if (customer.customerUid.isNotBlank() || customer.customerEmail.isNotBlank()) {
                runCatching {
                    createNotificationInternal(
                        recipientRole = "CUSTOMER",
                        customerId = customer.id,
                        customerUid = customer.customerUid,
                        customerEmail = customer.customerEmail,
                        category = "KHATA_UDHAAR",
                        title = "Extra Charge: ${InstallmentCalculator.formatPkr(amountPkr)}",
                        message = "UDHAAR|$amountPkr|$effectiveDate|${cleanReason.take(300)}",
                        ownerUid = ownerUid
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyPendingPayment(payment: PaymentRecord, customer: CustomerRecord): Result<Unit> {
        val path = "payments/${payment.id}"
        return try {
            val adminUid = requireUserId()
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            val payRef = db.collection("payments").document(payment.id)
            val custRef = db.collection("customers").document(customer.id)
            val now = System.currentTimeMillis()

            val (liveCust, liveAmount, txUpdates) = db.runTransaction { tx ->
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
                    throw IllegalStateException("Payment ${InstallmentCalculator.formatPkr(livePay.amountPkr)} exceeds remaining balance ${InstallmentCalculator.formatPkr(currentCust.remainingBalancePkr)}. Use Correct Payment first.")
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
                    nowEpochMs = now,
                    isPartialPayment = livePay.isPartialPayment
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
                Triple(currentCust, livePay.amountPkr, balanceUpdates)
            }.await()

            val newRemaining = (txUpdates["remainingBalancePkr"] as? Long) ?: 0L
            val contractUpdates = mutableMapOf<String, Any>(
                "totalPaidPkr" to (txUpdates["totalPaidPkr"] ?: liveCust.totalPaidPkr),
                "remainingBalancePkr" to newRemaining,
                "paidInstallments" to (txUpdates["paidInstallments"] ?: liveCust.paidInstallments),
                "financingStatus" to (txUpdates["financingStatus"] ?: liveCust.financingStatus),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            txUpdates["deviceLockStatus"]?.let { contractUpdates["deviceLockStatus"] = it }
            txUpdates["isLocked"]?.let { contractUpdates["isLocked"] = it }
            syncContractFields(customer.id, contractUpdates)
            notifyAfterVerifiedPayment(liveCust, liveAmount, newRemaining, adminUid, ownerUid)
            logAuditInternal(
                "PAYMENT",
                payment.id,
                "PAYMENT_VERIFIED",
                "Verified payment ${payment.receiptNumber} of ${InstallmentCalculator.formatPkr(liveAmount)}",
                adminUid,
                ownerUid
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
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            if (correctedAmountPkr <= 0L) {
                throw IllegalArgumentException("Corrected amount must be greater than zero.")
            }
            val payRef = db.collection("payments").document(payment.id)
            val custRef = db.collection("customers").document(customer.id)
            val now = System.currentTimeMillis()

            val (previousAmount, contractUpdateMap) = db.runTransaction { tx ->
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
                val contractMap = mutableMapOf<String, Any>(
                    "totalPaidPkr" to newPaid,
                    "remainingBalancePkr" to newRemaining,
                    "paidInstallments" to newPaidInst,
                    "financingStatus" to recomputedStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                balanceUpdates["deviceLockStatus"]?.let { contractMap["deviceLockStatus"] = it }
                balanceUpdates["isLocked"]?.let { contractMap["isLocked"] = it }
                livePay.amountPkr to contractMap
            }.await()

            syncContractFields(customer.id, contractUpdateMap)
            logAuditInternal(
                "PAYMENT",
                payment.id,
                "PAYMENT_CORRECTED",
                "Corrected ${payment.receiptNumber} from ${InstallmentCalculator.formatPkr(previousAmount)} to ${InstallmentCalculator.formatPkr(correctedAmountPkr)}. Reason: $correctionReason",
                adminUid,
                ownerUid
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
        adminUid: String,
        ownerUid: String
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
                    "Received ${InstallmentCalculator.formatPkr(amountPkr)}. Remaining balance: ${InstallmentCalculator.formatPkr(newRemaining)}."
                },
                ownerUid = ownerUid
            )
        }
        if (isCompleted) {
            runCatching { cleanupCustomerBulkyStorage(customer.id) }
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = "FINANCING_COMPLETED",
                title = "Released & Storage Cleaned: ${customer.customerCode}",
                message = "${customer.fullName} completed all installments. Device marked RELEASED and customer photos removed to free storage.",
                ownerUid = ownerUid
            )
        }
        logAuditInternal(
            "CUSTOMER",
            customer.id,
            "BALANCE_UPDATED",
            "Balance updated to ${InstallmentCalculator.formatPkr(newRemaining)} after verified payment of ${InstallmentCalculator.formatPkr(amountPkr)}",
            adminUid,
            ownerUid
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
            val effectiveOwnerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            val isLockedNow = (newLockStatus == DeviceLockStatus.LOCKED)
            val updateMap = mutableMapOf<String, Any>(
                "deviceLockStatus" to newLockStatus.name,
                "isLocked" to isLockedNow,
                "enrollmentStatus" to newEnrollmentStatus.name,
                "uninstallProtected" to uninstallProtected,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!externalDeviceId.isNullOrBlank()) {
                updateMap["externalDeviceId"] = externalDeviceId
            }
            db.collection("customers").document(customer.id).update(updateMap).await()
            syncContractFields(
                customer.id,
                mapOf(
                    "deviceLockStatus" to newLockStatus.name,
                    "isLocked" to isLockedNow,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val logRef = db.collection("dca_logs").document()
            logRef.set(
                mapOf(
                    "ownerUid" to effectiveOwnerUid,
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
                message = details.take(350),
                ownerUid = effectiveOwnerUid
            )
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category,
                title = "${customer.customerCode} — ${newLockStatus.label}",
                message = details.take(350),
                ownerUid = effectiveOwnerUid
            )
            if (newLockStatus == DeviceLockStatus.RELEASED) {
                runCatching { cleanupCustomerBulkyStorage(customer.id) }
            }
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
                    message = "${customer.fullName}'s device shared GPS (${String.format(Locale.US, "%.4f, %.4f", latitude, longitude)}).",
                    ownerUid = customer.ownerUid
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
        var path = "dca_config"
        return try {
            val uid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            path = "dca_config/$ownerUid"
            val docRef = db.collection("dca_config").document(ownerUid)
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
                        "ownerUid" to ownerUid,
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

    suspend fun fetchShopkeeperProfile(uid: String, email: String = ""): ShopkeeperProfile? {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        if (cleanUid.isBlank() && cleanEmail.isBlank()) return null
        val databases = listOfNotNull(db, fallbackDb).distinct()
        for (targetDb in databases) {
            try {
                if (cleanUid.isNotBlank()) {
                    val byId = targetDb.collection("shopkeepers").document(cleanUid).get().await()
                    ShopkeeperProfile.fromSnapshot(byId)?.let { return it }

                    val byUidQuery = targetDb.collection("shopkeepers")
                        .whereEqualTo("uid", cleanUid)
                        .limit(1)
                        .get()
                        .await()
                    byUidQuery.documents.firstOrNull()?.let { doc ->
                        ShopkeeperProfile.fromSnapshot(doc)?.let { return it }
                    }
                }
                if (cleanEmail.isNotBlank()) {
                    val byEmailQuery = targetDb.collection("shopkeepers")
                        .whereEqualTo("email", cleanEmail)
                        .limit(1)
                        .get()
                        .await()
                    byEmailQuery.documents.firstOrNull()?.let { doc ->
                        ShopkeeperProfile.fromSnapshot(doc)?.let { return it }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d("FinanceRepo", "Skipping shopkeepers read on db instance: ${e.message}")
            }
        }
        return null
    }

    fun observeShopkeeperProfile(uid: String, email: String = ""): Flow<ShopkeeperProfile?> = flow {
        val cleanUid = uid.trim()
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        if (cleanUid.isBlank() && cleanEmail.isBlank()) {
            emit(null)
            return@flow
        }
        val direct = fetchShopkeeperProfile(cleanUid, cleanEmail)
        val ownerScoped = if (direct == null && cleanUid.isNotBlank()) {
            val ownerUid = runCatching { resolveAdminOwnerScopeUid() }.getOrNull()
            if (!ownerUid.isNullOrBlank() && ownerUid != cleanUid) {
                fetchShopkeeperProfile(ownerUid, "")
            } else null
        } else null
        val initial = direct ?: ownerScoped
        emit(initial)

        val resolvedDocId = initial?.id?.takeIf { it.isNotBlank() } ?: cleanUid
        if (resolvedDocId.isBlank()) return@flow

        emitAll(
            db.collection("shopkeepers")
                .document(resolvedDocId)
                .snapshots()
                .map { snap -> ShopkeeperProfile.fromSnapshot(snap) ?: initial }
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.d("FinanceRepo", "Shopkeeper snapshot listener paused: ${e.message}")
                }
        )
    }

    suspend fun consumeShopkeeperTokenOnDeviceLock(profile: ShopkeeperProfile): Result<Unit> {
        if (profile.isMonthlyMode || profile.id.isBlank()) return Result.success(Unit)
        return try {
            val docRef = db.collection("shopkeepers").document(profile.id)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val current = (snap.get("tokens") as? Number)?.toLong() ?: profile.tokens
                val nextTokens = (current - 1L).coerceAtLeast(0L)
                tx.update(
                    docRef,
                    mapOf(
                        "tokens" to nextTokens,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FinanceRepo", "Non-blocking shopkeeper token decrement warning: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchQrProvisioningConfig(): QrProvisioningConfig? {
        val databases = listOfNotNull(db, fallbackDb).distinct()
        for (targetDb in databases) {
            try {
                val doc = targetDb.collection("app_config").document("qr_provisioning").get().await()
                if (!doc.exists()) continue
                val url = doc.getString("apkDownloadUrl").orEmpty().trim()
                val checksum = doc.getString("checksum").orEmpty().trim()
                val usePkg = doc.getBoolean("usePackageChecksum") ?: false
                val ssid = doc.getString("wifiSsid").orEmpty().trim()
                val pass = doc.getString("wifiPassword").orEmpty()
                val rawSupportPhone = (doc.getString("supportPhone")
                    ?: doc.getString("adminPhone")
                    ?: doc.getString("ownerPhone"))
                    .orEmpty().trim()
                val formattedSupport = InstallmentCalculator.formatPakistanPhoneDisplay(rawSupportPhone)
                val updatedBy = doc.getString("updatedByUid").orEmpty().trim()
                val updatedAtMs = (doc.get("updatedAtEpochMs") as? Number)?.toLong() ?: 0L
                return QrProvisioningConfig(
                    apkDownloadUrl = url.ifBlank { QrProvisioningConfig.DEFAULT_GITHUB_APK_URL },
                    checksum = checksum,
                    usePackageChecksum = usePkg,
                    wifiSsid = ssid,
                    wifiPassword = pass,
                    supportPhone = formattedSupport,
                    updatedByUid = updatedBy,
                    updatedAtEpochMs = updatedAtMs
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d("FinanceRepo", "Skipping qr_provisioning read on db instance: ${e.message}")
            }
        }
        return null
    }

    fun observeAdminAnnouncement(): Flow<AdminAnnouncementConfig?> = callbackFlow {
        val registration = db.collection("app_config").document("announcement")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.d("FinanceRepo", "Announcement listener error: ${error.message}")
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val enabled = snapshot.getBoolean("enabled") ?: false
                val title = snapshot.getString("title").orEmpty().trim()
                val message = snapshot.getString("message").orEmpty().trim()
                val rawUpdatedAt = snapshot.get("updatedAt")
                val updatedAtKey = when (rawUpdatedAt) {
                    is com.google.firebase.Timestamp -> "${rawUpdatedAt.seconds}:${rawUpdatedAt.nanoseconds}"
                    is Number -> rawUpdatedAt.toLong().toString()
                    is String -> rawUpdatedAt.trim()
                    else -> ""
                }
                trySend(
                    AdminAnnouncementConfig(
                        enabled = enabled,
                        title = title,
                        message = message,
                        updatedAt = updatedAtKey
                    )
                )
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveQrProvisioningConfig(config: QrProvisioningConfig): Result<Unit> {
        val path = "app_config/qr_provisioning"
        return try {
            val uid = requireUserId()
            val cleanUrl = config.apkDownloadUrl.trim().ifBlank { QrProvisioningConfig.DEFAULT_GITHUB_APK_URL }
            val updatedAtMs = if (config.updatedAtEpochMs > 0L) config.updatedAtEpochMs else System.currentTimeMillis()
            val payload = mapOf(
                "apkDownloadUrl" to cleanUrl,
                "checksum" to config.checksum.trim(),
                "usePackageChecksum" to config.usePackageChecksum,
                "wifiSsid" to config.wifiSsid.trim(),
                "wifiPassword" to config.wifiPassword,
                "updatedByUid" to uid,
                "updatedAtEpochMs" to updatedAtMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            var lastError: Exception? = null
            val databases = listOfNotNull(db, fallbackDb).distinct()
            for (targetDb in databases) {
                try {
                    targetDb.collection("app_config").document("qr_provisioning")
                        .set(payload, SetOptions.merge())
                        .await()
                    return Result.success(Unit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            val err = lastError ?: IllegalStateException("Could not save QR provisioning config to Firestore.")
            handleFirestoreError(err, OperationType.WRITE, path)
            Result.failure(err)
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
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = if (customer.financingStatus == FinancingStatus.OVERDUE.name) "OVERDUE_REMINDER" else "PAYMENT_REMINDER",
                title = "Installment Reminder (${customer.customerCode})",
                message = "Your monthly installment of ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} for ${customer.mobileBrand} ${customer.mobileModel} is due. Please clear dues to avoid device restrictions.",
                ownerUid = ownerUid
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
                message = "$receiptPrefix${customer.fullName}: ${reason.trim()}".take(400),
                ownerUid = customer.ownerUid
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
            val ownerUid = notification.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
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
                message = cleanNote.take(400),
                ownerUid = ownerUid
            )
            logAuditInternal(
                entityType = "DISPUTE",
                entityId = notification.id,
                action = "DISPUTE_REVIEWED",
                summary = "$cleanDecision for ${notification.customerEmail}: $cleanNote",
                actorUid = adminUid,
                ownerUid = ownerUid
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
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            val cleanTitle = title.trim().take(120)
            val cleanMsg = message.trim().take(400)
            createNotificationInternal(
                recipientRole = "CUSTOMER",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category.trim().ifBlank { "ADMIN_NOTICE" },
                title = cleanTitle,
                message = cleanMsg,
                ownerUid = ownerUid
            )
            logAuditInternal(
                entityType = "NOTIFICATION",
                entityId = customer.id,
                action = "NOTIFICATION_SENT",
                summary = "Sent notice '$cleanTitle' to ${customer.fullName} (${customer.customerCode})",
                actorUid = adminUid,
                ownerUid = ownerUid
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
        var path = "business_settings"
        return try {
            val uid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            path = "business_settings/$ownerUid"
            val docRef = db.collection("business_settings").document(ownerUid)
            val snap = docRef.get().await()
            val existingPinHash = snap.getString("masterPinHash").orEmpty()
            val shopName = config.shopName.trim().ifBlank { "Smart Mobile Finance" }
            val ownerName = config.ownerName.trim()
            val ownerPhone = config.ownerPhone.trim()
            val jazzCashTitle = config.jazzCashTitle.trim()
            val jazzCashNumber = config.jazzCashNumber.trim()
            val easyPaisaTitle = config.easyPaisaTitle.trim()
            val easyPaisaNumber = config.easyPaisaNumber.trim()
            val bankName = config.bankName.trim()
            val bankAccountTitle = config.bankAccountTitle.trim()
            val bankIban = config.bankIban.trim()
            val biometricLockEnabled = config.biometricLockEnabled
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
                        "bankName" to bankName,
                        "bankAccountTitle" to bankAccountTitle,
                        "bankIban" to bankIban,
                        "biometricLockEnabled" to biometricLockEnabled,
                        "supportNote" to supportNote,
                        "masterPinHash" to pinHashToSave,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "shopName" to shopName,
                        "ownerName" to ownerName,
                        "ownerPhone" to ownerPhone,
                        "jazzCashTitle" to jazzCashTitle,
                        "jazzCashNumber" to jazzCashNumber,
                        "easyPaisaTitle" to easyPaisaTitle,
                        "easyPaisaNumber" to easyPaisaNumber,
                        "bankName" to bankName,
                        "bankAccountTitle" to bankAccountTitle,
                        "bankIban" to bankIban,
                        "biometricLockEnabled" to biometricLockEnabled,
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
                entityId = ownerUid,
                action = "CONTACT_SETTINGS_UPDATED",
                summary = "Updated official Contact Us ($shopName / $ownerName / $ownerPhone) & payment accounts",
                actorUid = uid,
                ownerUid = ownerUid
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
        var path = "business_settings"
        return try {
            val uid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            path = "business_settings/$ownerUid"
            val cleanHash = pinHash.trim()
            require(cleanHash.contains('$')) { "Invalid Master PIN hash format." }
            val docRef = db.collection("business_settings").document(ownerUid)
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
                val defaults = BusinessContactConfig(ownerUid = ownerUid, masterPinHash = cleanHash)
                docRef.set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "shopName" to defaults.shopName,
                        "ownerName" to defaults.ownerName,
                        "ownerPhone" to defaults.ownerPhone,
                        "jazzCashTitle" to defaults.jazzCashTitle,
                        "jazzCashNumber" to defaults.jazzCashNumber,
                        "easyPaisaTitle" to defaults.easyPaisaTitle,
                        "easyPaisaNumber" to defaults.easyPaisaNumber,
                        "bankName" to defaults.bankName,
                        "bankAccountTitle" to defaults.bankAccountTitle,
                        "bankIban" to defaults.bankIban,
                        "biometricLockEnabled" to defaults.biometricLockEnabled,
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
                entityId = ownerUid,
                action = "MASTER_PIN_UPDATED",
                summary = "Admin updated DPC Master Security PIN hash",
                actorUid = uid,
                ownerUid = ownerUid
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
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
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
                CustomerDocType.GUARANTOR_PHOTO -> "hasGuarantorPhoto"
                CustomerDocType.CUSTOMER_SIGNATURE -> "hasSignature"
                CustomerDocType.PAYMENT_PROOF -> null
            }
            if (flagField != null) {
                db.collection("customers").document(customer.id).update(
                    mapOf(
                        flagField to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                entityType = "KYC_DOCUMENT",
                entityId = customer.id,
                action = "KYC_DOCUMENT_UPLOADED",
                summary = "Uploaded ${docType.label} for ${customer.fullName} (${customer.customerCode})",
                actorUid = adminUid,
                ownerUid = ownerUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun cleanupCustomerBulkyStorage(customerId: String): Result<Int> {
        val cleanId = customerId.trim()
        if (cleanId.isBlank()) return Result.success(0)
        return try {
            val docsRef = db.collection("customers").document(cleanId).collection("documents")
            val docsSnap = docsRef.get().await()
            var deletedCount = 0
            if (!docsSnap.isEmpty) {
                val batch = db.batch()
                for (doc in docsSnap.documents) {
                    batch.delete(doc.reference)
                    deletedCount++
                }
                batch.commit().await()
            }
            runCatching {
                db.collection("customers").document(cleanId).update(
                    mapOf(
                        "hasPhoto" to false,
                        "hasCnicFront" to false,
                        "hasCnicBack" to false,
                        "hasGuarantorPhoto" to false,
                        "hasSignature" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FinanceRepo", "Bulky storage cleanup skipped for $cleanId: ${e.message}")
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
            val scopeUid = resolveAdminOwnerScopeUid()
            val list = db.collection("customers")
                .whereEqualTo("ownerUid", scopeUid)
                .get()
                .await()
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

    suspend fun fetchBusinessContactConfigOnce(ownerUidOverride: String? = null): Result<BusinessContactConfig> {
        var docId = "contact"
        return try {
            val uid = requireUserId()
            docId = ownerUidOverride?.trim()?.takeIf { it.isNotBlank() } ?: resolveAdminOwnerScopeUid()
            val snap = db.collection("business_settings").document(docId).get().await()
            val cfg = if (snap.exists()) {
                snap.toObject(BusinessContactConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: BusinessContactConfig(ownerUid = docId)
            } else {
                BusinessContactConfig(ownerUid = docId.ifBlank { uid })
            }
            Result.success(cfg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "business_settings/$docId")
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
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            createNotificationInternal(
                recipientRole = "ADMIN",
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerEmail = customer.customerEmail,
                category = category,
                title = title,
                message = message,
                ownerUid = ownerUid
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
            val ownerUid = resolveAdminOwnerScopeUid()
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
                        "ownerUid" to ownerUid,
                        "email" to email.trim().lowercase(Locale.ROOT),
                        "displayName" to cleanName,
                        "shopName" to cleanName,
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
                actorUid = actorUid,
                ownerUid = ownerUid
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
            val ownerUid = resolveAdminOwnerScopeUid()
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
                        "ownerUid" to ownerUid,
                        "email" to cleanEmail,
                        "displayName" to cleanName,
                        "shopName" to "",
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
                actorUid = actorUid,
                ownerUid = ownerUid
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
            val ownerUid = targetAdmin.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            db.collection("admins").document(targetAdmin.uid).delete().await()
            logAuditInternal(
                entityType = "ADMIN_ACCESS",
                entityId = targetAdmin.uid,
                action = "ADMIN_ACCESS_REVOKED",
                summary = "Revoked staff access for ${targetAdmin.email} (${targetAdmin.uid})",
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createStaffSalesmanAccount(
        context: Context,
        displayName: String,
        email: String,
        password: String,
        shopName: String
    ): Result<String> {
        val cleanName = displayName.trim().take(100)
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val cleanPassword = password.trim()
        val cleanShop = shopName.trim().take(100)
        return try {
            val actorUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            require(cleanName.length >= 2) { "Enter staff/salesman name (at least 2 characters)." }
            require(cleanEmail.contains("@")) { "Enter a valid email address for staff login." }
            require(cleanPassword.length >= 6) { "Password must be at least 6 characters." }

            val creatorAuth = getOrCreateCustomerCreatorAuth(context)
            val createdUid = creatorAuth.createUserWithEmailAndPassword(cleanEmail, cleanPassword).await().user?.uid
                ?: throw IllegalStateException("Staff auth account creation failed.")
            runCatching { creatorAuth.signOut() }

            db.collection("admins").document(createdUid).set(
                mapOf(
                    "uid" to createdUid,
                    "ownerUid" to ownerUid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "shopName" to cleanShop,
                    "role" to "STAFF",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditInternal(
                entityType = "ADMIN_ACCESS",
                entityId = createdUid,
                action = "STAFF_ACCOUNT_CREATED",
                summary = "Created Staff/Salesman login for $cleanName ($cleanEmail)",
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(createdUid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admins")
            Result.failure(e)
        }
    }

    suspend fun saveRecoveryFollowUp(
        customerId: String,
        assignedCollector: String,
        promiseDateEpochMs: Long,
        followUpNote: String,
        ownerUidOverride: String = ""
    ): Result<RecoveryFollowUp> {
        return try {
            val actorUid = requireUserId()
            val ownerUid = ownerUidOverride.ifBlank { resolveAdminOwnerScopeUid() }
            val nowMs = System.currentTimeMillis()
            val summary = InstallmentCalculator.encodeRecoveryAuditSummary(
                collector = assignedCollector,
                promiseDateEpochMs = promiseDateEpochMs,
                updatedAtEpochMs = nowMs,
                note = followUpNote
            )
            logAuditInternal(
                entityType = "RECOVERY_FOLLOWUP",
                entityId = customerId,
                action = "RECOVERY_UPDATED",
                summary = summary,
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(
                RecoveryFollowUp(
                    customerId = customerId,
                    assignedCollector = assignedCollector.trim(),
                    promiseDateEpochMs = promiseDateEpochMs,
                    followUpNote = followUpNote.trim(),
                    updatedAtEpochMs = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
            Result.failure(e)
        }
    }

    suspend fun saveCollectorsList(collectors: List<String>): Result<Unit> {
        return try {
            val actorUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            val summary = InstallmentCalculator.encodeCollectorsAuditSummary(collectors)
            logAuditInternal(
                entityType = "SHOP_COLLECTORS",
                entityId = ownerUid,
                action = "COLLECTORS_UPDATED",
                summary = summary,
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
            Result.failure(e)
        }
    }


    private suspend fun logAuditInternal(
        entityType: String,
        entityId: String,
        action: String,
        summary: String,
        actorUid: String,
        ownerUid: String = ""
    ) {
        val resolvedOwner = ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
        db.collection("audit_logs").document().set(
            mapOf(
                "ownerUid" to resolvedOwner,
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
        message: String,
        ownerUid: String = ""
    ) {
        val resolvedOwner = ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
        db.collection("notifications").document().set(
            mapOf(
                "ownerUid" to resolvedOwner,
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

    suspend fun submitCustomerPaymentProof(
        customer: CustomerRecord,
        amountPkr: Long,
        method: PaymentMethod,
        referenceNumber: String,
        notes: String,
        proofBase64: String?
    ): Result<String> {
        var path = "payments"
        return try {
            val uid = requireUserId()
            require(amountPkr > 0L) { "Payment amount must be greater than zero." }
            require(amountPkr <= customer.remainingBalancePkr) {
                "Amount cannot exceed remaining balance (${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)})."
            }
            val now = System.currentTimeMillis()
            val receiptNo = "PROOF-${now.toString().takeLast(7)}"
            val payRef = db.collection("payments").document()
            path = payRef.path
            val isPartial = customer.monthlyInstallmentPkr > 0L &&
                amountPkr < customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr)
            val nextInstNum = (customer.paidInstallments + 1).coerceAtMost(customer.totalInstallments)

            val taggedProofNotes = InstallmentCalculator.encodeMethodTaggedNotes(
                method,
                notes.trim().ifBlank { "Customer submitted proof" }
            )
            payRef.set(
                mapOf(
                    "ownerUid" to customer.ownerUid,
                    "customerId" to customer.id,
                    "customerCode" to customer.customerCode,
                    "customerName" to customer.fullName,
                    "customerUid" to uid,
                    "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                    "amountPkr" to amountPkr,
                    "lateFeePkr" to 0L,
                    "isPartialPayment" to isPartial,
                    "paymentMethod" to method.firestoreValue,
                    "referenceNumber" to referenceNumber.trim(),
                    "receiptNumber" to receiptNo,
                    "installmentNumber" to nextInstNum,
                    "verificationStatus" to PaymentVerificationStatus.PENDING_VERIFICATION.name,
                    "notes" to taggedProofNotes,
                    "recordedByUid" to uid,
                    "verifiedByUid" to "",
                    "paidAtEpochMs" to now,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (!proofBase64.isNullOrBlank()) {
                val docRef = db.collection("customers").document(customer.id)
                    .collection("documents").document(CustomerDocType.PAYMENT_PROOF.name)
                val docSnap = docRef.get().await()
                if (docSnap.exists()) {
                    docRef.update(
                        mapOf(
                            "customerUid" to uid,
                            "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                            "base64Data" to proofBase64,
                            "sizeBytes" to proofBase64.length.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "customerUid" to uid,
                            "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                            "docType" to CustomerDocType.PAYMENT_PROOF.name,
                            "base64Data" to proofBase64,
                            "sizeBytes" to proofBase64.length.toLong(),
                            "protectedRecord" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            runCatching {
                createNotificationInternal(
                    recipientRole = "ADMIN",
                    customerId = customer.id,
                    customerUid = uid,
                    customerEmail = customer.customerEmail,
                    category = "PAYMENT_PROOF_UPLOADED",
                    title = "Payment Proof: ${customer.customerCode}",
                    message = "${customer.fullName} submitted ${InstallmentCalculator.formatPkr(amountPkr)} (${method.label}) ref ${referenceNumber.trim()}. Review & verify.",
                    ownerUid = customer.ownerUid
                )
            }
            Result.success(payRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun signAgreementWithSignature(customer: CustomerRecord, signatureBase64: String): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            val uid = requireUserId()
            val sigDocRef = db.collection("customers").document(customer.id)
                .collection("documents").document(CustomerDocType.CUSTOMER_SIGNATURE.name)
            val snap = sigDocRef.get().await()
            if (snap.exists()) {
                sigDocRef.update(
                    mapOf(
                        "customerUid" to uid,
                        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                        "base64Data" to signatureBase64,
                        "sizeBytes" to signatureBase64.length.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                sigDocRef.set(
                    mapOf(
                        "customerUid" to uid,
                        "customerEmail" to customer.customerEmail.trim().lowercase(Locale.ROOT),
                        "docType" to CustomerDocType.CUSTOMER_SIGNATURE.name,
                        "base64Data" to signatureBase64,
                        "sizeBytes" to signatureBase64.length.toLong(),
                        "protectedRecord" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            db.collection("customers").document(customer.id).update(
                mapOf(
                    "agreementSigned" to true,
                    "hasSignature" to true,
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

    suspend fun reportCustomerTamperAttempt(customerId: String, reason: String): Result<Unit> {
        val path = "customers/$customerId"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().ifBlank { "Security tamper attempt detected" }.take(240)
            val now = System.currentTimeMillis()
            db.collection("customers").document(customerId).update(
                mapOf(
                    "tamperAlert" to true,
                    "tamperReason" to cleanReason,
                    "tamperEpochMs" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val custSnap = runCatching { db.collection("customers").document(customerId).get().await() }.getOrNull()
            val cust = custSnap?.toObject(CustomerRecord::class.java)
            if (cust != null && cust.ownerUid.isNotBlank()) {
                runCatching {
                    createNotificationInternal(
                        recipientRole = "ADMIN",
                        customerId = cust.id,
                        customerUid = uid,
                        customerEmail = cust.customerEmail,
                        category = "TAMPER_ALERT",
                        title = "Tamper Alert: ${cust.customerCode}",
                        message = "${cust.fullName} (${cust.mobileBrand} ${cust.mobileModel}): $cleanReason",
                        ownerUid = cust.ownerUid
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCustomerTamperAlert(customer: CustomerRecord): Result<Unit> {
        val path = "customers/${customer.id}"
        return try {
            val adminUid = requireUserId()
            val ownerUid = customer.ownerUid.ifBlank { resolveAdminOwnerScopeUid() }
            db.collection("customers").document(customer.id).update(
                mapOf(
                    "tamperAlert" to false,
                    "tamperReason" to "",
                    "tamperEpochMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(
                entityType = "SECURITY",
                entityId = customer.id,
                action = "TAMPER_ALERT_CLEARED",
                summary = "Cleared tamper alert for ${customer.customerCode} (${customer.fullName})",
                actorUid = adminUid,
                ownerUid = ownerUid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeInventory(): Flow<List<InventoryItem>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("inventory")
                    .whereEqualTo("ownerUid", scopeUid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(InventoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    }
                    .catch { e ->
                        handleFlowError(e, OperationType.LIST, "inventory")
                        throw e
                    }
            )
        }
    }

    suspend fun addInventoryItem(
        brand: String,
        model: String,
        imei1: String,
        purchaseCostPkr: Long,
        sellingPricePkr: Long,
        conditionType: DeviceConditionType
    ): Result<String> {
        var path = "inventory"
        return try {
            val actorUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            val docRef = db.collection("inventory").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "ownerUid" to ownerUid,
                    "brand" to brand.trim(),
                    "model" to model.trim(),
                    "imei1" to imei1.trim(),
                    "purchaseCostPkr" to purchaseCostPkr.coerceAtLeast(0L),
                    "sellingPricePkr" to sellingPricePkr.coerceAtLeast(0L),
                    "conditionType" to conditionType.name,
                    "status" to InventoryStatus.IN_STOCK.name,
                    "soldCustomerId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(
                entityType = "INVENTORY",
                entityId = docRef.id,
                action = "INVENTORY_ADDED",
                summary = "Added ${brand.trim()} ${model.trim()} (IMEI ${imei1.trim()}) • Cost ${InstallmentCalculator.formatPkr(purchaseCostPkr)}",
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markInventoryItemSold(itemId: String, customerId: String = ""): Result<Unit> {
        val path = "inventory/$itemId"
        return try {
            requireUserId()
            db.collection("inventory").document(itemId).update(
                mapOf(
                    "status" to InventoryStatus.SOLD.name,
                    "soldCustomerId" to customerId.trim(),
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

    suspend fun deleteInventoryItem(itemId: String): Result<Unit> {
        val path = "inventory/$itemId"
        return try {
            requireUserId()
            db.collection("inventory").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeExpenses(): Flow<List<ExpenseRecord>> = observeWithFallback { targetDb ->
        flow {
            val scopeUid = resolveAdminOwnerScopeUid(targetDb)
            emitAll(
                targetDb.collection("expenses")
                    .whereEqualTo("ownerUid", scopeUid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ExpenseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.spentAtEpochMs }
                    }
                    .catch { e ->
                        handleFlowError(e, OperationType.LIST, "expenses")
                        throw e
                    }
            )
        }
    }

    suspend fun addExpenseRecord(
        title: String,
        category: String,
        amountPkr: Long,
        notes: String,
        spentAtEpochMs: Long = System.currentTimeMillis()
    ): Result<String> {
        var path = "expenses"
        return try {
            val actorUid = requireUserId()
            val ownerUid = resolveAdminOwnerScopeUid()
            require(amountPkr > 0L) { "Expense amount must be greater than zero." }
            val docRef = db.collection("expenses").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "ownerUid" to ownerUid,
                    "title" to title.trim(),
                    "category" to category.trim().ifBlank { "Misc" },
                    "amountPkr" to amountPkr,
                    "notes" to notes.trim(),
                    "spentAtEpochMs" to spentAtEpochMs,
                    "recordedByUid" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(
                entityType = "EXPENSE",
                entityId = docRef.id,
                action = "EXPENSE_ADDED",
                summary = "Recorded expense '${title.trim()}' (${category.trim()}) ${InstallmentCalculator.formatPkr(amountPkr)}",
                actorUid = actorUid,
                ownerUid = ownerUid
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpenseRecord(expenseId: String): Result<Unit> {
        val path = "expenses/$expenseId"
        return try {
            requireUserId()
            db.collection("expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception) ?: return
        handleFirestoreError(ex, op, path)
    }
}
