package com.example.ui.customer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.CustomerDocType
import com.example.data.model.CustomerDocument
import com.example.data.model.CustomerRecord
import com.example.data.model.DcaProviderType
import com.example.data.model.DeviceLockStatus
import com.example.data.model.FinancingStatus
import com.example.data.model.InstallmentCalculator
import com.example.data.model.KhataEntryType
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentRecord
import com.example.dca.DeviceControlManager
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.LocalDpcStatus
import com.example.dca.LockMonitorService
import com.example.export.ReportExporter
import com.example.location.LocationTrackingManager
import com.example.ui.admin.UiState
import com.example.ui.lock.DeviceLockOverlay
import com.example.ui.components.AgreementTermsContent
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.BusinessContactInfo
import com.example.ui.components.ContactAndPaymentScreen
import com.example.ui.components.ExitConfirmationDialog
import com.example.ui.components.FullScreenKycImageDialog
import com.example.ui.components.GpsCoordinateRadarCard
import com.example.ui.components.SignaturePadCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatDueCountdown
import com.example.ui.components.launchActivitySafely
import com.example.ui.components.statusColorFor
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AnimatedCircularProgressRing
import com.example.ui.theme.AppMotion
import com.example.ui.theme.BrandLoadingView
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.CrispMint
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HeroPortfolioGradient
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.MutedSlateDark
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.PlatinumBlueTint
import com.example.ui.theme.PlatinumWhite
import com.example.ui.theme.SkyCobalt
import com.example.ui.theme.SlateBorderDark
import com.example.ui.theme.SlateCardGradient
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.TealEmerald
import com.example.ui.theme.ThemeToggleIconButton
import com.example.ui.theme.neoBankBorderColor
import com.example.ui.theme.rememberAppHaptic
import com.example.ui.theme.staggeredSpringEntrance
import com.example.ui.theme.subtlePressScale
import kotlinx.coroutines.launch

private const val ROUTE_CUSTOMER_HOME = "customer_home"
private const val ROUTE_CUSTOMER_PAYMENTS = "customer_payments"
private const val ROUTE_CUSTOMER_AGREEMENT = "customer_agreement"
private const val ROUTE_CUSTOMER_DEVICE_GPS = "customer_device_gps"
private const val ROUTE_CUSTOMER_ALERTS = "customer_alerts"
private const val ROUTE_CUSTOMER_CONTACT_US = "customer_contact_us"

private enum class CustomerTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    OVERVIEW(ROUTE_CUSTOMER_HOME, "Home", Icons.Default.Home, "customer_tab_overview"),
    PAYMENTS(ROUTE_CUSTOMER_PAYMENTS, "Payments", Icons.Default.Payments, "customer_tab_payments"),
    AGREEMENT(ROUTE_CUSTOMER_AGREEMENT, "Agreement", Icons.Default.Description, "customer_tab_agreement"),
    DEVICE_GPS(ROUTE_CUSTOMER_DEVICE_GPS, "Security", Icons.Default.Security, "customer_tab_device_gps"),
    ALERTS(ROUTE_CUSTOMER_ALERTS, "Alerts", Icons.Default.Notifications, "customer_tab_alerts")
}

@Composable
fun CustomerPortalScreen(
    viewModel: CustomerViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val customerState by viewModel.customerState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.paymentsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val customerDocs by viewModel.customerDocs.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val localDpcStatus by viewModel.localDpcStatus.collectAsStateWithLifecycle()
    val businessContact by viewModel.businessContactState.collectAsStateWithLifecycle()

    val customer = (customerState as? UiState.Success)?.data
    LaunchedEffect(customer, businessContact) {
        viewModel.syncPolicyAndEnforceProtection(context, customer, businessContact)
        customer?.id?.let { viewModel.loadCustomerDocuments(it) }
    }

    val policyStore = remember(context) { DpcLocalPolicyStore(context.applicationContext) }
    var policySnapshot by remember { mutableStateOf(policyStore.readSnapshot()) }
    DisposableEffect(policyStore) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            policySnapshot = policyStore.readSnapshot()
        }
        policyStore.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { policyStore.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val shouldEnforceRealtimeLock = customer?.deviceLockStatus != DeviceLockStatus.RELEASED.name &&
        !policySnapshot.isBypassActive() &&
        (policySnapshot.shouldEnforceLock() ||
            customer?.isLocked == true ||
            customer?.deviceLockStatus == DeviceLockStatus.LOCKED.name)

    if (shouldEnforceRealtimeLock) {
        val effectiveSnapshot = if (customer != null && (customer.isLocked || customer.deviceLockStatus == DeviceLockStatus.LOCKED.name) && !policySnapshot.isLocked) {
            policySnapshot.copy(
                customerId = customer.id,
                customerCode = customer.customerCode,
                customerFullName = customer.fullName,
                customerPhone = customer.primaryPhone,
                remainingBalancePkr = customer.remainingBalancePkr,
                monthlyInstallmentPkr = customer.monthlyInstallmentPkr,
                deviceLockStatus = DeviceLockStatus.LOCKED.name,
                isLocked = true
            )
        } else {
            policySnapshot
        }
        DeviceLockOverlay(
            snapshot = effectiveSnapshot,
            onUnlocked = { policySnapshot = policyStore.readSnapshot() }
        )
        return
    }

    CustomerPortalContent(
        customerState = customerState,
        paymentsState = paymentsState,
        notificationsState = notificationsState,
        customerDocs = customerDocs,
        localDpcStatus = localDpcStatus,
        statusBanner = statusBanner,
        onClearBanner = viewModel::clearBanner,
        onAcceptAgreement = { cust -> viewModel.signFinancingAgreement(cust) },
        onRefreshDpc = { cust -> viewModel.syncPolicyAndEnforceProtection(context, cust, businessContact) },
        onToggleConsent = { cust, granted -> viewModel.updateGpsConsent(context, cust, granted) },
        onSyncGps = { cust -> viewModel.syncCurrentGpsLocation(context, cust) },
        onReleaseWithPin = { cust, pin -> viewModel.releaseWithMasterPin(context, cust, pin) },
        onMarkAlertRead = viewModel::markNotificationRead,
        onSubmitDispute = viewModel::submitDisputeReview,
        onSignOut = onSignOut,
        businessContact = businessContact,
        onSignAgreementWithSignature = { cust, bmp -> viewModel.signAgreementWithSignature(cust, bmp) },
        onSubmitPaymentProof = { cust, amt, method, ref, notes, uri ->
            viewModel.submitPaymentProof(context, cust, amt, method, ref, notes, uri)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerPortalContent(
    customerState: UiState<CustomerRecord?>,
    paymentsState: UiState<List<PaymentRecord>>,
    notificationsState: UiState<List<AppNotification>>,
    customerDocs: List<CustomerDocument>,
    localDpcStatus: LocalDpcStatus?,
    statusBanner: String?,
    onClearBanner: () -> Unit,
    onAcceptAgreement: (CustomerRecord) -> Unit,
    onRefreshDpc: (CustomerRecord) -> Unit,
    onToggleConsent: (CustomerRecord, Boolean) -> Unit,
    onSyncGps: (CustomerRecord) -> Unit,
    onReleaseWithPin: (CustomerRecord, String) -> Result<String> = { _, _ -> Result.failure(IllegalStateException("Unavailable")) },
    onMarkAlertRead: (String) -> Unit,
    onSubmitDispute: (CustomerRecord, PaymentRecord?, String, String) -> Unit = { _, _, _, _ -> },
    onSignOut: () -> Unit,
    onExitApp: (() -> Unit)? = null,
    businessContact: com.example.data.model.BusinessContactConfig = com.example.data.model.BusinessContactConfig(),
    onSignAgreementWithSignature: ((CustomerRecord, Bitmap?) -> Unit)? = null,
    onSubmitPaymentProof: ((CustomerRecord, Long, PaymentMethod, String, String, Uri?) -> Unit)? = null
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_CUSTOMER_HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showExitDialog by remember { mutableStateOf(false) }

    val customer = (customerState as? UiState.Success)?.data
    val activeCustomer = customer?.takeIf { !it.archived && it.portalAccessEnabled }
    val isOnMainDashboard = currentRoute == ROUTE_CUSTOMER_HOME || activeCustomer == null

    BackHandler(enabled = isOnMainDashboard) {
        showExitDialog = true
    }

    if (showExitDialog) {
        ExitConfirmationDialog(
            onConfirmExit = {
                showExitDialog = false
                if (onExitApp != null) {
                    onExitApp()
                } else {
                    (context as? Activity)?.finish()
                }
            },
            onDismiss = { showExitDialog = false }
        )
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearBanner()
        }
    }

    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val unreadAlerts = notifications.count { !it.readStatus }
    val showPortalChrome = activeCustomer != null && currentRoute != ROUTE_CUSTOMER_CONTACT_US

    val navigateToTab: (CustomerTab) -> Unit = { tab ->
        if (tab == CustomerTab.OVERVIEW) {
            navController.navigate(ROUTE_CUSTOMER_HOME) {
                popUpTo(ROUTE_CUSTOMER_HOME) { inclusive = false }
                launchSingleTop = true
            }
        } else {
            navController.navigate(tab.route) {
                launchSingleTop = true
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                if (currentRoute != ROUTE_CUSTOMER_CONTACT_US) {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = businessContact.shopName.ifBlank { "Customer Portal" },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                customer?.customerCode?.takeIf { it.isNotBlank() }?.let { code ->
                                    Text(
                                        text = code,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                        actions = {
                            ThemeToggleIconButton()
                            IconButton(
                                onClick = {
                                    navController.navigate(ROUTE_CUSTOMER_CONTACT_US) {
                                        launchSingleTop = true
                                    }
                                },
                                modifier = Modifier.testTag("customer_topbar_contact_btn")
                            ) {
                                Icon(Icons.Default.ContactPhone, contentDescription = "Contact Us & Payments")
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("customer_sign_out_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showPortalChrome && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CustomerTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab) },
                                colors = navColors,
                                icon = {
                                    if (tab == CustomerTab.ALERTS && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadAlerts.toString()) } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (currentRoute == tab.route) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
            ) {
                if (showPortalChrome && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CustomerTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab) },
                                colors = railColors,
                                icon = {
                                    if (tab == CustomerTab.ALERTS && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadAlerts.toString()) } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (currentRoute == tab.route) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (customerState) {
                        is UiState.Loading -> DashboardShimmerSkeleton()
                        is UiState.Error -> Box(
                            Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = customerState.message,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        is UiState.Success -> {
                            val cust = customer
                            if (cust == null) {
                                Box(
                                    Modifier.fillMaxSize().padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Your contract record is not currently linked. Contact the shop administrator.")
                                }
                            } else if (cust.archived || !cust.portalAccessEnabled) {
                                UnlinkedCustomerScreen(
                                    signedInEmail = cust.customerEmail.ifBlank { "(Customer Account)" },
                                    onRetryLookup = { onRefreshDpc(cust) },
                                    onSignOut = onSignOut,
                                    accountUid = cust.customerUid,
                                    isSuspended = true
                                )
                            } else {
                                val payments = (paymentsState as? UiState.Success)?.data ?: emptyList()
                                NavHost(
                                    navController = navController,
                                    startDestination = ROUTE_CUSTOMER_HOME,
                                    enterTransition = { AppMotion.navEnterTransition },
                                    exitTransition = { AppMotion.navExitTransition },
                                    popEnterTransition = { AppMotion.navPopEnterTransition },
                                    popExitTransition = { AppMotion.navPopExitTransition }
                                ) {
                                    composable(ROUTE_CUSTOMER_HOME) {
                                        CustomerOverviewTab(
                                            customer = cust,
                                            docs = customerDocs,
                                            localDpcStatus = localDpcStatus,
                                            businessContact = businessContact,
                                            onOpenAgreement = {
                                                navController.navigate(ROUTE_CUSTOMER_AGREEMENT) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onOpenDeviceGps = {
                                                navController.navigate(ROUTE_CUSTOMER_DEVICE_GPS) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onOpenContactUs = {
                                                navController.navigate(ROUTE_CUSTOMER_CONTACT_US) {
                                                    launchSingleTop = true
                                                }
                                            },
                                            onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                        )
                                    }
                                    composable(ROUTE_CUSTOMER_PAYMENTS) {
                                        CustomerPaymentsTab(
                                            customer = cust,
                                            payments = payments,
                                            notifications = notifications,
                                            shopName = businessContact.shopName,
                                            onSubmitDispute = { payment, subject, reason ->
                                                onSubmitDispute(cust, payment, subject, reason)
                                            },
                                            onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                            onSubmitPaymentProof = if (onSubmitPaymentProof != null) {
                                                { amt, method, ref, notes, uri ->
                                                    onSubmitPaymentProof(cust, amt, method, ref, notes, uri)
                                                }
                                            } else null
                                        )
                                    }
                                    composable(ROUTE_CUSTOMER_AGREEMENT) {
                                        CustomerAgreementTab(
                                            customer = cust,
                                            onAcceptAgreement = { onAcceptAgreement(cust) },
                                            onSignWithSignature = if (onSignAgreementWithSignature != null) {
                                                { bmp -> onSignAgreementWithSignature(cust, bmp) }
                                            } else null
                                        )
                                    }
                                    composable(ROUTE_CUSTOMER_DEVICE_GPS) {
                                        CustomerDeviceAndGpsTab(
                                            customer = cust,
                                            localDpcStatus = localDpcStatus,
                                            onRefreshDpc = { onRefreshDpc(cust) },
                                            onToggleConsent = { granted -> onToggleConsent(cust, granted) },
                                            onSyncGps = { onSyncGps(cust) },
                                            onReleaseWithPin = { pin -> onReleaseWithPin(cust, pin) },
                                            onRequestManualReview = { subject, reason ->
                                                onSubmitDispute(cust, null, subject, reason)
                                            },
                                            onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                        )
                                    }
                                    composable(ROUTE_CUSTOMER_ALERTS) {
                                        CustomerAlertsTab(
                                            notifications = notifications,
                                            onMarkRead = onMarkAlertRead
                                        )
                                    }
                                    composable(ROUTE_CUSTOMER_CONTACT_US) {
                                        ContactAndPaymentScreen(
                                            onBack = { navController.popBackStack() },
                                            onShowConfirmation = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            contactConfig = businessContact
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerOverviewTab(
    customer: CustomerRecord,
    docs: List<CustomerDocument>,
    localDpcStatus: LocalDpcStatus? = null,
    onOpenAgreement: () -> Unit,
    onOpenDeviceGps: () -> Unit,
    onOpenContactUs: () -> Unit,
    onMessage: (String) -> Unit = {},
    businessContact: com.example.data.model.BusinessContactConfig = com.example.data.model.BusinessContactConfig()
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    val photoDoc = docs.firstOrNull { it.docType == CustomerDocType.CUSTOMER_PHOTO.name }
    var showFullPhoto by remember { mutableStateOf(false) }
    val progress = remember(customer.totalPricePkr, customer.totalPaidPkr) {
        if (customer.totalPricePkr > 0L) {
            (customer.totalPaidPkr.toFloat() / customer.totalPricePkr.toFloat()).coerceIn(0f, 1f)
        } else 1f
    }
    val shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
    val countdownLabel = remember(customer.nextPaymentDateEpochMs, customer.gracePeriodDays, customer.remainingBalancePkr) {
        formatDueCountdown(
            nextDueEpochMs = customer.nextPaymentDateEpochMs,
            gracePeriodDays = customer.gracePeriodDays,
            remainingBalancePkr = customer.remainingBalancePkr
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_overview_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Royal Cobalt & Midnight Slate Contract Card + Shield Pill
        item(key = "customer_black_titanium_card", contentType = "titanium_contract_card") {
            val isLocked = customer.deviceLockStatus == DeviceLockStatus.LOCKED.name
            val isReleased = customer.deviceLockStatus == DeviceLockStatus.RELEASED.name
            val pillLabel = when {
                isLocked -> "Device Locked"
                isReleased -> "Ownership Released"
                else -> "Device Protected"
            }
            val pillColor = when {
                isLocked -> StatusCrimsonAlert
                isReleased -> ElectricCyan
                else -> LuxuryEmerald
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, SlateBorderDark),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .staggeredSpringEntrance(0)
                    .testTag("customer_shield_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateCardGradient)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shopName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = customer.fullName,
                                style = MaterialTheme.typography.titleLarge,
                                color = PlatinumWhite,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${customer.mobileBrand} ${customer.mobileModel}".trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = PlatinumBlueTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = pillColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, pillColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.VerifiedUser,
                                    contentDescription = pillLabel,
                                    tint = pillColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = pillLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pillColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "REMAINING BALANCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSlateDark
                            )
                            Text(
                                text = InstallmentCalculator.formatPkr(customer.remainingBalancePkr),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PlatinumWhite,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Next Due: ${formatDateShort(customer.nextPaymentDateEpochMs)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PlatinumBlueTint
                            )
                        }

                        AnimatedCircularProgressRing(
                            progress = progress,
                            centerPrimary = "${(progress * 100).toInt()}%",
                            centerSecondary = "Paid",
                            size = 92.dp,
                            strokeWidth = 9.dp,
                            progressColor = CobaltBrightBlue,
                            trackColor = Color(0xFF1E293B),
                            centerTextColor = PlatinumWhite,
                            centerSubtextColor = MutedSlateDark,
                            useGoldGlow = true
                        )
                    }

                    HorizontalDivider(color = SlateBorderDark)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("MONTHLY EMI", style = MaterialTheme.typography.labelSmall, color = MutedSlateDark)
                            Text(
                                text = InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PlatinumWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("INSTALLMENTS", style = MaterialTheme.typography.labelSmall, color = MutedSlateDark)
                            Text(
                                text = "${customer.paidInstallments}/${customer.totalInstallments}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = PlatinumBlueTint,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("CONTRACT ID", style = MaterialTheme.typography.labelSmall, color = MutedSlateDark)
                            Text(
                                text = customer.customerCode,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (customer.deviceLockStatus == DeviceLockStatus.LOCKED.name ||
            customer.financingStatus == FinancingStatus.OVERDUE.name
        ) {
            item(key = "customer_overdue_lock_banner", contentType = "alert_banner") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = StatusCrimsonAlert)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (customer.deviceLockStatus == DeviceLockStatus.LOCKED.name) {
                                "Device Management Status: LOCKED due to overdue installment. Please pay your installment with the shop to restore full access."
                            } else {
                                "Installment Overdue: Please clear your due installment of ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} promptly to prevent device locking."
                            },
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else if (customer.remainingBalancePkr > 0L && customer.nextPaymentDateEpochMs > 0L) {
            val msUntilDue = customer.nextPaymentDateEpochMs - System.currentTimeMillis()
            val threeDaysMs = 3L * 24L * 60L * 60L * 1000L
            if (msUntilDue <= threeDaysMs) {
                item(key = "customer_upcoming_due_banner", contentType = "alert_banner") {
                    LuxuryGlassCard(
                        cornerRadius = 16.dp,
                        borderColor = StatusAmberDue.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("customer_due_reminder_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = StatusAmberDue)
                                Spacer(Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = countdownLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusAmberDue
                                    )
                                    Text(
                                        text = "Installment ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} due on ${formatDateShort(customer.nextPaymentDateEpochMs)}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    haptic.tap()
                                    onOpenContactUs()
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Pay Now", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (localDpcStatus != null &&
            !localDpcStatus.isDeviceOwner &&
            !localDpcStatus.isDeviceAdminActive &&
            customer.deviceLockStatus != DeviceLockStatus.RELEASED.name
        ) {
            item(key = "customer_enable_dpc_banner", contentType = "action_banner") {
                LuxuryGlassCard(
                    cornerRadius = 16.dp,
                    borderColor = neoBankBorderColor()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Enable Device Protection",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Activate Device Admin protection for your installment agreement.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = {
                                haptic.tap()
                                launchActivitySafely(
                                    context,
                                    DeviceControlManager(context).buildActivateDeviceAdminIntent(),
                                    onMessage
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("overview_enable_protection_btn")
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        if (!customer.agreementSigned) {
            item(key = "customer_sign_agreement_banner", contentType = "action_banner") {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Action Required: Sign Agreement", fontWeight = FontWeight.Bold)
                            Text("Review and sign your electronic mobile financing contract.", style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalButton(
                            onClick = {
                                haptic.tap()
                                onOpenAgreement()
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Sign")
                        }
                    }
                }
            }
        }

        // Identity & Device Hero Card
        item(key = "customer_identity_device_card", contentType = "identity_card") {
            LuxuryGlassCard(
                cornerRadius = 18.dp,
                modifier = Modifier.staggeredSpringEntrance(1)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(124.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_device_shield_1795438940141),
                            contentDescription = "Protected device financing banner",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(HeroPortfolioGradient.let { DeepSpaceNavy.copy(alpha = 0.85f) })
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterStart)) {
                                if (photoDoc != null) {
                                    Base64ImagePreview(
                                        base64Data = photoDoc.base64Data,
                                        contentDescription = "Customer photo",
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .clickable { showFullPhoto = true }
                                    )
                                } else {
                                    Surface(
                                        color = CobaltBrightBlue,
                                        shape = CircleShape,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Person, contentDescription = "Customer avatar", tint = Color.White, modifier = Modifier.size(34.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = "Holder: ${customer.fullName}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Customer ID: ${customer.customerCode}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = ElectricCyan
                                    )
                                }
                            }
                        }
                    }

                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill("Financing: ${customer.financingStatus}", statusColorFor(customer.financingStatus))
                            StatusPill("Device: ${customer.deviceLockStatus}", statusColorFor(customer.deviceLockStatus))
                        }
                        Text(
                            text = "${customer.mobileBrand} ${customer.mobileModel} (${customer.deviceConditionType})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "IMEI Number: ${customer.imei1}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = NeoBankSansFontFamily,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Text("Portal Email: ${customer.customerEmail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Complete Installment Summary Card with Animated Progress Ring & Bar
        item(key = "customer_installment_plan_card", contentType = "plan_summary") {
            LuxuryGlassCard(
                cornerRadius = 18.dp,
                modifier = Modifier.staggeredSpringEntrance(2)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("My Installment Plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = countdownLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (countdownLabel.startsWith("OVERDUE")) StatusCrimsonAlert else SkyCobalt
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${customer.paidInstallments} of ${customer.totalInstallments} installments paid",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedCircularProgressRing(
                            progress = progress,
                            centerPrimary = "${(progress * 100).toInt()}%",
                            centerSecondary = "Settled",
                            size = 84.dp,
                            strokeWidth = 8.dp,
                            progressColor = CrispMint
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = CrispMint
                    )
                    HorizontalDivider()
                    SummaryRow("Total Mobile Price", InstallmentCalculator.formatPkr(customer.totalPricePkr))
                    SummaryRow("Down Payment", InstallmentCalculator.formatPkr(customer.downPaymentPkr))
                    SummaryRow("Total Amount Paid", InstallmentCalculator.formatPkr(customer.totalPaidPkr))
                    SummaryRow("Remaining Balance", InstallmentCalculator.formatPkr(customer.remainingBalancePkr))
                    SummaryRow("Monthly Installment", InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr))
                    SummaryRow("Paid Installments", customer.paidInstallments.toString())
                    SummaryRow("Remaining Installments", customer.remainingInstallments().toString())
                    SummaryRow("Next Payment Date", formatDateShort(customer.nextPaymentDateEpochMs))
                    SummaryRow("Device Management Status", "${customer.enrollmentStatus} (${customer.deviceLockStatus})")
                    SummaryRow("Financing Status", customer.financingStatus)
                }
            }
        }

        item(key = "customer_contact_accounts_card", contentType = "entry_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, neoBankBorderColor()),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                        haptic.tap()
                        onOpenContactUs()
                    }
                    .subtlePressScale()
                    .testTag("customer_dashboard_contact_btn")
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
                                text = "Call ${businessContact.ownerName.ifBlank { "Shop Support" }} or view payment accounts",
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

        item(key = "customer_device_gps_button", contentType = "action_button") {
            OutlinedButton(
                onClick = {
                    haptic.tap()
                    onOpenDeviceGps()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .subtlePressScale()
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Device Management & GPS Settings")
            }
        }
    }

    if (showFullPhoto && photoDoc != null) {
        FullScreenKycImageDialog(
            title = "${customer.fullName} — Customer Photo",
            base64Data = photoDoc.base64Data,
            onDismiss = { showFullPhoto = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerPaymentsTab(
    customer: CustomerRecord,
    payments: List<PaymentRecord>,
    notifications: List<AppNotification> = emptyList(),
    shopName: String = "Smart Mobile Finance",
    onSubmitDispute: (PaymentRecord?, String, String) -> Unit,
    onMessage: (String) -> Unit = {},
    onSubmitPaymentProof: ((Long, PaymentMethod, String, String, Uri?) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    var disputeTarget by remember { mutableStateOf<Pair<PaymentRecord?, String>?>(null) }
    var showUploadProofDialog by remember { mutableStateOf(false) }

    val udhaarEntries = remember(notifications) {
        notifications
            .filter { it.category == "KHATA_UDHAAR" }
            .mapNotNull { InstallmentCalculator.parseUdhaarPayload(it.message) }
    }
    val khataTimeline = remember(customer, payments, udhaarEntries) {
        InstallmentCalculator.buildKhataTimeline(customer, payments, udhaarEntries)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_payments_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "customer_payments_header", contentType = "section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Payment History (${payments.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            haptic.tap()
                            disputeTarget = null to "Balance / Account Review"
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("customer_dispute_btn")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dispute")
                    }
                }

                // Customer DigiKhata Summary Card
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("Total Sale", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = InstallmentCalculator.formatPkr(customer.totalPricePkr),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                color = TealEmerald.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("Total Jama", style = MaterialTheme.typography.labelSmall, color = TealEmerald)
                                    Text(
                                        text = InstallmentCalculator.formatPkr(customer.totalPaidPkr),
                                        style = MaterialTheme.typography.labelLarge.copy(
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
                                color = if (customer.remainingBalancePkr > 0L) StatusCrimsonAlert.copy(alpha = 0.12f) else TealEmerald.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                val baqiColor = if (customer.remainingBalancePkr > 0L) StatusCrimsonAlert else TealEmerald
                                Column(Modifier.padding(10.dp)) {
                                    Text("Net Baqi", style = MaterialTheme.typography.labelSmall, color = baqiColor)
                                    Text(
                                        text = InstallmentCalculator.formatPkr(customer.remainingBalancePkr),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = NeoBankSansFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = baqiColor,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptic.tap()
                                    ReportExporter.exportCustomerKhataPdf(
                                        context = context,
                                        shopName = shopName,
                                        customer = customer,
                                        timelineRows = khataTimeline
                                    ).onSuccess { file ->
                                        val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                        launchActivitySafely(context, Intent.createChooser(share, "Share Khata PDF"), onMessage)
                                    }.onFailure { err ->
                                        onMessage(err.localizedMessage ?: "Failed generating Khata PDF.")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("customer_khata_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Khata PDF", maxLines = 1)
                            }
                            if (onSubmitPaymentProof != null && customer.remainingBalancePkr > 0L) {
                                Button(
                                    onClick = {
                                        haptic.tap()
                                        showUploadProofDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("customer_upload_proof_btn"),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload Payment Proof", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (payments.isEmpty() && udhaarEntries.isEmpty()) {
            item(key = "customer_payments_empty", contentType = "empty_state") {
                LuxuryGlassCard(cornerRadius = 16.dp) {
                    Column(Modifier.padding(18.dp)) {
                        Text("No monthly installment payments have been posted yet. Down payment recorded: ${InstallmentCalculator.formatPkr(customer.downPaymentPkr)}.")
                    }
                }
            }
        }
        items(
            items = khataTimeline,
            key = { it.id },
            contentType = { "khata_ledger_item" }
        ) { row ->
            val p = row.paymentRecord
            val entryColor = when (row.type) {
                KhataEntryType.JAMA -> TealEmerald
                KhataEntryType.UDHAAR -> StatusCrimsonAlert
                KhataEntryType.SALE_OPENING -> MaterialTheme.colorScheme.onSurface
            }
            val signPrefix = when (row.type) {
                KhataEntryType.JAMA -> "- "
                KhataEntryType.UDHAAR -> "+ "
                KhataEntryType.SALE_OPENING -> ""
            }
            LuxuryGlassCard(cornerRadius = 16.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, fontWeight = FontWeight.Bold)
                            Text(
                                text = row.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatDateTime(row.timestampEpochMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "$signPrefix${InstallmentCalculator.formatPkr(row.amountPkr)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = entryColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Baqi: ${InstallmentCalculator.formatPkr(row.runningBalancePkr)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (p != null) {
                        StatusPill(p.verificationStatus, statusColorFor(p.verificationStatus))
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (row.type != KhataEntryType.SALE_OPENING) {
                            OutlinedButton(
                                onClick = {
                                    haptic.tap()
                                    ReportExporter.exportDigitalParchiImage(context, shopName, customer, row).onSuccess { file ->
                                        val share = ReportExporter.buildShareFileIntent(context, file, "image/png")
                                        launchActivitySafely(context, Intent.createChooser(share, "Share Parchi"), onMessage)
                                    }.onFailure { err ->
                                        onMessage(err.localizedMessage ?: "Failed generating Parchi.")
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share Parchi", maxLines = 1)
                            }
                        }
                        if (p != null) {
                            OutlinedButton(
                                onClick = {
                                    haptic.tap()
                                    ReportExporter.exportPaymentReceiptPdf(context, customer, p, shopName).onSuccess { file ->
                                        val share = ReportExporter.buildShareFileIntent(context, file, "application/pdf")
                                        launchActivitySafely(context, Intent.createChooser(share, "Share Official Receipt PDF"), onMessage)
                                    }.onFailure { err ->
                                        onMessage(err.localizedMessage ?: "Failed generating receipt PDF.")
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
                                    disputeTarget = p to "Receipt ${p.receiptNumber} Dispute"
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dispute_payment_${p.receiptNumber}")
                            ) {
                                Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Review", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    disputeTarget?.let { (payment, defaultSubject) ->
        CustomerDisputeDialog(
            initialSubject = defaultSubject,
            onDismiss = { disputeTarget = null },
            onSubmit = { subject, reason ->
                disputeTarget = null
                onSubmitDispute(payment, subject, reason)
            }
        )
    }

    if (showUploadProofDialog && onSubmitPaymentProof != null) {
        var amountText by remember {
            mutableStateOf(customer.monthlyInstallmentPkr.coerceAtMost(customer.remainingBalancePkr).toString())
        }
        var selectedMethod by remember { mutableStateOf(PaymentMethod.JAZZCASH) }
        var refText by remember { mutableStateOf("") }
        var notesText by remember { mutableStateOf("") }
        var receiptUri by remember { mutableStateOf<Uri?>(null) }
        var proofError by remember { mutableStateOf<String?>(null) }

        val proofPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) receiptUri = uri }

        AlertDialog(
            onDismissRequest = { showUploadProofDialog = false },
            modifier = Modifier.testTag("customer_upload_proof_dialog"),
            title = { Text("Submit Payment Proof") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter(Char::isDigit); proofError = null },
                        label = { Text("Paid Amount (Rs.) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("proof_amount_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.entries.forEach { method ->
                            androidx.compose.material3.FilterChip(
                                selected = selectedMethod == method,
                                onClick = { selectedMethod = method },
                                label = { Text(method.shortLabel, maxLines = 1) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = refText,
                        onValueChange = { refText = it; proofError = null },
                        label = { Text("Transaction ID / TID / IBFT Ref *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("proof_ref_input")
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("proof_pick_image_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (receiptUri != null) "Screenshot Attached (Change)" else "Attach Receipt Screenshot")
                    }
                    proofError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toLongOrNull() ?: 0L
                        when {
                            amt <= 0L -> proofError = "Enter a valid paid amount."
                            amt > customer.remainingBalancePkr -> proofError = "Amount exceeds remaining balance."
                            refText.trim().length < 3 -> proofError = "Enter the transaction reference / TID."
                            else -> {
                                showUploadProofDialog = false
                                onSubmitPaymentProof(amt, selectedMethod, refText.trim(), notesText.trim(), receiptUri)
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_upload_proof_btn")
                ) { Text("Submit Proof") }
            },
            dismissButton = {
                TextButton(onClick = { showUploadProofDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CustomerAgreementTab(
    customer: CustomerRecord,
    onAcceptAgreement: () -> Unit,
    onSignWithSignature: ((Bitmap?) -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "customer_agreement_card", contentType = "agreement_card") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AgreementTermsContent(customer)
                    HorizontalDivider()
                    if (customer.agreementSigned) {
                        Surface(
                            color = StatusVerifiedGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusVerifiedGreen)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Electronically Accepted & Signed (${customer.agreementVersion}) on ${formatDateTime(customer.agreementSignedEpochMs)}.",
                                    color = StatusVerifiedGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        if (onSignWithSignature != null) {
                            SignaturePadCard(
                                title = "Customer Finger Signature",
                                subtitle = "Draw your signature inside the pad to accept and sign your financing contract.",
                                confirmLabel = "Sign & Accept Agreement",
                                onConfirmSignature = { bmp -> onSignWithSignature(bmp) }
                            )
                        }
                        Button(
                            onClick = onAcceptAgreement,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("sign_agreement_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("I Accept & Electronically Sign Agreement")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerDeviceAndGpsTab(
    customer: CustomerRecord,
    localDpcStatus: LocalDpcStatus?,
    onRefreshDpc: () -> Unit,
    onToggleConsent: (Boolean) -> Unit,
    onSyncGps: () -> Unit,
    onReleaseWithPin: (String) -> Result<String> = { Result.failure(IllegalStateException("Unavailable")) },
    onRequestManualReview: (String, String) -> Unit,
    onMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locationManager = remember(context) { LocationTrackingManager(context) }
    var hasForegroundPerm by remember { mutableStateOf(locationManager.hasForegroundLocationPermission()) }
    var hasBackgroundPerm by remember { mutableStateOf(locationManager.hasBackgroundLocationPermission()) }
    var hasOverlayPerm by remember { mutableStateOf(LockMonitorService.hasOverlayPermission(context)) }
    var hasUsagePerm by remember { mutableStateOf(LockMonitorService.hasUsageStatsPermission(context)) }
    var showBgDisclosureDialog by remember { mutableStateOf(false) }
    var showDeviceReviewDialog by remember { mutableStateOf(false) }
    var showPinReleaseDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasForegroundPerm = locationManager.hasForegroundLocationPermission()
                hasBackgroundPerm = locationManager.hasBackgroundLocationPermission()
                hasOverlayPerm = LockMonitorService.hasOverlayPermission(context)
                hasUsagePerm = LockMonitorService.hasUsageStatsPermission(context)
                onRefreshDpc()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        hasForegroundPerm = granted
        if (granted) {
            onSyncGps()
        }
    }

    val bgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBackgroundPerm = granted
        if (granted) {
            locationManager.startForegroundLocationService()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (customer.deviceLockStatus != DeviceLockStatus.RELEASED.name) {
            item(key = "customer_security_setup_card", contentType = "security_setup") {
                val adminReady = localDpcStatus?.isDeviceAdminActive == true || localDpcStatus?.isDeviceOwner == true
                LuxuryGlassCard(cornerRadius = 18.dp, borderColor = neoBankBorderColor()) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .testTag("customer_security_setup_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("3-Step Device Protection Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Keep all 3 steps active during your installment contract for seamless device protection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        SecuritySetupStepRow(
                            stepTitle = "1. Device Admin Policy",
                            isReady = adminReady,
                            onAction = {
                                launchActivitySafely(
                                    context,
                                    DeviceControlManager(context).buildActivateDeviceAdminIntent(),
                                    onMessage
                                )
                            },
                            testTag = "security_step_admin_btn"
                        )
                        SecuritySetupStepRow(
                            stepTitle = "2. Lock Overlay Permission",
                            isReady = hasOverlayPerm,
                            onAction = {
                                launchActivitySafely(
                                    context,
                                    LockMonitorService.buildOverlaySettingsIntent(context),
                                    onMessage
                                )
                            },
                            testTag = "security_step_overlay_btn"
                        )
                        SecuritySetupStepRow(
                            stepTitle = "3. Anti-Tamper Usage Access",
                            isReady = hasUsagePerm,
                            onAction = {
                                launchActivitySafely(
                                    context,
                                    LockMonitorService.buildUsageAccessSettingsIntent(),
                                    onMessage
                                )
                            },
                            testTag = "security_step_usage_btn"
                        )
                    }
                }
            }
        }

        item(key = "customer_dpc_status_card", contentType = "dpc_status_card") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Device Protection & Security Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = onRefreshDpc) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh device protection status")
                        }
                    }
                    SummaryRow("Account Status", customer.deviceLockStatus)
                    SummaryRow("Protection Status", customer.enrollmentStatus)
                    SummaryRow("Protection Mode", DcaProviderType.fromRaw(customer.dcaProvider).label)
                    SummaryRow("Compatibility Tier", customer.compatibilityTier)
                    if (localDpcStatus != null) {
                        SummaryRow("This Handset", "${localDpcStatus.manufacturer} ${localDpcStatus.model} (Android ${localDpcStatus.androidRelease})")
                        SummaryRow("Device Owner Mode", if (localDpcStatus.isDeviceOwner) "Active (Full Protection)" else "Standard")
                        SummaryRow("Device Admin Policy", if (localDpcStatus.isDeviceAdminActive) "Active" else "Inactive")
                        SummaryRow("Uninstall Protection", if (localDpcStatus.isUninstallBlocked) "Blocked" else "Standard")
                        SummaryRow("Factory Reset Block", if (localDpcStatus.isFactoryResetBlocked) "Enforced" else "Standard")
                        SummaryRow("Safe Boot Block", if (localDpcStatus.isSafeBootBlocked) "Enforced" else "Standard")
                        SummaryRow("Location Config Lock", if (localDpcStatus.isConfigLocationBlocked) "Locked On" else "Standard")
                        SummaryRow("USB/ADB Debugging", if (localDpcStatus.isDebuggingBlocked) "Blocked" else "Standard")
                        SummaryRow("Kiosk Lock-Task Mode", if (localDpcStatus.isLockTaskPermitted) "Permitted" else "Standard")

                        if (!localDpcStatus.isDeviceOwner && !localDpcStatus.isDeviceAdminActive &&
                            customer.deviceLockStatus != DeviceLockStatus.RELEASED.name
                        ) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    launchActivitySafely(
                                        context,
                                        DeviceControlManager(context).buildActivateDeviceAdminIntent(),
                                        onMessage
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Activate Device Admin Policy")
                            }
                        }

                        if (localDpcStatus.isDeviceOwner || localDpcStatus.isDeviceAdminActive) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = { showPinReleaseDialog = true },
                                enabled = customer.remainingBalancePkr == 0L,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("customer_master_pin_release_btn")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (customer.remainingBalancePkr == 0L) {
                                        "Shopkeeper Master PIN Release"
                                    } else {
                                        "Unenroll Locked Until Rs. 0 Balance"
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showDeviceReviewDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("customer_device_review_btn")
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Request Lock / Account Manual Review")
                    }
                }
            }
        }

        item(key = "customer_gps_consent_card", contentType = "gps_consent_card") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GPS Location Sharing & Consent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Per your installment agreement, Smart Mobile Finance uses explicit consent-based GPS sharing for asset protection. You can pause or sync location below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow Installment GPS Sharing", fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = customer.gpsConsentGranted,
                            onCheckedChange = { onToggleConsent(it) },
                            modifier = Modifier.testTag("customer_gps_consent_switch")
                        )
                    }

                    GpsCoordinateRadarCard(
                        latitude = customer.lastLatitude,
                        longitude = customer.lastLongitude,
                        accuracyMeters = customer.lastLocationAccuracyM,
                        isSharingActive = customer.gpsSharingActive,
                        lastUpdatedMs = customer.lastLocationEpochMs
                    )

                    Button(
                        onClick = {
                            if (locationManager.hasForegroundLocationPermission()) {
                                hasForegroundPerm = true
                                onSyncGps()
                            } else {
                                fgLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = customer.gpsConsentGranted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("customer_sync_gps_btn")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasForegroundPerm) "Sync Current GPS Location Now" else "Grant Location Permission & Sync")
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasForegroundPerm && !hasBackgroundPerm) {
                        OutlinedButton(
                            onClick = { showBgDisclosureDialog = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Optional: Enable Background Recovery Location")
                        }
                    }
                }
            }
        }
    }

    if (showBgDisclosureDialog) {
        AlertDialog(
            onDismissRequest = { showBgDisclosureDialog = false },
            title = { Text("Background Location Disclosure") },
            text = {
                Text(
                    "Smart Mobile Finance requests optional background location access only when you enable installment GPS recovery consent, so lost or overdue financed devices can report coordinates even when the app is closed. Location data is visible only to you and the shopkeeper and stops when consent is turned off or the device is released."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showBgDisclosureDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        bgLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showBgDisclosureDialog = false }) { Text("Not Now") }
            }
        )
    }

    if (showPinReleaseDialog) {
        var pinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPinReleaseDialog = false },
            modifier = Modifier.testTag("customer_pin_release_dialog"),
            title = { Text("Shopkeeper Master PIN Release") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the Shopkeeper Master PIN to clear Device Owner restrictions now that remaining balance is Rs. 0.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it.filter { ch -> ch.isDigit() }.take(12)
                            pinError = null
                        },
                        label = { Text("Master PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("customer_pin_release_input")
                    )
                    pinError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReleaseWithPin(pinInput)
                            .onSuccess {
                                showPinReleaseDialog = false
                                onMessage(it)
                            }
                            .onFailure { err ->
                                pinError = err.localizedMessage ?: "Invalid Master PIN."
                            }
                    },
                    modifier = Modifier.testTag("customer_pin_release_confirm_btn")
                ) { Text("Unenroll") }
            },
            dismissButton = {
                TextButton(onClick = { showPinReleaseDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeviceReviewDialog) {
        CustomerDisputeDialog(
            initialSubject = "Device Lock / Status Review",
            onDismiss = { showDeviceReviewDialog = false },
            onSubmit = { subject, reason ->
                showDeviceReviewDialog = false
                onRequestManualReview(subject, reason)
            }
        )
    }
}

@Composable
private fun CustomerDisputeDialog(
    initialSubject: String,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var subject by remember { mutableStateOf(initialSubject) }
    var reason by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("customer_dispute_dialog"),
        title = { Text("Request Manual Review / Dispute") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "If you believe a payment receipt, balance, or device lock was applied in error, submit details for manual Admin review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dispute_subject_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Explain issue or transaction reference *") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dispute_reason_input")
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (subject.trim().length < 3 || reason.trim().length < 5) {
                        errorMsg = "Please enter a clear subject and explanation."
                    } else {
                        onSubmit(subject, reason)
                    }
                },
                modifier = Modifier.testTag("submit_dispute_btn")
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomerAlertsTab(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "customer_alerts_header", contentType = "section_header") {
            Text("My Alerts & Reminders", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (notifications.isEmpty()) {
            item(key = "customer_alerts_empty", contentType = "empty_state") {
                Text("No reminders or alerts yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(
                items = notifications,
                key = { it.id },
                contentType = { "alert_item" }
            ) { n ->
                LuxuryGlassCard(cornerRadius = 16.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(n.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusPill(n.category, statusColorFor(n.category))
                        }
                        Text(n.message, style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(formatDateTime((n.createdAt?.seconds ?: 0L) * 1000L), style = MaterialTheme.typography.labelSmall)
                            if (!n.readStatus) {
                                TextButton(onClick = { onMarkRead(n.id) }) { Text("Mark Read") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UnlinkedCustomerScreen(
    signedInEmail: String,
    onRetryLookup: () -> Unit,
    onSignOut: () -> Unit,
    accountUid: String = "",
    isSuspended: Boolean = false
) {
    val context = LocalContext.current
    var uidCopied by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (isSuspended) StatusCrimsonAlert else CobaltBrightBlue,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (isSuspended) "Portal Access Deactivated / Suspended" else "Account Not Linked Yet",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isSuspended) {
                        "Signed in as:\n$signedInEmail\n\nYour customer portal access has been deactivated or suspended by the shop Administrator. Please contact Smart Mobile Finance to restore access or settle your account."
                    } else {
                        "Signed in as:\n$signedInEmail\n\nNo installment contract is currently linked to this Google email. Please ask the Smart Mobile Finance shop Admin to register your email on your customer profile."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (accountUid.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Account ID (for Staff / Co-Admin linking):",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = accountUid,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    BusinessContactInfo.copyAccountNumber(context, "Account ID", accountUid)
                                    uidCopied = true
                                },
                                modifier = Modifier.testTag("unlinked_copy_uid_btn")
                            ) {
                                Text(if (uidCopied) "Account ID Copied" else "Copy Account ID")
                            }
                        }
                    }
                }
                Button(
                    onClick = onRetryLookup,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Check Again")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("unlinked_sign_out_btn")
                ) {
                    Text("Sign Out & Switch Account")
                }
            }
        }
    }
}

@Composable
private fun SecuritySetupStepRow(
    stepTitle: String,
    isReady: Boolean,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (isReady) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isReady) StatusVerifiedGreen else StatusAmberDue,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stepTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
        if (isReady) {
            StatusPill("Active", StatusVerifiedGreen)
        } else {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Text("Enable")
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
