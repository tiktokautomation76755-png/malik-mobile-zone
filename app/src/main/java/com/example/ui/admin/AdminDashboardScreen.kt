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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceLockStatus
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
import com.example.ui.theme.CrispMint
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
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
    onActionMessage: (String) -> Unit = {}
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
            val m = metricsCalculator(customers, payments)
            val now = System.currentTimeMillis()
            val overdueCustomers = customers.filter {
                !it.archived && it.remainingBalancePkr > 0L &&
                    (it.financingStatus == FinancingStatus.OVERDUE.name ||
                        InstallmentCalculator.computeOverdueStatus(it, now).first == FinancingStatus.OVERDUE)
            }
            val collectionRatio = if (m.totalSalesRevenuePkr > 0L) {
                (m.totalPaymentsReceivedPkr.toFloat() / m.totalSalesRevenuePkr.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val latestGpsCustomer = customers
                .filter { !it.archived && it.lastLatitude != null && it.lastLongitude != null }
                .maxByOrNull { it.lastLocationEpochMs ?: 0L }

            val q = dashboardSearch.trim().lowercase()
            val quickCustomers = customers.filter { c ->
                val matchFilter = when (quickFilter) {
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
            }.take(4)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    // Luxury Midnight Obsidian + Deep Emerald Executive Hero Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, GoldAccent.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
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
                                        listOf(ObsidianBg.copy(alpha = 0.94f), Color(0xCC0B3B2E))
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
                                        text = businessContact.shopName.ifBlank { "MALIK MOBILE ZONE" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldAccent,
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

                // Automated Overdue Alert Banner with Direct WhatsApp & Call
                if (overdueCustomers.isNotEmpty()) {
                    val urgent = overdueCustomers.first()
                    val shopTitle = businessContact.shopName.ifBlank { "Malik Mobile Zone" }
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF2B0F13)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StatusCrimsonAlert.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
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

                // Quick Actions (Responsive for 320dp–360dp phones)
                item {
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

                // Collection Velocity Ring + Executive Portfolio Health Card
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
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
                                progressColor = CrispMint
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
                                    color = CrispMint,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Outstanding: ${InstallmentCalculator.formatPkr(m.totalRemainingBalancePkr)}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
                                        text = "Owner: ${businessContact.ownerName.ifBlank { BusinessContactInfo.OWNER_NAME }} • JazzCash & Easypaisa",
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

                // Live GPS Fleet Coordinate Card
                if (latestGpsCustomer != null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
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
                    val liveGpsCount = customers.count {
                        !it.archived && it.lastLatitude != null && it.lastLongitude != null && it.gpsSharingActive
                    }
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

                item {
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
                    item {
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
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "ALL" to "All Active",
                                        "OVERDUE" to "Overdue",
                                        "LOCKED" to "Locked",
                                        "GPS" to "Live GPS"
                                    )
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

                    items(quickCustomers, key = { "quick_${it.id}" }) { cust ->
                        val isLocked = cust.deviceLockStatus == DeviceLockStatus.LOCKED.name
                        val isReleased = cust.deviceLockStatus == DeviceLockStatus.RELEASED.name
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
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
                item {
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
                        val isLocked = customer.deviceLockStatus == DeviceLockStatus.LOCKED.name
                        val shopTitle = businessContact.shopName.ifBlank { "Malik Mobile Zone" }
                        val countdown = formatDueCountdown(
                            nextDueEpochMs = customer.nextPaymentDateEpochMs,
                            gracePeriodDays = customer.gracePeriodDays,
                            remainingBalancePkr = customer.remainingBalancePkr
                        )
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, StatusCrimsonAlert.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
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
