package com.example.ui.customer

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppNotification
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentRecord
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceControlManager
import com.example.dca.DpcActionResult
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.LocalDpcStatus
import com.example.location.LocationTrackingManager
import com.example.ui.admin.UiState
import com.example.ui.lock.DeviceLockActivity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CustomerViewModel(
    private val repository: FinanceRepository,
    private val customerUid: String
) : ViewModel() {

    val customerState: StateFlow<UiState<CustomerRecord?>> = repository.observeCustomerByUid(customerUid)
        .map<CustomerRecord?, UiState<CustomerRecord?>> { UiState.Success(it) }
        .catch { e -> emit(unwrapError(e, "customer profile")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val paymentsState: StateFlow<UiState<List<PaymentRecord>>> = repository.observeCustomerPayments(customerUid)
        .map<List<PaymentRecord>, UiState<List<PaymentRecord>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapError(e, "payment history")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = repository.observeCustomerNotifications(customerUid)
        .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
        .catch { e -> emit(unwrapError(e, "notifications")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val businessContactState: StateFlow<BusinessContactConfig> = repository.observeBusinessContactConfig()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w("CustomerVM", "Could not observe business contact settings", e)
            emit(BusinessContactConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BusinessContactConfig())

    private val _customerDocs = MutableStateFlow<List<com.example.data.model.CustomerDocument>>(emptyList())
    val customerDocs: StateFlow<List<com.example.data.model.CustomerDocument>> = _customerDocs.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _localDpcStatus = MutableStateFlow<LocalDpcStatus?>(null)
    val localDpcStatus: StateFlow<LocalDpcStatus?> = _localDpcStatus.asStateFlow()

    fun clearBanner() {
        _statusBanner.value = null
    }

    private var docsJob: Job? = null

    fun loadCustomerDocuments(customerId: String) {
        if (customerId.isBlank()) return
        docsJob?.cancel()
        docsJob = viewModelScope.launch {
            repository.observeCustomerDocuments(customerId)
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.w("CustomerVM", "Could not load customer docs", e)
                }
                .collect { docs ->
                    _customerDocs.value = docs
                }
        }
    }

    fun syncPolicyAndEnforceProtection(
        context: Context,
        customer: CustomerRecord?,
        businessContact: BusinessContactConfig
    ) {
        val policyStore = DpcLocalPolicyStore(context.applicationContext)
        policyStore.syncBusinessContact(businessContact)
        if (customer != null) {
            policyStore.syncCustomerRecord(customer)
        }
        refreshLocalDpcStatus(context, customer)
    }

    fun refreshLocalDpcStatus(context: Context, customer: CustomerRecord?) {
        val appContext = context.applicationContext
        val dcm = DeviceControlManager(appContext)
        val policyStore = DpcLocalPolicyStore(appContext)
        val locationManager = LocationTrackingManager(appContext)
        var status = dcm.inspectLocalDpcStatus()

        if (customer != null) {
            val isReleased = customer.deviceLockStatus == DeviceLockStatus.RELEASED.name
            if (isReleased) {
                locationManager.stopForegroundLocationService()
                if (status.isDeviceOwner || status.isDeviceAdminActive) {
                    val releaseResult = dcm.releaseDeviceOwnership(
                        remainingBalancePkr = customer.remainingBalancePkr,
                        adminAuthorized = true
                    )
                    status = dcm.inspectLocalDpcStatus()
                    if (releaseResult is DpcActionResult.Applied) {
                        _statusBanner.value = releaseResult.message
                    }
                }
            } else {
                // Keep strict anti-tamper & uninstall protection active whenever balance > 0 or uninstallProtected == true
                if ((customer.uninstallProtected || customer.remainingBalancePkr > 0L) &&
                    status.isDeviceOwner &&
                    (!status.isUninstallBlocked || !status.isFactoryResetBlocked || !status.isLockTaskPermitted)
                ) {
                    dcm.enforceStrictDeviceOwnerPolicies()
                    status = dcm.inspectLocalDpcStatus()
                }

                // Manage 24/7 foreground GPS service per consent
                if (customer.gpsConsentGranted && locationManager.hasForegroundLocationPermission()) {
                    locationManager.startForegroundLocationService()
                } else if (!customer.gpsConsentGranted) {
                    locationManager.stopForegroundLocationService()
                }

                // Check remote lock OR offline overdue lock
                val snapshot = policyStore.readSnapshot()
                if (snapshot.shouldEnforceLock()) {
                    val overdueAmt = snapshot.computeEffectiveOverdueAmount()
                    policyStore.setLocalAutoLocked(true, overdueAmt)
                    if (status.isDeviceOwner || status.isDeviceAdminActive) {
                        dcm.applyLockNow(
                            "${snapshot.shopName}: Installment overdue (${InstallmentCalculator.formatPkr(overdueAmt)}). Contact ${snapshot.adminPhone}."
                        )
                    }
                    if (status.isLockTaskPermitted) {
                        val lockIntent = Intent(appContext, DeviceLockActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        try {
                            appContext.startActivity(lockIntent)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
        _localDpcStatus.value = status
    }

    fun releaseWithMasterPin(context: Context, customer: CustomerRecord, masterPin: String): Result<String> {
        val dcm = DeviceControlManager(context.applicationContext)
        return when (
            val res = dcm.releaseDeviceOwnership(
                remainingBalancePkr = customer.remainingBalancePkr,
                adminAuthorized = false,
                masterPin = masterPin
            )
        ) {
            is DpcActionResult.Applied -> {
                LocationTrackingManager(context.applicationContext).stopForegroundLocationService()
                _localDpcStatus.value = dcm.inspectLocalDpcStatus()
                _statusBanner.value = res.message
                Result.success(res.message)
            }
            is DpcActionResult.Failed -> Result.failure(IllegalStateException(res.message))
            is DpcActionResult.RequiresProvisioning -> Result.failure(IllegalStateException(res.message))
        }
    }

    fun signFinancingAgreement(customer: CustomerRecord) {
        viewModelScope.launch {
            repository.acceptElectronicAgreement(customer.id)
                .onSuccess {
                    _statusBanner.value = "Electronic Financing Agreement (${FinanceRepository.AGREEMENT_VERSION}) signed."
                }
                .onFailure {
                    _statusBanner.value = "Could not sign agreement: ${it.localizedMessage}"
                }
        }
    }

    fun syncCurrentGpsLocation(context: Context, customer: CustomerRecord) {
        viewModelScope.launch {
            val locationManager = LocationTrackingManager(context.applicationContext)
            DpcLocalPolicyStore(context.applicationContext).syncCustomerRecord(
                customer.copy(gpsConsentGranted = true, gpsSharingActive = true)
            )
            locationManager.startForegroundLocationService()
            locationManager.fetchCurrentLocation()
                .onSuccess { reading ->
                    repository.updateCustomerGpsLocation(
                        customer = customer,
                        consentGranted = true,
                        sharingActive = true,
                        latitude = reading.latitude,
                        longitude = reading.longitude,
                        accuracyMeters = reading.accuracyMeters
                    ).onSuccess {
                        _statusBanner.value = "24/7 GPS protection active & location synced with Admin."
                    }.onFailure { err ->
                        _statusBanner.value = "Location sync failed: ${err.localizedMessage}"
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Unable to obtain GPS fix."
                }
        }
    }

    fun updateGpsConsent(context: Context, customer: CustomerRecord, granted: Boolean) {
        viewModelScope.launch {
            val locationManager = LocationTrackingManager(context.applicationContext)
            if (granted && locationManager.hasForegroundLocationPermission()) {
                DpcLocalPolicyStore(context.applicationContext).syncCustomerRecord(
                    customer.copy(gpsConsentGranted = true, gpsSharingActive = true)
                )
                locationManager.startForegroundLocationService()
            } else if (!granted) {
                locationManager.stopForegroundLocationService()
            }
            repository.updateCustomerGpsLocation(
                customer = customer,
                consentGranted = granted,
                sharingActive = granted,
                latitude = null,
                longitude = null,
                accuracyMeters = null
            ).onSuccess {
                _statusBanner.value = if (granted) "24/7 Location consent enabled." else "Location sharing paused."
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun submitDisputeReview(
        customer: CustomerRecord,
        payment: PaymentRecord?,
        subject: String,
        reason: String
    ) {
        viewModelScope.launch {
            repository.submitCustomerDispute(customer, payment, subject, reason)
                .onSuccess {
                    _statusBanner.value = "Manual review request submitted. You will receive an update in Alerts."
                }
                .onFailure {
                    _statusBanner.value = "Could not submit review request: ${it.localizedMessage}"
                }
        }
    }

    private fun <T> unwrapError(error: Throwable, label: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("CustomerVM", "Error observing $label", root)
        return UiState.Error(root.message ?: "Failed to load $label")
    }
}
