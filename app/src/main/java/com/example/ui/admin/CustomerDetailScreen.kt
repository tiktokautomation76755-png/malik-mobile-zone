package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerDocType
import com.example.data.model.CustomerDocument
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceConditionType
import com.example.data.model.DeviceLockStatus
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentReceiptSummary
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.WhatsAppReminderTemplate
import com.example.export.ReportExporter
import com.example.location.LocationTrackingManager
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.FullScreenKycImageDialog
import com.example.ui.components.GpsCoordinateRadarCard
import com.example.ui.components.StatusPill
import com.example.ui.components.buildDialIntent
import com.example.ui.components.buildWhatsAppIntent
import com.example.ui.components.formatDateShort
import com.example.ui.components.formatDateTime
import com.example.ui.components.launchActivitySafely
import com.example.ui.components.statusColorFor
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.rememberAppHaptic
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerDetailScreen(
    customer: CustomerRecord,
    payments: List<PaymentRecord>,
    documents: List<CustomerDocument>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onLoadDocs: (String) -> Unit,
    onRecordPayment: (Long, PaymentMethod, String, String, Boolean) -> Unit,
    onVerifyPayment: (PaymentRecord) -> Unit,
    onCorrectPayment: (PaymentRecord, Long, String) -> Unit,
    onUpdateCustomer: (String, String, String?, String, String, Boolean) -> Unit,
    onEnrollDevice: () -> Unit,
    onLockDevice: (String) -> Unit,
    onUnlockDevice: (String) -> Unit,
    onReleaseDevice: () -> Unit,
    onSendReminder: () -> Unit,
    onUpdateDevice: (
        brand: String,
        model: String,
        androidVersion: Int,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onUpdatePlan: (
        totalInstallments: Long,
        overrideMonthlyPkr: Long?,
        dueDayOfMonth: Long,
        gracePeriodDays: Long,
        nextPaymentDateEpochMs: Long
    ) -> Unit = { _, _, _, _, _ -> },
    onManageLogin: (
        newEmail: String,
        resetBoundUid: Boolean,
        portalAccessEnabled: Boolean
    ) -> Unit = { _, _, _ -> },
    onUploadKycDoc: (CustomerDocType, Uri) -> Unit = { _, _ -> },
    onActionMessage: (String) -> Unit = {},
    shopName: String = "Smart Mobile Finance",
    onRecordPaymentDetailed: ((Long, PaymentMethod, String, String, Boolean, Long, Boolean) -> Unit)? = null,
    onClearTamperAlert: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    LaunchedEffect(customer.id) {
        onLoadDocs(customer.id)
    }

    var showPaymentDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showEditDeviceDialog by remember { mutableStateOf(false) }
    var showEditPlanDialog by remember { mutableStateOf(false) }
    var showManageLoginDialog by remember { mutableStateOf(false) }
    var showDeactivateConfirmDialog by remember { mutableStateOf(false) }
    var showWhatsAppTemplateDialog by remember { mutableStateOf(false) }
    var showCorrectDialog by remember { mutableStateOf<PaymentRecord?>(null) }
    var previewKycDoc by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingKycDocType by remember { mutableStateOf(CustomerDocType.CUSTOMER_PHOTO) }

    val kycPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadKycDoc(pendingKycDocType, uri)
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "${customer.fullName} (${customer.customerCode})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.testTag("detail_edit_customer_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Customer")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (customer.tamperAlert) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusCrimsonAlert.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("detail_tamper_banner")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = StatusCrimsonAlert)
                            Text("Security Tamper Alert", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StatusCrimsonAlert)
                        }
                        Text(
                            text = customer.tamperReason.ifBlank { "Attempted disabling Device Admin or modifying app settings." },
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (customer.tamperEpochMs > 0L) {
                            Text(
                                text = "Detected: ${formatDateTime(customer.tamperEpochMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onClearTamperAlert,
                            enabled = !isBusy,
                            modifier = Modifier.height(48.dp).testTag("detail_clear_tamper_btn")
                        ) {
                            Text("Acknowledge & Clear Alert")
                        }
                    }
                }
            }

            // Summary Header Card (Customer & Mobile Hardware)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(customer.financingStatus, statusColorFor(customer.financingStatus))
                        StatusPill(customer.deviceLockStatus, statusColorFor(customer.deviceLockStatus))
                        StatusPill(customer.compatibilityTier, statusColorFor(customer.compatibilityTier))
                    }
                    Text(
                        "${customer.mobileBrand} ${customer.mobileModel} (${customer.deviceConditionType})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "IMEI 1: ${customer.imei1}${customer.imei2?.takeIf { it.isNotBlank() }?.let { " • IMEI 2: $it" } ?: ""} • Serial: ${customer.serialNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = NeoBankSansFontFamily,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    customer.conditionNotes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Text("Condition Notes: $notes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "CNIC: ${customer.cnicNumber} • Phone: ${customer.primaryPhone}" +
                            (customer.secondaryPhone?.takeIf { it.isNotBlank() }?.let { " / $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val (guarantorName, guarantorPhone) = remember(customer.emergencyContact) {
                        InstallmentCalculator.parseGuarantorContact(customer.emergencyContact)
                    }
                    if (guarantorName.isNotBlank() || guarantorPhone.isNotBlank()) {
                        val guarantorLabel = listOf(guarantorName, guarantorPhone)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        Text(
                            text = "Guarantor (Zamin): $guarantorLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptic.tap()
                                launchActivitySafely(context, buildDialIntent(customer.primaryPhone), onActionMessage)
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call Customer", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                haptic.tap()
                                showWhatsAppTemplateDialog = true
                            },
                            modifier = Modifier.height(48.dp).testTag("detail_whatsapp_template_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                    }
                    Text("Portal Email: ${customer.customerEmail}", style = MaterialTheme.typography.bodyMedium)
                    Text("Address: ${customer.address}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (customer.agreementSigned) {
                            "Agreement Signed (${customer.agreementVersion}) on ${formatDateTime(customer.agreementSignedEpochMs)}"
                        } else {
                            "Agreement Status: Awaiting customer digital signature"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (customer.agreementSigned) StatusVerifiedGreen else MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(
                        onClick = { showEditDeviceDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_edit_device_btn")
                    ) {
                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Mobile Device & IMEI")
                    }
                }
            }

            // Financial Ledger & Installment Plan Card
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Installment Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    DetailLine("Total Price", InstallmentCalculator.formatPkr(customer.totalPricePkr))
                    DetailLine("Down Payment", InstallmentCalculator.formatPkr(customer.downPaymentPkr))
                    DetailLine("Total Paid", InstallmentCalculator.formatPkr(customer.totalPaidPkr))
                    DetailLine("Remaining Balance", InstallmentCalculator.formatPkr(customer.remainingBalancePkr))
                    DetailLine("Monthly Installment", InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr))
                    DetailLine("Installments", "${customer.paidInstallments} paid / ${customer.remainingInstallments()} remaining (of ${customer.totalInstallments})")
                    DetailLine("Due Day / Grace", "Day ${customer.dueDayOfMonth} • ${customer.gracePeriodDays} grace days")
                    DetailLine("Next Payment Date", formatDateShort(customer.nextPaymentDateEpochMs))
                    DetailLine("Final Payment Date", formatDateShort(customer.finalPaymentDateEpochMs))
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showPaymentDialog = true },
                            enabled = !isBusy && customer.remainingBalancePkr > 0L,
                            modifier = Modifier.height(48.dp).testTag("detail_record_payment_btn")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Payment", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                haptic.tap()
                                onSendReminder()
                            },
                            enabled = !isBusy,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Send Reminder", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { showEditPlanDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_edit_plan_btn")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reschedule / Edit Installment Plan")
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                ReportExporter.exportInstallmentAgreementPdf(
                                    context = context,
                                    shopName = shopName,
                                    customer = customer,
                                    documents = documents
                                ).onSuccess { file ->
                                    val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                    launchActivitySafely(context, Intent.createChooser(share, "Share Agreement PDF"), onActionMessage)
                                }.onFailure { err ->
                                    onActionMessage(err.localizedMessage ?: "Failed generating agreement PDF.")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_agreement_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agreement PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                ReportExporter.exportNocClearancePdf(
                                    context = context,
                                    shopName = shopName,
                                    customer = customer
                                ).onSuccess { file ->
                                    val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                    launchActivitySafely(context, Intent.createChooser(share, "Share NOC Clearance PDF"), onActionMessage)
                                }.onFailure { err ->
                                    onActionMessage(err.localizedMessage ?: "Failed generating NOC PDF.")
                                }
                            },
                            enabled = customer.remainingBalancePkr == 0L,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_noc_pdf_btn")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("NOC PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Customer Login Account & Portal Access Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("detail_login_card")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Customer Login Account", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        val accessLabel = when {
                            customer.archived -> "Deactivated"
                            !customer.portalAccessEnabled -> "Portal Suspended"
                            else -> "Portal Active"
                        }
                        val accessColor = if (!customer.archived && customer.portalAccessEnabled) {
                            StatusVerifiedGreen
                        } else {
                            StatusCrimsonAlert
                        }
                        StatusPill(accessLabel, accessColor)
                    }
                    DetailLine("Google Sign-In Email", customer.customerEmail)
                    DetailLine(
                        "Bound Google UID",
                        if (customer.customerUid.isNotBlank()) "Linked (${customer.customerUid.take(10)}...)" else "Awaiting First Sign-In"
                    )
                    OutlinedButton(
                        onClick = { showManageLoginDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_manage_login_btn")
                    ) {
                        Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manage Customer Login & Portal Access")
                    }
                }
            }

            // Device Control (DCA) Card
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Device Control (DCA)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Provider: ${customer.dcaProvider} • Method: ${customer.enrollmentMethod} • Enrollment: ${customer.enrollmentStatus}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Uninstall Protection: ${if (customer.uninstallProtected) "Enabled" else "Off"} • Last Online: ${formatDateTime(customer.lastOnlineEpochMs)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptic.tap()
                                onEnrollDevice()
                            },
                            enabled = !isBusy,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Enroll", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                haptic.heavyAction()
                                onLockDevice("Overdue installment beyond grace period")
                            },
                            enabled = !isBusy && customer.deviceLockStatus != DeviceLockStatus.RELEASED.name,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCrimsonAlert),
                            modifier = Modifier.height(48.dp).testTag("detail_lock_btn")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lock", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                haptic.heavyAction()
                                onUnlockDevice("Payment verified by Admin")
                            },
                            enabled = !isBusy && customer.deviceLockStatus == DeviceLockStatus.LOCKED.name,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusVerifiedGreen),
                            modifier = Modifier.height(48.dp).testTag("detail_unlock_btn")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unlock", maxLines = 1)
                        }
                    }
                    if (customer.remainingBalancePkr == 0L || customer.financingStatus == FinancingStatus.COMPLETED.name) {
                        Button(
                            onClick = {
                                haptic.heavyAction()
                                onReleaseDevice()
                            },
                            enabled = !isBusy && customer.deviceLockStatus != DeviceLockStatus.RELEASED.name,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("detail_release_btn")
                        ) {
                            Text("RELEASE DEVICE (Remove Management Restrictions)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // GPS Location Card
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GPS Location Telemetry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    GpsCoordinateRadarCard(
                        latitude = customer.lastLatitude,
                        longitude = customer.lastLongitude,
                        accuracyMeters = customer.lastLocationAccuracyM,
                        isSharingActive = customer.gpsSharingActive,
                        lastUpdatedMs = customer.lastLocationEpochMs
                    )
                    if (customer.lastLatitude != null && customer.lastLongitude != null) {
                        OutlinedButton(
                            onClick = {
                                val intent = LocationTrackingManager(context).buildOpenInMapsIntent(
                                    customer.lastLatitude,
                                    customer.lastLongitude,
                                    "${customer.fullName} (${customer.customerCode})"
                                )
                                launchActivitySafely(context, intent, onActionMessage)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open Last Known Location in Maps")
                        }
                    }
                }
            }

            // KYC Documents (View + Upload/Replace via Zero-Permission Photo Picker)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Protected KYC Documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    CustomerDocType.entries.forEach { docType ->
                        val doc = documents.firstOrNull { it.docType == docType.name }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(docType.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            OutlinedButton(
                                onClick = {
                                    pendingKycDocType = docType
                                    kycPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("upload_kyc_${docType.name.lowercase()}")
                            ) {
                                Text(if (doc != null) "Replace" else "Upload")
                            }
                        }
                        if (doc != null) {
                            Base64ImagePreview(
                                base64Data = doc.base64Data,
                                contentDescription = docType.label,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptic.tap()
                                        previewKycDoc = docType.label to doc.base64Data
                                    }
                            )
                            Text(
                                text = "Tap image to inspect full screen",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "Not uploaded yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Payment History
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Payment History (${payments.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (payments.isEmpty()) {
                        Text("No installment payments recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        payments.forEach { p ->
                            HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${p.receiptNumber} • #${p.installmentNumber}", fontWeight = FontWeight.Bold)
                                    StatusPill(p.verificationStatus, statusColorFor(p.verificationStatus))
                                }
                                Text("${InstallmentCalculator.formatPkr(p.amountPkr)} via ${p.paymentMethod} (${p.referenceNumber.ifBlank { "Cash" }})")
                                Text(formatDateTime(p.paidAtEpochMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (p.verificationStatus == PaymentVerificationStatus.PENDING_VERIFICATION.name) {
                                        FilledTonalButton(
                                            onClick = {
                                                haptic.tap()
                                                onVerifyPayment(p)
                                            },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Verify", maxLines = 1)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            showCorrectDialog = p
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Correct", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            ReportExporter.exportPaymentReceiptPdf(context, customer, p, shopName).onSuccess { file ->
                                                val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                                launchActivitySafely(context, Intent.createChooser(share, "Share Receipt PDF"), onActionMessage)
                                            }.onFailure { err ->
                                                onActionMessage(err.localizedMessage ?: "Failed generating receipt PDF.")
                                            }
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Receipt", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            val receiptText = InstallmentCalculator.formatWhatsAppPaymentReceipt(
                                                PaymentReceiptSummary(
                                                    shopName = shopName,
                                                    customerName = customer.fullName,
                                                    customerPhone = customer.primaryPhone,
                                                    mobileDevice = "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                                                    paidAmountPkr = p.amountPkr,
                                                    remainingBalancePkr = customer.remainingBalancePkr,
                                                    nextDueEpochMs = customer.nextPaymentDateEpochMs,
                                                    receiptNumber = p.receiptNumber
                                                )
                                            )
                                            launchActivitySafely(
                                                context,
                                                buildWhatsAppIntent(customer.primaryPhone, receiptText),
                                                onActionMessage
                                            )
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("WhatsApp", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Activate / Deactivate Account (Preserves immutable financial & audit records)
            OutlinedButton(
                onClick = { showDeactivateConfirmDialog = true },
                enabled = !isBusy,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (customer.archived) StatusVerifiedGreen else StatusCrimsonAlert
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("detail_toggle_active_btn")
            ) {
                Icon(
                    imageVector = if (customer.archived) Icons.Default.CheckCircle else Icons.Default.Block,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (customer.archived) {
                        "Activate Customer Account (Restore to Active List)"
                    } else {
                        "Deactivate Customer Account (Soft Delete)"
                    }
                )
            }
        }
    }

    if (showPaymentDialog) {
        RecordPaymentDialog(
            defaultAmount = customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr),
            maxAmountPkr = customer.remainingBalancePkr,
            onDismiss = { showPaymentDialog = false },
            onConfirm = { amt, method, ref, notes, verify ->
                showPaymentDialog = false
                onRecordPayment(amt, method, ref, notes, verify)
            },
            onConfirmDetailed = { amt, method, ref, notes, verify, lateFee, isPartial ->
                showPaymentDialog = false
                if (onRecordPaymentDetailed != null) {
                    onRecordPaymentDetailed(amt, method, ref, notes, verify, lateFee, isPartial)
                } else {
                    onRecordPayment(amt, method, ref, notes, verify)
                }
            }
        )
    }

    if (showWhatsAppTemplateDialog) {
        var selectedTemplate by remember { mutableStateOf(WhatsAppReminderTemplate.UPCOMING_DUE) }
        var draftMessage by remember {
            mutableStateOf(
                InstallmentCalculator.formatWhatsAppReminder(
                    WhatsAppReminderTemplate.UPCOMING_DUE,
                    shopName,
                    customer
                )
            )
        }
        AlertDialog(
            onDismissRequest = { showWhatsAppTemplateDialog = false },
            modifier = Modifier.testTag("whatsapp_template_dialog"),
            title = { Text("WhatsApp Reminder Templates") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WhatsAppReminderTemplate.entries.forEach { tpl ->
                            FilterChip(
                                selected = selectedTemplate == tpl,
                                onClick = {
                                    selectedTemplate = tpl
                                    draftMessage = InstallmentCalculator.formatWhatsAppReminder(tpl, shopName, customer)
                                },
                                label = { Text(tpl.label) },
                                modifier = Modifier.testTag("wa_tpl_${tpl.name.lowercase()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = { draftMessage = it },
                        label = { Text("Message Preview") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("wa_template_message_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWhatsAppTemplateDialog = false
                        launchActivitySafely(
                            context,
                            buildWhatsAppIntent(customer.primaryPhone, draftMessage),
                            onActionMessage
                        )
                    },
                    modifier = Modifier.testTag("send_whatsapp_template_btn")
                ) { Text("Send WhatsApp") }
            },
            dismissButton = {
                TextButton(onClick = { showWhatsAppTemplateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(customer.fullName) }
        var phone by remember { mutableStateOf(customer.primaryPhone) }
        var secPhone by remember { mutableStateOf(customer.secondaryPhone.orEmpty()) }
        var email by remember { mutableStateOf(customer.customerEmail) }
        var addr by remember { mutableStateOf(customer.address) }
        var editError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Customer Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Primary Phone *") })
                    OutlinedTextField(value = secPhone, onValueChange = { secPhone = it }, label = { Text("Secondary Phone") })
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Email *") })
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("Address *") })
                    editError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        name.trim().length < 2 -> editError = "Enter a valid full name."
                        phone.trim().length < 7 -> editError = "Enter a valid primary phone."
                        !email.contains("@") -> editError = "Enter a valid Google email."
                        addr.trim().length < 4 -> editError = "Enter customer address."
                        else -> {
                            showEditDialog = false
                            onUpdateCustomer(
                                name,
                                phone,
                                secPhone.trim().ifEmpty { null },
                                addr,
                                email,
                                customer.archived
                            )
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEditDeviceDialog) {
        EditDeviceImeiDialog(
            customer = customer,
            onDismiss = { showEditDeviceDialog = false },
            onSave = { brand, model, androidVer, imei1, imei2, serial, condType, condNotes ->
                showEditDeviceDialog = false
                onUpdateDevice(brand, model, androidVer, imei1, imei2, serial, condType, condNotes)
            }
        )
    }

    if (showEditPlanDialog) {
        EditInstallmentPlanDialog(
            customer = customer,
            onDismiss = { showEditPlanDialog = false },
            onSave = { totalInst, overrideMonthly, dueDay, graceDays, nextDueMs ->
                showEditPlanDialog = false
                onUpdatePlan(totalInst, overrideMonthly, dueDay, graceDays, nextDueMs)
            }
        )
    }

    if (showManageLoginDialog) {
        ManageCustomerLoginDialog(
            customer = customer,
            onDismiss = { showManageLoginDialog = false },
            onSave = { newEmail, resetUid, portalEnabled ->
                showManageLoginDialog = false
                onManageLogin(newEmail, resetUid, portalEnabled)
            }
        )
    }

    if (showDeactivateConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeactivateConfirmDialog = false },
            modifier = Modifier.testTag("detail_deactivate_confirm_dialog"),
            title = {
                Text(if (customer.archived) "Activate Customer Account?" else "Deactivate Customer Account?")
            },
            text = {
                Text(
                    if (customer.archived) {
                        "Restoring ${customer.fullName} returns them to the Active Customers directory and allows customer portal sign-in (if portal access is enabled)."
                    } else {
                        "Deactivating ${customer.fullName} removes them from the Active directory and blocks customer portal login, while preserving all payment receipts, CNIC documents, and audit history as required by financial integrity rules."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeactivateConfirmDialog = false
                        onUpdateCustomer(
                            customer.fullName,
                            customer.primaryPhone,
                            customer.secondaryPhone,
                            customer.address,
                            customer.customerEmail,
                            !customer.archived
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (customer.archived) StatusVerifiedGreen else StatusCrimsonAlert
                    ),
                    modifier = Modifier.testTag("detail_confirm_toggle_active_btn")
                ) {
                    Text(if (customer.archived) "Activate" else "Deactivate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeactivateConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }

    showCorrectDialog?.let { payment ->
        var amountText by remember { mutableStateOf(payment.amountPkr.toString()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCorrectDialog = null },
            title = { Text("Correct Payment (${payment.receiptNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Original amount: ${InstallmentCalculator.formatPkr(payment.amountPkr)}. All corrections are recorded in the permanent Audit History.")
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Corrected Amount (PKR)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason *") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toLongOrNull() ?: payment.amountPkr
                    if (amt > 0 && reason.isNotBlank()) {
                        showCorrectDialog = null
                        onCorrectPayment(payment, amt, reason)
                    }
                }) { Text("Apply Correction") }
            },
            dismissButton = {
                TextButton(onClick = { showCorrectDialog = null }) { Text("Cancel") }
            }
        )
    }

    previewKycDoc?.let { (docTitle, base64) ->
        FullScreenKycImageDialog(
            title = "${customer.fullName} — $docTitle",
            base64Data = base64,
            onDismiss = { previewKycDoc = null }
        )
    }
}

@Composable
private fun EditDeviceImeiDialog(
    customer: CustomerRecord,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String?, String, DeviceConditionType, String?) -> Unit
) {
    var brand by remember { mutableStateOf(customer.mobileBrand) }
    var model by remember { mutableStateOf(customer.mobileModel) }
    var androidVerText by remember { mutableStateOf("14") }
    var imei1 by remember { mutableStateOf(customer.imei1) }
    var imei2 by remember { mutableStateOf(customer.imei2.orEmpty()) }
    var serial by remember { mutableStateOf(customer.serialNumber) }
    var conditionType by remember { mutableStateOf(DeviceConditionType.fromRaw(customer.deviceConditionType)) }
    var conditionNotes by remember { mutableStateOf(customer.conditionNotes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("edit_device_imei_dialog"),
        title = { Text("Edit Mobile Device & IMEI") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeviceConditionType.entries.forEach { cond ->
                        FilterChip(
                            selected = conditionType == cond,
                            onClick = { conditionType = cond },
                            label = { Text("${cond.label} Phone") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Mobile Brand *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_device_brand_input")
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Mobile Model *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_device_model_input")
                )
                OutlinedTextField(
                    value = androidVerText,
                    onValueChange = { androidVerText = it },
                    label = { Text("Android OS Version (9–16)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = imei1,
                    onValueChange = { imei1 = it.filter { ch -> ch.isDigit() }.take(15) },
                    label = { Text("Primary IMEI (15 digits) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_device_imei1_input")
                )
                OutlinedTextField(
                    value = imei2,
                    onValueChange = { imei2 = it.filter { ch -> ch.isDigit() }.take(15) },
                    label = { Text("Secondary IMEI (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it },
                    label = { Text("Device Serial Number *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_device_serial_input")
                )
                OutlinedTextField(
                    value = conditionNotes,
                    onValueChange = { conditionNotes = it },
                    label = { Text("Condition Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanImei2 = imei2.trim()
                    val err = when {
                        brand.isBlank() || model.isBlank() -> "Mobile brand and model are required."
                        !InstallmentCalculator.isValidImeiFormat(imei1) -> "IMEI 1 must be 15 numeric digits."
                        cleanImei2.isNotEmpty() && !InstallmentCalculator.isValidImeiFormat(cleanImei2) -> "IMEI 2 must be 15 numeric digits."
                        serial.isBlank() -> "Device serial number is required."
                        else -> null
                    }
                    if (err != null) {
                        errorMsg = err
                    } else {
                        onSave(
                            brand.trim(),
                            model.trim(),
                            androidVerText.toIntOrNull()?.coerceIn(8, 16) ?: 14,
                            imei1.trim(),
                            cleanImei2.ifEmpty { null },
                            serial.trim(),
                            conditionType,
                            conditionNotes.trim().ifEmpty { null }
                        )
                    }
                },
                modifier = Modifier.testTag("save_device_imei_btn")
            ) { Text("Save Device") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditInstallmentPlanDialog(
    customer: CustomerRecord,
    onDismiss: () -> Unit,
    onSave: (Long, Long?, Long, Long, Long) -> Unit
) {
    var totalInstText by remember { mutableStateOf(customer.totalInstallments.toString()) }
    var overrideMonthlyText by remember { mutableStateOf("") }
    var dueDayText by remember { mutableStateOf(customer.dueDayOfMonth.toString()) }
    var graceDaysText by remember { mutableStateOf(customer.gracePeriodDays.toString()) }
    var dueOffsetMode by remember { mutableIntStateOf(0) } // 0 = Keep current, 1 = +7d, 2 = +1 Month
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val baseDueMs = remember(dueOffsetMode, customer.nextPaymentDateEpochMs) {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (customer.nextPaymentDateEpochMs > 0L) customer.nextPaymentDateEpochMs else System.currentTimeMillis()
        }
        when (dueOffsetMode) {
            1 -> cal.add(Calendar.DAY_OF_YEAR, 7)
            2 -> cal.add(Calendar.MONTH, 1)
        }
        cal.timeInMillis
    }

    val preview = InstallmentCalculator.recalculateAdjustedPlan(
        remainingBalancePkr = customer.remainingBalancePkr,
        paidInstallments = customer.paidInstallments,
        requestedTotalInstallments = totalInstText.toLongOrNull() ?: customer.totalInstallments,
        overrideMonthlyInstallmentPkr = overrideMonthlyText.toLongOrNull(),
        dueDayOfMonth = dueDayText.toLongOrNull() ?: customer.dueDayOfMonth,
        gracePeriodDays = graceDaysText.toLongOrNull() ?: customer.gracePeriodDays,
        baseNextDueDateEpochMs = baseDueMs
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("edit_installment_plan_dialog"),
        title = { Text("Reschedule Installment Plan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Remaining Balance: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)} • Already Paid: ${customer.paidInstallments} installments",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = totalInstText,
                    onValueChange = { totalInstText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Total Installments (>= ${customer.paidInstallments.coerceAtLeast(1L)}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plan_total_installments_input")
                )
                OutlinedTextField(
                    value = overrideMonthlyText,
                    onValueChange = { overrideMonthlyText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Custom Monthly PKR (Blank = auto-calculate)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plan_monthly_override_input")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Due Day (1–28)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("plan_due_day_input")
                    )
                    OutlinedTextField(
                        value = graceDaysText,
                        onValueChange = { graceDaysText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Grace Days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("plan_grace_days_input")
                    )
                }
                Text("Next Due Date Adjustment:", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Keep Month", 1 to "+7 Days", 2 to "+1 Month").forEach { (mode, lbl) ->
                        FilterChip(
                            selected = dueOffsetMode == mode,
                            onClick = { dueOffsetMode = mode },
                            label = { Text(lbl) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Surface(color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f), shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Preview: ${InstallmentCalculator.formatPkr(preview.monthlyInstallmentPkr)} / month",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Next Due: ${formatDateShort(preview.nextPaymentDateEpochMs)} • Final: ${formatDateShort(preview.finalPaymentDateEpochMs)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val reqTotal = totalInstText.toLongOrNull()
                    val dueDay = dueDayText.toLongOrNull()
                    val grace = graceDaysText.toLongOrNull()
                    val overrideAmt = overrideMonthlyText.toLongOrNull()
                    val err = when {
                        reqTotal == null || reqTotal < customer.paidInstallments.coerceAtLeast(1L) || reqTotal > 60L ->
                            "Total installments must be between ${customer.paidInstallments.coerceAtLeast(1L)} and 60."
                        dueDay == null || dueDay !in 1L..28L -> "Due day must be between 1 and 28."
                        grace == null || grace !in 0L..30L -> "Grace days must be between 0 and 30."
                        overrideMonthlyText.isNotBlank() && (overrideAmt == null || overrideAmt <= 0L) ->
                            "Monthly amount override must be greater than 0."
                        else -> null
                    }
                    if (err != null) {
                        errorMsg = err
                    } else {
                        onSave(
                            preview.totalInstallments,
                            overrideAmt,
                            preview.dueDayOfMonth,
                            preview.gracePeriodDays,
                            preview.nextPaymentDateEpochMs
                        )
                    }
                },
                modifier = Modifier.testTag("save_installment_plan_btn")
            ) { Text("Save Plan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ManageCustomerLoginDialog(
    customer: CustomerRecord,
    onDismiss: () -> Unit,
    onSave: (String, Boolean, Boolean) -> Unit
) {
    var email by remember { mutableStateOf(customer.customerEmail) }
    var portalEnabled by remember { mutableStateOf(customer.portalAccessEnabled) }
    var resetBoundUid by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("manage_login_dialog"),
        title = { Text("Manage Customer Login") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Authorized Google Sign-In Email *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manage_login_email_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Customer Portal Access", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (portalEnabled) "Customer can sign in and view portal" else "Portal access suspended (blocks sign-in)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (portalEnabled) MaterialTheme.colorScheme.onSurfaceVariant else StatusAmberDue
                        )
                    }
                    Switch(
                        checked = portalEnabled,
                        onCheckedChange = { portalEnabled = it },
                        modifier = Modifier.testTag("manage_login_portal_switch")
                    )
                }
                if (customer.customerUid.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = resetBoundUid,
                            onCheckedChange = { resetBoundUid = it },
                            modifier = Modifier.testTag("manage_login_reset_uid_checkbox")
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("Unlink / Reset Bound Google UID", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Use if customer switched Google accounts (current UID: ${customer.customerUid.take(10)}...)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedEmail = email.trim()
                    if (!trimmedEmail.contains("@") || trimmedEmail.length < 5) {
                        errorMsg = "Enter a valid Google email address."
                    } else {
                        onSave(trimmedEmail, resetBoundUid, portalEnabled)
                    }
                },
                modifier = Modifier.testTag("save_manage_login_btn")
            ) { Text("Update Login") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun RecordPaymentDialog(
    defaultAmount: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long, PaymentMethod, String, String, Boolean) -> Unit,
    maxAmountPkr: Long? = null,
    onConfirmDetailed: ((Long, PaymentMethod, String, String, Boolean, Long, Boolean) -> Unit)? = null
) {
    var amountText by remember { mutableStateOf(defaultAmount.toString()) }
    var lateFeeText by remember { mutableStateOf("0") }
    var isPartialPayment by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var reference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var verifyNow by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Installment Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() }
                        errorMsg = null
                    },
                    label = { Text("Amount (PKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lateFeeText,
                    onValueChange = { lateFeeText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Late Fee / Penalty (PKR, Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_late_fee_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isPartialPayment,
                        onCheckedChange = { isPartialPayment = it },
                        modifier = Modifier.testTag("payment_partial_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Partial Payment (reduces balance without advancing due date)", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.name.take(6)) }
                        )
                    }
                }
                OutlinedTextField(value = reference, onValueChange = { reference = it }, label = { Text("Transaction Ref / IBFT / Wallet ID") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = verifyNow, onClick = { verifyNow = true }, label = { Text("Verify Now") })
                    FilterChip(selected = !verifyNow, onClick = { verifyNow = false }, label = { Text("Pending Verify") })
                }
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toLongOrNull() ?: 0L
                val lateFee = lateFeeText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                when {
                    amt <= 0L -> errorMsg = "Enter a payment amount greater than zero."
                    maxAmountPkr != null && amt > maxAmountPkr ->
                        errorMsg = "Amount cannot exceed remaining balance (${InstallmentCalculator.formatPkr(maxAmountPkr)})."
                    onConfirmDetailed != null -> onConfirmDetailed(amt, method, reference, notes, verifyNow, lateFee, isPartialPayment)
                    else -> onConfirm(amt, method, reference, notes, verifyNow)
                }
            }) { Text("Save Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
