package com.example.ui.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentRecord
import com.example.export.StorageHealthStats
import com.example.ui.components.BusinessContactInfo
import com.example.ui.components.KpiStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.components.statusColorFor
import com.example.ui.theme.BrandLoadingView
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusSlateReleased
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.subtlePressScale

@Composable
fun AdminDashboardScreen(
    customersState: UiState<List<CustomerRecord>>,
    paymentsState: UiState<List<PaymentRecord>>,
    unreadNotificationsCount: Int,
    storageStats: StorageHealthStats?,
    metricsCalculator: (List<CustomerRecord>, List<PaymentRecord>) -> AdminDashboardMetrics,
    onOpenRegisterCustomer: () -> Unit,
    onOpenEnrollmentCenter: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenContactUs: () -> Unit,
    onSelectCustomer: (CustomerRecord) -> Unit,
    onSendReminder: (CustomerRecord) -> Unit,
    businessContact: BusinessContactConfig = BusinessContactConfig(),
    onOpenAdminSettings: () -> Unit = {}
) {
    when (customersState) {
        is UiState.Loading -> {
            BrandLoadingView(message = "Loading dashboard portfolio...")
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = customersState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        is UiState.Success -> {
            val customers = customersState.data
            val payments = (paymentsState as? UiState.Success)?.data ?: emptyList()
            val m = metricsCalculator(customers, payments)
            val now = System.currentTimeMillis()
            val overdueCustomers = customers.filter {
                !it.archived && it.remainingBalancePkr > 0L &&
                    (it.financingStatus == FinancingStatus.OVERDUE.name ||
                        InstallmentCalculator.computeOverdueStatus(it, now).first == FinancingStatus.OVERDUE)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    // Hero Overview Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(152.dp)
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_finance_hero_1795438940172),
                            contentDescription = "Admin dashboard header",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xEE0B3B2E), Color(0x880B3B2E))
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Column(modifier = Modifier.align(Alignment.CenterStart)) {
                                Text(
                                    text = "SMART MOBILE FINANCE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAccent
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total Portfolio Sales • ${m.totalMobileSalesCount} Financed Phones",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD5F2E5)
                                )
                            }
                            Row(
                                modifier = Modifier.align(Alignment.TopEnd),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = onOpenAdminSettings,
                                    modifier = Modifier.testTag("dashboard_settings_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Admin Profile and Settings",
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("dashboard_notifications_btn")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "Notifications",
                                            tint = Color.White
                                        )
                                        if (unreadNotificationsCount > 0) {
                                            Surface(
                                                color = GoldAccent,
                                                shape = RoundedCornerShape(999.dp),
                                                modifier = Modifier.align(Alignment.TopEnd)
                                            ) {
                                                Text(
                                                    text = unreadNotificationsCount.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF221600),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (storageStats?.isApproachingLimit == true) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenReports() }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = StatusCrimsonAlert)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Cloud free-tier storage is ${(storageStats.usageFraction * 100).toInt()}% full. Tap to manage cache safely.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Quick Actions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenRegisterCustomer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .subtlePressScale()
                                .testTag("quick_register_customer"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Sale")
                        }
                        FilledTonalButton(
                            onClick = onOpenEnrollmentCenter,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .subtlePressScale()
                                .testTag("quick_qr_enrollment"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DCA & QR")
                        }
                        FilledTonalButton(
                            onClick = onOpenReports,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .subtlePressScale()
                                .testTag("quick_reports"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reports")
                        }
                    }
                }

                // Contact Us & Payment Accounts Quick Entry Card
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenContactUs)
                            .subtlePressScale()
                            .testTag("dashboard_contact_us_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.ContactPhone,
                                            contentDescription = "Contact Us and Payment Info",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Contact Us & Payment Accounts",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Owner: ${businessContact.ownerName.ifBlank { BusinessContactInfo.OWNER_NAME }} • JazzCash & Easypaisa",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Contact Us",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // 14 KPI Metrics in crisp 2-column rows
                item {
                    Text(
                        text = "Portfolio & Revenue Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Total Customers",
                            value = m.totalCustomers.toString(),
                            subtitle = "${m.activeCustomers} active",
                            icon = Icons.Default.Group,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Total Mobile Sales",
                            value = m.totalMobileSalesCount.toString(),
                            subtitle = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                            icon = Icons.Default.ShoppingBag,
                            accentColor = GoldAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Down Payments",
                            value = InstallmentCalculator.formatPkr(m.totalDownPaymentsPkr),
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Payments Received",
                            value = InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr),
                            icon = Icons.Default.Payments,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Remaining Balance",
                            value = InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr),
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = StatusAmberDue,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Today's Installments",
                            value = m.todaysInstallmentsCount.toString(),
                            subtitle = "${m.upcomingInstallmentsCount} upcoming (7d)",
                            icon = Icons.Default.EventAvailable,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Overdue Installments",
                            value = m.overdueInstallmentsCount.toString(),
                            icon = Icons.Default.Warning,
                            accentColor = StatusCrimsonAlert,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Completed Plans",
                            value = m.completedInstallmentsCount.toString(),
                            icon = Icons.Default.CheckCircle,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Text(
                        text = "Device Control Fleet (DCA)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Active Managed",
                            value = m.activeManagedDevices.toString(),
                            icon = Icons.Default.Devices,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Locked Devices",
                            value = m.lockedDevices.toString(),
                            icon = Icons.Default.Lock,
                            accentColor = StatusCrimsonAlert,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Released",
                            value = m.releasedDevices.toString(),
                            icon = Icons.Default.LockOpen,
                            accentColor = StatusSlateReleased,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Overdue & Grace Watchlist
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overdue & Action Watchlist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        StatusPill(
                            label = "${overdueCustomers.size} Flagged",
                            color = if (overdueCustomers.isEmpty()) StatusVerifiedGreen else StatusCrimsonAlert
                        )
                    }
                }

                if (overdueCustomers.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.EventRepeat, contentDescription = null, tint = StatusVerifiedGreen)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "No overdue installments right now. Register a new mobile sale or monitor upcoming due dates.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(overdueCustomers, key = { it.id }) { customer ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(customer) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${customer.fullName} (${customer.customerCode})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${customer.mobileBrand} ${customer.mobileModel} • Due ${formatDateShort(customer.nextPaymentDateEpochMs)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusPill(customer.financingStatus, statusColorFor(customer.financingStatus))
                                        StatusPill(customer.deviceLockStatus, statusColorFor(customer.deviceLockStatus))
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onSendReminder(customer) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Remind")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
