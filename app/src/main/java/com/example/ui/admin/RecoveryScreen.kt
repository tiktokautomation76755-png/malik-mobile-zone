package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomerRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.components.launchActivitySafely
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.neoBankBorderColor
import com.example.util.SimSmsHelper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private const val RECOVERY_FILTER_LATE = "LATE"
private const val RECOVERY_FILTER_DUE_7 = "DUE_7"
private const val RECOVERY_FILTER_PROMISED = "PROMISED"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecoveryScreen(
    customersState: UiState<List<CustomerRecord>>,
    collectors: List<String> = emptyList(),
    isBusy: Boolean = false,
    shopName: String = "Smart Mobile Finance",
    onSelectCustomer: (CustomerRecord) -> Unit,
    onUpdateRecoveryFollowUp: (
        customer: CustomerRecord,
        assignedCollector: String,
        promiseDateEpochMs: Long,
        followUpNote: String
    ) -> Unit,
    onActionMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(RECOVERY_FILTER_LATE) }
    var selectedCollectorFilter by remember { mutableStateOf("ALL") }
    var editingCustomer by remember { mutableStateOf<CustomerRecord?>(null) }

    val allCustomers = (customersState as? UiState.Success)?.data ?: emptyList()
    val now = System.currentTimeMillis()
    val sevenDaysMs = 7L * 24L * 3600L * 1000L

    val activeAccounts = remember(allCustomers) {
        allCustomers.filter {
            !it.archived &&
                it.remainingBalancePkr > 0L &&
                it.financingStatus != FinancingStatus.COMPLETED.name
        }
    }

    fun isLate(c: CustomerRecord): Boolean {
        return (c.nextPaymentDateEpochMs in 1L until now) ||
            c.overdueAmountPkr > 0L ||
            c.financingStatus == FinancingStatus.OVERDUE.name
    }

    fun daysLateFor(c: CustomerRecord): Long {
        return when {
            c.nextPaymentDateEpochMs in 1L until now -> ((now - c.nextPaymentDateEpochMs) / 86_400_000L).coerceAtLeast(1L)
            c.overdueAmountPkr > 0L || c.financingStatus == FinancingStatus.OVERDUE.name -> 1L
            else -> 0L
        }
    }

    fun isDueIn7Days(c: CustomerRecord): Boolean {
        return c.nextPaymentDateEpochMs in now..(now + sevenDaysMs)
    }

    fun isPromised(c: CustomerRecord): Boolean {
        return c.promiseDateEpochMs > 0L || c.lastFollowUpNote.isNotBlank()
    }

    val lateCustomers = remember(activeAccounts) {
        activeAccounts.filter(::isLate).sortedByDescending(::daysLateFor)
    }
    val due7Customers = remember(activeAccounts) {
        activeAccounts.filter(::isDueIn7Days).sortedBy { it.nextPaymentDateEpochMs }
    }
    val promisedCustomers = remember(activeAccounts) {
        activeAccounts.filter(::isPromised).sortedBy { it.promiseDateEpochMs.takeIf { ms -> ms > 0L } ?: Long.MAX_VALUE }
    }

    val lateAmountPkr = remember(lateCustomers) {
        lateCustomers.sumOf {
            when {
                it.overdueAmountPkr > 0L -> it.overdueAmountPkr
                it.monthlyInstallmentPkr > 0L -> minOf(it.monthlyInstallmentPkr, it.remainingBalancePkr)
                else -> it.remainingBalancePkr
            }
        }
    }
    val due7DaysAmountPkr = remember(due7Customers) {
        due7Customers.sumOf {
            if (it.monthlyInstallmentPkr > 0L) minOf(it.monthlyInstallmentPkr, it.remainingBalancePkr) else it.remainingBalancePkr
        }
    }

    val baseFiltered = when (activeFilter) {
        RECOVERY_FILTER_DUE_7 -> due7Customers
        RECOVERY_FILTER_PROMISED -> promisedCustomers
        else -> lateCustomers
    }
    val displayedCustomers = remember(baseFiltered, selectedCollectorFilter) {
        if (selectedCollectorFilter == "ALL") baseFiltered
        else baseFiltered.filter { it.assignedCollector.equals(selectedCollectorFilter, ignoreCase = true) }
    }

    val collectorNamesFromRecords = remember(activeAccounts, collectors) {
        (collectors + activeAccounts.mapNotNull { it.assignedCollector.trim().takeIf(String::isNotEmpty) }).distinct()
    }

    if (customersState is UiState.Loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("recovery_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "recovery_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Recovery & Follow-Ups",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecoverySummaryCard(
                        title = "Late Amount",
                        value = InstallmentCalculator.formatPkr(lateAmountPkr),
                        accent = StatusCrimsonAlert,
                        modifier = Modifier.weight(1f).testTag("recovery_summary_late")
                    )
                    RecoverySummaryCard(
                        title = "Due in 7 Days",
                        value = InstallmentCalculator.formatPkr(due7DaysAmountPkr),
                        accent = StatusAmberDue,
                        modifier = Modifier.weight(1f).testTag("recovery_summary_due_7d")
                    )
                    RecoverySummaryCard(
                        title = "Promises",
                        value = promisedCustomers.size.toString(),
                        accent = LuxuryEmerald,
                        modifier = Modifier.weight(1f).testTag("recovery_summary_promises")
                    )
                }
            }
        }

        item(key = "recovery_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeFilter == RECOVERY_FILTER_LATE,
                        onClick = { activeFilter = RECOVERY_FILTER_LATE },
                        label = { Text("Late (${lateCustomers.size})", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("recovery_filter_late")
                    )
                    FilterChip(
                        selected = activeFilter == RECOVERY_FILTER_DUE_7,
                        onClick = { activeFilter = RECOVERY_FILTER_DUE_7 },
                        label = { Text("Due in 7 Days (${due7Customers.size})", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("recovery_filter_due7")
                    )
                    FilterChip(
                        selected = activeFilter == RECOVERY_FILTER_PROMISED,
                        onClick = { activeFilter = RECOVERY_FILTER_PROMISED },
                        label = { Text("Promised (${promisedCustomers.size})", maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("recovery_filter_promised")
                    )
                }

                if (collectorNamesFromRecords.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCollectorFilter == "ALL",
                            onClick = { selectedCollectorFilter = "ALL" },
                            label = { Text("All Collectors", maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        collectorNamesFromRecords.forEach { collector ->
                            FilterChip(
                                selected = selectedCollectorFilter.equals(collector, ignoreCase = true),
                                onClick = { selectedCollectorFilter = collector },
                                label = { Text(collector, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }

        if (displayedCustomers.isEmpty()) {
            item(key = "recovery_empty") {
                val label = when (activeFilter) {
                    RECOVERY_FILTER_DUE_7 -> "No installments due in the next 7 days."
                    RECOVERY_FILTER_PROMISED -> "No promise-to-pay follow-ups logged yet."
                    else -> "No overdue accounts right now."
                }
                LuxuryGlassCard(
                    cornerRadius = 18.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = LuxuryEmerald,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "All Clear",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = displayedCustomers,
                key = { it.id },
                contentType = { "recovery_card" }
            ) { customer ->
                val dLate = daysLateFor(customer)
                val pillColor = when {
                    dLate > 0L -> StatusCrimsonAlert
                    isDueIn7Days(customer) -> StatusAmberDue
                    else -> LuxuryEmerald
                }
                val badgeLabel = when {
                    dLate > 0L -> "$dLate ${if (dLate == 1L) "day" else "days"} late"
                    customer.nextPaymentDateEpochMs > 0L -> "Due ${formatDateShort(customer.nextPaymentDateEpochMs)}"
                    else -> "Active"
                }

                LuxuryGlassCard(
                    cornerRadius = 18.dp,
                    borderColor = if (dLate > 0L) StatusCrimsonAlert.copy(alpha = 0.35f) else neoBankBorderColor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectCustomer(customer) }
                        .testTag("recovery_customer_card_${customer.customerCode}")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customer.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${customer.mobileBrand} ${customer.mobileModel} • ${InstallmentCalculator.formatPakistanPhoneDisplay(customer.primaryPhone)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusPill(badgeLabel, pillColor)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Paid ${customer.paidInstallments} of ${customer.totalInstallments}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("recovery_installments_${customer.customerCode}")
                                )
                                Text(
                                    text = "EMI: ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = InstallmentCalculator.formatPkr(customer.remainingBalancePkr),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = if (dLate > 0L) StatusCrimsonAlert else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Remaining",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        Icons.Default.PersonPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Collector: ${customer.assignedCollector.ifBlank { "Shopkeeper" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (customer.promiseDateEpochMs > 0L) {
                                    Text(
                                        text = "Promise-to-Pay: ${formatDateShort(customer.promiseDateEpochMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LuxuryEmerald,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (customer.lastFollowUpNote.isNotBlank()) {
                                    Text(
                                        text = "Note: ${customer.lastFollowUpNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = neoBankBorderColor())

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val dialPhone = InstallmentCalculator.formatPakistanPhoneDisplay(customer.primaryPhone)
                                    launchActivitySafely(
                                        context,
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialPhone"))
                                    ) {
                                        onActionMessage("No phone app available.")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("recovery_call_${customer.customerCode}")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Call", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    val msg = buildString {
                                        append("Assalam-o-Alaikum ${customer.fullName}, ")
                                        append("friendly reminder from $shopName: ")
                                        append("your installment of ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} ")
                                        append("for ${customer.mobileBrand} ${customer.mobileModel} ")
                                        if (dLate > 0L) append("is $dLate days overdue. ")
                                        else append("is due on ${formatDateShort(customer.nextPaymentDateEpochMs)}. ")
                                        append("Remaining balance: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}.")
                                    }
                                    launchActivitySafely(
                                        context,
                                        SimSmsHelper.buildWhatsAppFallbackIntent(customer.primaryPhone, msg)
                                    ) {
                                        onActionMessage("WhatsApp is not installed.")
                                    }
                                },
                                border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("recovery_whatsapp_${customer.customerCode}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = LuxuryEmerald, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp", fontSize = 12.sp, color = LuxuryEmerald, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = { editingCustomer = customer },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("recovery_update_${customer.customerCode}")
                            ) {
                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Update", fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }

    editingCustomer?.let { target ->
        RecoveryFollowUpDialog(
            customer = target,
            collectors = collectorNamesFromRecords,
            onDismiss = { editingCustomer = null },
            onSave = { chosenCollector, promiseMs, note ->
                onUpdateRecoveryFollowUp(target, chosenCollector, promiseMs, note)
                editingCustomer = null
            }
        )
    }
}

@Composable
private fun RecoverySummaryCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    LuxuryGlassCard(
        cornerRadius = 14.dp,
        borderColor = accent.copy(alpha = 0.35f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = NeoBankSansFontFamily,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecoveryFollowUpDialog(
    customer: CustomerRecord,
    collectors: List<String>,
    onDismiss: () -> Unit,
    onSave: (assignedCollector: String, promiseDateEpochMs: Long, note: String) -> Unit
) {
    var collectorInput by remember { mutableStateOf(customer.assignedCollector) }
    var promiseDateMs by remember { mutableLongStateOf(customer.promiseDateEpochMs) }
    var noteInput by remember { mutableStateOf(customer.lastFollowUpNote) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Follow-Up • ${customer.fullName}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (collectors.isNotEmpty()) {
                    Text(
                        text = "Assign Collector",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = collectorInput.isBlank(),
                            onClick = { collectorInput = "" },
                            label = { Text("Shopkeeper") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        collectors.forEach { name ->
                            FilterChip(
                                selected = collectorInput.equals(name, ignoreCase = true),
                                onClick = { collectorInput = name },
                                label = { Text(name) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = collectorInput,
                    onValueChange = { collectorInput = it },
                    label = { Text("Collector Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_dialog_collector_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recovery_dialog_promise_date_btn")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (promiseDateMs > 0L) "Promise: ${formatDateShort(promiseDateMs)}" else "Set Promise Date",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (promiseDateMs > 0L) {
                        TextButton(onClick = { promiseDateMs = 0L }) {
                            Text("Clear")
                        }
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Call / Visit Note") },
                    placeholder = { Text("e.g. Promised payment after salary on 5th") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_dialog_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(collectorInput.trim(), promiseDateMs, noteInput.trim()) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("recovery_dialog_save_btn")
            ) {
                Text("Save Follow-Up")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val initMs = promiseDateMs.takeIf { it > 0L }
            ?: LocalDate.now().plusDays(3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ms = state.selectedDateMillis
                        if (ms != null) {
                            val local = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            promiseDateMs = local.atTime(10, 0).atZone(ZoneOffset.UTC).toInstant().toEpochMilli()
                        }
                        showDatePicker = false
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
