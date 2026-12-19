package com.example.ui.admin

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.ExpenseRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.data.model.ShopkeeperProfile
import com.example.export.StorageHealthStats
import com.example.ui.components.GpsCoordinateRadarCard
import com.example.ui.components.KpiStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.buildDialIntent
import com.example.ui.components.buildWhatsAppIntent
import com.example.ui.components.formatDateShort
import com.example.ui.components.formatDueCountdown
import com.example.ui.components.launchActivitySafely
import com.example.ui.components.statusColorFor
import com.example.ui.theme.AnimatedCircularProgressRing
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.CrispMint
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.RoyalCobaltBlue
import com.example.ui.theme.SkyCobalt
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusSlateReleased
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.TealEmerald
import com.example.ui.theme.neoBankBorderColor
import com.example.ui.theme.rememberAppHaptic
import com.example.ui.theme.staggeredSpringEntrance
import com.example.ui.theme.subtlePressScale

@OptIn(ExperimentalLayoutApi::class)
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
    onOpenAdminSettings: () -> Unit = {},
    onToggleDeviceLock: (CustomerRecord, Boolean) -> Unit = { _, _ -> },
    onActionMessage: (String) -> Unit = {},
    onOpenQuickCreateCustomer: () -> Unit = {},
    expensesState: UiState<List<ExpenseRecord>> = UiState.Success(emptyList()),
    onOpenInventory: () -> Unit = {},
    onOpenExpenses: () -> Unit = {},
    onOpenEmiCalculator: () -> Unit = {},
    shopkeeperProfile: ShopkeeperProfile? = null,
    onRecordQuickPayment: (CustomerRecord, Long, Long, PaymentMethod, String, String, Boolean, Uri?) -> Unit = { _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    var dashboardSearch by remember { mutableStateOf("") }
    var quickFilter by remember { mutableStateOf("ALL") }
    var quickReceiveCustomer by remember { mutableStateOf<CustomerRecord?>(null) }

    when (customersState) {
        is UiState.Loading -> {
            DashboardShimmerSkeleton()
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
            val expenses = (expensesState as? UiState.Success)?.data ?: emptyList()
            val m = remember(customers, payments) { metricsCalculator(customers, payments) }
            val profitSummary = remember(customers, expenses) {
                InstallmentCalculator.computeShopFinancialSummary(customers, expenses)
            }
            val tamperCustomers = remember(customers) {
                customers.filter { !it.archived && it.tamperAlert }
            }
            val overdueCustomers = remember(customers) {
                val now = System.currentTimeMillis()
                customers.filter {
                    !it.archived && it.remainingBalancePkr > 0L &&
                        (it.financingStatus == FinancingStatus.OVERDUE.name ||
                            InstallmentCalculator.computeOverdueStatus(it, now).first == FinancingStatus.OVERDUE)
                }
            }
            val overdueTotalPkr = remember(overdueCustomers) {
                overdueCustomers.sumOf {
                    when {
                        it.overdueAmountPkr > 0L -> it.overdueAmountPkr
                        it.monthlyInstallmentPkr > 0L -> minOf(it.monthlyInstallmentPkr, it.remainingBalancePkr)
                        else -> it.remainingBalancePkr
                    }
                }
            }
            val collectionRatio = remember(m.totalSalesRevenuePkr, m.totalPaymentsReceivedPkr) {
                if (m.totalSalesRevenuePkr > 0L) {
                    (m.totalPaymentsReceivedPkr.toFloat() / m.totalSalesRevenuePkr.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
            val animatedRatio by animateFloatAsState(
                targetValue = collectionRatio,
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "dashboard_collection_ratio"
            )
            val animatedRecoveryPct by animateIntAsState(
                targetValue = (collectionRatio * 100).toInt(),
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "dashboard_recovery_pct"
            )
            val latestGpsCustomer = remember(customers) {
                customers
                    .filter { !it.archived && it.lastLatitude != null && it.lastLongitude != null }
                    .maxByOrNull { it.lastLocationEpochMs ?: 0L }
            }
            val liveGpsCount = remember(customers) {
                customers.count {
                    !it.archived && it.lastLatitude != null && it.lastLongitude != null && it.gpsSharingActive
                }
            }

            val dueOrOverdueToday = remember(customers) {
                val now = System.currentTimeMillis()
                customers.filter { c ->
                    !c.archived && c.remainingBalancePkr > 0L && (
                        InstallmentCalculator.isInstallmentDueToday(c, now) ||
                            c.financingStatus == FinancingStatus.OVERDUE.name ||
                            InstallmentCalculator.computeOverdueStatus(c, now).first == FinancingStatus.OVERDUE
                        )
                }.sortedBy { it.nextPaymentDateEpochMs }.take(8)
            }

            val quickCustomers = remember(customers, dashboardSearch, quickFilter) {
                val q = dashboardSearch.trim().lowercase()
                val now = System.currentTimeMillis()
                customers.filter { c ->
                    val matchFilter = when (quickFilter) {
                        "DUE_TODAY" -> InstallmentCalculator.isInstallmentDueToday(c, now)
                        "LOCKED" -> !c.archived && c.deviceLockStatus == DeviceLockStatus.LOCKED.name
                        "OVERDUE" -> !c.archived && (c.financingStatus == FinancingStatus.OVERDUE.name ||
                            InstallmentCalculator.computeOverdueStatus(c, now).first == FinancingStatus.OVERDUE)
                        "GPS" -> !c.archived && c.gpsSharingActive && c.lastLatitude != null
                        else -> !c.archived
                    }
                    val matchQuery = q.isEmpty() ||
                        c.fullName.lowercase().contains(q) ||
                        c.customerCode.lowercase().contains(q) ||
                        c.primaryPhone.contains(q) ||
                        c.imei1.contains(q)
                    matchFilter && matchQuery
                }.take(30)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Wise / SadaPay Open-Balance Hero Card
                item(key = "admin_hero_card", contentType = "hero") {
                    LuxuryGlassCard(
                        cornerRadius = 24.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredSpringEntrance(0)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    label = "${m.totalMobileSalesCount} Active Phones",
                                    color = TealEmerald
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Pending Receivable",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    text = InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            LinearProgressIndicator(
                                progress = { animatedRatio },
                                color = TealEmerald,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = TealEmerald.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = "Collected",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TealEmerald
                                        )
                                        Text(
                                            text = InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = TealEmerald,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = "Total Portfolio",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LuxuryGoldButton(
                                    onClick = {
                                        haptic.tap()
                                        onOpenRegisterCustomer()
                                    },
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hero_new_sale_btn")
                                ) {
                                    Text("+ New Installment Sale", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.tap()
                                        onOpenEnrollmentCenter()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hero_qr_lock_btn")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("QR Lock", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Simple 2x2 Shop Financial Summary (Receivable, Collected, Overdue, Expenses)
                item(key = "home_2x2_summary_grid", contentType = "summary_grid") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_home_summary_grid"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiStatCard(
                                title = "Receivable",
                                value = InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr),
                                subtitle = "${m.totalMobileSalesCount} active plans",
                                accentColor = RoyalCobaltBlue,
                                icon = Icons.Default.AccountBalanceWallet,
                                modifier = Modifier.weight(1f).testTag("home_summary_receivable")
                            )
                            KpiStatCard(
                                title = "Collected",
                                value = InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr),
                                subtitle = "$animatedRecoveryPct% recovery",
                                accentColor = TealEmerald,
                                icon = Icons.Default.Payments,
                                modifier = Modifier.weight(1f).testTag("home_summary_collected")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiStatCard(
                                title = "Overdue",
                                value = InstallmentCalculator.formatPkr(overdueTotalPkr),
                                subtitle = "${overdueCustomers.size} late accounts",
                                accentColor = StatusCrimsonAlert,
                                icon = Icons.Default.Warning,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { quickFilter = "OVERDUE" }
                                    .testTag("home_summary_overdue")
                            )
                            KpiStatCard(
                                title = "Expenses",
                                value = InstallmentCalculator.formatPkr(profitSummary.totalExpensesPkr),
                                subtitle = "Shop expenses",
                                accentColor = CobaltBrightBlue,
                                icon = Icons.Default.TrendingUp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenExpenses() }
                                    .testTag("home_summary_expenses")
                            )
                        }
                    }
                }

                // Shopkeeper Billing / Token / Monthly Subscription Card
                shopkeeperProfile?.let { profile ->
                    item(key = "shopkeeper_plan_status_card", contentType = "plan_status") {
                        LuxuryGlassCard(
                            cornerRadius = 20.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptic.tap()
                                    onOpenAdminSettings()
                                }
                                .subtlePressScale()
                                .testTag("shopkeeper_plan_status_card")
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
                                        color = if (profile.hasRemainingQuota()) {
                                            TealEmerald.copy(alpha = 0.14f)
                                        } else {
                                            StatusCrimsonAlert.copy(alpha = 0.14f)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.CreditCard,
                                                contentDescription = "Shopkeeper Plan Status",
                                                tint = if (profile.hasRemainingQuota()) TealEmerald else StatusCrimsonAlert
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = if (profile.isMonthlyMode) "Monthly Plan" else "Token Balance",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = profile.billingSummaryText(),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (profile.hasRemainingQuota()) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                StatusCrimsonAlert
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    label = if (profile.isBlocked) {
                                        "BLOCKED"
                                    } else if (profile.hasRemainingQuota()) {
                                        "ACTIVE"
                                    } else {
                                        "TOP UP"
                                    },
                                    color = if (!profile.isBlocked && profile.hasRemainingQuota()) {
                                        StatusVerifiedGreen
                                    } else {
                                        StatusCrimsonAlert
                                    }
                                )
                            }
                        }
                    }
                }

                // Security Tamper Banner
                if (tamperCustomers.isNotEmpty()) {
                    val flagged = tamperCustomers.first()
                    item(key = "tamper_alert_banner", contentType = "alert_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(flagged) }
                                .testTag("dashboard_tamper_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = StatusCrimsonAlert)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${tamperCustomers.size} Security Tamper Alert(s)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${flagged.fullName}: ${flagged.tamperReason.ifBlank { "Device protection tamper detected" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Due & Overdue Today 1-Tap Vasooli Section
                if (dueOrOverdueToday.isNotEmpty()) {
                    val shopTitle = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
                    item(key = "due_today_header", contentType = "section_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Due & Overdue Today",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                label = "${dueOrOverdueToday.size} Due",
                                color = StatusCrimsonAlert
                            )
                        }
                    }
                    items(
                        items = dueOrOverdueToday,
                        key = { "due_today_${it.id}" },
                        contentType = { "due_today_card" }
                    ) { dueCust ->
                        val duePkr = dueCust.overdueAmountPkr
                            .coerceAtLeast(dueCust.monthlyInstallmentPkr)
                            .coerceAtMost(dueCust.remainingBalancePkr)
                        LuxuryGlassCard(
                            cornerRadius = 18.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(dueCust) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = dueCust.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dueCust.mobileBrand} ${dueCust.mobileModel} • ${formatDateShort(dueCust.nextPaymentDateEpochMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = InstallmentCalculator.formatPkr(duePkr),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = StatusCrimsonAlert,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            haptic.tap()
                                            quickReceiveCustomer = dueCust
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TealEmerald,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("dashboard_receive_${dueCust.customerCode}")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Receive", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            val dueText = InstallmentCalculator.formatPkr(duePkr)
                                            val msg = "Assalam-o-Alaikum ${dueCust.fullName}, gentle reminder from $shopTitle: your installment of $dueText for ${dueCust.mobileBrand} ${dueCust.mobileModel} is due. Please transfer and share your receipt."
                                            launchActivitySafely(
                                                context,
                                                buildWhatsAppIntent(dueCust.primaryPhone, msg),
                                                onActionMessage
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("WhatsApp", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                if (storageStats?.isApproachingLimit == true) {
                    item(key = "storage_warning_banner", contentType = "alert_banner") {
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
                                    text = "Shop storage is ${(storageStats.usageFraction * 100).toInt()}% used. Tap to clean temporary export files.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Symmetrical 2x4 Quick Action Grid
                item(key = "neo_bank_quick_actions_grid", contentType = "action_grid") {
                    LuxuryGlassCard(
                        cornerRadius = 22.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .staggeredSpringEntrance(1)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Quick Actions",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuickGridTile(
                                    label = "+ Add Client",
                                    icon = Icons.Default.PersonAdd,
                                    tint = RoyalCobaltBlue,
                                    onClick = {
                                        haptic.tap()
                                        onOpenQuickCreateCustomer()
                                    },
                                    modifier = Modifier.weight(1f).testTag("quick_create_customer_account")
                                )
                                QuickGridTile(
                                    label = "New Sale",
                                    icon = Icons.Default.ShoppingBag,
                                    tint = CobaltBrightBlue,
                                    onClick = {
                                        haptic.tap()
                                        onOpenRegisterCustomer()
                                    },
                                    modifier = Modifier.weight(1f).testTag("quick_register_customer")
                                )
                                QuickGridTile(
                                    label = "QR Lock",
                                    icon = Icons.Default.QrCode2,
                                    tint = ElectricCyan,
                                    onClick = {
                                        haptic.tap()
                                        onOpenEnrollmentCenter()
                                    },
                                    modifier = Modifier.weight(1f).testTag("quick_qr_enrollment")
                                )
                                QuickGridTile(
                                    label = "Reports",
                                    icon = Icons.Default.Assessment,
                                    tint = LuxuryEmerald,
                                    onClick = {
                                        haptic.tap()
                                        onOpenReports()
                                    },
                                    modifier = Modifier.weight(1f).testTag("quick_reports")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuickGridTile(
                                    label = "Inventory",
                                    icon = Icons.Default.Inventory2,
                                    tint = SkyCobalt,
                                    onClick = {
                                        haptic.tap()
                                        onOpenInventory()
                                    },
                                    modifier = Modifier.weight(1f).testTag("dashboard_inventory_btn")
                                )
                                QuickGridTile(
                                    label = "Expenses",
                                    icon = Icons.Default.TrendingUp,
                                    tint = StatusCrimsonAlert,
                                    onClick = {
                                        haptic.tap()
                                        onOpenExpenses()
                                    },
                                    modifier = Modifier.weight(1f).testTag("dashboard_expenses_btn")
                                )
                                QuickGridTile(
                                    label = "EMI Calc",
                                    icon = Icons.Default.Calculate,
                                    tint = CobaltBrightBlue,
                                    onClick = {
                                        haptic.tap()
                                        onOpenEmiCalculator()
                                    },
                                    modifier = Modifier.weight(1f).testTag("dashboard_emi_calc_btn")
                                )
                                QuickGridTile(
                                    label = "Accounts",
                                    icon = Icons.Default.AccountBalanceWallet,
                                    tint = LuxuryEmerald,
                                    onClick = {
                                        haptic.tap()
                                        onOpenContactUs()
                                    },
                                    modifier = Modifier.weight(1f).testTag("dashboard_contact_us_btn")
                                )
                            }
                        }
                    }
                }

                // Collection Velocity Ring OR Interactive Empty Onboarding Card
                item(key = "executive_recovery_card", contentType = "summary_ring") {
                    if (customers.isEmpty()) {
                        LuxuryGlassCard(
                            cornerRadius = 22.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredSpringEntrance(2)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Smartphone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    text = "Welcome to Your Shop Portal",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Add your first mobile installment customer or set up your shop payment accounts to start tracking collections.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            haptic.tap()
                                            onOpenQuickCreateCustomer()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Add Client", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            onOpenContactUs()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Shop Accounts", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else {
                        LuxuryGlassCard(
                            cornerRadius = 20.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredSpringEntrance(2)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AnimatedCircularProgressRing(
                                    progress = animatedRatio,
                                    centerPrimary = "$animatedRecoveryPct%",
                                    centerSecondary = "Collected",
                                    size = 86.dp,
                                    strokeWidth = 8.dp,
                                    progressColor = LuxuryEmerald,
                                    useGoldGlow = true
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Recovery & Net Profit",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Collected: ${InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = LuxuryEmerald,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Pending: ${InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr)}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Net Profit: ${InstallmentCalculator.formatPkr(profitSummary.netProfitPkr)} • Exp: ${InstallmentCalculator.formatPkr(profitSummary.totalExpensesPkr)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (profitSummary.netProfitPkr >= 0L) LuxuryEmerald else StatusCrimsonAlert,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Live GPS Fleet Coordinate Card
                if (latestGpsCustomer != null) {
                    item(key = "latest_gps_radar_${latestGpsCustomer.id}", contentType = "gps_radar") {
                        LuxuryGlassCard(
                            cornerRadius = 18.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(latestGpsCustomer) }
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Latest Location: ${latestGpsCustomer.fullName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(
                                        label = latestGpsCustomer.customerCode,
                                        color = CrispMint
                                    )
                                }
                                GpsCoordinateRadarCard(
                                    latitude = latestGpsCustomer.lastLatitude,
                                    longitude = latestGpsCustomer.lastLongitude,
                                    accuracyMeters = latestGpsCustomer.lastLocationAccuracyM,
                                    isSharingActive = latestGpsCustomer.gpsSharingActive,
                                    lastUpdatedMs = latestGpsCustomer.lastLocationEpochMs
                                )
                            }
                        }
                    }
                }

                // KPI Metrics Grid
                item(key = "kpi_section_header", contentType = "section_header") {
                    Text(
                        text = "Portfolio Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item(key = "kpi_row_portfolio", contentType = "kpi_row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Total Portfolio",
                            value = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                            subtitle = "${m.totalMobileSalesCount} financed",
                            icon = Icons.Default.ShoppingBag,
                            accentColor = CobaltBrightBlue,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Total Collected",
                            value = InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr),
                            subtitle = "Down + EMI",
                            icon = Icons.Default.Payments,
                            accentColor = LuxuryEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "kpi_row_pending_customers", contentType = "kpi_row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Pending Balance",
                            value = InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr),
                            subtitle = "Remaining total",
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = SkyCobalt,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Total Clients",
                            value = m.totalCustomers.toString(),
                            subtitle = "${m.activeCustomers} active",
                            icon = Icons.Default.Group,
                            accentColor = CobaltBrightBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "kpi_row_down_today", contentType = "kpi_row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Down Payments",
                            value = InstallmentCalculator.formatPkr(m.totalDownPaymentsPkr),
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Due Today",
                            value = m.todaysInstallmentsCount.toString(),
                            subtitle = "${m.upcomingInstallmentsCount} next 7d",
                            icon = Icons.Default.EventAvailable,
                            accentColor = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "kpi_row_overdue_completed", contentType = "kpi_row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Overdue",
                            value = m.overdueInstallmentsCount.toString(),
                            icon = Icons.Default.Warning,
                            accentColor = StatusCrimsonAlert,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Completed",
                            value = m.completedInstallmentsCount.toString(),
                            icon = Icons.Default.CheckCircle,
                            accentColor = StatusVerifiedGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "dca_fleet_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Device Protection Status",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = "$liveGpsCount Live GPS",
                            color = if (liveGpsCount > 0) StatusVerifiedGreen else StatusSlateReleased
                        )
                    }
                }

                item(key = "dca_fleet_stats", contentType = "kpi_row") {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (maxWidth < 360.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiStatCard(
                                        title = "Managed Phones",
                                        value = m.activeManagedDevices.toString(),
                                        icon = Icons.Default.Devices,
                                        accentColor = StatusVerifiedGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiStatCard(
                                        title = "Locked Phones",
                                        value = m.lockedDevices.toString(),
                                        icon = Icons.Default.Lock,
                                        accentColor = StatusCrimsonAlert,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                KpiStatCard(
                                    title = "Released",
                                    value = m.releasedDevices.toString(),
                                    icon = Icons.Default.LockOpen,
                                    accentColor = StatusSlateReleased,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiStatCard(
                                    title = "Managed",
                                    value = m.activeManagedDevices.toString(),
                                    icon = Icons.Default.Devices,
                                    accentColor = StatusVerifiedGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "Locked",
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
                    }
                }

                // Quick Customer & Lock Controls
                if (customers.isNotEmpty()) {
                    item(key = "quick_finder_header", contentType = "search_filter") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Quick Customer & Lock Control",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = dashboardSearch,
                                onValueChange = { dashboardSearch = it },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                label = { Text("Search customer, IMEI, or phone") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_quick_search_input")
                            )
                            val quickFilterOptions = remember {
                                listOf(
                                    "ALL" to "All",
                                    "DUE_TODAY" to "Due Today",
                                    "OVERDUE" to "Overdue",
                                    "LOCKED" to "Locked",
                                    "GPS" to "Live GPS"
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    items = quickFilterOptions,
                                    key = { (filterKey, _) -> filterKey },
                                    contentType = { "filter_chip" }
                                ) { (key, lbl) ->
                                    FilterChip(
                                        selected = quickFilter == key,
                                        onClick = { quickFilter = key },
                                        label = { Text(lbl, maxLines = 1) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = quickCustomers,
                        key = { "quick_${it.id}" },
                        contentType = { "quick_customer_card" }
                    ) { cust ->
                        val isLocked = cust.deviceLockStatus == DeviceLockStatus.LOCKED.name
                        val isReleased = cust.deviceLockStatus == DeviceLockStatus.RELEASED.name
                        LuxuryGlassCard(
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(cust) }
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "${cust.fullName} • ${cust.customerCode}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${cust.mobileBrand} ${cust.mobileModel} • Rem ${InstallmentCalculator.formatPkr(cust.remainingBalancePkr)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(cust.deviceLockStatus, statusColorFor(cust.deviceLockStatus))
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!isReleased) {
                                        Button(
                                            onClick = {
                                                haptic.heavyAction()
                                                onToggleDeviceLock(cust, !isLocked)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isLocked) StatusVerifiedGreen else StatusCrimsonAlert
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .subtlePressScale()
                                                .testTag("dashboard_toggle_lock_${cust.customerCode}")
                                        ) {
                                            Icon(
                                                if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isLocked) "Unlock" else "Lock Phone", maxLines = 1)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            val shopTitle = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
                                            val dueText = InstallmentCalculator.formatPkr(
                                                cust.monthlyInstallmentPkr.coerceAtMost(cust.remainingBalancePkr).coerceAtLeast(cust.overdueAmountPkr)
                                            )
                                            val msg = "Assalam-o-Alaikum ${cust.fullName}, gentle reminder from $shopTitle: your installment of $dueText for ${cust.mobileBrand} ${cust.mobileModel} (${cust.customerCode}) is due on ${formatDateShort(cust.nextPaymentDateEpochMs)}. Please pay on time to avoid auto-lock."
                                            launchActivitySafely(context, buildWhatsAppIntent(cust.primaryPhone, msg), onActionMessage)
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("dashboard_quick_whatsapp_${cust.customerCode}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("WhatsApp", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            launchActivitySafely(context, buildDialIntent(cust.primaryPhone), onActionMessage)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Call", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Overdue & Action Watchlist
                item(key = "overdue_watchlist_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overdue Watchlist",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = "${overdueCustomers.size} Flagged",
                            color = if (overdueCustomers.isEmpty()) StatusVerifiedGreen else StatusCrimsonAlert
                        )
                    }
                }

                if (overdueCustomers.isEmpty()) {
                    item(key = "overdue_empty_card", contentType = "empty_state") {
                        LuxuryGlassCard(cornerRadius = 16.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.EventRepeat, contentDescription = null, tint = StatusVerifiedGreen)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "All installment accounts are up to date with zero overdue alerts.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = overdueCustomers,
                        key = { "overdue_${it.id}" },
                        contentType = { "overdue_customer_card" }
                    ) { customer ->
                        val isLocked = customer.deviceLockStatus == DeviceLockStatus.LOCKED.name
                        val shopTitle = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
                        val countdown = formatDueCountdown(
                            nextDueEpochMs = customer.nextPaymentDateEpochMs,
                            gracePeriodDays = customer.gracePeriodDays,
                            remainingBalancePkr = customer.remainingBalancePkr
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, StatusCrimsonAlert.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCustomer(customer) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${customer.fullName} (${customer.customerCode})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${customer.mobileBrand} ${customer.mobileModel} • Due ${formatDateShort(customer.nextPaymentDateEpochMs)} • $countdown",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusPill(customer.financingStatus, statusColorFor(customer.financingStatus))
                                    StatusPill(customer.deviceLockStatus, statusColorFor(customer.deviceLockStatus))
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.tap()
                                            onSendReminder(customer)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Remind", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            val dueText = InstallmentCalculator.formatPkr(
                                                customer.overdueAmountPkr.coerceAtLeast(customer.monthlyInstallmentPkr)
                                            )
                                            val msg = "Assalam-o-Alaikum ${customer.fullName}, your installment of $dueText for ${customer.mobileBrand} ${customer.mobileModel} ($shopTitle) is overdue."
                                            launchActivitySafely(context, buildWhatsAppIntent(customer.primaryPhone, msg), onActionMessage)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("WhatsApp", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            launchActivitySafely(context, buildDialIntent(customer.primaryPhone), onActionMessage)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Call", maxLines = 1)
                                    }
                                    val isReleasedOrPaidOff = customer.remainingBalancePkr <= 0L ||
                                        customer.financingStatus == FinancingStatus.COMPLETED.name ||
                                        customer.deviceLockStatus == DeviceLockStatus.RELEASED.name
                                    Button(
                                        onClick = {
                                            haptic.heavyAction()
                                            onToggleDeviceLock(customer, !isLocked)
                                        },
                                        enabled = isLocked || !isReleasedOrPaidOff,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isLocked) StatusVerifiedGreen else StatusCrimsonAlert
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                isLocked -> "Unlock"
                                                isReleasedOrPaidOff -> "Released"
                                                else -> "Lock"
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            quickReceiveCustomer?.let { targetCustomer ->
                RecordPaymentDialog(
                    defaultAmount = targetCustomer.monthlyInstallmentPkr.coerceAtMost(targetCustomer.remainingBalancePkr),
                    maxAmountPkr = targetCustomer.remainingBalancePkr,
                    onDismiss = { quickReceiveCustomer = null },
                    onConfirm = { amt, method, ref, notes, verify ->
                        quickReceiveCustomer = null
                        onRecordQuickPayment(
                            targetCustomer,
                            amt,
                            System.currentTimeMillis(),
                            method,
                            ref,
                            notes,
                            verify,
                            null
                        )
                    },
                    onConfirmKhata = { amt, paidAt, method, ref, notes, verify, _, _, proofUri ->
                        quickReceiveCustomer = null
                        onRecordQuickPayment(
                            targetCustomer,
                            amt,
                            paidAt,
                            method,
                            ref,
                            notes,
                            verify,
                            proofUri
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickGridTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .subtlePressScale()
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
