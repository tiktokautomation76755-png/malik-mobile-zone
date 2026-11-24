package com.example.ui.customer

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppNotification
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.PaymentRecord
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceControlManager
import com.example.dca.LocalDpcStatus
import com.example.location.LocationTrackingManager
import com.example.ui.admin.UiState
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

    fun refreshLocalDpcStatus(context: Context, customer: CustomerRecord?) {
        val dcm = DeviceControlManager(context)
        var status = dcm.inspectLocalDpcStatus()
        if (customer != null) {
            when (customer.deviceLockStatus) {
                DeviceLockStatus.LOCKED.name -> {
                    if (status.isDeviceOwner || status.isDeviceAdminActive) {
                        dcm.applyLockNow("Smart Mobile Finance: Overdue installment (${customer.customerCode}). Pay to unlock.")
                    }
                }
                DeviceLockStatus.RELEASED.name -> {
                    if (status.isDeviceOwner || status.isDeviceAdminActive) {
                        val releaseResult = dcm.releaseDeviceOwnership()
                        status = dcm.inspectLocalDpcStatus()
                        if (releaseResult is com.example.dca.DpcActionResult.Applied) {
                            _statusBanner.value = releaseResult.message
                        }
                    }
                }
            }
            if (customer.deviceLockStatus != DeviceLockStatus.RELEASED.name &&
                customer.uninstallProtected &&
                status.isDeviceOwner &&
                !status.isUninstallBlocked
            ) {
                dcm.setUninstallProtection(true)
                status = dcm.inspectLocalDpcStatus()
            }
        }
        _localDpcStatus.value = status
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
            val locationManager = LocationTrackingManager(context)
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
                        _statusBanner.value = "GPS location synced with Admin backend."
                    }.onFailure { err ->
                        _statusBanner.value = "Location sync failed: ${err.localizedMessage}"
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Unable to obtain GPS fix."
                }
        }
    }

    fun updateGpsConsent(customer: CustomerRecord, granted: Boolean) {
        viewModelScope.launch {
            repository.updateCustomerGpsLocation(
                customer = customer,
                consentGranted = granted,
                sharingActive = granted,
                latitude = null,
                longitude = null,
                accuracyMeters = null
            ).onSuccess {
                _statusBanner.value = if (granted) "Location consent enabled." else "Location sharing paused."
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
