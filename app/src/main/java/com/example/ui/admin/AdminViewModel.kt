package com.example.ui.admin

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminAnnouncementConfig
import com.example.data.model.AdminUser
import com.example.data.model.AppNotification
import com.example.data.model.AppReleaseInfo
import com.example.data.model.AuditLog
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerDocType
import com.example.data.model.CustomerDocument
import com.example.data.model.CustomerRecord
import com.example.data.model.DcaConfig
import com.example.data.model.DcaLog
import com.example.data.model.DcaProviderType
import com.example.data.model.DeviceConditionType
import com.example.data.model.DeviceLockStatus
import com.example.data.model.EnrollmentStatus
import com.example.data.model.ExpenseRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.InventoryItem
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentReceiptSummary
import com.example.data.model.PaymentRecord
import com.example.data.model.QrProvisioningConfig
import com.example.data.model.RecoveryFollowUp
import com.example.data.model.ShopReminderSettings
import com.example.data.model.ShopkeeperProfile
import com.example.data.remote.DcaCommandRequest
import com.example.data.remote.DcaEnrollRequest
import com.example.data.remote.DcaExternalGateway
import com.example.data.remote.DcaRemoteResult
import com.example.data.repository.CustomerAccountCreationResult
import com.example.data.repository.FinanceRepository
import com.example.data.repository.OtpDispatchResult
import com.example.dca.DeviceCompatibilityChecker
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.MasterPinCrypto
import com.example.dca.QrProvisioningGenerator
import com.example.export.ReportExporter
import com.example.export.StorageHealthStats
import com.example.ui.components.SignatureCaptureType
import com.example.update.InAppUpdateManager
import com.example.util.ImageCompressor
import com.example.util.SimSmsHelper
import com.example.worker.InstallmentCheckWorker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AdminDashboardMetrics(
    val totalCustomers: Int = 0,
    val activeCustomers: Int = 0,
    val totalMobileSalesCount: Int = 0,
    val totalSalesRevenuePkr: Long = 0L,
    val totalDownPaymentsPkr: Long = 0L,
    val totalPaymentsReceivedPkr: Long = 0L,
    val totalRemainingBalancePkr: Long = 0L,
    val todaysInstallmentsCount: Int = 0,
    val upcomingInstallmentsCount: Int = 0,
    val overdueInstallmentsCount: Int = 0,
    val completedInstallmentsCount: Int = 0,
    val activeManagedDevices: Int = 0,
    val lockedDevices: Int = 0,
    val releasedDevices: Int = 0
)

sealed interface CustomerCreationOtpState {
    data object Idle : CustomerCreationOtpState
    data object Sending : CustomerCreationOtpState
    data class CodeSent(
        val phoneE164: String,
        val otpCode: String,
        val messageText: String
    ) : CustomerCreationOtpState
    data class FallbackReady(
        val phoneE164: String,
        val otpCode: String,
        val messageText: String,
        val reason: String
    ) : CustomerCreationOtpState
    data class Error(val message: String) : CustomerCreationOtpState
}

data class ShopkeeperTopUpPrompt(
    val title: String,
    val message: String,
    val supportPhone: String,
    val billingMode: String,
    val remainingTokens: Long,
    val monthlyExpiryLabel: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
    private val repository: FinanceRepository,
    private val dcaGateway: DcaExternalGateway = DcaExternalGateway()
) : ViewModel() {

    private val syncedOverdueIds = mutableSetOf<String>()

    private val _localRecoveryMap = MutableStateFlow<Map<String, RecoveryFollowUp>>(emptyMap())
    private val _localShopLogoBase64 = MutableStateFlow<String?>(null)
    private val _localCollectors = MutableStateFlow<List<String>?>(null)

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> = repository.observeAuditLogs()
        .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "audit logs")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val rawCustomersFlow: StateFlow<UiState<List<CustomerRecord>>> = repository.observeAllCustomers()
        .onEach { list -> syncOverdueCustomersIfNeeded(list) }
        .map<List<CustomerRecord>, UiState<List<CustomerRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "customers")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val customersState: StateFlow<UiState<List<CustomerRecord>>> = combine(
        rawCustomersFlow,
        auditLogsState,
        _localRecoveryMap
    ) { rawCustState, auditState, localMap ->
        when (rawCustState) {
            is UiState.Success -> {
                val auditLogs = (auditState as? UiState.Success)?.data.orEmpty()
                val cloudRecoveryMap = mutableMapOf<String, RecoveryFollowUp>()
                auditLogs
                    .filter { it.entityType == "RECOVERY_FOLLOWUP" }
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                    .forEach { log ->
                        InstallmentCalculator.parseRecoveryAuditSummary(log.entityId, log.summary)?.let { parsed ->
                            cloudRecoveryMap[log.entityId] = parsed
                        }
                    }
                val enriched = rawCustState.data.map { c ->
                    val localF = localMap[c.id]
                    val cloudF = cloudRecoveryMap[c.id]
                    val effective = when {
                        localF != null && cloudF != null ->
                            if (localF.updatedAtEpochMs >= cloudF.updatedAtEpochMs) localF else cloudF
                        else -> localF ?: cloudF
                    }
                    if (effective != null) {
                        c.copy(
                            assignedCollector = effective.assignedCollector,
                            promiseDateEpochMs = effective.promiseDateEpochMs,
                            lastFollowUpNote = effective.followUpNote,
                            lastFollowUpEpochMs = effective.updatedAtEpochMs
                        )
                    } else c
                }
                UiState.Success(enriched)
            }
            else -> rawCustState
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val paymentsState: StateFlow<UiState<List<PaymentRecord>>> = repository.observeAllPayments()
        .map<List<PaymentRecord>, UiState<List<PaymentRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "payments")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dcaLogsState: StateFlow<UiState<List<DcaLog>>> = repository.observeDcaLogs()
        .map<List<DcaLog>, UiState<List<DcaLog>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "DCA logs")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = repository.observeAdminNotifications()
        .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "notifications")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dcaConfigState: StateFlow<DcaConfig?> = repository.observeDcaConfig()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w("AdminVM", "Error observing dcaConfig", e)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val adminsState: StateFlow<UiState<List<AdminUser>>> = repository.observeAdmins()
        .map<List<AdminUser>, UiState<List<AdminUser>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "shopkeeper accounts")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _shopkeeperSession = MutableStateFlow<Pair<String, String>>(
        runCatching {
            val u = FirebaseAuth.getInstance().currentUser
            (u?.uid.orEmpty()) to (u?.email.orEmpty())
        }.getOrDefault("" to "")
    )
    private val _shopkeeperRefreshTick = MutableStateFlow(0)

    val shopkeeperProfileState: StateFlow<ShopkeeperProfile?> = _shopkeeperRefreshTick
        .flatMapLatest {
            val (uid, email) = _shopkeeperSession.value
            val resolvedUid = uid.ifBlank {
                runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")
            }
            val resolvedEmail = email.ifBlank {
                runCatching { FirebaseAuth.getInstance().currentUser?.email.orEmpty() }.getOrDefault("")
            }
            if (resolvedUid.isBlank() && resolvedEmail.isBlank()) {
                flowOf(null)
            } else {
                repository.observeShopkeeperProfile(resolvedUid, resolvedEmail)
            }
        }
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w("AdminVM", "Error observing shopkeeper profile", e)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val rawBusinessContactFlow: StateFlow<BusinessContactConfig> = repository.observeBusinessContactConfig()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w("AdminVM", "Error observing businessContactConfig", e)
            emit(BusinessContactConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BusinessContactConfig())

    val businessContactState: StateFlow<BusinessContactConfig> = combine(
        rawBusinessContactFlow,
        auditLogsState,
        _localShopLogoBase64,
        _localCollectors
    ) { rawConfig, auditState, localLogo, localCollectors ->
        val auditLogs = (auditState as? UiState.Success)?.data.orEmpty()
        val cloudCollectors = auditLogs
            .filter { it.entityType == "SHOP_COLLECTORS" }
            .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
            ?.let { InstallmentCalculator.parseCollectorsAuditSummary(it.summary) }
        val resolvedCollectors = localCollectors ?: cloudCollectors ?: rawConfig.collectors
        val resolvedLogo = localLogo ?: rawConfig.shopLogoBase64
        rawConfig.copy(
            shopLogoBase64 = resolvedLogo,
            collectors = resolvedCollectors
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BusinessContactConfig())

    val inventoryState: StateFlow<UiState<List<InventoryItem>>> = repository.observeInventory()
        .map<List<InventoryItem>, UiState<List<InventoryItem>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "inventory")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val expensesState: StateFlow<UiState<List<ExpenseRecord>>> = repository.observeExpenses()
        .map<List<ExpenseRecord>, UiState<List<ExpenseRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "expenses")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedCustomerDocs = MutableStateFlow<List<CustomerDocument>>(emptyList())
    val selectedCustomerDocs: StateFlow<List<CustomerDocument>> = _selectedCustomerDocs.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _storageStats = MutableStateFlow<StorageHealthStats?>(null)
    val storageStats: StateFlow<StorageHealthStats?> = _storageStats.asStateFlow()

    private val _createdCustomerCredentials = MutableStateFlow<CustomerAccountCreationResult?>(null)
    val createdCustomerCredentials: StateFlow<CustomerAccountCreationResult?> = _createdCustomerCredentials.asStateFlow()

    private val _latestRegistrationResult = MutableStateFlow<CustomerAccountCreationResult?>(null)
    val latestRegistrationResult: StateFlow<CustomerAccountCreationResult?> = _latestRegistrationResult.asStateFlow()

    private val _customerOtpState = MutableStateFlow<CustomerCreationOtpState>(CustomerCreationOtpState.Idle)
    val customerOtpState: StateFlow<CustomerCreationOtpState> = _customerOtpState.asStateFlow()

    private val _latestPaymentReceipt = MutableStateFlow<PaymentReceiptSummary?>(null)
    val latestPaymentReceipt: StateFlow<PaymentReceiptSummary?> = _latestPaymentReceipt.asStateFlow()

    private val _latestReleaseState = MutableStateFlow<AppReleaseInfo?>(null)
    val latestReleaseState: StateFlow<AppReleaseInfo?> = _latestReleaseState.asStateFlow()

    private val _qrProvisioningConfigState = MutableStateFlow(QrProvisioningConfig())
    val qrProvisioningConfigState: StateFlow<QrProvisioningConfig> = _qrProvisioningConfigState.asStateFlow()

    val announcementState: StateFlow<AdminAnnouncementConfig?> =
        repository.observeAdminAnnouncement()
            .catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _topUpPromptState = MutableStateFlow<ShopkeeperTopUpPrompt?>(null)
    val topUpPromptState: StateFlow<ShopkeeperTopUpPrompt?> = _topUpPromptState.asStateFlow()

    fun refreshShopkeeperProfile(uid: String = "", email: String = "") {
        if (uid.isNotBlank() || email.isNotBlank()) {
            _shopkeeperSession.value = uid.trim() to email.trim()
        }
        _shopkeeperRefreshTick.value += 1
    }

    fun dismissTopUpPrompt() {
        _topUpPromptState.value = null
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    fun clearLatestPaymentReceipt() {
        _latestPaymentReceipt.value = null
    }

    fun resetCustomerOtpState() {
        _customerOtpState.value = CustomerCreationOtpState.Idle
    }

    fun clearCreatedCustomerCredentials() {
        _createdCustomerCredentials.value = null
        _customerOtpState.value = CustomerCreationOtpState.Idle
    }

    fun clearLatestRegistrationResult() {
        _latestRegistrationResult.value = null
    }

    fun refreshQrProvisioningConfig(context: Context) {
        viewModelScope.launch {
            val appCtx = context.applicationContext
            val policyStore = DpcLocalPolicyStore(appCtx)
            val localConfig = policyStore.readQrProvisioningConfig()
            _qrProvisioningConfigState.value = localConfig

            val remote = repository.fetchQrProvisioningConfig()
            if (remote != null && (localConfig.updatedAtEpochMs == 0L || remote.updatedAtEpochMs >= localConfig.updatedAtEpochMs)) {
                policyStore.saveQrProvisioningConfig(remote)
                _qrProvisioningConfigState.value = remote
            }
        }
    }

    fun saveQrProvisioningConfig(context: Context, config: QrProvisioningConfig) {
        viewModelScope.launch {
            val appCtx = context.applicationContext
            val cleanConfig = config.copy(
                apkDownloadUrl = config.apkDownloadUrl.trim().ifBlank { QrProvisioningGenerator.DEFAULT_APK_DOWNLOAD_URL },
                checksum = config.checksum.trim(),
                wifiSsid = config.wifiSsid.trim(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            DpcLocalPolicyStore(appCtx).saveQrProvisioningConfig(cleanConfig)
            _qrProvisioningConfigState.value = cleanConfig

            _isBusy.value = true
            val result = repository.saveQrProvisioningConfig(cleanConfig)
            _isBusy.value = false
            result.onSuccess {
                _actionBanner.value = "Permanent QR URL, checksum & Wi-Fi settings saved."
            }.onFailure { err ->
                _actionBanner.value = "QR settings saved on this device (cloud sync skipped: ${err.localizedMessage ?: "try again"})."
            }
        }
    }

    fun refreshLatestRelease(context: Context) {
        viewModelScope.launch {
            val appCtx = context.applicationContext
            val manager = InAppUpdateManager(appCtx)
            if (_latestReleaseState.value == null) {
                val draft = manager.getLocalReleaseDraft()
                if (draft.apkUrl.isNotBlank() || draft.apkChecksum.isNotBlank() || draft.playStoreUrl.isNotBlank()) {
                    _latestReleaseState.value = draft
                }
            }
            val primaryDb = FinanceRepository.createPrimaryFirestore(appCtx)
            val fallbackDb = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            val remote = manager.fetchRemoteReleaseMetadata(primaryDb, fallbackDb)
            if (remote != null) {
                _latestReleaseState.value = remote
            }
        }
    }

    fun computeMetrics(customers: List<CustomerRecord>, payments: List<PaymentRecord>): AdminDashboardMetrics {
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfToday = startOfToday + 24L * 60L * 60L * 1000L - 1L
        val sevenDaysLater = endOfToday + 7L * 24L * 60L * 60L * 1000L

        val activeList = customers.filter { !it.archived && it.financingStatus != FinancingStatus.COMPLETED.name }
        val todaysCount = activeList.count { it.nextPaymentDateEpochMs in startOfToday..endOfToday }
        val upcomingCount = activeList.count { it.nextPaymentDateEpochMs in (endOfToday + 1)..sevenDaysLater }
        val overdueCount = activeList.count {
            it.financingStatus == FinancingStatus.OVERDUE.name ||
                InstallmentCalculator.computeOverdueStatus(it, now).first == FinancingStatus.OVERDUE
        }
        val completedCount = customers.count { it.financingStatus == FinancingStatus.COMPLETED.name || it.remainingBalancePkr == 0L }

        return AdminDashboardMetrics(
            totalCustomers = customers.size,
            activeCustomers = activeList.size,
            totalMobileSalesCount = customers.size,
            totalSalesRevenuePkr = customers.sumOf { it.totalPricePkr },
            totalDownPaymentsPkr = customers.sumOf { it.downPaymentPkr },
            totalPaymentsReceivedPkr = customers.sumOf { it.totalPaidPkr },
            totalRemainingBalancePkr = customers.sumOf { it.remainingBalancePkr },
            todaysInstallmentsCount = todaysCount,
            upcomingInstallmentsCount = upcomingCount,
            overdueInstallmentsCount = overdueCount,
            completedInstallmentsCount = completedCount,
            activeManagedDevices = customers.count {
                it.enrollmentStatus == EnrollmentStatus.ENROLLED.name && it.deviceLockStatus != DeviceLockStatus.RELEASED.name
            },
            lockedDevices = customers.count { it.deviceLockStatus == DeviceLockStatus.LOCKED.name },
            releasedDevices = customers.count { it.deviceLockStatus == DeviceLockStatus.RELEASED.name }
        )
    }

    private var docsJob: Job? = null

    fun loadCustomerDocuments(customerId: String) {
        if (customerId.isBlank()) return
        docsJob?.cancel()
        docsJob = viewModelScope.launch {
            repository.observeCustomerDocuments(customerId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    _actionBanner.value = "Failed loading documents: ${e.localizedMessage}"
                }
                .collect { docs ->
                    _selectedCustomerDocs.value = docs
                }
        }
    }

    private fun syncOverdueCustomersIfNeeded(customers: List<CustomerRecord>) {
        val now = System.currentTimeMillis()
        customers.forEach { customer ->
            if (customer.id.isNotBlank() &&
                !customer.archived &&
                customer.financingStatus == FinancingStatus.ACTIVE.name &&
                !syncedOverdueIds.contains(customer.id)
            ) {
                val (computedStatus, overdueAmount, _) = InstallmentCalculator.computeOverdueStatus(customer, now)
                if (computedStatus == FinancingStatus.OVERDUE) {
                    syncedOverdueIds.add(customer.id)
                    viewModelScope.launch {
                        repository.syncOverdueStatus(customer, overdueAmount)
                    }
                }
            }
        }
    }

    fun registerNewCustomer(
        context: Context,
        fullName: String,
        fatherName: String,
        primaryPhone: String,
        secondaryPhone: String?,
        cnicNumber: String,
        address: String,
        emergencyContact: String?,
        customerEmail: String,
        mobileBrand: String,
        mobileModel: String,
        androidVersion: Int,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        dueDayOfMonth: Int,
        gracePeriodDays: Int,
        photoUri: Uri?,
        cnicFrontUri: Uri?,
        cnicBackUri: Uri?,
        purchaseCostPkr: Long = 0L,
        signatureBitmap: Bitmap? = null,
        saleDateEpochMs: Long = System.currentTimeMillis(),
        firstStartDateEpochMs: Long? = null,
        finalEndDateEpochMs: Long? = null,
        signatureCaptureType: SignatureCaptureType = SignatureCaptureType.SIGNATURE,
        guarantorPhotoUri: Uri? = null,
        precompressedDocs: Map<CustomerDocType, String> = emptyMap(),
        portalPin: String = "",
        assignedCollector: String = "",
        onRegistered: (String) -> Unit
    ) {
        viewModelScope.launch {
            val existingCustomers = (customersState.value as? UiState.Success)?.data.orEmpty()
            val cleanImei = imei1.trim()
            if (existingCustomers.any { !it.archived && it.imei1 == cleanImei }) {
                _actionBanner.value = "An active customer account already uses IMEI $cleanImei."
                return@launch
            }
            _isBusy.value = true
            val effectiveSaleMs = if (saleDateEpochMs > 0L) saleDateEpochMs else System.currentTimeMillis()
            val calc = if (firstStartDateEpochMs != null && firstStartDateEpochMs > 0L) {
                val startDate = InstallmentCalculator.epochMsToLocalDate(firstStartDateEpochMs)
                val dueTime = InstallmentCalculator.epochMsToLocalTime(firstStartDateEpochMs)
                val endDate = finalEndDateEpochMs?.takeIf { it > 0L }?.let { InstallmentCalculator.epochMsToLocalDate(it) }
                InstallmentCalculator.calculatePlanWithExplicitDates(
                    totalPricePkr = totalPricePkr,
                    downPaymentPkr = downPaymentPkr,
                    durationMonths = durationMonths,
                    firstStartDate = startDate,
                    finalEndDate = endDate,
                    dueTime = dueTime
                )
            } else {
                InstallmentCalculator.calculatePlan(
                    totalPricePkr = totalPricePkr,
                    downPaymentPkr = downPaymentPkr,
                    durationMonths = durationMonths,
                    dueDayOfMonth = dueDayOfMonth,
                    saleDateEpochMs = effectiveSaleMs
                )
            }
            val effectiveDueDay = if (firstStartDateEpochMs != null && firstStartDateEpochMs > 0L) {
                InstallmentCalculator.epochMsToLocalDate(firstStartDateEpochMs).dayOfMonth.coerceIn(1, 28)
            } else {
                dueDayOfMonth.coerceIn(1, 28)
            }
            val compatibility = DeviceCompatibilityChecker.evaluate(mobileBrand, mobileModel, androidVersion)
            val code = "SMF-${Calendar.getInstance().get(Calendar.YEAR)}-${(1000..9999).random()}"

            val docs = mutableMapOf<CustomerDocType, String>()
            suspend fun encodeDoc(uri: Uri?, type: CustomerDocType, label: String): Boolean {
                val precompressed = precompressedDocs[type]
                if (!precompressed.isNullOrBlank()) {
                    docs[type] = precompressed
                    return true
                }
                if (uri == null) return true
                val b64 = repository.compressImageUriToBase64(context, uri)
                if (b64 == null) {
                    _isBusy.value = false
                    _actionBanner.value = "Could not compress $label photo for upload. Please choose a clearer smaller image."
                    return false
                }
                docs[type] = b64
                return true
            }
            if (!encodeDoc(photoUri, CustomerDocType.CUSTOMER_PHOTO, "Customer Photo")) return@launch
            if (!encodeDoc(cnicFrontUri, CustomerDocType.CNIC_FRONT, "CNIC Front")) return@launch
            if (!encodeDoc(cnicBackUri, CustomerDocType.CNIC_BACK, "CNIC Back")) return@launch
            if (!encodeDoc(guarantorPhotoUri, CustomerDocType.GUARANTOR_PHOTO, "Guarantor Photo")) return@launch
            val preSig = precompressedDocs[CustomerDocType.CUSTOMER_SIGNATURE]
            if (!preSig.isNullOrBlank()) {
                docs[CustomerDocType.CUSTOMER_SIGNATURE] = preSig
            } else if (signatureBitmap != null) {
                ImageCompressor.compressBitmapToBase64(signatureBitmap).getOrNull()?.let {
                    docs[CustomerDocType.CUSTOMER_SIGNATURE] = it
                }
            }

            val provider = dcaConfigState.value?.selectedProvider ?: DcaProviderType.ANDROID_DPC_LOCAL.name
            val normalizedPrimaryPhone = if (InstallmentCalculator.isValidPakistanMobile(primaryPhone)) {
                InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
            } else {
                primaryPhone.trim()
            }
            val normalizedSecondaryPhone = secondaryPhone?.trim()?.takeIf { it.isNotEmpty() }?.let { rawSec ->
                if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                    InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                } else {
                    rawSec
                }
            }
            val agreementVer = if (signatureCaptureType == SignatureCaptureType.THUMBPRINT) {
                "v2.0-THUMBPRINT"
            } else {
                "v2.0-SIGNATURE"
            }
            val generatedPin = portalPin.filter(Char::isDigit).takeIf { it.length == 6 }
                ?: SimSmsHelper.generateSixDigitOtp()
            val record = CustomerRecord(
                customerCode = code,
                fullName = fullName.trim(),
                fatherName = fatherName.trim(),
                primaryPhone = normalizedPrimaryPhone,
                secondaryPhone = normalizedSecondaryPhone,
                cnicNumber = cnicNumber.trim(),
                address = address.trim(),
                emergencyContact = emergencyContact?.trim(),
                customerEmail = customerEmail.trim().lowercase(java.util.Locale.ROOT),
                customerUid = "",
                phoneVerified = true,
                mobileBrand = mobileBrand.trim(),
                mobileModel = mobileModel.trim(),
                imei1 = cleanImei,
                imei2 = imei2?.trim()?.takeIf { it.isNotEmpty() },
                serialNumber = serialNumber.trim(),
                deviceConditionType = conditionType.name,
                conditionNotes = conditionNotes?.trim(),
                purchaseCostPkr = purchaseCostPkr.coerceAtLeast(0L),
                totalPricePkr = calc.totalPricePkr,
                downPaymentPkr = calc.downPaymentPkr,
                remainingBalancePkr = calc.financedPrincipalPkr,
                totalPaidPkr = calc.downPaymentPkr,
                monthlyInstallmentPkr = calc.monthlyInstallmentPkr,
                totalInstallments = calc.totalInstallments,
                paidInstallments = 0L,
                dueDayOfMonth = effectiveDueDay.toLong(),
                gracePeriodDays = gracePeriodDays.toLong(),
                overdueAmountPkr = 0L,
                saleDateEpochMs = effectiveSaleMs,
                nextPaymentDateEpochMs = calc.nextPaymentDateEpochMs,
                finalPaymentDateEpochMs = calc.finalPaymentDateEpochMs,
                financingStatus = if (calc.financedPrincipalPkr == 0L) FinancingStatus.COMPLETED.name else FinancingStatus.ACTIVE.name,
                compatibilityTier = compatibility.tier.name,
                enrollmentMethod = compatibility.recommendedMethod.name,
                enrollmentStatus = EnrollmentStatus.PENDING.name,
                deviceLockStatus = DeviceLockStatus.UNLOCKED.name,
                dcaProvider = provider,
                lastOnlineEpochMs = System.currentTimeMillis(),
                uninstallProtected = false,
                agreementSigned = docs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE),
                agreementVersion = agreementVer,
                agreementSignedEpochMs = if (docs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE)) System.currentTimeMillis() else 0L,
                gpsConsentGranted = false,
                gpsSharingActive = false,
                portalAccessEnabled = true,
                archived = false
            )

            val accountRes = if (InstallmentCalculator.isValidPakistanMobile(normalizedPrimaryPhone)) {
                repository.createVerifiedCustomerAccount(
                    context = context,
                    record = record,
                    loginPassword = "",
                    portalPin = generatedPin,
                    compressedDocs = docs
                )
            } else {
                Result.failure(IllegalStateException("Non-PK phone"))
            }

            if (accountRes.isSuccess) {
                val created = accountRes.getOrThrow()
                if (assignedCollector.isNotBlank()) {
                    runCatching {
                        val saved = repository.saveRecoveryFollowUp(
                            customerId = created.customerId,
                            assignedCollector = assignedCollector,
                            promiseDateEpochMs = 0L,
                            followUpNote = "Assigned at Qist sale"
                        ).getOrNull()
                        if (saved != null) {
                            DpcLocalPolicyStore(context.applicationContext).saveRecoveryFollowUp(saved)
                            _localRecoveryMap.value = _localRecoveryMap.value + (created.customerId to saved)
                        }
                    }
                }
                _isBusy.value = false
                _latestRegistrationResult.value = created
                _actionBanner.value = "Customer ${created.customerCode} registered! Portal PIN: ${created.portalPin}"
                onRegistered(created.customerId)
            } else {
                val fallbackRes = repository.registerCustomer(record, docs)
                _isBusy.value = false
                fallbackRes.onSuccess { newId ->
                    if (assignedCollector.isNotBlank()) {
                        viewModelScope.launch {
                            val saved = repository.saveRecoveryFollowUp(
                                customerId = newId,
                                assignedCollector = assignedCollector,
                                promiseDateEpochMs = 0L,
                                followUpNote = "Assigned at Qist sale"
                            ).getOrNull()
                            if (saved != null) {
                                DpcLocalPolicyStore(context.applicationContext).saveRecoveryFollowUp(saved)
                                _localRecoveryMap.value = _localRecoveryMap.value + (newId to saved)
                            }
                        }
                    }
                    _latestRegistrationResult.value = CustomerAccountCreationResult(
                        customerId = newId,
                        customerUid = "",
                        customerCode = code,
                        email = record.customerEmail,
                        password = "",
                        phone = normalizedPrimaryPhone,
                        portalPin = generatedPin,
                        phoneVerified = true,
                        record = record.copy(id = newId)
                    )
                    _actionBanner.value = "Customer $code registered successfully."
                    onRegistered(newId)
                }.onFailure { err ->
                    _actionBanner.value = "Registration failed: ${err.localizedMessage}"
                }
            }
        }
    }

    fun createCustomerAccountWithAuth(
        context: Context,
        fullName: String,
        phone: String,
        email: String,
        password: String,
        mobileBrandModel: String,
        imei: String,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int
    ) {
        viewModelScope.launch {
            val cleanName = fullName.trim()
            val cleanPhone = if (InstallmentCalculator.isValidPakistanMobile(phone)) {
                InstallmentCalculator.normalizePakistanE164Phone(phone)
            } else {
                phone.trim()
            }
            val cleanEmail = email.trim().lowercase(java.util.Locale.ROOT)
            val cleanImei = imei.trim()
            val cleanDevice = mobileBrandModel.trim()

            if (cleanName.isBlank()) {
                _actionBanner.value = "Please enter customer full name."
                return@launch
            }
            if (cleanPhone.isBlank()) {
                _actionBanner.value = "Please enter customer phone number."
                return@launch
            }
            if (!cleanEmail.contains("@")) {
                _actionBanner.value = "Please enter a valid customer login email."
                return@launch
            }
            if (password.length < 6) {
                _actionBanner.value = "Login password must be at least 6 characters."
                return@launch
            }
            if (cleanDevice.isBlank()) {
                _actionBanner.value = "Please enter the mobile model."
                return@launch
            }
            if (cleanImei.length < 14) {
                _actionBanner.value = "Please enter a valid 15-digit IMEI number."
                return@launch
            }
            if (totalPricePkr <= 0L) {
                _actionBanner.value = "Total price must be greater than Rs. 0."
                return@launch
            }
            if (downPaymentPkr < 0L || downPaymentPkr > totalPricePkr) {
                _actionBanner.value = "Down payment cannot exceed total price."
                return@launch
            }

            val existingCustomers = (customersState.value as? UiState.Success)?.data.orEmpty()
            if (existingCustomers.any { !it.archived && it.imei1 == cleanImei }) {
                _actionBanner.value = "An active customer account already uses IMEI $cleanImei."
                return@launch
            }

            _isBusy.value = true
            val now = System.currentTimeMillis()
            val dueDayOfMonth = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH).coerceIn(1, 28)
            val calc = InstallmentCalculator.calculatePlan(
                totalPricePkr = totalPricePkr,
                downPaymentPkr = downPaymentPkr,
                durationMonths = durationMonths.coerceAtLeast(1),
                dueDayOfMonth = dueDayOfMonth,
                saleDateEpochMs = now
            )

            val parts = cleanDevice.split(Regex("\\s+"), limit = 2)
            val brand = if (parts.size > 1) parts[0] else "Mobile"
            val model = if (parts.size > 1) parts[1] else cleanDevice

            val compatibility = DeviceCompatibilityChecker.evaluate(brand, model, 14)
            val code = "SMF-${Calendar.getInstance().get(Calendar.YEAR)}-${(1000..9999).random()}"
            val provider = dcaConfigState.value?.selectedProvider ?: DcaProviderType.ANDROID_DPC_LOCAL.name

            val record = CustomerRecord(
                customerCode = code,
                fullName = cleanName,
                fatherName = "-",
                primaryPhone = cleanPhone,
                secondaryPhone = null,
                cnicNumber = "PENDING-KYC",
                address = "Registered in Store",
                emergencyContact = null,
                customerEmail = cleanEmail,
                customerUid = "",
                mobileBrand = brand,
                mobileModel = model,
                imei1 = cleanImei,
                imei2 = null,
                serialNumber = cleanImei.takeLast(8),
                deviceConditionType = DeviceConditionType.NEW.name,
                conditionNotes = null,
                totalPricePkr = calc.totalPricePkr,
                downPaymentPkr = calc.downPaymentPkr,
                remainingBalancePkr = calc.financedPrincipalPkr,
                totalPaidPkr = calc.downPaymentPkr,
                monthlyInstallmentPkr = calc.monthlyInstallmentPkr,
                totalInstallments = calc.totalInstallments,
                paidInstallments = 0L,
                dueDayOfMonth = dueDayOfMonth.toLong(),
                gracePeriodDays = 3L,
                overdueAmountPkr = 0L,
                saleDateEpochMs = now,
                nextPaymentDateEpochMs = calc.nextPaymentDateEpochMs,
                finalPaymentDateEpochMs = calc.finalPaymentDateEpochMs,
                financingStatus = if (calc.financedPrincipalPkr == 0L) FinancingStatus.COMPLETED.name else FinancingStatus.ACTIVE.name,
                compatibilityTier = compatibility.tier.name,
                enrollmentMethod = compatibility.recommendedMethod.name,
                enrollmentStatus = EnrollmentStatus.PENDING.name,
                deviceLockStatus = DeviceLockStatus.UNLOCKED.name,
                dcaProvider = provider,
                lastOnlineEpochMs = now,
                uninstallProtected = false,
                agreementSigned = false,
                agreementVersion = FinanceRepository.AGREEMENT_VERSION,
                agreementSignedEpochMs = 0L,
                gpsConsentGranted = false,
                gpsSharingActive = false,
                portalAccessEnabled = true,
                archived = false
            )

            val res = repository.createCustomerWithAuthAndContract(
                context = context,
                record = record,
                loginPassword = password
            )
            _isBusy.value = false
            res.onSuccess { created ->
                _createdCustomerCredentials.value = created
                _actionBanner.value = "Customer account ${created.customerCode} created! Admin session kept active."
            }.onFailure { err ->
                _actionBanner.value = "Account creation failed: ${err.localizedMessage ?: "Please check details and try again."}"
            }
        }
    }

    fun sendCustomerOtp(rawPhone: String) {
        val normalized = InstallmentCalculator.normalizePakistanE164Phone(rawPhone)
        if (!InstallmentCalculator.isValidPakistanMobile(normalized)) {
            _customerOtpState.value = CustomerCreationOtpState.Error("Enter a valid Pakistani mobile (+92 3XX XXXXXXX).")
            return
        }
        viewModelScope.launch {
            _customerOtpState.value = CustomerCreationOtpState.Sending
            when (val res = repository.dispatchTier1OtpWithFallback(
                rawPhone = normalized,
                shopName = businessContactState.value.shopName,
                timeoutMs = 10_000L
            )) {
                is OtpDispatchResult.GatewaySent -> {
                    _customerOtpState.value = CustomerCreationOtpState.CodeSent(
                        phoneE164 = res.phoneE164,
                        otpCode = res.otpCode,
                        messageText = res.messageText
                    )
                    _actionBanner.value = "OTP sent to ${res.phoneE164} via Central SMS Gateway."
                }
                is OtpDispatchResult.FallbackRequired -> {
                    _customerOtpState.value = CustomerCreationOtpState.FallbackReady(
                        phoneE164 = res.phoneE164,
                        otpCode = res.otpCode,
                        messageText = res.messageText,
                        reason = res.reason
                    )
                    _actionBanner.value = "Use Send via My SIM, WhatsApp, or share 6-digit PIN ${res.otpCode}."
                }
            }
        }
    }

    fun verifyOtpAndCreateCustomerAccount(
        context: Context,
        fullName: String,
        phone: String,
        otpCode: String,
        email: String,
        password: String,
        mobileBrandModel: String,
        imei: String,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        cnicNumber: String = "",
        guarantorName: String = "",
        guarantorPhone: String = "",
        gracePeriodDays: Long = 3L,
        purchaseCostPkr: Long = 0L,
        photoUri: Uri? = null,
        cnicFrontUri: Uri? = null,
        cnicBackUri: Uri? = null,
        signatureBitmap: Bitmap? = null,
        saleDateEpochMs: Long = System.currentTimeMillis(),
        firstDueEpochMs: Long? = null,
        finalDueEpochMs: Long? = null,
        signatureCaptureType: SignatureCaptureType = SignatureCaptureType.SIGNATURE,
        guarantorPhotoUri: Uri? = null,
        precompressedDocs: Map<CustomerDocType, String> = emptyMap()
    ) {
        viewModelScope.launch {
            val cleanName = fullName.trim()
            val phoneE164 = InstallmentCalculator.normalizePakistanE164Phone(phone)
            val cleanOtp = otpCode.filter(Char::isDigit).take(6)
            val cleanEmail = email.trim().lowercase(java.util.Locale.ROOT)
            val cleanImei = imei.trim()
            val cleanDevice = mobileBrandModel.trim()
            val cleanCnic = cnicNumber.trim()
            val packedGuarantor = InstallmentCalculator.formatGuarantorContact(guarantorName, guarantorPhone)
            val safeGraceDays = gracePeriodDays.coerceIn(0L, 30L)

            if (cleanName.isBlank()) {
                _actionBanner.value = "Please enter customer full name."
                return@launch
            }
            if (!InstallmentCalculator.isValidPakistanMobile(phoneE164)) {
                _actionBanner.value = "Enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
                return@launch
            }
            val otpSnapshot = _customerOtpState.value
            if (cleanOtp.length != 6) {
                _actionBanner.value = "Enter the 6-digit OTP / Portal PIN code first."
                return@launch
            }
            if (otpSnapshot is CustomerCreationOtpState.CodeSent && cleanOtp != otpSnapshot.otpCode) {
                _actionBanner.value = "OTP code does not match the sent verification code."
                return@launch
            }
            if (cleanEmail.isNotBlank() && (!cleanEmail.contains("@") || password.length < 6)) {
                _actionBanner.value = "Provide a valid login email & 6+ character password (or leave email blank for Phone + PIN login)."
                return@launch
            }
            if (cleanDevice.isBlank()) {
                _actionBanner.value = "Please enter mobile brand and model."
                return@launch
            }
            if (cleanImei.length < 14) {
                _actionBanner.value = "Please enter a valid 15-digit IMEI number."
                return@launch
            }
            if (totalPricePkr <= 0L) {
                _actionBanner.value = "Total price must be greater than Rs. 0."
                return@launch
            }
            if (downPaymentPkr < 0L || downPaymentPkr > totalPricePkr) {
                _actionBanner.value = "Down payment cannot exceed total price."
                return@launch
            }

            val existingCustomers = (customersState.value as? UiState.Success)?.data.orEmpty()
            if (existingCustomers.any { !it.archived && it.imei1 == cleanImei }) {
                _actionBanner.value = "An active customer account already uses IMEI $cleanImei."
                return@launch
            }

            _isBusy.value = true
            val docs = mutableMapOf<CustomerDocType, String>()
            suspend fun resolveDoc(uri: Uri?, type: CustomerDocType) {
                val pre = precompressedDocs[type]
                if (!pre.isNullOrBlank()) {
                    docs[type] = pre
                } else if (uri != null) {
                    repository.compressImageUriToBase64(context, uri)?.let { docs[type] = it }
                }
            }
            resolveDoc(photoUri, CustomerDocType.CUSTOMER_PHOTO)
            resolveDoc(cnicFrontUri, CustomerDocType.CNIC_FRONT)
            resolveDoc(cnicBackUri, CustomerDocType.CNIC_BACK)
            resolveDoc(guarantorPhotoUri, CustomerDocType.GUARANTOR_PHOTO)
            val preSig = precompressedDocs[CustomerDocType.CUSTOMER_SIGNATURE]
            if (!preSig.isNullOrBlank()) {
                docs[CustomerDocType.CUSTOMER_SIGNATURE] = preSig
            } else if (signatureBitmap != null) {
                ImageCompressor.compressBitmapToBase64(signatureBitmap).getOrNull()?.let {
                    docs[CustomerDocType.CUSTOMER_SIGNATURE] = it
                }
            }

            val effectiveSaleMs = if (saleDateEpochMs > 0L) saleDateEpochMs else System.currentTimeMillis()
            val calc = if (firstDueEpochMs != null && firstDueEpochMs > 0L) {
                val startDate = InstallmentCalculator.epochMsToLocalDate(firstDueEpochMs)
                val dueTime = InstallmentCalculator.epochMsToLocalTime(firstDueEpochMs)
                val endDate = finalDueEpochMs?.takeIf { it > 0L }?.let { InstallmentCalculator.epochMsToLocalDate(it) }
                InstallmentCalculator.calculatePlanWithExplicitDates(
                    totalPricePkr = totalPricePkr,
                    downPaymentPkr = downPaymentPkr,
                    durationMonths = durationMonths.coerceAtLeast(1),
                    firstStartDate = startDate,
                    finalEndDate = endDate,
                    dueTime = dueTime
                )
            } else {
                val fallbackDueDay = Calendar.getInstance().apply { timeInMillis = effectiveSaleMs }
                    .get(Calendar.DAY_OF_MONTH).coerceIn(1, 28)
                InstallmentCalculator.calculatePlan(
                    totalPricePkr = totalPricePkr,
                    downPaymentPkr = downPaymentPkr,
                    durationMonths = durationMonths.coerceAtLeast(1),
                    dueDayOfMonth = fallbackDueDay,
                    saleDateEpochMs = effectiveSaleMs
                )
            }
            val dueDayOfMonth = InstallmentCalculator.epochMsToLocalDate(calc.nextPaymentDateEpochMs)
                .dayOfMonth.coerceIn(1, 28)

            val parts = cleanDevice.split(Regex("\\s+"), limit = 2)
            val brand = if (parts.size > 1) parts[0] else "Mobile"
            val model = if (parts.size > 1) parts[1] else cleanDevice

            val compatibility = DeviceCompatibilityChecker.evaluate(brand, model, 14)
            val code = "SMF-${Calendar.getInstance().get(Calendar.YEAR)}-${(1000..9999).random()}"
            val provider = dcaConfigState.value?.selectedProvider ?: DcaProviderType.ANDROID_DPC_LOCAL.name
            val agreementVer = if (signatureCaptureType == SignatureCaptureType.THUMBPRINT) {
                "v2.0-THUMBPRINT"
            } else {
                "v2.0-SIGNATURE"
            }

            val record = CustomerRecord(
                customerCode = code,
                fullName = cleanName,
                fatherName = "-",
                primaryPhone = phoneE164,
                secondaryPhone = null,
                cnicNumber = cleanCnic.ifBlank { "VERIFIED-KYC" },
                address = "Registered in Store",
                emergencyContact = packedGuarantor,
                customerEmail = cleanEmail,
                customerUid = "",
                phoneVerified = true,
                mobileBrand = brand,
                mobileModel = model,
                imei1 = cleanImei,
                imei2 = null,
                serialNumber = cleanImei.takeLast(8),
                deviceConditionType = DeviceConditionType.NEW.name,
                conditionNotes = null,
                purchaseCostPkr = purchaseCostPkr.coerceAtLeast(0L),
                totalPricePkr = calc.totalPricePkr,
                downPaymentPkr = calc.downPaymentPkr,
                remainingBalancePkr = calc.financedPrincipalPkr,
                totalPaidPkr = calc.downPaymentPkr,
                monthlyInstallmentPkr = calc.monthlyInstallmentPkr,
                totalInstallments = calc.totalInstallments,
                paidInstallments = 0L,
                dueDayOfMonth = dueDayOfMonth.toLong(),
                gracePeriodDays = safeGraceDays,
                overdueAmountPkr = 0L,
                saleDateEpochMs = effectiveSaleMs,
                nextPaymentDateEpochMs = calc.nextPaymentDateEpochMs,
                finalPaymentDateEpochMs = calc.finalPaymentDateEpochMs,
                financingStatus = if (calc.financedPrincipalPkr == 0L) FinancingStatus.COMPLETED.name else FinancingStatus.ACTIVE.name,
                compatibilityTier = compatibility.tier.name,
                enrollmentMethod = compatibility.recommendedMethod.name,
                enrollmentStatus = EnrollmentStatus.PENDING.name,
                deviceLockStatus = DeviceLockStatus.UNLOCKED.name,
                isLocked = false,
                dcaProvider = provider,
                lastOnlineEpochMs = System.currentTimeMillis(),
                uninstallProtected = false,
                agreementSigned = docs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE),
                agreementVersion = agreementVer,
                agreementSignedEpochMs = if (docs.containsKey(CustomerDocType.CUSTOMER_SIGNATURE)) System.currentTimeMillis() else 0L,
                gpsConsentGranted = false,
                gpsSharingActive = false,
                portalAccessEnabled = true,
                archived = false
            )

            val res = repository.createVerifiedCustomerAccount(
                context = context,
                record = record,
                loginPassword = password,
                portalPin = cleanOtp,
                compressedDocs = docs
            )
            _isBusy.value = false
            res.onSuccess { created ->
                _createdCustomerCredentials.value = created
                _actionBanner.value = "Verified customer ${created.customerCode} created! Portal PIN: ${created.portalPin}"
            }.onFailure { err ->
                _actionBanner.value = "Account creation failed: ${err.localizedMessage ?: "Please check details and try again."}"
            }
        }
    }

    fun recordPayment(
        customer: CustomerRecord,
        amountPkr: Long,
        method: PaymentMethod,
        reference: String,
        notes: String,
        verifyImmediately: Boolean,
        lateFeePkr: Long = 0L,
        isPartialPayment: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val now = System.currentTimeMillis()
            val receiptNo = "RCPT-${now.toString().takeLast(7)}"
            val res = repository.recordInstallmentPayment(
                customer = customer,
                amountPkr = amountPkr,
                method = method,
                referenceNumber = reference,
                notes = notes,
                verifyImmediately = verifyImmediately,
                receiptNoOverride = receiptNo,
                lateFeePkr = lateFeePkr,
                isPartialPayment = isPartialPayment
            )
            _isBusy.value = false
            res.onSuccess {
                if (verifyImmediately) {
                    val projected = InstallmentCalculator.applyVerifiedPaymentMath(
                        totalPricePkr = customer.totalPricePkr,
                        downPaymentPkr = customer.downPaymentPkr,
                        currentTotalPaidPkr = customer.totalPaidPkr,
                        currentRemainingBalancePkr = customer.remainingBalancePkr,
                        currentPaidInstallments = customer.paidInstallments,
                        totalInstallments = customer.totalInstallments,
                        dueDayOfMonth = customer.dueDayOfMonth,
                        currentNextPaymentDateEpochMs = customer.nextPaymentDateEpochMs,
                        paymentAmountPkr = amountPkr,
                        nowEpochMs = now,
                        isPartialPayment = isPartialPayment
                    )
                    _latestPaymentReceipt.value = PaymentReceiptSummary(
                        shopName = businessContactState.value.shopName.ifBlank { "Smart Mobile Finance" },
                        customerName = customer.fullName,
                        customerPhone = customer.primaryPhone,
                        mobileDevice = "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                        paidAmountPkr = amountPkr,
                        remainingBalancePkr = (projected["remainingBalancePkr"] as? Long)
                            ?: (customer.remainingBalancePkr - amountPkr).coerceAtLeast(0L),
                        nextDueEpochMs = (projected["nextPaymentDateEpochMs"] as? Long)
                            ?: customer.nextPaymentDateEpochMs,
                        receiptNumber = receiptNo,
                        methodLabel = method.label,
                        paidAtEpochMs = now
                    )
                    _actionBanner.value = "Payment of ${InstallmentCalculator.formatPkr(amountPkr)} verified and balances updated."
                } else {
                    _actionBanner.value = "Payment recorded as Pending Verification."
                }
            }.onFailure { err ->
                _actionBanner.value = "Payment failed: ${err.localizedMessage}"
            }
        }
    }

    fun recordKhataPayment(
        context: Context,
        customer: CustomerRecord,
        amountPkr: Long,
        paidAtEpochMs: Long,
        method: PaymentMethod,
        reference: String,
        notes: String,
        verifyImmediately: Boolean,
        lateFeePkr: Long = 0L,
        isPartialPayment: Boolean = false,
        receiptProofUri: Uri? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val effectiveTime = paidAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            val receiptNo = "RCPT-${System.currentTimeMillis().toString().takeLast(7)}"
            val proofBase64 = receiptProofUri?.let { uri ->
                runCatching { repository.compressImageUriToBase64(context, uri) }.getOrNull()
            }
            val res = repository.recordInstallmentPayment(
                customer = customer,
                amountPkr = amountPkr,
                method = method,
                referenceNumber = reference,
                notes = notes,
                verifyImmediately = verifyImmediately,
                receiptNoOverride = receiptNo,
                lateFeePkr = lateFeePkr,
                isPartialPayment = isPartialPayment,
                paidAtEpochMs = effectiveTime,
                receiptProofBase64 = proofBase64
            )
            _isBusy.value = false
            res.onSuccess {
                if (proofBase64 != null) {
                    loadCustomerDocuments(customer.id)
                }
                if (verifyImmediately) {
                    val projected = InstallmentCalculator.applyVerifiedPaymentMath(
                        totalPricePkr = customer.totalPricePkr,
                        downPaymentPkr = customer.downPaymentPkr,
                        currentTotalPaidPkr = customer.totalPaidPkr,
                        currentRemainingBalancePkr = customer.remainingBalancePkr,
                        currentPaidInstallments = customer.paidInstallments,
                        totalInstallments = customer.totalInstallments,
                        dueDayOfMonth = customer.dueDayOfMonth,
                        currentNextPaymentDateEpochMs = customer.nextPaymentDateEpochMs,
                        paymentAmountPkr = amountPkr,
                        nowEpochMs = effectiveTime,
                        isPartialPayment = isPartialPayment
                    )
                    _latestPaymentReceipt.value = PaymentReceiptSummary(
                        shopName = businessContactState.value.shopName.ifBlank { "Smart Mobile Finance" },
                        customerName = customer.fullName,
                        customerPhone = customer.primaryPhone,
                        mobileDevice = "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                        paidAmountPkr = amountPkr,
                        remainingBalancePkr = (projected["remainingBalancePkr"] as? Long)
                            ?: (customer.remainingBalancePkr - amountPkr).coerceAtLeast(0L),
                        nextDueEpochMs = (projected["nextPaymentDateEpochMs"] as? Long)
                            ?: customer.nextPaymentDateEpochMs,
                        receiptNumber = receiptNo,
                        methodLabel = method.label,
                        paidAtEpochMs = effectiveTime
                    )
                    _actionBanner.value = "Jama ${InstallmentCalculator.formatPkr(amountPkr)} saved to Khata."
                } else {
                    _actionBanner.value = "Jama entry saved as Pending Verification."
                }
            }.onFailure { err ->
                _actionBanner.value = "Jama failed: ${err.localizedMessage}"
            }
        }
    }

    fun addCustomerUdhaarCharge(
        customer: CustomerRecord,
        amountPkr: Long,
        chargeDateEpochMs: Long,
        reason: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addCustomerUdhaarCharge(
                customer = customer,
                amountPkr = amountPkr,
                chargeDateEpochMs = chargeDateEpochMs,
                reason = reason
            ).onSuccess {
                _actionBanner.value = "Udhaar ${InstallmentCalculator.formatPkr(amountPkr)} added to ${customer.fullName}'s Khata."
            }.onFailure { err ->
                _actionBanner.value = "Udhaar charge failed: ${err.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun verifyPayment(payment: PaymentRecord, customer: CustomerRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            val now = System.currentTimeMillis()
            repository.verifyPendingPayment(payment, customer)
                .onSuccess {
                    val projected = InstallmentCalculator.applyVerifiedPaymentMath(
                        totalPricePkr = customer.totalPricePkr,
                        downPaymentPkr = customer.downPaymentPkr,
                        currentTotalPaidPkr = customer.totalPaidPkr,
                        currentRemainingBalancePkr = customer.remainingBalancePkr,
                        currentPaidInstallments = customer.paidInstallments,
                        totalInstallments = customer.totalInstallments,
                        dueDayOfMonth = customer.dueDayOfMonth,
                        currentNextPaymentDateEpochMs = customer.nextPaymentDateEpochMs,
                        paymentAmountPkr = payment.amountPkr,
                        nowEpochMs = now,
                        isPartialPayment = payment.isPartialPayment
                    )
                    _latestPaymentReceipt.value = PaymentReceiptSummary(
                        shopName = businessContactState.value.shopName.ifBlank { "Smart Mobile Finance" },
                        customerName = customer.fullName,
                        customerPhone = customer.primaryPhone,
                        mobileDevice = "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                        paidAmountPkr = payment.amountPkr,
                        remainingBalancePkr = (projected["remainingBalancePkr"] as? Long)
                            ?: (customer.remainingBalancePkr - payment.amountPkr).coerceAtLeast(0L),
                        nextDueEpochMs = (projected["nextPaymentDateEpochMs"] as? Long)
                            ?: customer.nextPaymentDateEpochMs,
                        receiptNumber = payment.receiptNumber,
                        methodLabel = payment.resolvedMethod().label,
                        paidAtEpochMs = payment.paidAtEpochMs.takeIf { it > 0L } ?: now
                    )
                    _actionBanner.value = "Payment ${payment.receiptNumber} verified."
                }
                .onFailure { _actionBanner.value = "Verification error: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun correctPayment(payment: PaymentRecord, customer: CustomerRecord, correctedAmount: Long, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.correctPaymentEntry(payment, customer, correctedAmount, reason)
                .onSuccess { _actionBanner.value = "Payment corrected with immutable audit record." }
                .onFailure { _actionBanner.value = "Correction failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun updateCustomer(
        customerId: String,
        fullName: String,
        primaryPhone: String,
        secondaryPhone: String?,
        address: String,
        customerEmail: String,
        archived: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val normalizedPrimary = if (InstallmentCalculator.isValidPakistanMobile(primaryPhone)) {
                InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
            } else {
                primaryPhone.trim()
            }
            val normalizedSecondary = secondaryPhone?.trim()?.takeIf { it.isNotEmpty() }?.let { rawSec ->
                if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                    InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                } else {
                    rawSec
                }
            }
            repository.updateCustomerProfile(customerId, fullName, normalizedPrimary, normalizedSecondary, address, customerEmail, archived)
                .onSuccess { _actionBanner.value = if (archived) "Customer deactivated (financial & audit records preserved)." else "Customer profile active and updated." }
                .onFailure { _actionBanner.value = "Update failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun updateCustomerDevice(
        customer: CustomerRecord,
        mobileBrand: String,
        mobileModel: String,
        androidVersion: Int,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?
    ) {
        viewModelScope.launch {
            val cleanImei = imei1.trim()
            val existingCustomers = (customersState.value as? UiState.Success)?.data.orEmpty()
            if (existingCustomers.any { it.id != customer.id && !it.archived && it.imei1 == cleanImei }) {
                _actionBanner.value = "Another active customer already has IMEI $cleanImei."
                return@launch
            }
            _isBusy.value = true
            val compatibility = DeviceCompatibilityChecker.evaluate(mobileBrand, mobileModel, androidVersion)
            repository.updateCustomerDeviceAndImei(
                customerId = customer.id,
                mobileBrand = mobileBrand,
                mobileModel = mobileModel,
                imei1 = cleanImei,
                imei2 = imei2,
                serialNumber = serialNumber,
                conditionType = conditionType,
                conditionNotes = conditionNotes,
                compatibilityTier = compatibility.tier,
                enrollmentMethod = compatibility.recommendedMethod
            ).onSuccess {
                _actionBanner.value = "Device & IMEI updated (${compatibility.tier.label})."
            }.onFailure {
                _actionBanner.value = "Device update failed: ${it.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun updateCustomerInstallmentPlan(
        customerId: String,
        totalInstallments: Long,
        overrideMonthlyPkr: Long?,
        dueDayOfMonth: Long,
        gracePeriodDays: Long,
        nextPaymentDateEpochMs: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateCustomerInstallmentPlan(
                customerId = customerId,
                requestedTotalInstallments = totalInstallments,
                overrideMonthlyInstallmentPkr = overrideMonthlyPkr,
                dueDayOfMonth = dueDayOfMonth,
                gracePeriodDays = gracePeriodDays,
                newNextPaymentDateEpochMs = nextPaymentDateEpochMs
            ).onSuccess {
                _actionBanner.value = "Installment plan rescheduled with audit log."
            }.onFailure {
                _actionBanner.value = "Plan update failed: ${it.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun manageCustomerLoginAccount(
        customerId: String,
        newEmail: String,
        resetBoundUid: Boolean,
        portalAccessEnabled: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.manageCustomerLoginAccount(
                customerId = customerId,
                newEmail = newEmail,
                resetBoundUid = resetBoundUid,
                portalAccessEnabled = portalAccessEnabled
            ).onSuccess {
                _actionBanner.value = buildString {
                    append("Login account updated")
                    if (resetBoundUid) append(" • Google UID unlinked")
                    if (!portalAccessEnabled) append(" • Portal suspended")
                }
            }.onFailure {
                _actionBanner.value = "Login update failed: ${it.localizedMessage}"
            }
            _isBusy.value = false
        }
    }

    fun sendReminder(customer: CustomerRecord) {
        viewModelScope.launch {
            repository.sendPaymentReminderNotification(customer)
                .onSuccess { _actionBanner.value = "Payment reminder sent to ${customer.fullName}." }
                .onFailure { _actionBanner.value = "Reminder failed: ${it.localizedMessage}" }
        }
    }

    fun markQrGenerated(customer: CustomerRecord) {
        viewModelScope.launch {
            val provider = DcaProviderType.fromRaw(customer.dcaProvider)
            repository.updateDeviceControlState(
                customer = customer,
                newLockStatus = DeviceLockStatus.fromRaw(customer.deviceLockStatus),
                newEnrollmentStatus = EnrollmentStatus.QR_GENERATED,
                uninstallProtected = customer.uninstallProtected,
                actionName = "QR_GENERATED",
                provider = provider,
                logStatus = "SUCCESS",
                details = "Android Enterprise QR Provisioning payload generated for IMEI ${customer.imei1}."
            ).onSuccess {
                _actionBanner.value = "Enrollment QR marked ready for ${customer.customerCode}."
            }
        }
    }

    fun executeRemoteEnroll(customer: CustomerRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            val provider = DcaProviderType.fromRaw(dcaConfigState.value?.selectedProvider ?: customer.dcaProvider)
            val baseUrl = dcaConfigState.value?.baseUrl
            if (provider == DcaProviderType.ANDROID_DPC_LOCAL) {
                repository.updateDeviceControlState(
                    customer = customer,
                    newLockStatus = DeviceLockStatus.UNLOCKED,
                    newEnrollmentStatus = EnrollmentStatus.ENROLLED,
                    uninstallProtected = true,
                    actionName = "DEVICE_ENROLLED",
                    provider = provider,
                    logStatus = "SUCCESS",
                    details = "Enrolled under Android Enterprise Local DPC; uninstall protection policy enabled."
                ).onSuccess {
                    _actionBanner.value = "Device ${customer.imei1} enrolled with Android Enterprise DPC."
                }
            } else {
                when (val apiRes = dcaGateway.dispatchEnroll(
                    baseUrl,
                    DcaEnrollRequest(
                        imei1 = customer.imei1,
                        imei2 = customer.imei2,
                        serialNumber = customer.serialNumber,
                        customerCode = customer.customerCode,
                        brand = customer.mobileBrand,
                        model = customer.mobileModel,
                        provider = provider.name
                    )
                )) {
                    is DcaRemoteResult.Success -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.UNLOCKED,
                            newEnrollmentStatus = EnrollmentStatus.ENROLLED,
                            uninstallProtected = true,
                            actionName = "DEVICE_ENROLLED",
                            provider = provider,
                            logStatus = "SUCCESS",
                            details = apiRes.message,
                            externalDeviceId = apiRes.externalDeviceId
                        )
                        _actionBanner.value = "Enrolled via ${provider.label}: ${apiRes.message}"
                    }
                    is DcaRemoteResult.NotConfigured -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.fromRaw(customer.deviceLockStatus),
                            newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                            uninstallProtected = customer.uninstallProtected,
                            actionName = "DEVICE_ENROLLED",
                            provider = provider,
                            logStatus = "FAILED",
                            details = apiRes.reason
                        )
                        _actionBanner.value = apiRes.reason
                    }
                    is DcaRemoteResult.Failure -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.fromRaw(customer.deviceLockStatus),
                            newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                            uninstallProtected = customer.uninstallProtected,
                            actionName = "DEVICE_ENROLLED",
                            provider = provider,
                            logStatus = "FAILED",
                            details = apiRes.errorMessage
                        )
                        _actionBanner.value = "DCA API error: ${apiRes.errorMessage}"
                    }
                }
            }
            _isBusy.value = false
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun executeRemoteLock(context: Context, customer: CustomerRecord, reason: String) {
        viewModelScope.launch {
            if (customer.remainingBalancePkr <= 0L ||
                customer.financingStatus == FinancingStatus.COMPLETED.name ||
                customer.deviceLockStatus == DeviceLockStatus.RELEASED.name
            ) {
                _actionBanner.value = "Account completed/released (${InstallmentCalculator.formatPkr(0L)} remaining) — device cannot be locked."
                return@launch
            }
            val alreadyLocked = customer.deviceLockStatus == DeviceLockStatus.LOCKED.name || customer.isLocked
            val profile = shopkeeperProfileState.value
            if (!alreadyLocked && profile != null && !profile.canLockNewDevice()) {
                val supportPhone = qrProvisioningConfigState.value.supportPhone.ifBlank {
                    InstallmentCalculator.formatPakistanPhoneDisplay(businessContactState.value.ownerPhone)
                }
                val promptTitle = if (profile.isMonthlyMode) {
                    "Monthly Plan Expired"
                } else {
                    "Device Lock Tokens Depleted"
                }
                val expiryDisplay = profile.formattedMonthlyExpiry().ifBlank { "Expired" }
                val promptMsg = if (profile.isMonthlyMode) {
                    "Your monthly plan ($expiryDisplay) has expired. Top up your Shopkeeper subscription to lock new customer devices."
                } else {
                    "You have 0 device lock tokens remaining. Top up your Shopkeeper token balance to lock new customer devices."
                }
                _topUpPromptState.value = ShopkeeperTopUpPrompt(
                    title = promptTitle,
                    message = promptMsg,
                    supportPhone = supportPhone,
                    billingMode = profile.billingMode,
                    remainingTokens = profile.tokens,
                    monthlyExpiryLabel = profile.formattedMonthlyExpiry()
                )
                return@launch
            }

            _isBusy.value = true
            val provider = DcaProviderType.fromRaw(dcaConfigState.value?.selectedProvider ?: customer.dcaProvider)
            val baseUrl = dcaConfigState.value?.baseUrl
            val lockNotice = "Smart Mobile Finance: Installment overdue (${customer.customerCode}). Contact shop to unlock."

            if (provider == DcaProviderType.ANDROID_DPC_LOCAL) {
                repository.updateDeviceControlState(
                    customer = customer,
                    newLockStatus = DeviceLockStatus.LOCKED,
                    newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                    uninstallProtected = customer.uninstallProtected,
                    actionName = "LOCK_COMMAND",
                    provider = provider,
                    logStatus = "DISPATCHED",
                    details = "$reason — Lock command synced to customer device (${customer.imei1}) for Android Enterprise DPC enforcement."
                ).onSuccess {
                    if (!alreadyLocked && profile != null && !profile.isMonthlyMode) {
                        repository.consumeShopkeeperTokenOnDeviceLock(profile)
                        refreshShopkeeperProfile()
                    }
                    _actionBanner.value = "Remote lock command synced to ${customer.customerCode}."
                }.onFailure { err ->
                    _actionBanner.value = "Failed to sync lock command: ${err.localizedMessage}"
                }
            } else {
                when (val apiRes = dcaGateway.dispatchLock(
                    baseUrl,
                    customer.imei1,
                    DcaCommandRequest(customer.imei1, customer.customerCode, reason, lockNotice)
                )) {
                    is DcaRemoteResult.Success -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.LOCKED,
                            newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                            uninstallProtected = true,
                            actionName = "LOCK_COMMAND",
                            provider = provider,
                            logStatus = "SUCCESS",
                            details = apiRes.message
                        )
                        if (!alreadyLocked && profile != null && !profile.isMonthlyMode) {
                            repository.consumeShopkeeperTokenOnDeviceLock(profile)
                            refreshShopkeeperProfile()
                        }
                        _actionBanner.value = "Remote lock applied via ${provider.label}."
                    }
                    is DcaRemoteResult.NotConfigured -> {
                        _actionBanner.value = apiRes.reason
                    }
                    is DcaRemoteResult.Failure -> {
                        _actionBanner.value = "Remote lock failed: ${apiRes.errorMessage}"
                    }
                }
            }
            _isBusy.value = false
        }
    }

    fun executeRemoteUnlock(customer: CustomerRecord, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val provider = DcaProviderType.fromRaw(dcaConfigState.value?.selectedProvider ?: customer.dcaProvider)
            val baseUrl = dcaConfigState.value?.baseUrl
            if (provider == DcaProviderType.ANDROID_DPC_LOCAL) {
                repository.updateDeviceControlState(
                    customer = customer,
                    newLockStatus = DeviceLockStatus.UNLOCKED,
                    newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                    uninstallProtected = customer.uninstallProtected,
                    actionName = "UNLOCK_COMMAND",
                    provider = provider,
                    logStatus = "SUCCESS",
                    details = "Remote unlock authorized after payment verification ($reason)."
                ).onSuccess {
                    _actionBanner.value = "Device ${customer.customerCode} unlocked."
                }
            } else {
                when (val apiRes = dcaGateway.dispatchUnlock(
                    baseUrl,
                    customer.imei1,
                    DcaCommandRequest(customer.imei1, customer.customerCode, reason)
                )) {
                    is DcaRemoteResult.Success -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.UNLOCKED,
                            newEnrollmentStatus = EnrollmentStatus.fromRaw(customer.enrollmentStatus),
                            uninstallProtected = customer.uninstallProtected,
                            actionName = "UNLOCK_COMMAND",
                            provider = provider,
                            logStatus = "SUCCESS",
                            details = apiRes.message
                        )
                        _actionBanner.value = "Unlocked via ${provider.label}."
                    }
                    is DcaRemoteResult.NotConfigured -> _actionBanner.value = apiRes.reason
                    is DcaRemoteResult.Failure -> _actionBanner.value = "Unlock failed: ${apiRes.errorMessage}"
                }
            }
            _isBusy.value = false
        }
    }

    fun executeReleaseDevice(context: Context, customer: CustomerRecord) {
        viewModelScope.launch {
            if (customer.remainingBalancePkr > 0L) {
                _actionBanner.value = "Cannot release device while remaining balance is ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}."
                return@launch
            }
            _isBusy.value = true
            val provider = DcaProviderType.fromRaw(dcaConfigState.value?.selectedProvider ?: customer.dcaProvider)
            val baseUrl = dcaConfigState.value?.baseUrl

            if (provider == DcaProviderType.ANDROID_DPC_LOCAL) {
                repository.updateDeviceControlState(
                    customer = customer,
                    newLockStatus = DeviceLockStatus.RELEASED,
                    newEnrollmentStatus = EnrollmentStatus.RELEASED,
                    uninstallProtected = false,
                    actionName = "RELEASE_COMMAND",
                    provider = provider,
                    logStatus = "DISPATCHED",
                    details = "Financing completed. Clean DPC release command synced to customer device (${customer.imei1})."
                ).onSuccess {
                    ImageCompressor.clearTempCameraPhotos(context.applicationContext)
                    _actionBanner.value = "Device released permanently (${customer.customerCode}) & customer photos deleted to free storage."
                }.onFailure { err ->
                    _actionBanner.value = "Release failed: ${err.localizedMessage}"
                }
            } else {
                when (val apiRes = dcaGateway.dispatchRelease(
                    baseUrl,
                    customer.imei1,
                    DcaCommandRequest(customer.imei1, customer.customerCode, "All installments completed")
                )) {
                    is DcaRemoteResult.Success -> {
                        repository.updateDeviceControlState(
                            customer = customer,
                            newLockStatus = DeviceLockStatus.RELEASED,
                            newEnrollmentStatus = EnrollmentStatus.RELEASED,
                            uninstallProtected = false,
                            actionName = "RELEASE_COMMAND",
                            provider = provider,
                            logStatus = "SUCCESS",
                            details = apiRes.message
                        )
                        ImageCompressor.clearTempCameraPhotos(context.applicationContext)
                        _actionBanner.value = "Device released via ${provider.label} & customer photos deleted to free storage."
                    }
                    is DcaRemoteResult.NotConfigured -> _actionBanner.value = apiRes.reason
                    is DcaRemoteResult.Failure -> _actionBanner.value = "Release failed: ${apiRes.errorMessage}"
                }
            }
            _isBusy.value = false
        }
    }

    fun saveProviderConfig(
        provider: DcaProviderType,
        baseUrl: String,
        webhookUrl: String,
        graceDays: Long,
        autoLockDays: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveDcaConfig(provider, baseUrl, webhookUrl, graceDays, autoLockDays)
                .onSuccess { _actionBanner.value = "DCA configuration saved for ${provider.label}." }
                .onFailure { _actionBanner.value = "Save failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun markAllNotificationsRead() {
        val currentList = (notificationsState.value as? UiState.Success)?.data ?: return
        val unreadIds = currentList.filter { !it.readStatus }.map { it.id }.filter { it.isNotBlank() }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.markAllAdminNotificationsRead(unreadIds)
                .onSuccess { count -> _actionBanner.value = "Marked $count notifications as read." }
                .onFailure { _actionBanner.value = "Could not mark all read: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun sendCustomCustomerNotice(customer: CustomerRecord, title: String, message: String, category: String = "ADMIN_NOTICE") {
        viewModelScope.launch {
            _isBusy.value = true
            repository.sendCustomNotificationToCustomer(customer, title, message, category)
                .onSuccess { _actionBanner.value = "Notification sent to ${customer.fullName}." }
                .onFailure { _actionBanner.value = "Could not send notice: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun resolveDisputeNotification(
        notification: AppNotification,
        decisionLabel: String,
        resolutionNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.resolveCustomerDispute(notification, decisionLabel, resolutionNote)
                .onSuccess { _actionBanner.value = "Manual review saved and response sent to customer." }
                .onFailure { _actionBanner.value = "Could not complete review: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun saveBusinessContactInfo(context: Context, config: BusinessContactConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveBusinessContactConfig(config)
                .onSuccess {
                    DpcLocalPolicyStore(context.applicationContext).syncBusinessContact(config)
                    _actionBanner.value = "Contact Us & Official Payment Accounts updated."
                }
                .onFailure { _actionBanner.value = "Failed updating contact info: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun saveAdminMasterPin(context: Context, newPin: String) {
        viewModelScope.launch {
            val clean = newPin.trim()
            if (clean.length !in 4..12) {
                _actionBanner.value = "Master PIN must be 4 to 12 digits."
                return@launch
            }
            _isBusy.value = true
            val pinHash = MasterPinCrypto.hashPin(clean)
            repository.saveAdminMasterPinHash(pinHash)
                .onSuccess {
                    DpcLocalPolicyStore(context.applicationContext).setMasterPinHash(pinHash)
                    _actionBanner.value = "Shopkeeper Master Security PIN updated & synced securely."
                }
                .onFailure { _actionBanner.value = "Failed updating Master PIN: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun uploadCustomerKycDocument(
        context: Context,
        customer: CustomerRecord,
        docType: CustomerDocType,
        uri: Uri
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val base64 = repository.compressImageUriToBase64(context, uri)
            if (base64 == null) {
                _isBusy.value = false
                _actionBanner.value = "Could not compress ${docType.label} photo for upload. Try a smaller image."
                return@launch
            }
            repository.uploadCustomerKycDocument(customer, docType, base64)
                .onSuccess {
                    _actionBanner.value = "${docType.label} uploaded for ${customer.fullName}."
                }
                .onFailure { err ->
                    _actionBanner.value = "Upload failed: ${err.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun syncLocalBusinessAndAlerts(
        context: Context,
        customers: List<CustomerRecord>,
        contact: BusinessContactConfig
    ) {
        val policyStore = DpcLocalPolicyStore(context.applicationContext)
        if (_localShopLogoBase64.value == null) {
            _localShopLogoBase64.value = policyStore.readShopLogoBase64()
        }
        if (_localCollectors.value == null) {
            val cachedCollectors = policyStore.readCollectors()
            if (cachedCollectors.isNotEmpty()) _localCollectors.value = cachedCollectors
        }
        if (_localRecoveryMap.value.isEmpty()) {
            val cachedRecovery = policyStore.readAllRecoveryFollowUps()
            if (cachedRecovery.isNotEmpty()) _localRecoveryMap.value = cachedRecovery
        }
        policyStore.syncBusinessContact(contact)
        viewModelScope.launch {
            InstallmentCheckWorker.processAdminInstallmentAlerts(
                context = context.applicationContext,
                repository = repository,
                policyStore = policyStore,
                customers = customers
            )
        }
    }

    fun saveShopLogoFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val compressed = ImageCompressor.compressUriToBase64(
                context = context,
                uri = uri,
                maxLongestEdge = 320,
                initialQuality = 50,
                maxRawBytes = 40 * 1024
            ).getOrNull()
            if (compressed.isNullOrBlank()) {
                _actionBanner.value = "Could not process Shop Logo image. Please try another image."
            } else {
                DpcLocalPolicyStore(context.applicationContext).saveShopLogoBase64(compressed)
                _localShopLogoBase64.value = compressed
                _actionBanner.value = "Shop Logo updated and ready for Lock Screen & Customer Portal."
            }
            _isBusy.value = false
        }
    }

    fun clearShopLogo(context: Context) {
        DpcLocalPolicyStore(context.applicationContext).saveShopLogoBase64("")
        _localShopLogoBase64.value = ""
        _actionBanner.value = "Shop Logo removed."
    }

    fun saveCollectors(context: Context, collectors: List<String>) {
        viewModelScope.launch {
            val clean = collectors.map { it.trim().replace("|", " ") }
                .filter { it.isNotEmpty() }
                .distinct()
            DpcLocalPolicyStore(context.applicationContext).saveCollectors(clean)
            _localCollectors.value = clean
            repository.saveCollectorsList(clean)
                .onSuccess { _actionBanner.value = "Recovery collectors updated (${clean.size})." }
                .onFailure { _actionBanner.value = "Collectors saved locally (cloud sync pending)." }
        }
    }

    fun saveRecoveryFollowUp(
        context: Context,
        customer: CustomerRecord,
        assignedCollector: String,
        promiseDateEpochMs: Long,
        followUpNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val nowMs = System.currentTimeMillis()
            val localItem = RecoveryFollowUp(
                customerId = customer.id,
                assignedCollector = assignedCollector.trim(),
                promiseDateEpochMs = promiseDateEpochMs,
                followUpNote = followUpNote.trim(),
                updatedAtEpochMs = nowMs
            )
            DpcLocalPolicyStore(context.applicationContext).saveRecoveryFollowUp(localItem)
            _localRecoveryMap.value = _localRecoveryMap.value + (customer.id to localItem)
            repository.saveRecoveryFollowUp(
                customerId = customer.id,
                assignedCollector = assignedCollector,
                promiseDateEpochMs = promiseDateEpochMs,
                followUpNote = followUpNote,
                ownerUidOverride = customer.ownerUid
            ).onSuccess {
                _actionBanner.value = "Recovery follow-up saved for ${customer.fullName}."
            }.onFailure { err ->
                _actionBanner.value = "Follow-up saved locally (${err.localizedMessage ?: "offline"})."
            }
            _isBusy.value = false
        }
    }

    fun createStaffAccount(
        context: Context,
        displayName: String,
        email: String,
        password: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val shopName = businessContactState.value.shopName.ifBlank { "Smart Mobile Finance" }
            repository.createStaffSalesmanAccount(context, displayName, email, password, shopName)
                .onSuccess {
                    _actionBanner.value = "Staff/Salesman login created for $email."
                }
                .onFailure { err ->
                    _actionBanner.value = "Staff creation failed: ${err.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    fun revokeStaffAccount(targetAdmin: AdminUser) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.revokeStaffAdminAccount(targetAdmin)
                .onSuccess { _actionBanner.value = "Removed staff login (${targetAdmin.email})." }
                .onFailure { err -> _actionBanner.value = "Remove failed: ${err.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun saveShopReminderSettings(context: Context, settings: ShopReminderSettings) {
        DpcLocalPolicyStore(context.applicationContext).saveShopReminderSettings(settings)
        _actionBanner.value = "Shop installment reminder settings saved."
    }

    fun updateOwnAdminProfile(uid: String, displayName: String, email: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateOwnAdminProfile(uid, displayName, email)
                .onSuccess { _actionBanner.value = "Shopkeeper profile updated." }
                .onFailure { _actionBanner.value = "Profile update failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun refreshStorageStats(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>) {
        val tempCache = ReportExporter.calculateTempCacheBytes(context)
        val docCount = customers.sumOf {
            (if (it.hasPhoto == true) 1 else 0) +
                (if (it.hasCnicFront == true) 1 else 0) +
                (if (it.hasCnicBack == true) 1 else 0) +
                (if (it.hasGuarantorPhoto == true) 1 else 0)
        }
        val estimatedDocBytes = docCount * 55_000L
        _storageStats.value = StorageHealthStats(
            tempCacheBytes = tempCache,
            protectedDocBytes = estimatedDocBytes,
            protectedDocCount = docCount,
            customerRecordCount = customers.size,
            paymentRecordCount = payments.size
        )
    }

    fun cleanTempCacheOnly(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>) {
        val freed = ReportExporter.clearTemporaryCache(context)
        refreshStorageStats(context, customers, payments)
        _actionBanner.value = "Cleaned ${freed / 1024} KB temporary cache. Protected CNICs, photos, agreements & payment records untouched."
    }

    fun exportPdfReport(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>): File? {
        val result = ReportExporter.exportBusinessReportPdf(
            context = context,
            customers = customers,
            payments = payments,
            shopName = businessContactState.value.shopName
        )
        result.onFailure { _actionBanner.value = "PDF export failed: ${it.localizedMessage}" }
        return result.getOrNull()
    }

    fun exportExcelReport(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>): File? {
        val result = ReportExporter.exportBusinessReportExcelXml(context, customers, payments)
        result.onFailure { _actionBanner.value = "Excel export failed: ${it.localizedMessage}" }
        return result.getOrNull()
    }

    fun exportKhataCsv(
        context: Context,
        customers: List<CustomerRecord>,
        payments: List<PaymentRecord>,
        expenses: List<ExpenseRecord>
    ): File? {
        val result = ReportExporter.exportBusinessKhataCsv(context, customers, payments, expenses)
        result.onFailure { _actionBanner.value = "Khata CSV export failed: ${it.localizedMessage}" }
        return result.getOrNull()
    }

    fun clearTamperAlert(customer: CustomerRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.clearCustomerTamperAlert(customer)
                .onSuccess { _actionBanner.value = "Security tamper alert cleared for ${customer.fullName}." }
                .onFailure { _actionBanner.value = "Could not clear tamper alert: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun addInventoryItem(
        brand: String,
        model: String,
        imei1: String,
        purchaseCostPkr: Long,
        sellingPricePkr: Long,
        conditionType: DeviceConditionType
    ) {
        viewModelScope.launch {
            if (brand.isBlank() || model.isBlank() || imei1.trim().length < 14) {
                _actionBanner.value = "Enter mobile brand, model, and valid 15-digit IMEI."
                return@launch
            }
            _isBusy.value = true
            repository.addInventoryItem(brand, model, imei1, purchaseCostPkr, sellingPricePkr, conditionType)
                .onSuccess { _actionBanner.value = "$brand $model added to shop inventory." }
                .onFailure { _actionBanner.value = "Failed to add stock: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun markInventorySold(item: InventoryItem) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.markInventoryItemSold(item.id)
                .onSuccess { _actionBanner.value = "${item.brand} ${item.model} marked as Sold." }
                .onFailure { _actionBanner.value = "Update failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun deleteInventoryItem(item: InventoryItem) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteInventoryItem(item.id)
                .onSuccess { _actionBanner.value = "Inventory item removed." }
                .onFailure { _actionBanner.value = "Delete failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun addExpense(title: String, category: String, amountPkr: Long, notes: String) {
        viewModelScope.launch {
            if (title.isBlank() || amountPkr <= 0L) {
                _actionBanner.value = "Enter expense title and positive Rs. amount."
                return@launch
            }
            _isBusy.value = true
            repository.addExpenseRecord(title, category, amountPkr, notes)
                .onSuccess { _actionBanner.value = "Expense recorded (${InstallmentCalculator.formatPkr(amountPkr)})." }
                .onFailure { _actionBanner.value = "Failed recording expense: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun deleteExpense(expense: ExpenseRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteExpenseRecord(expense.id)
                .onSuccess { _actionBanner.value = "Expense deleted." }
                .onFailure { _actionBanner.value = "Delete failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    private fun <T> unwrapFlowError(error: Throwable, label: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("AdminVM", "Error observing $label", root)
        return UiState.Error(root.message ?: "Failed to load $label")
    }
}
