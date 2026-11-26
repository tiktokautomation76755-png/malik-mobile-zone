package com.example.ui.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
import com.example.data.model.ExpenseRecord
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.PaymentRecord
import com.example.export.StorageHealthStats
import com.example.ui.components.BusinessContactInfo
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
import com.example.ui.theme.BlackTitaniumGradient
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.CrispMint
import com.example.ui.theme.CrispOffWhite
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBorderStrong
import com.example.ui.theme.GoldHairlineBorder
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RoyalMidnightBlack
import com.example.ui.theme.SlateMutedText
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusSlateReleased
import com.example.ui.theme.StatusVerifiedGreen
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
    onOpenReleaseManager: () -> Unit = {},
    expensesState: UiState<List<ExpenseRecord>> = UiState.Success(emptyList()),
    onOpenInventory: () -> Unit = {},
    onOpenExpenses: () -> Unit = {},
    onOpenEmiCalculator: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    var dashboardSearch by remember { mutableStateOf("") }
    var quickFilter by remember { mutableStateOf("ALL") }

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
            val collectionRatio = remember(m.totalSalesRevenuePkr, m.totalPaymentsReceivedPkr) {
                if (m.totalSalesRevenuePkr > 0L) {
                    (m.totalPaymentsReceivedPkr.toFloat() / m.totalSalesRevenuePkr.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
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
                item(key = "admin_hero_card", contentType = "hero") {
                    // Royal Midnight Black & 24K Champagne Gold Executive Hero Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, GoldBorderStrong, RoundedCornerShape(22.dp))
                            .staggeredSpringEntrance(0)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_finance_hero_1795438940172),
                            contentDescription = "Admin dashboard header",
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(RoyalMidnightBlack.copy(alpha = 0.95f), Color(0xD9111521))
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = businessContact.shopName.ifBlank { "SMART MOBILE FINANCE" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = MonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Total Financed • ${m.totalMobileSalesCount} Handsets",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFD5F2E5),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = {
                                            haptic.tap()
                                            onOpenAdminSettings()
                                        },
                                        modifier = Modifier.testTag("dashboard_settings_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Admin Profile and Settings",
                                            tint = Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptic.tap()
                                            onOpenNotifications()
                                        },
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
                }

                if (tamperCustomers.isNotEmpty()) {
                    val flagged = tamperCustomers.first()
                    item(key = "tamper_alert_banner", contentType = "alert_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF331117),
                            border = BorderStroke(1.dp, StatusCrimsonAlert),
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
                                Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFFCA5A5))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${tamperCustomers.size} Security Tamper Alert(s)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${flagged.fullName}: ${flagged.tamperReason.ifBlank { "Device protection tamper detected" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFFEE2E2),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Automated Overdue Alert Banner with Direct WhatsApp & Call
                if (overdueCustomers.isNotEmpty()) {
                    val urgent = overdueCustomers.first()
                    val shopTitle = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
                    item(key = "overdue_alert_banner", contentType = "alert_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF2B0F13),
                            border = BorderStroke(1.dp, StatusCrimsonAlert.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredSpringEntrance(1)
                                .testTag("dashboard_overdue_banner")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFCA5A5))
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "${overdueCustomers.size} Overdue Installment Alert(s)",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Priority: ${urgent.fullName} • ${InstallmentCalculator.formatPkr(urgent.overdueAmountPkr.coerceAtLeast(urgent.monthlyInstallmentPkr))}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFFEE2E2),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.tap()
                                            val dueText = InstallmentCalculator.formatPkr(
                                                urgent.overdueAmountPkr.coerceAtLeast(urgent.monthlyInstallmentPkr)
                                            )
                                            val msg = "Assalam-o-Alaikum ${urgent.fullName}, your installment of $dueText for ${urgent.mobileBrand} ${urgent.mobileModel} ($shopTitle) is overdue. Please settle promptly to keep your phone unlocked."
                                            launchActivitySafely(
                                                context,
                                                buildWhatsAppIntent(urgent.primaryPhone, msg),
                                                onActionMessage
                                            )
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("WhatsApp", maxLines = 1)
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.tap()
                                            launchActivitySafely(
                                                context,
                                                buildDialIntent(urgent.primaryPhone),
                                                onActionMessage
                                            )
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Call", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            onSendReminder(urgent)
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp), tint = GoldAccent)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Send Alert", color = GoldAccent, maxLines = 1)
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
                                    text = "Cloud free-tier storage is ${(storageStats.usageFraction * 100).toInt()}% full. Tap to manage cache safely.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Prominent 24K Champagne Gold Pill CTA for In-App Customer Login + Contract Creation
                item(key = "quick_create_customer_cta", contentType = "primary_cta") {
                    LuxuryGoldButton(
                        onClick = {
                            haptic.tap()
                            onOpenQuickCreateCustomer()
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("quick_create_customer_account")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "+ Add Customer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Quick Actions (Responsive for 320dp–360dp phones)
                item(key = "quick_actions_row", contentType = "action_row") {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val isNarrow = maxWidth < 360.dp
                        if (isNarrow) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { haptic.tap(); onOpenRegisterCustomer() },
                                    modifier = Modifier.height(48.dp).subtlePressScale().testTag("quick_register_customer"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("New Sale", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { haptic.tap(); onOpenEnrollmentCenter() },
                                    modifier = Modifier.height(48.dp).subtlePressScale().testTag("quick_qr_enrollment"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("DCA & QR", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { haptic.tap(); onOpenReports() },
                                    modifier = Modifier.height(48.dp).subtlePressScale().testTag("quick_reports"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Reports", maxLines = 1)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { haptic.tap(); onOpenRegisterCustomer() },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .subtlePressScale()
                                        .testTag("quick_register_customer"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("New Sale", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = { haptic.tap(); onOpenEnrollmentCenter() },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .subtlePressScale()
                                        .testTag("quick_qr_enrollment"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("DCA & QR", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                FilledTonalButton(
                                    onClick = { haptic.tap(); onOpenReports() },
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .subtlePressScale()
                                        .testTag("quick_reports"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Reports", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                item(key = "shop_operations_row", contentType = "action_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { haptic.tap(); onOpenInventory() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GoldHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_inventory_btn")
                        ) {
                            Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Inventory", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { haptic.tap(); onOpenExpenses() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GoldHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_expenses_btn")
                        ) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Expenses", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { haptic.tap(); onOpenEmiCalculator() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GoldHairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_emi_calc_btn")
                        ) {
                            Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EMI Calc", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Collection Velocity Ring + Executive Portfolio Health Card
                item(key = "executive_recovery_card", contentType = "summary_ring") {
                    LuxuryGlassCard(
                        cornerRadius = 18.dp,
                        borderColor = GoldBorderStrong,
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
                                progress = collectionRatio,
                                centerPrimary = "${(collectionRatio * 100).toInt()}%",
                                centerSecondary = "Collected",
                                size = 88.dp,
                                strokeWidth = 8.dp,
                                progressColor = LuxuryEmerald,
                                useGoldGlow = true
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Executive Recovery Summary",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Collected: ${InstallmentCalculator.formatPkr(m.totalPaymentsReceivedPkr)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = MonoFontFamily,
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
                                        fontFamily = MonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Net Profit: ${InstallmentCalculator.formatPkr(profitSummary.netProfitPkr)} • Exp: ${InstallmentCalculator.formatPkr(profitSummary.totalExpensesPkr)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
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

                // Contact Us & Payment Accounts Quick Entry Card
                item(key = "contact_accounts_entry", contentType = "entry_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, GoldHairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptic.tap()
                                onOpenContactUs()
                            }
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
                                        text = "Owner: ${businessContact.ownerName.ifBlank { "Not configured" }} • Wallets & Bank",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

                // App Updates & OTA Release Manager Entry Card
                item(key = "ota_release_manager_entry", contentType = "entry_card") {
                    LuxuryGlassCard(
                        cornerRadius = 18.dp,
                        borderColor = GoldHairlineBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.tap()
                                onOpenReleaseManager()
                            }
                            .subtlePressScale()
                            .testTag("dashboard_release_manager_btn")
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
                                    color = ChampagneGold.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.SystemUpdate,
                                            contentDescription = "App Updates and Release Manager",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "App Updates & Release Manager",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Publish new signed APK updates directly to all users",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Open Release Manager",
                                tint = MaterialTheme.colorScheme.primary
                            )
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
                                        text = "Latest Live GPS Ping: ${latestGpsCustomer.fullName}",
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
                        text = "Portfolio & Revenue Overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item(key = "kpi_row_portfolio", contentType = "kpi_row") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard(
                            title = "Total Portfolio (PKR)",
                            value = InstallmentCalculator.formatPkr(m.totalSalesRevenuePkr),
                            subtitle = "${m.totalMobileSalesCount} financed",
                            icon = Icons.Default.ShoppingBag,
                            accentColor = ChampagneGold,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Collected (PKR)",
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
                            title = "Pending (PKR)",
                            value = InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr),
                            subtitle = "Outstanding balance",
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = StatusAmberDue,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Total Customers",
                            value = m.totalCustomers.toString(),
                            subtitle = "${m.activeCustomers} active",
                            icon = Icons.Default.Group,
                            accentColor = ChampagneGold,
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
                            title = "Today's Installments",
                            value = m.todaysInstallmentsCount.toString(),
                            subtitle = "${m.upcomingInstallmentsCount} upcoming (7d)",
                            icon = Icons.Default.EventAvailable,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "kpi_row_overdue_completed", contentType = "kpi_row") {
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

                item(key = "dca_fleet_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Device Control Fleet (DCA)",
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
                                }
                                KpiStatCard(
                                    title = "Released Devices",
                                    value = m.releasedDevices.toString(),
                                    icon = Icons.Default.LockOpen,
                                    accentColor = StatusSlateReleased,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiStatCard(
                                    title = "Active",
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

                // Interactive Customer Quick Finder & One-Tap Lock Controls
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
                                        label = { Text(lbl) },
                                        modifier = Modifier.height(48.dp)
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
                                                .height(48.dp)
                                                .subtlePressScale()
                                                .testTag("dashboard_toggle_lock_${cust.customerCode}")
                                        ) {
                                            Icon(
                                                if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isLocked) "Unlock" else "One-Tap Lock", maxLines = 1)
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
                                            .height(48.dp)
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
                                        modifier = Modifier.height(48.dp)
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

                // Overdue & Grace Watchlist
                item(key = "overdue_watchlist_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overdue & Action Watchlist",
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
                                    text = "No overdue installments right now. Register a new mobile sale or monitor upcoming due dates.",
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
                                        modifier = Modifier.height(48.dp)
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
                                        modifier = Modifier.height(48.dp)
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
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Call", maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            haptic.heavyAction()
                                            onToggleDeviceLock(customer, !isLocked)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isLocked) StatusVerifiedGreen else StatusCrimsonAlert
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(
                                            if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isLocked) "Unlock" else "Lock", maxLines = 1)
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
