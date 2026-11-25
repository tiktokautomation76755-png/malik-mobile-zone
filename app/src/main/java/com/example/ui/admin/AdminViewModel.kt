package com.example.ui.admin

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminUser
import com.example.data.model.AppNotification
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
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.data.remote.DcaCommandRequest
import com.example.data.remote.DcaEnrollRequest
import com.example.data.remote.DcaExternalGateway
import com.example.data.remote.DcaRemoteResult
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceCompatibilityChecker
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.MasterPinCrypto
import com.example.export.ReportExporter
import com.example.export.StorageHealthStats
import com.example.worker.InstallmentCheckWorker
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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

class AdminViewModel(
    private val repository: FinanceRepository,
    private val dcaGateway: DcaExternalGateway = DcaExternalGateway()
) : ViewModel() {

    private val syncedOverdueIds = mutableSetOf<String>()

    val customersState: StateFlow<UiState<List<CustomerRecord>>> = repository.observeAllCustomers()
        .onEach { list -> syncOverdueCustomersIfNeeded(list) }
        .map<List<CustomerRecord>, UiState<List<CustomerRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "customers")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val paymentsState: StateFlow<UiState<List<PaymentRecord>>> = repository.observeAllPayments()
        .map<List<PaymentRecord>, UiState<List<PaymentRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "payments")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dcaLogsState: StateFlow<UiState<List<DcaLog>>> = repository.observeDcaLogs()
        .map<List<DcaLog>, UiState<List<DcaLog>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "DCA logs")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> = repository.observeAuditLogs()
        .map<List<AuditLog>, UiState<List<AuditLog>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapFlowError(e, "audit logs")) }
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
        .catch { e -> emit(unwrapFlowError(e, "admin accounts")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val businessContactState: StateFlow<BusinessContactConfig> = repository.observeBusinessContactConfig()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w("AdminVM", "Error observing businessContactConfig", e)
            emit(BusinessContactConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BusinessContactConfig())

    private val _selectedCustomerDocs = MutableStateFlow<List<CustomerDocument>>(emptyList())
    val selectedCustomerDocs: StateFlow<List<CustomerDocument>> = _selectedCustomerDocs.asStateFlow()

    private val _actionBanner = MutableStateFlow<String?>(null)
    val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _storageStats = MutableStateFlow<StorageHealthStats?>(null)
    val storageStats: StateFlow<StorageHealthStats?> = _storageStats.asStateFlow()

    fun clearBanner() {
        _actionBanner.value = null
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
            val now = System.currentTimeMillis()
            val calc = InstallmentCalculator.calculatePlan(
                totalPricePkr = totalPricePkr,
                downPaymentPkr = downPaymentPkr,
                durationMonths = durationMonths,
                dueDayOfMonth = dueDayOfMonth,
                saleDateEpochMs = now
            )
            val compatibility = DeviceCompatibilityChecker.evaluate(mobileBrand, mobileModel, androidVersion)
            val code = "SMF-${Calendar.getInstance().get(Calendar.YEAR)}-${(1000..9999).random()}"

            val docs = mutableMapOf<CustomerDocType, String>()
            suspend fun encodeDoc(uri: Uri?, type: CustomerDocType, label: String): Boolean {
                if (uri == null) return true
                val b64 = repository.compressImageUriToBase64(context, uri)
                if (b64 == null) {
                    _isBusy.value = false
                    _actionBanner.value = "Could not process $label image under Firestore 450 KB security limit. Choose a clearer smaller image."
                    return false
                }
                docs[type] = b64
                return true
            }
            if (!encodeDoc(photoUri, CustomerDocType.CUSTOMER_PHOTO, "Customer Photo")) return@launch
            if (!encodeDoc(cnicFrontUri, CustomerDocType.CNIC_FRONT, "CNIC Front")) return@launch
            if (!encodeDoc(cnicBackUri, CustomerDocType.CNIC_BACK, "CNIC Back")) return@launch

            val provider = dcaConfigState.value?.selectedProvider ?: DcaProviderType.ANDROID_DPC_LOCAL.name
            val record = CustomerRecord(
                customerCode = code,
                fullName = fullName,
                fatherName = fatherName,
                primaryPhone = primaryPhone,
                secondaryPhone = secondaryPhone,
                cnicNumber = cnicNumber,
                address = address,
                emergencyContact = emergencyContact,
                customerEmail = customerEmail,
                customerUid = "",
                mobileBrand = mobileBrand,
                mobileModel = mobileModel,
                imei1 = imei1,
                imei2 = imei2,
                serialNumber = serialNumber,
                deviceConditionType = conditionType.name,
                conditionNotes = conditionNotes,
                totalPricePkr = calc.totalPricePkr,
                downPaymentPkr = calc.downPaymentPkr,
                remainingBalancePkr = calc.financedPrincipalPkr,
                totalPaidPkr = calc.downPaymentPkr,
                monthlyInstallmentPkr = calc.monthlyInstallmentPkr,
                totalInstallments = calc.totalInstallments,
                paidInstallments = 0L,
                dueDayOfMonth = dueDayOfMonth.toLong(),
                gracePeriodDays = gracePeriodDays.toLong(),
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
                archived = false
            )

            val res = repository.registerCustomer(record, docs)
            _isBusy.value = false
            res.onSuccess { newId ->
                _actionBanner.value = "Customer $code registered successfully."
                onRegistered(newId)
            }.onFailure { err ->
                _actionBanner.value = "Registration failed: ${err.localizedMessage}"
            }
        }
    }

    fun recordPayment(
        customer: CustomerRecord,
        amountPkr: Long,
        method: PaymentMethod,
        reference: String,
        notes: String,
        verifyImmediately: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordInstallmentPayment(customer, amountPkr, method, reference, notes, verifyImmediately)
            _isBusy.value = false
            res.onSuccess {
                _actionBanner.value = if (verifyImmediately) {
                    "Payment of ${InstallmentCalculator.formatPkr(amountPkr)} verified and balances updated."
                } else {
                    "Payment recorded as Pending Verification."
                }
            }.onFailure { err ->
                _actionBanner.value = "Payment failed: ${err.localizedMessage}"
            }
        }
    }

    fun verifyPayment(payment: PaymentRecord, customer: CustomerRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.verifyPendingPayment(payment, customer)
                .onSuccess { _actionBanner.value = "Payment ${payment.receiptNumber} verified." }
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
            repository.updateCustomerProfile(customerId, fullName, primaryPhone, secondaryPhone, address, customerEmail, archived)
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
                    _actionBanner.value = "Device release command synced for ${customer.customerCode}. Financial records preserved."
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
                        _actionBanner.value = "Device released via ${provider.label}."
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
                    _actionBanner.value = "Admin Master Security PIN updated & synced securely."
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
                _actionBanner.value = "Could not compress ${docType.label} under 450 KB. Try a smaller image."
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

    fun updateOwnAdminProfile(uid: String, displayName: String, email: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateOwnAdminProfile(uid, displayName, email)
                .onSuccess { _actionBanner.value = "Admin profile updated." }
                .onFailure { _actionBanner.value = "Profile update failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun saveStaffAdmin(targetUid: String, email: String, displayName: String, role: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveStaffAdminAccount(targetUid, email, displayName, role)
                .onSuccess { _actionBanner.value = "Admin role permissions updated ($role)." }
                .onFailure { _actionBanner.value = "Permission update failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun revokeStaffAdmin(targetAdmin: AdminUser) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.revokeStaffAdminAccount(targetAdmin)
                .onSuccess { _actionBanner.value = "Admin access revoked for ${targetAdmin.email}." }
                .onFailure { _actionBanner.value = "Revoke failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun refreshStorageStats(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>) {
        val tempCache = ReportExporter.calculateTempCacheBytes(context)
        val docCount = customers.sumOf {
            (if (it.hasPhoto == true) 1 else 0) + (if (it.hasCnicFront == true) 1 else 0) + (if (it.hasCnicBack == true) 1 else 0)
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
        val result = ReportExporter.exportBusinessReportPdf(context, customers, payments)
        result.onFailure { _actionBanner.value = "PDF export failed: ${it.localizedMessage}" }
        return result.getOrNull()
    }

    fun exportExcelReport(context: Context, customers: List<CustomerRecord>, payments: List<PaymentRecord>): File? {
        val result = ReportExporter.exportBusinessReportExcelXml(context, customers, payments)
        result.onFailure { _actionBanner.value = "Excel export failed: ${it.localizedMessage}" }
        return result.getOrNull()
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
