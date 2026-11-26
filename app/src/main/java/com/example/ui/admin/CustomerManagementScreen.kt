package com.example.ui.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.components.statusColorFor
import com.example.ui.theme.BrandLoadingView
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerManagementScreen(
    customersState: UiState<List<CustomerRecord>>,
    onOpenRegister: () -> Unit,
    onSelectCustomer: (CustomerRecord) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("ALL") }

    val allData = (customersState as? UiState.Success)?.data ?: emptyList()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenRegister,
                modifier = Modifier.testTag("fab_add_customer")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Register Customer")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Search name, ID, phone, CNIC, or IMEI") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_search_input"),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.height(10.dp))

            val filterItems = remember(allData) {
                listOf(
                    "ALL" to "ALL (${allData.count { !it.archived }})",
                    "ACTIVE" to "ACTIVE (${allData.count { !it.archived && it.financingStatus == "ACTIVE" }})",
                    "OVERDUE" to "OVERDUE (${allData.count { !it.archived && it.financingStatus == "OVERDUE" }})",
                    "COMPLETED" to "COMPLETED (${allData.count { !it.archived && it.financingStatus == "COMPLETED" }})",
                    "ARCHIVED" to "DEACTIVATED (${allData.count { it.archived }})"
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    items = filterItems,
                    key = { (key, _) -> key },
                    contentType = { "filter_chip" }
                ) { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (customersState) {
                is UiState.Loading -> DashboardShimmerSkeleton()
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(customersState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val filtered = remember(customersState.data, searchQuery, selectedFilter) {
                        val q = searchQuery.trim().lowercase()
                        customersState.data.filter { c ->
                            val matchesFilter = when (selectedFilter) {
                                "ALL" -> !c.archived
                                "ARCHIVED" -> c.archived
                                else -> !c.archived && c.financingStatus == selectedFilter
                            }
                            val matchesQuery = q.isEmpty() ||
                                c.fullName.lowercase().contains(q) ||
                                c.customerCode.lowercase().contains(q) ||
                                c.primaryPhone.contains(q) ||
                                c.cnicNumber.contains(q) ||
                                c.imei1.contains(q)
                            matchesFilter && matchesQuery
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No matching customers. Tap + to register a new mobile installment sale.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                                contentType = { "customer_list_card" }
                            ) { customer ->
                                LuxuryGlassCard(
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectCustomer(customer) }
                                        .testTag("customer_card_${customer.customerCode}")
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = customer.fullName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${customer.customerCode} • ${customer.primaryPhone}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StatusPill(
                                                label = if (customer.archived) "Deactivated" else FinancingStatus.fromRaw(customer.financingStatus).label,
                                                color = if (customer.archived) StatusCrimsonAlert else statusColorFor(customer.financingStatus)
                                            )
                                        }
                                        Text(
                                            text = "${customer.mobileBrand} ${customer.mobileModel} (${customer.deviceConditionType}) • IMEI ${customer.imei1}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Remaining: ${InstallmentCalculator.formatPkr(customer.remainingBalancePkr)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Due: ${formatDateShort(customer.nextPaymentDateEpochMs)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StatusPill(customer.deviceLockStatus, statusColorFor(customer.deviceLockStatus))
                                            StatusPill(customer.enrollmentStatus, statusColorFor(customer.enrollmentStatus))
                                            val (loginLabel, loginColor) = when {
                                                !customer.portalAccessEnabled -> "Portal Suspended" to StatusCrimsonAlert
                                                customer.customerUid.isNotBlank() -> "Login Linked" to StatusVerifiedGreen
                                                else -> "Awaiting Login" to StatusAmberDue
                                            }
                                            StatusPill(loginLabel, loginColor)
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
