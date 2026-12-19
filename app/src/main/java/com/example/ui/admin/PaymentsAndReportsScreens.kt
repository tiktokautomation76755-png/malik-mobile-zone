package com.example.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Share
import com.example.data.model.AppNotification
import com.example.data.model.AuditLog
import com.example.data.model.CustomerRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentPeriodFilter
import com.example.data.model.PaymentReceiptSummary
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentVerificationStatus
import com.example.export.ReportExporter
import com.example.export.StorageHealthStats
import com.example.location.LocationTrackingManager
import com.example.ui.components.GpsCoordinateRadarCard
import com.example.ui.components.StatusPill
import com.example.ui.components.buildWhatsAppIntent
import com.example.ui.components.formatDateTime
import com.example.ui.components.launchActivitySafely
import com.example.ui.components.statusColorFor
import com.example.ui.theme.BrandLoadingView
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.neoBankBorderColor
import java.io.File
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaymentsScreen(
    customersState: UiState<List<CustomerRecord>>,
    paymentsState: UiState<List<PaymentRecord>>,
    auditLogsState: UiState<List<AuditLog>>,
    isBusy: Boolean,
    onRecordPayment: (CustomerRecord, Long, PaymentMethod, String, String, Boolean) -> Unit,
    onVerifyPayment: (PaymentRecord, CustomerRecord) -> Unit,
    onCorrectPayment: (PaymentRecord, CustomerRecord, Long, String) -> Unit,
    requestedTab: String? = null,
    onConsumeRequestedTab: () -> Unit = {},
    onActionMessage: (String) -> Unit = {},
    shopName: String = "Smart Mobile Finance",
    onRecordPaymentDetailed: ((CustomerRecord, Long, PaymentMethod, String, String, Boolean, Long, Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(requestedTab ?: "ALL") } // ALL, PENDING, AUDIT
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            activeTab = requestedTab
            onConsumeRequestedTab()
        }
    }
    var showAddPicker by remember { mutableStateOf(false) }
    var paymentTargetCustomer by remember { mutableStateOf<CustomerRecord?>(null) }
    var correctTarget by remember { mutableStateOf<Pair<PaymentRecord, CustomerRecord>?>(null) }
    var receiptPreviewTarget by remember { mutableStateOf<Pair<PaymentRecord, CustomerRecord>?>(null) }
    var selectedPeriod by remember { mutableStateOf(PaymentPeriodFilter.THIS_MONTH) }
    var selectedMethodFilter by remember { mutableStateOf<PaymentMethod?>(null) }

    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val customersById = remember(customers) { customers.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Khata & Receipts",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { showAddPicker = true },
                enabled = !isBusy && customers.any { it.remainingBalancePkr > 0L },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("payments_add_btn"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Payment", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(10.dp))

        val pendingCount = remember(paymentsState) {
            (paymentsState as? UiState.Success)?.data?.count {
                it.verificationStatus == PaymentVerificationStatus.PENDING_VERIFICATION.name
            } ?: 0
        }
        val tabItems = remember(pendingCount) {
            listOf("ALL" to "All Receipts", "PENDING" to "Pending Verify ($pendingCount)", "AUDIT" to "Audit Logs")
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = tabItems,
                key = { (key, _) -> key },
                contentType = { "payments_tab_chip" }
            ) { (key, label) ->
                FilterChip(
                    selected = activeTab == key,
                    onClick = { activeTab = key },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("payments_tab_$key")
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (activeTab == "AUDIT") {
            when (auditLogsState) {
                is UiState.Loading -> DashboardShimmerSkeleton()
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(auditLogsState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val logs = auditLogsState.data
                    if (logs.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            LuxuryGlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("No audit history recorded yet.", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("Every payment, verification, lock, and account change is logged automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = logs,
                                key = { it.id },
                                contentType = { "audit_log_card" }
                            ) { log ->
                                LuxuryGlassCard(cornerRadius = 16.dp) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(log.action, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                            StatusPill(log.entityType, MaterialTheme.colorScheme.primary)
                                        }
                                        Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = "Recorded: ${formatDateTime((log.createdAt?.seconds ?: 0L) * 1000L)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (paymentsState) {
                is UiState.Loading -> DashboardShimmerSkeleton()
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(paymentsState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val tabScoped = remember(paymentsState.data, activeTab) {
                        paymentsState.data.filter {
                            if (activeTab == "PENDING") it.verificationStatus == PaymentVerificationStatus.PENDING_VERIFICATION.name else true
                        }
                    }
                    val effectivePeriod = if (activeTab == "PENDING") PaymentPeriodFilter.ALL_TIME else selectedPeriod
                    val periodScoped = remember(tabScoped, effectivePeriod) {
                        InstallmentCalculator.filterPaymentsByPeriod(tabScoped, effectivePeriod)
                    }
                    val breakdown = remember(periodScoped) {
                        InstallmentCalculator.computePaymentMethodBreakdown(periodScoped)
                    }
                    val list = remember(periodScoped, selectedMethodFilter) {
                        val m = selectedMethodFilter
                        if (m == null) periodScoped else periodScoped.filter { it.resolvedMethod() == m }
                    }
                    val periodTotalPkr = remember(periodScoped) {
                        periodScoped.filter { it.verificationStatus == PaymentVerificationStatus.VERIFIED.name }
                            .sumOf { it.amountPkr }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeTab != "PENDING") {
                            item(key = "payments_monthly_summary") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PaymentPeriodFilter.entries.forEach { period ->
                                            FilterChip(
                                                selected = selectedPeriod == period,
                                                onClick = { selectedPeriod = period },
                                                label = { Text(period.label, maxLines = 1) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("payments_period_${period.name}")
                                            )
                                        }
                                    }

                                    LuxuryGlassCard(
                                        cornerRadius = 18.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("payments_method_breakdown_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "${selectedPeriod.label} Verified Collection",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = InstallmentCalculator.formatPkr(periodTotalPkr),
                                                        style = MaterialTheme.typography.titleLarge.copy(
                                                            fontFamily = NeoBankSansFontFamily,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        fontWeight = FontWeight.Bold,
                                                        color = LuxuryEmerald
                                                    )
                                                }
                                                StatusPill("${periodScoped.size} Receipts", MaterialTheme.colorScheme.primary)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                breakdown.take(2).forEach { summary ->
                                                    MethodBreakdownPill(
                                                        label = summary.method.shortLabel,
                                                        amountPkr = summary.totalAmountPkr,
                                                        count = summary.count,
                                                        selected = selectedMethodFilter == summary.method,
                                                        onClick = {
                                                            selectedMethodFilter =
                                                                if (selectedMethodFilter == summary.method) null else summary.method
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                breakdown.drop(2).take(2).forEach { summary ->
                                                    MethodBreakdownPill(
                                                        label = summary.method.shortLabel,
                                                        amountPkr = summary.totalAmountPkr,
                                                        count = summary.count,
                                                        selected = selectedMethodFilter == summary.method,
                                                        onClick = {
                                                            selectedMethodFilter =
                                                                if (selectedMethodFilter == summary.method) null else summary.method
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "payments_method_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedMethodFilter == null,
                                    onClick = { selectedMethodFilter = null },
                                    label = { Text("All Methods", maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("payments_method_filter_ALL")
                                )
                                PaymentMethod.entries.forEach { method ->
                                    FilterChip(
                                        selected = selectedMethodFilter == method,
                                        onClick = {
                                            selectedMethodFilter = if (selectedMethodFilter == method) null else method
                                        },
                                        label = { Text(method.shortLabel, maxLines = 1) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("payments_method_filter_${method.name}")
                                    )
                                }
                            }
                        }

                        if (list.isEmpty()) {
                            item(key = "payments_empty_card") {
                                LuxuryGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.AddCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                        }
                                        Text(
                                            text = if (activeTab == "PENDING") "No Pending Verifications" else "No Receipts in This View",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = if (activeTab == "PENDING") {
                                                "Submitted JazzCash, Easypaisa, and Bank receipts awaiting approval will appear here."
                                            } else {
                                                "Record an installment receipt or adjust your month/method filter."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        if (activeTab != "PENDING" && customers.any { it.remainingBalancePkr > 0L }) {
                                            Button(
                                                onClick = { showAddPicker = true },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("+ Record Payment", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                items = list,
                                key = { it.id },
                                contentType = { "payment_record_card" }
                            ) { payment ->
                                val cust = customersById[payment.customerId]
                                val resolvedMethod = payment.resolvedMethod()
                                val cleanNotes = payment.displayNotes()
                                LuxuryGlassCard(cornerRadius = 16.dp) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${payment.customerName} (${payment.customerCode})", fontWeight = FontWeight.Bold)
                                                Text("Receipt ${payment.receiptNumber} • Installment #${payment.installmentNumber}", style = MaterialTheme.typography.labelSmall)
                                            }
                                            StatusPill(payment.verificationStatus, statusColorFor(payment.verificationStatus))
                                        }
                                        Text(
                                            text = "${InstallmentCalculator.formatPkr(payment.amountPkr)} via ${resolvedMethod.label}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (payment.referenceNumber.isNotBlank()) {
                                            Text("Ref: ${payment.referenceNumber}", style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (cleanNotes.isNotBlank()) {
                                            Text("Notes: $cleanNotes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(formatDateTime(payment.paidAtEpochMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (cust != null && payment.verificationStatus == PaymentVerificationStatus.PENDING_VERIFICATION.name) {
                                                FilledTonalButton(
                                                    onClick = { onVerifyPayment(payment, cust) },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Verify", maxLines = 1)
                                                }
                                            }
                                            if (cust != null) {
                                                OutlinedButton(
                                                    onClick = { correctTarget = payment to cust },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Correct", maxLines = 1)
                                                }
                                                FilledTonalButton(
                                                    onClick = { receiptPreviewTarget = payment to cust },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("payments_receipt_btn_${payment.receiptNumber}")
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Receipt", maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    receiptPreviewTarget?.let { (payment, cust) ->
        val resolvedMethod = payment.resolvedMethod()
        val receiptSummary = PaymentReceiptSummary(
            shopName = shopName,
            customerName = cust.fullName,
            customerPhone = cust.primaryPhone,
            mobileDevice = "${cust.mobileBrand} ${cust.mobileModel}".trim(),
            paidAmountPkr = payment.amountPkr,
            remainingBalancePkr = cust.remainingBalancePkr,
            nextDueEpochMs = cust.nextPaymentDateEpochMs,
            receiptNumber = payment.receiptNumber,
            methodLabel = resolvedMethod.label,
            paidAtEpochMs = payment.paidAtEpochMs
        )
        val receiptText = InstallmentCalculator.formatWhatsAppPaymentReceipt(receiptSummary)
        AlertDialog(
            onDismissRequest = { receiptPreviewTarget = null },
            title = { Text("Payment Receipt • ${payment.receiptNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, neoBankBorderColor())
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(shopName.ifBlank { "Smart Mobile Finance" }, fontWeight = FontWeight.Bold)
                            Text("Customer: ${cust.fullName}")
                            Text("Date: ${formatDateTime(payment.paidAtEpochMs)}", style = MaterialTheme.typography.bodySmall)
                            Text("Method: ${resolvedMethod.label}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "Paid: ${InstallmentCalculator.formatPkr(payment.amountPkr)}",
                                fontWeight = FontWeight.Bold,
                                color = LuxuryEmerald
                            )
                            Text("Remaining Balance: ${InstallmentCalculator.formatPkr(cust.remainingBalancePkr)}")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        launchActivitySafely(
                            context,
                            buildWhatsAppIntent(cust.primaryPhone, receiptText),
                            onActionMessage
                        )
                        receiptPreviewTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("receipt_share_whatsapp_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share WhatsApp")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            ReportExporter.exportPaymentReceiptPdf(context, cust, payment, shopName).onSuccess { file ->
                                val intent = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                launchActivitySafely(context, Intent.createChooser(intent, "Share Receipt PDF"), onActionMessage)
                            }.onFailure { err ->
                                onActionMessage(err.localizedMessage ?: "Failed generating receipt PDF.")
                            }
                            receiptPreviewTarget = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("receipt_share_pdf_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                    TextButton(onClick = { receiptPreviewTarget = null }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showAddPicker) {
        val activeWithDue = customers.filter { !it.archived && it.remainingBalancePkr > 0L }
        var picked by remember { mutableStateOf(activeWithDue.firstOrNull()) }
        var expanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddPicker = false },
            title = { Text("Select Customer Account") },
            text = {
                if (activeWithDue.isEmpty()) {
                    Text("All active customer accounts currently have zero remaining balance.")
                } else {
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(
                            value = picked?.let { "${it.customerCode} • ${it.fullName} (Rem: ${InstallmentCalculator.formatPkr(it.remainingBalancePkr)})" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            activeWithDue.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.customerCode} • ${c.fullName}") },
                                    onClick = {
                                        picked = c
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddPicker = false
                        paymentTargetCustomer = picked
                    },
                    enabled = picked != null
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPicker = false }) { Text("Cancel") }
            }
        )
    }

    paymentTargetCustomer?.let { target ->
        RecordPaymentDialog(
            defaultAmount = target.monthlyInstallmentPkr.coerceAtMost(target.remainingBalancePkr),
            maxAmountPkr = target.remainingBalancePkr,
            onDismiss = { paymentTargetCustomer = null },
            onConfirm = { amount, method, ref, notes, verify ->
                paymentTargetCustomer = null
                onRecordPayment(target, amount, method, ref, notes, verify)
            },
            onConfirmDetailed = { amount, method, ref, notes, verify, lateFee, isPartial ->
                paymentTargetCustomer = null
                val detailed = onRecordPaymentDetailed
                if (detailed != null) {
                    detailed(target, amount, method, ref, notes, verify, lateFee, isPartial)
                } else {
                    onRecordPayment(target, amount, method, ref, notes, verify)
                }
            }
        )
    }

    correctTarget?.let { (payment, cust) ->
        var amountText by remember { mutableStateOf(payment.amountPkr.toString()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correctTarget = null },
            title = { Text("Correct Receipt ${payment.receiptNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Original: ${InstallmentCalculator.formatPkr(payment.amountPkr)}. All edits write an immutable Audit Log entry.")
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Corrected Amount (Rs.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Correction Audit Reason *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toLongOrNull() ?: payment.amountPkr
                    if (amt > 0L && reason.isNotBlank()) {
                        correctTarget = null
                        onCorrectPayment(payment, cust, amt, reason)
                    }
                }) { Text("Save Correction") }
            },
            dismissButton = {
                TextButton(onClick = { correctTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun GpsTrackingScreen(
    customersState: UiState<List<CustomerRecord>>,
    onSelectCustomer: (CustomerRecord) -> Unit,
    onActionMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val fifteenMinsMs = 15L * 60L * 1000L

    when (customersState) {
        is UiState.Loading -> BrandLoadingView("Loading fleet telemetry...")
        is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(customersState.message, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> {
            val customers = customersState.data.filter { !it.archived }
            val sharingCount = customers.count { it.gpsSharingActive && it.lastLatitude != null }
            val onlineCount = customers.count { it.lastOnlineEpochMs > 0L && (now - it.lastOnlineEpochMs) <= fifteenMinsMs }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "gps_fleet_header", contentType = "header_card") {
                    LuxuryGlassCard(cornerRadius = 18.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Live Device Location & Status", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Live device location updates once the customer grants permission and activates location sharing in their portal.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("$sharingCount GPS Shared", StatusVerifiedGreen)
                                StatusPill("$onlineCount Online (<15m)", MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                if (customers.isEmpty()) {
                    item(key = "gps_fleet_empty", contentType = "empty_state") {
                        LuxuryGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.fillMaxWidth().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                                }
                                Text("No Active Handsets Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Add an installment customer first to view live device location and online status here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = customers,
                        key = { "gps_${it.id}" },
                        contentType = { "gps_customer_card" }
                    ) { cust ->
                        val isOnline = cust.lastOnlineEpochMs > 0L && (now - cust.lastOnlineEpochMs) <= fifteenMinsMs
                        LuxuryGlassCard(
                            cornerRadius = 16.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${cust.fullName} (${cust.customerCode})", fontWeight = FontWeight.Bold)
                                        Text("${cust.mobileBrand} ${cust.mobileModel} • IMEI ${cust.imei1}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    StatusPill(
                                        label = if (isOnline) "ONLINE" else "OFFLINE",
                                        color = if (isOnline) StatusVerifiedGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                GpsCoordinateRadarCard(
                                    latitude = cust.lastLatitude,
                                    longitude = cust.lastLongitude,
                                    accuracyMeters = cust.lastLocationAccuracyM,
                                    isSharingActive = cust.gpsSharingActive,
                                    lastUpdatedMs = cust.lastLocationEpochMs
                                )

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onSelectCustomer(cust) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("Open Profile")
                                    }
                                    if (cust.lastLatitude != null && cust.lastLongitude != null) {
                                        Button(
                                            onClick = {
                                                val intent = LocationTrackingManager(context).buildOpenInMapsIntent(
                                                    cust.lastLatitude,
                                                    cust.lastLongitude,
                                                    "${cust.fullName} (${cust.customerCode})"
                                                )
                                                launchActivitySafely(context, intent, onActionMessage)
                                            },
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("View Map")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportsAndStorageScreen(
    customersState: UiState<List<CustomerRecord>>,
    paymentsState: UiState<List<PaymentRecord>>,
    storageStats: StorageHealthStats?,
    onRefreshStorage: (List<CustomerRecord>, List<PaymentRecord>) -> Unit,
    onCleanCache: (List<CustomerRecord>, List<PaymentRecord>) -> Unit,
    onExportPdf: (List<CustomerRecord>, List<PaymentRecord>) -> File?,
    onExportExcel: (List<CustomerRecord>, List<PaymentRecord>) -> File?,
    onActionMessage: (String) -> Unit = {},
    onExportKhataCsv: ((List<CustomerRecord>, List<PaymentRecord>) -> File?)? = null,
    onBack: (() -> Unit)? = null
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val context = LocalContext.current
    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val payments = (paymentsState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(customers.size, payments.size) {
        onRefreshStorage(customers, payments)
    }

    val now = System.currentTimeMillis()
    val startOfDay = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val startOfMonth = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val dailySalesPkr = customers.filter { it.saleDateEpochMs >= startOfDay }.sumOf { it.totalPricePkr }
    val monthlySalesPkr = customers.filter { it.saleDateEpochMs >= startOfMonth }.sumOf { it.totalPricePkr }
    val totalRevenuePkr = customers.sumOf { it.totalPricePkr }
    val totalReceivedPkr = customers.sumOf { it.totalPaidPkr }
    val totalOutstandingPkr = customers.sumOf { it.remainingBalancePkr }
    val overdueCount = customers.count { it.financingStatus == FinancingStatus.OVERDUE.name }
    val completedCount = customers.count { it.financingStatus == FinancingStatus.COMPLETED.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onBack != null) {
            item(key = "reports_back_header", contentType = "header_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text("Reports & Storage Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        item(key = "reports_summary_card", contentType = "report_summary") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Financial & Fleet Performance Report", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    ReportRow("Today's Mobile Sales", InstallmentCalculator.formatPkr(dailySalesPkr))
                    ReportRow("This Month's Sales", InstallmentCalculator.formatPkr(monthlySalesPkr))
                    ReportRow("Total Portfolio Revenue", InstallmentCalculator.formatPkr(totalRevenuePkr))
                    ReportRow("Total Collected (Down + Installments)", InstallmentCalculator.formatPkr(totalReceivedPkr))
                    ReportRow("Total Outstanding Balance", InstallmentCalculator.formatPkr(totalOutstandingPkr))
                    ReportRow("Overdue Accounts / Completed", "$overdueCount Overdue / $completedCount Completed")
                    ReportRow("Payment Transactions Recorded", payments.size.toString())

                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onExportPdf(customers, payments)?.let { file ->
                                    val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                    launchActivitySafely(context, Intent.createChooser(share, "Share Business Report PDF"), onActionMessage)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = {
                                onExportExcel(customers, payments)?.let { file ->
                                    val share = ReportExporter.buildShareFileIntent(context, file, "application/vnd.ms-excel")
                                    launchActivitySafely(context, Intent.createChooser(share, "Share Excel Spreadsheet"), onActionMessage)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_excel_btn")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Excel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (onExportKhataCsv != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onExportKhataCsv(customers, payments)?.let { file ->
                                    val share = ReportExporter.buildShareFileIntent(context, file, "text/csv")
                                    launchActivitySafely(context, Intent.createChooser(share, "Share Khata CSV"), onActionMessage)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("export_khata_csv_btn")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Khata CSV Ledger", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "reports_storage_card", contentType = "storage_manager") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Shop Storage & Smart Cache Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    val stats = storageStats
                    if (stats != null) {
                        val mbUsed = stats.estimatedCloudBytes / (1024.0 * 1024.0)
                        Text(
                            text = String.format(java.util.Locale.US, "Active Shop Cloud Records: %.2f MB / 1024 MB", mbUsed),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { stats.usageFraction.coerceAtLeast(0.02f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                            color = if (stats.isApproachingLimit) StatusCrimsonAlert else StatusVerifiedGreen
                        )
                        if (stats.isApproachingLimit) {
                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp)) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = StatusCrimsonAlert)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Storage usage is above 80%. Clean temporary export files to free local space—your customer records stay safe.",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        Text(
                            "Protected Records (Always Kept Safe): ${stats.customerRecordCount} customers, ${stats.paymentRecordCount} payment receipts, ${stats.protectedDocCount} KYC/CNIC scans & signed electronic agreements.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Temporary Local Cache (exported PDFs/XLS & temp buffers): ${stats.tempCacheBytes / 1024} KB",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    OutlinedButton(
                        onClick = { onCleanCache(customers, payments) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clean_temp_cache_btn")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Clean Temporary Cache Only")
                    }
                }
            }
        }

        item(key = "reports_cost_card", contentType = "info_card") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Shop Cloud & Protection Guide / دکان گائیڈ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "• All CNIC photos, customer signatures, and payment screenshots are automatically compressed cleanly (~60–90 KB each) for fast loading.\n" +
                            "• PDF receipts, Excel/CSV Khata ledgers, and NOC clearance certificates generate directly on your phone anytime.\n" +
                            "• گاہک کی تصاویر اور دستخط خودکار طور پر محفوظ اور تیز رفتار بیک اپ میں محفوظ رہتے ہیں۔",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notificationsState: UiState<List<AppNotification>>,
    onMarkRead: (String) -> Unit,
    isBusy: Boolean = false,
    onResolveDispute: (AppNotification, String, String) -> Unit = { _, _, _ -> },
    customers: List<CustomerRecord> = emptyList(),
    onMarkAllRead: () -> Unit = {},
    onSendCustomNotice: (CustomerRecord, String, String) -> Unit = { _, _, _ -> },
    onBack: (() -> Unit)? = null
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    var reviewTarget by remember { mutableStateOf<AppNotification?>(null) }
    var showSendNoticeDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (onBack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Shop Alerts & Notices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        val currentList = (notificationsState as? UiState.Success)?.data.orEmpty()
        val hasUnread = currentList.any { !it.readStatus }
        val activeCustomers = customers.filter { !it.archived }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onMarkAllRead,
                enabled = !isBusy && hasUnread,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("admin_mark_all_read_btn")
            ) {
                Text("Mark All Read")
            }
            FilledTonalButton(
                onClick = { showSendNoticeDialog = true },
                enabled = !isBusy && activeCustomers.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("admin_send_notice_btn")
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send Notice")
            }
        }

        when (notificationsState) {
            is UiState.Loading -> BrandLoadingView("Loading notifications...")
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(notificationsState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val list = notificationsState.data
                if (list.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        LuxuryGlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("No system notifications yet.", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Due reminders, payment proofs, and security alerts appear here automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = list,
                            key = { it.id },
                            contentType = { "admin_notification_card" }
                        ) { item ->
                            val isDispute = item.category == "DISPUTE_REVIEW"
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (item.readStatus) {
                                        MaterialTheme.colorScheme.surface
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    }
                                )
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(item.title, fontWeight = FontWeight.Bold)
                                        }
                                        StatusPill(
                                            item.category,
                                            if (isDispute) StatusCrimsonAlert else statusColorFor(item.recipientRole)
                                        )
                                    }
                                    Text(item.message, style = MaterialTheme.typography.bodyMedium)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${item.recipientRole} • ${formatDateTime((item.createdAt?.seconds ?: 0L) * 1000L)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (isDispute) {
                                                FilledTonalButton(
                                                    onClick = { reviewTarget = item },
                                                    enabled = !isBusy,
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("admin_review_dispute_btn")
                                                ) {
                                                    Text("Manual Review")
                                                }
                                            }
                                            if (!item.readStatus) {
                                                TextButton(onClick = { onMarkRead(item.id) }) {
                                                    Text("Mark Read")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSendNoticeDialog) {
        val activeCustomers = customers.filter { !it.archived }
        var pickedCustomer by remember(activeCustomers) { mutableStateOf(activeCustomers.firstOrNull()) }
        var dropdownExpanded by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showSendNoticeDialog = false },
            modifier = Modifier.testTag("admin_send_notice_dialog"),
            title = { Text("Send Customer Notification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = dropdownExpanded,
                        onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = pickedCustomer?.let { "${it.customerCode} • ${it.fullName}" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Recipient Customer *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            activeCustomers.forEach { cust ->
                                DropdownMenuItem(
                                    text = { Text("${cust.customerCode} • ${cust.fullName}") },
                                    onClick = {
                                        pickedCustomer = cust
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Notice Title *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("custom_notice_title_input")
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Message for Customer *") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("custom_notice_message_input")
                    )
                    errorMsg?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pickedCustomer
                        when {
                            target == null -> errorMsg = "Select a customer."
                            title.trim().length < 2 -> errorMsg = "Enter a notice title."
                            body.trim().length < 4 -> errorMsg = "Enter a clear message."
                            else -> {
                                showSendNoticeDialog = false
                                onSendCustomNotice(target, title.trim(), body.trim())
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_send_notice_btn")
                ) { Text("Send Notice") }
            },
            dismissButton = {
                TextButton(onClick = { showSendNoticeDialog = false }) { Text("Cancel") }
            }
        )
    }

    reviewTarget?.let { target ->
        val decisionOptions = listOf(
            "Adjustment Applied",
            "Device Unlocked After Review",
            "Ledger Verified & Confirmed",
            "Need Payment Screenshot"
        )
        var selectedDecision by remember(target.id) { mutableStateOf(decisionOptions.first()) }
        var note by remember(target.id) { mutableStateOf("") }
        var errorMsg by remember(target.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            modifier = Modifier.testTag("admin_dispute_review_dialog"),
            title = { Text("Manual Dispute Review") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.title, fontWeight = FontWeight.Bold)
                    Text(target.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Resolution Decision:", style = MaterialTheme.typography.labelLarge)
                    decisionOptions.forEach { option ->
                        FilterChip(
                            selected = selectedDecision == option,
                            onClick = { selectedDecision = option },
                            label = { Text(option) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Admin Review Response for Customer *") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_review_note_input")
                    )
                    errorMsg?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (note.trim().length < 4) {
                            errorMsg = "Enter a clear explanation for the audit log and customer."
                        } else {
                            reviewTarget = null
                            onResolveDispute(target, selectedDecision, note)
                        }
                    },
                    modifier = Modifier.testTag("admin_submit_review_btn")
                ) { Text("Send Resolution") }
            },
            dismissButton = {
                TextButton(onClick = { reviewTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MethodBreakdownPill(
    label: String,
    amountPkr: Long,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else neoBankBorderColor()
        ),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$label ($count)",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = InstallmentCalculator.formatPkr(amountPkr),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = NeoBankSansFontFamily,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

