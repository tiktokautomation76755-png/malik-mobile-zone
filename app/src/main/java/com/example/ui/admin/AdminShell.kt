package com.example.ui.admin

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.unit.sp
import com.example.data.model.AdminAnnouncementConfig
import com.example.data.model.InstallmentCalculator
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.MasterPinCrypto
import com.example.ui.components.ContactAndPaymentScreen
import com.example.ui.components.ExitConfirmationDialog
import com.example.ui.components.buildDialIntent
import com.example.ui.components.buildWhatsAppIntent
import com.example.ui.components.launchActivitySafely
import com.example.ui.theme.AppMotion
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.MutedSlateDark
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.PlatinumWhite
import com.example.ui.theme.SlateBorderDark
import com.example.ui.theme.SlateCardGradient
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.ThemeToggleIconButton
import com.example.util.BiometricAuthHelper
import kotlinx.coroutines.launch

private const val ROUTE_DASHBOARD = "admin_dashboard"
private const val ROUTE_CUSTOMERS = "admin_customers"
private const val ROUTE_REGISTER_CUSTOMER = "admin_register_customer"
private const val ROUTE_CUSTOMER_DETAIL = "admin_customer_detail"
private const val ROUTE_PAYMENTS = "admin_payments"
private const val ROUTE_DCA_CENTER = "admin_dca_center"
private const val ROUTE_GPS_FLEET = "admin_gps_fleet"
private const val ROUTE_REPORTS = "admin_reports"
private const val ROUTE_NOTIFICATIONS = "admin_notifications"
private const val ROUTE_CONTACT_US = "admin_contact_us"
private const val ROUTE_ADMIN_SETTINGS = "admin_settings"
private const val ROUTE_INVENTORY = "admin_inventory"
private const val ROUTE_EXPENSES = "admin_expenses"
private const val ROUTE_RECOVERY = "admin_recovery"
private const val ROUTE_MORE = "admin_more"

private data class AdminNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val adminNavItems = listOf(
    AdminNavItem(ROUTE_DASHBOARD, "Home", Icons.Default.Dashboard, "nav_admin_dashboard"),
    AdminNavItem(ROUTE_CUSTOMERS, "Clients", Icons.Default.Group, "nav_admin_customers"),
    AdminNavItem(ROUTE_RECOVERY, "Recovery", Icons.Default.PhoneCallback, "nav_admin_recovery"),
    AdminNavItem(ROUTE_PAYMENTS, "Khata", Icons.Default.Payments, "nav_admin_payments"),
    AdminNavItem(ROUTE_MORE, "More", Icons.Default.Apps, "nav_admin_more")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminShell(
    viewModel: AdminViewModel,
    adminEmail: String,
    onSignOut: () -> Unit,
    adminUid: String = ""
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DASHBOARD

    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.paymentsState.collectAsStateWithLifecycle()
    val dcaLogsState by viewModel.dcaLogsState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val dcaConfig by viewModel.dcaConfigState.collectAsStateWithLifecycle()
    val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()
    val businessContact by viewModel.businessContactState.collectAsStateWithLifecycle()
    val inventoryState by viewModel.inventoryState.collectAsStateWithLifecycle()
    val expensesState by viewModel.expensesState.collectAsStateWithLifecycle()
    val selectedCustomerDocs by viewModel.selectedCustomerDocs.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val createdCustomerCredentials by viewModel.createdCustomerCredentials.collectAsStateWithLifecycle()
    val latestRegistrationResult by viewModel.latestRegistrationResult.collectAsStateWithLifecycle()
    val customerOtpState by viewModel.customerOtpState.collectAsStateWithLifecycle()
    val latestPaymentReceipt by viewModel.latestPaymentReceipt.collectAsStateWithLifecycle()
    val latestReleaseState by viewModel.latestReleaseState.collectAsStateWithLifecycle()
    val qrProvisioningConfigState by viewModel.qrProvisioningConfigState.collectAsStateWithLifecycle()
    val announcementState by viewModel.announcementState.collectAsStateWithLifecycle()
    val shopkeeperProfile by viewModel.shopkeeperProfileState.collectAsStateWithLifecycle()
    val topUpPrompt by viewModel.topUpPromptState.collectAsStateWithLifecycle()

    val policyStore = remember(context) { DpcLocalPolicyStore(context.applicationContext) }
    val biometricEnabled = policyStore.isBiometricOwnerLockEnabled() || businessContact.biometricLockEnabled
    var vaultUnlocked by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showExitDialog by remember { mutableStateOf(false) }
    var showQuickCreateCustomerSheet by remember { mutableStateOf(false) }
    var showEmiCalculatorDialog by remember { mutableStateOf(false) }
    var paymentsTabRequest by remember { mutableStateOf<String?>(null) }
    var pendingRegistrationCollector by remember { mutableStateOf("") }
    var dismissedAnnouncementKey by remember {
        mutableStateOf(policyStore.readDismissedAnnouncementVersion())
    }

    LaunchedEffect(adminUid, adminEmail) {
        viewModel.refreshShopkeeperProfile(adminUid, adminEmail)
        viewModel.refreshLatestRelease(context)
        viewModel.refreshQrProvisioningConfig(context)
    }

    BackHandler(enabled = currentRoute == ROUTE_DASHBOARD) {
        showExitDialog = true
    }

    if (showExitDialog) {
        ExitConfirmationDialog(
            onConfirmExit = {
                showExitDialog = false
                (context as? Activity)?.finish()
            },
            onDismiss = { showExitDialog = false }
        )
    }

    LaunchedEffect(actionBanner) {
        val msg = actionBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val customersListForSync = (customersState as? UiState.Success)?.data
    LaunchedEffect(customersListForSync, businessContact) {
        if (customersListForSync != null) {
            viewModel.syncLocalBusinessAndAlerts(context, customersListForSync, businessContact)
        }
    }

    val notifications = (notificationsState as? UiState.Success)?.data ?: emptyList()
    val unreadCount = notifications.count { !it.readStatus }

    val showChromeBars = currentRoute in setOf(
        ROUTE_DASHBOARD,
        ROUTE_CUSTOMERS,
        ROUTE_RECOVERY,
        ROUTE_PAYMENTS,
        ROUTE_MORE,
        ROUTE_GPS_FLEET,
        ROUTE_REPORTS,
        ROUTE_NOTIFICATIONS
    ) || currentRoute.startsWith(ROUTE_DCA_CENTER)

    if (shopkeeperProfile?.isBlocked == true) {
        val resolvedSupportPhone = qrProvisioningConfigState.supportPhone.ifBlank {
            InstallmentCalculator.formatPakistanPhoneDisplay(businessContact.ownerPhone)
        }
        ShopkeeperSuspendedScreen(
            shopName = shopkeeperProfile?.shopName?.ifBlank { businessContact.shopName }
                ?: businessContact.shopName.ifBlank { "Smart Mobile Finance" },
            supportPhone = resolvedSupportPhone,
            onRefreshStatus = {
                viewModel.refreshShopkeeperProfile(adminUid, adminEmail)
                viewModel.refreshQrProvisioningConfig(context)
            },
            onSignOut = onSignOut
        )
        return
    }

    val isVaultLocked = biometricEnabled && !vaultUnlocked
    if (isVaultLocked) {
        OwnerBiometricVaultOverlay(
            shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
            masterPinHash = businessContact.masterPinHash,
            onUnlocked = { vaultUnlocked = true },
            onSignOut = onSignOut
        )
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                if (showChromeBars) {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (businessContact.shopLogoBase64.isNotBlank()) {
                                    com.example.ui.components.ShopLogoBadge(
                                        logoBase64 = businessContact.shopLogoBase64,
                                        contentDescription = "Shop Logo",
                                        size = 32.dp,
                                        cornerRadius = 8.dp
                                    )
                                }
                                Text(
                                    text = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        actions = {
                            ThemeToggleIconButton()
                            IconButton(
                                onClick = { navController.navigate(ROUTE_NOTIFICATIONS) { launchSingleTop = true } },
                                modifier = Modifier.testTag("topbar_notifications_btn")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge { Text(unreadCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                                }
                            }
                            IconButton(
                                onClick = { navController.navigate(ROUTE_ADMIN_SETTINGS) { launchSingleTop = true } },
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "Shopkeeper Profile & Settings")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showChromeBars && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        adminNavItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(ROUTE_DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                colors = navColors,
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (currentRoute == item.route) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (showChromeBars && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        adminNavItems.forEach { item ->
                            NavigationRailItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(ROUTE_DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                colors = railColors,
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (currentRoute == item.route) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD,
                        enterTransition = { AppMotion.navEnterTransition },
                        exitTransition = { AppMotion.navExitTransition },
                        popEnterTransition = { AppMotion.navPopEnterTransition },
                        popExitTransition = { AppMotion.navPopExitTransition }
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            AdminDashboardScreen(
                                customersState = customersState,
                                paymentsState = paymentsState,
                                unreadNotificationsCount = unreadCount,
                                storageStats = storageStats,
                                metricsCalculator = viewModel::computeMetrics,
                                onOpenRegisterCustomer = { navController.navigate(ROUTE_REGISTER_CUSTOMER) },
                                onOpenQuickCreateCustomer = {
                                    viewModel.clearCreatedCustomerCredentials()
                                    showQuickCreateCustomerSheet = true
                                },
                                onOpenEnrollmentCenter = { navController.navigate(ROUTE_DCA_CENTER) },
                                onOpenReports = { navController.navigate(ROUTE_REPORTS) },
                                onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                                onOpenContactUs = { navController.navigate(ROUTE_CONTACT_US) { launchSingleTop = true } },
                                onSelectCustomer = { cust -> navController.navigate("$ROUTE_CUSTOMER_DETAIL/${cust.id}") },
                                onSendReminder = viewModel::sendReminder,
                                businessContact = businessContact,
                                onOpenAdminSettings = { navController.navigate(ROUTE_ADMIN_SETTINGS) { launchSingleTop = true } },
                                onToggleDeviceLock = { cust, shouldLock ->
                                    if (shouldLock) {
                                        viewModel.executeRemoteLock(context, cust, "One-tap Shopkeeper Dashboard lock")
                                    } else {
                                        viewModel.executeRemoteUnlock(cust, "One-tap Shopkeeper Dashboard unlock")
                                    }
                                },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                expensesState = expensesState,
                                onOpenInventory = { navController.navigate(ROUTE_INVENTORY) { launchSingleTop = true } },
                                onOpenExpenses = { navController.navigate(ROUTE_EXPENSES) { launchSingleTop = true } },
                                onOpenEmiCalculator = { showEmiCalculatorDialog = true },
                                shopkeeperProfile = shopkeeperProfile,
                                onRecordQuickPayment = { cust, amt, paidAt, method, ref, notes, verify, proofUri ->
                                    viewModel.recordKhataPayment(
                                        context = context,
                                        customer = cust,
                                        amountPkr = amt,
                                        paidAtEpochMs = paidAt,
                                        method = method,
                                        reference = ref,
                                        notes = notes,
                                        verifyImmediately = verify,
                                        receiptProofUri = proofUri
                                    )
                                }
                            )
                        }
                        composable(ROUTE_CUSTOMERS) {
                            CustomerManagementScreen(
                                customersState = customersState,
                                onOpenRegister = { navController.navigate(ROUTE_REGISTER_CUSTOMER) },
                                onSelectCustomer = { cust -> navController.navigate("$ROUTE_CUSTOMER_DETAIL/${cust.id}") }
                            )
                        }
                        composable(ROUTE_RECOVERY) {
                            RecoveryScreen(
                                customersState = customersState,
                                collectors = businessContact.collectors,
                                isBusy = isBusy,
                                shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
                                onSelectCustomer = { cust -> navController.navigate("$ROUTE_CUSTOMER_DETAIL/${cust.id}") },
                                onUpdateRecoveryFollowUp = { cust, collector, promiseMs, note ->
                                    viewModel.saveRecoveryFollowUp(context, cust, collector, promiseMs, note)
                                },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(ROUTE_REGISTER_CUSTOMER) {
                            CustomerRegistrationScreen(
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSubmit = { fullName, fatherName, primaryPhone, secondaryPhone, cnicNumber,
                                             address, emergencyContact, customerEmail, mobileBrand, mobileModel,
                                             androidVer, imei1, imei2, serial, condType, condNotes, totalPrice,
                                             downPayment, durationMonths, dueDay, graceDays, photoUri, cnicFrontUri,
                                             cnicBackUri ->
                                    viewModel.registerNewCustomer(
                                        context = context,
                                        fullName = fullName,
                                        fatherName = fatherName,
                                        primaryPhone = primaryPhone,
                                        secondaryPhone = secondaryPhone,
                                        cnicNumber = cnicNumber,
                                        address = address,
                                        emergencyContact = emergencyContact,
                                        customerEmail = customerEmail,
                                        mobileBrand = mobileBrand,
                                        mobileModel = mobileModel,
                                        androidVersion = androidVer,
                                        imei1 = imei1,
                                        imei2 = imei2,
                                        serialNumber = serial,
                                        conditionType = condType,
                                        conditionNotes = condNotes,
                                        totalPricePkr = totalPrice,
                                        downPaymentPkr = downPayment,
                                        durationMonths = durationMonths,
                                        dueDayOfMonth = dueDay,
                                        gracePeriodDays = graceDays,
                                        photoUri = photoUri,
                                        cnicFrontUri = cnicFrontUri,
                                        cnicBackUri = cnicBackUri,
                                        assignedCollector = pendingRegistrationCollector,
                                        onRegistered = { pendingRegistrationCollector = "" }
                                    )
                                },
                                onSubmitWithExtras = { fullName, fatherName, primaryPhone, secondaryPhone, cnicNumber,
                                                       address, emergencyContact, customerEmail, mobileBrand, mobileModel,
                                                       androidVer, imei1, imei2, serial, condType, condNotes, totalPrice,
                                                       downPayment, durationMonths, dueDay, graceDays, photoUri, cnicFrontUri,
                                                       cnicBackUri, purchaseCostPkr, signatureBitmap,
                                                       saleDateEpochMs, firstStartDateEpochMs, finalEndDateEpochMs,
                                                       signatureCaptureType, guarantorPhotoUri, precompressedDocs, portalPin ->
                                    viewModel.registerNewCustomer(
                                        context = context,
                                        fullName = fullName,
                                        fatherName = fatherName,
                                        primaryPhone = primaryPhone,
                                        secondaryPhone = secondaryPhone,
                                        cnicNumber = cnicNumber,
                                        address = address,
                                        emergencyContact = emergencyContact,
                                        customerEmail = customerEmail,
                                        mobileBrand = mobileBrand,
                                        mobileModel = mobileModel,
                                        androidVersion = androidVer,
                                        imei1 = imei1,
                                        imei2 = imei2,
                                        serialNumber = serial,
                                        conditionType = condType,
                                        conditionNotes = condNotes,
                                        totalPricePkr = totalPrice,
                                        downPaymentPkr = downPayment,
                                        durationMonths = durationMonths,
                                        dueDayOfMonth = dueDay,
                                        gracePeriodDays = graceDays,
                                        photoUri = photoUri,
                                        cnicFrontUri = cnicFrontUri,
                                        cnicBackUri = cnicBackUri,
                                        purchaseCostPkr = purchaseCostPkr,
                                        signatureBitmap = signatureBitmap,
                                        saleDateEpochMs = saleDateEpochMs,
                                        firstStartDateEpochMs = firstStartDateEpochMs,
                                        finalEndDateEpochMs = finalEndDateEpochMs,
                                        signatureCaptureType = signatureCaptureType,
                                        guarantorPhotoUri = guarantorPhotoUri,
                                        precompressedDocs = precompressedDocs,
                                        portalPin = portalPin,
                                        assignedCollector = pendingRegistrationCollector,
                                        onRegistered = { pendingRegistrationCollector = "" }
                                    )
                                },
                                otpState = customerOtpState,
                                onSendOtp = { rawPhone -> viewModel.sendCustomerOtp(rawPhone) },
                                onResetOtp = viewModel::resetCustomerOtpState,
                                latestRegistrationResult = latestRegistrationResult,
                                onClearRegistrationResult = viewModel::clearLatestRegistrationResult,
                                onOpenCustomerProfile = { newId ->
                                    viewModel.clearLatestRegistrationResult()
                                    navController.popBackStack()
                                    navController.navigate("$ROUTE_CUSTOMER_DETAIL/$newId")
                                },
                                shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
                                collectors = businessContact.collectors,
                                onAssignedCollectorSelected = { pendingRegistrationCollector = it },
                                onLaunchQrEnrollment = { newId ->
                                    viewModel.clearLatestRegistrationResult()
                                    navController.popBackStack()
                                    navController.navigate("$ROUTE_DCA_CENTER?customerId=$newId") { launchSingleTop = true }
                                }
                            )
                        }
                        composable(
                            route = "$ROUTE_CUSTOMER_DETAIL/{customerId}",
                            arguments = listOf(navArgument("customerId") { type = NavType.StringType })
                        ) { entry ->
                            val customerId = entry.arguments?.getString("customerId").orEmpty()
                            val customer = (customersState as? UiState.Success)?.data?.firstOrNull { it.id == customerId }
                            val customerPayments = (paymentsState as? UiState.Success)?.data?.filter { it.customerId == customerId } ?: emptyList()
                            val customerAuditLogs = (auditLogsState as? UiState.Success)?.data?.filter { it.entityId == customerId } ?: emptyList()

                            if (customer != null) {
                                CustomerDetailScreen(
                                    customer = customer,
                                    payments = customerPayments,
                                    documents = selectedCustomerDocs,
                                    isBusy = isBusy,
                                    onBack = { navController.popBackStack() },
                                    onLoadDocs = viewModel::loadCustomerDocuments,
                                    onRecordPayment = { amt, method, ref, notes, verify ->
                                        viewModel.recordPayment(customer, amt, method, ref, notes, verify)
                                    },
                                    onVerifyPayment = { p -> viewModel.verifyPayment(p, customer) },
                                    onCorrectPayment = { p, amt, reason -> viewModel.correctPayment(p, customer, amt, reason) },
                                    onUpdateCustomer = { name, phone, sec, addr, email, archived ->
                                        viewModel.updateCustomer(customer.id, name, phone, sec, addr, email, archived)
                                    },
                                    onEnrollDevice = { viewModel.executeRemoteEnroll(customer) },
                                    onLockDevice = { reason -> viewModel.executeRemoteLock(context, customer, reason) },
                                    onUnlockDevice = { reason -> viewModel.executeRemoteUnlock(customer, reason) },
                                    onReleaseDevice = { viewModel.executeReleaseDevice(context, customer) },
                                    onSendReminder = { viewModel.sendReminder(customer) },
                                    onUpdateDevice = { brand, model, androidVer, imei1, imei2, serial, condType, condNotes ->
                                        viewModel.updateCustomerDevice(
                                            customer = customer,
                                            mobileBrand = brand,
                                            mobileModel = model,
                                            androidVersion = androidVer,
                                            imei1 = imei1,
                                            imei2 = imei2,
                                            serialNumber = serial,
                                            conditionType = condType,
                                            conditionNotes = condNotes
                                        )
                                    },
                                    onUpdatePlan = { totalInst, overrideMonthly, dueDay, graceDays, nextDueMs ->
                                        viewModel.updateCustomerInstallmentPlan(
                                            customerId = customer.id,
                                            totalInstallments = totalInst,
                                            overrideMonthlyPkr = overrideMonthly,
                                            dueDayOfMonth = dueDay,
                                            gracePeriodDays = graceDays,
                                            nextPaymentDateEpochMs = nextDueMs
                                        )
                                    },
                                    onManageLogin = { newEmail, resetUid, portalEnabled ->
                                        viewModel.manageCustomerLoginAccount(
                                            customerId = customer.id,
                                            newEmail = newEmail,
                                            resetBoundUid = resetUid,
                                            portalAccessEnabled = portalEnabled
                                        )
                                    },
                                    onUploadKycDoc = { docType, uri ->
                                        viewModel.uploadCustomerKycDocument(context, customer, docType, uri)
                                    },
                                    onActionMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    shopName = businessContact.shopName,
                                    onRecordPaymentDetailed = { amt, method, ref, notes, verify, lateFee, isPartial ->
                                        viewModel.recordPayment(customer, amt, method, ref, notes, verify, lateFee, isPartial)
                                    },
                                    onClearTamperAlert = { viewModel.clearTamperAlert(customer) },
                                    auditLogs = customerAuditLogs,
                                    onRecordKhataPayment = { amt, paidAt, method, ref, notes, verify, lateFee, isPartial, proofUri ->
                                        viewModel.recordKhataPayment(
                                            context = context,
                                            customer = customer,
                                            amountPkr = amt,
                                            paidAtEpochMs = paidAt,
                                            method = method,
                                            reference = ref,
                                            notes = notes,
                                            verifyImmediately = verify,
                                            lateFeePkr = lateFee,
                                            isPartialPayment = isPartial,
                                            receiptProofUri = proofUri
                                        )
                                    },
                                    onAddUdhaarCharge = { amt, chargeDate, reason ->
                                        viewModel.addCustomerUdhaarCharge(customer, amt, chargeDate, reason)
                                    }
                                )
                            } else {
                                Box(Modifier.fillMaxSize().padding(24.dp)) {
                                    Text("Customer record unavailable or loading...")
                                }
                            }
                        }
                        composable(ROUTE_PAYMENTS) {
                            PaymentsScreen(
                                customersState = customersState,
                                paymentsState = paymentsState,
                                auditLogsState = auditLogsState,
                                isBusy = isBusy,
                                onRecordPayment = viewModel::recordPayment,
                                onVerifyPayment = viewModel::verifyPayment,
                                onCorrectPayment = viewModel::correctPayment,
                                requestedTab = paymentsTabRequest,
                                onConsumeRequestedTab = { paymentsTabRequest = null },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                shopName = businessContact.shopName,
                                onRecordPaymentDetailed = viewModel::recordPayment
                            )
                        }
                        composable(ROUTE_MORE) {
                            AdminMoreScreen(
                                shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" },
                                onOpenDeviceLock = { navController.navigate(ROUTE_DCA_CENTER) { launchSingleTop = true } },
                                onOpenGps = { navController.navigate(ROUTE_GPS_FLEET) { launchSingleTop = true } },
                                onOpenReports = { navController.navigate(ROUTE_REPORTS) { launchSingleTop = true } },
                                onOpenInventory = { navController.navigate(ROUTE_INVENTORY) { launchSingleTop = true } },
                                onOpenExpenses = { navController.navigate(ROUTE_EXPENSES) { launchSingleTop = true } },
                                onOpenEmiCalculator = { showEmiCalculatorDialog = true },
                                onOpenAccounts = { navController.navigate(ROUTE_CONTACT_US) { launchSingleTop = true } },
                                onOpenSettings = { navController.navigate(ROUTE_ADMIN_SETTINGS) { launchSingleTop = true } }
                            )
                        }
                        composable(
                            route = "$ROUTE_DCA_CENTER?customerId={customerId}",
                            arguments = listOf(
                                navArgument("customerId") {
                                    type = NavType.StringType
                                    defaultValue = ""
                                }
                            )
                        ) { entry ->
                            val preselectedCustomerId = entry.arguments?.getString("customerId").orEmpty()
                            DeviceEnrollmentCenterScreen(
                                customersState = customersState,
                                dcaLogsState = dcaLogsState,
                                dcaConfig = dcaConfig,
                                isBusy = isBusy,
                                onMarkQrGenerated = viewModel::markQrGenerated,
                                onEnrollDevice = viewModel::executeRemoteEnroll,
                                onLockDevice = { c, reason -> viewModel.executeRemoteLock(context, c, reason) },
                                onUnlockDevice = viewModel::executeRemoteUnlock,
                                onReleaseDevice = { c -> viewModel.executeReleaseDevice(context, c) },
                                onSaveDcaConfig = viewModel::saveProviderConfig,
                                businessContact = businessContact,
                                latestRelease = latestReleaseState,
                                qrProvisioningConfig = qrProvisioningConfigState,
                                onSaveQrProvisioningConfig = { cfg -> viewModel.saveQrProvisioningConfig(context, cfg) },
                                initialCustomerId = preselectedCustomerId
                            )
                        }
                        composable(ROUTE_GPS_FLEET) {
                            GpsTrackingScreen(
                                customersState = customersState,
                                onSelectCustomer = { cust -> navController.navigate("$ROUTE_CUSTOMER_DETAIL/${cust.id}") },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(ROUTE_REPORTS) {
                            ReportsAndStorageScreen(
                                customersState = customersState,
                                paymentsState = paymentsState,
                                storageStats = storageStats,
                                onRefreshStorage = { custs, pays -> viewModel.refreshStorageStats(context, custs, pays) },
                                onCleanCache = { custs, pays -> viewModel.cleanTempCacheOnly(context, custs, pays) },
                                onExportPdf = { custs, pays -> viewModel.exportPdfReport(context, custs, pays) },
                                onExportExcel = { custs, pays -> viewModel.exportExcelReport(context, custs, pays) },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                onExportKhataCsv = { custs, pays ->
                                    viewModel.exportKhataCsv(
                                        context,
                                        custs,
                                        pays,
                                        (expensesState as? UiState.Success)?.data ?: emptyList()
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_INVENTORY) {
                            InventoryManagerScreen(
                                inventoryState = inventoryState,
                                isBusy = isBusy,
                                onAddInventoryItem = viewModel::addInventoryItem,
                                onMarkSold = viewModel::markInventorySold,
                                onDeleteItem = viewModel::deleteInventoryItem,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_EXPENSES) {
                            ExpensesAndProfitScreen(
                                customersState = customersState,
                                expensesState = expensesState,
                                isBusy = isBusy,
                                onAddExpense = viewModel::addExpense,
                                onDeleteExpense = viewModel::deleteExpense,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_NOTIFICATIONS) {
                            NotificationsScreen(
                                notificationsState = notificationsState,
                                onMarkRead = viewModel::markNotificationRead,
                                isBusy = isBusy,
                                onResolveDispute = viewModel::resolveDisputeNotification,
                                customers = (customersState as? UiState.Success)?.data ?: emptyList(),
                                onMarkAllRead = viewModel::markAllNotificationsRead,
                                onSendCustomNotice = { customer, title, message ->
                                    viewModel.sendCustomCustomerNotice(customer, title, message)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_CONTACT_US) {
                            ContactAndPaymentScreen(
                                onBack = { navController.popBackStack() },
                                onShowConfirmation = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                contactConfig = businessContact,
                                onEditContactInfo = {
                                    navController.navigate(ROUTE_ADMIN_SETTINGS) { launchSingleTop = true }
                                }
                            )
                        }
                        composable(ROUTE_ADMIN_SETTINGS) {
                            val reminderSettings = remember(businessContact) {
                                DpcLocalPolicyStore(context.applicationContext).readShopReminderSettings()
                            }
                            AdminSettingsScreen(
                                currentAdminUid = adminUid,
                                currentAdminEmail = adminEmail,
                                adminsState = adminsState,
                                businessContact = businessContact,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSaveOwnProfile = viewModel::updateOwnAdminProfile,
                                onSaveBusinessContact = { cfg -> viewModel.saveBusinessContactInfo(context, cfg) },
                                onSaveMasterPin = { pin -> viewModel.saveAdminMasterPin(context, pin) },
                                onOpenContactPreview = {
                                    navController.navigate(ROUTE_CONTACT_US) { launchSingleTop = true }
                                },
                                onOpenReports = {
                                    navController.navigate(ROUTE_REPORTS) { launchSingleTop = true }
                                },
                                onOpenAuditLogs = {
                                    paymentsTabRequest = "AUDIT"
                                    navController.navigate(ROUTE_PAYMENTS) { launchSingleTop = true }
                                },
                                onOpenDcaConfig = {
                                    navController.navigate(ROUTE_DCA_CENTER) { launchSingleTop = true }
                                },
                                onSignOut = onSignOut,
                                shopReminderSettings = reminderSettings,
                                onSaveShopReminderSettings = { settings ->
                                    viewModel.saveShopReminderSettings(context, settings)
                                },
                                shopkeeperProfile = shopkeeperProfile,
                                supportPhone = qrProvisioningConfigState.supportPhone.ifBlank {
                                    InstallmentCalculator.formatPakistanPhoneDisplay(businessContact.ownerPhone)
                                },
                                onSaveShopLogo = { uri -> viewModel.saveShopLogoFromUri(context, uri) },
                                onClearShopLogo = { viewModel.clearShopLogo(context) },
                                onSaveCollectors = { list -> viewModel.saveCollectors(context, list) },
                                onCreateStaffAccount = { name, email, pass ->
                                    viewModel.createStaffAccount(context, name, email, pass)
                                },
                                onRevokeStaffAccount = { staff ->
                                    viewModel.revokeStaffAccount(staff)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickCreateCustomerSheet) {
        QuickCreateCustomerSheet(
            isBusy = isBusy,
            otpState = customerOtpState,
            createdResult = createdCustomerCredentials,
            onDismiss = {
                showQuickCreateCustomerSheet = false
                viewModel.clearCreatedCustomerCredentials()
                viewModel.resetCustomerOtpState()
            },
            onSendOtp = { rawPhone ->
                viewModel.sendCustomerOtp(rawPhone)
            },
            onVerifyAndCreate = { fullName, phone, otpCode, email, password, mobileBrandModel, imei, totalPricePkr, downPaymentPkr, durationMonths, cnicNumber, guarantorName, guarantorPhone, gracePeriodDays, purchaseCostPkr, photoUri, cnicFrontUri, cnicBackUri, signatureBitmap, saleDateEpochMs, firstDueEpochMs, finalDueEpochMs, signatureCaptureType, guarantorPhotoUri, precompressedDocs ->
                viewModel.verifyOtpAndCreateCustomerAccount(
                    context = context,
                    fullName = fullName,
                    phone = phone,
                    otpCode = otpCode,
                    email = email,
                    password = password,
                    mobileBrandModel = mobileBrandModel,
                    imei = imei,
                    totalPricePkr = totalPricePkr,
                    downPaymentPkr = downPaymentPkr,
                    durationMonths = durationMonths,
                    cnicNumber = cnicNumber,
                    guarantorName = guarantorName,
                    guarantorPhone = guarantorPhone,
                    gracePeriodDays = gracePeriodDays,
                    purchaseCostPkr = purchaseCostPkr,
                    photoUri = photoUri,
                    cnicFrontUri = cnicFrontUri,
                    cnicBackUri = cnicBackUri,
                    signatureBitmap = signatureBitmap,
                    saleDateEpochMs = saleDateEpochMs,
                    firstDueEpochMs = firstDueEpochMs,
                    finalDueEpochMs = finalDueEpochMs,
                    signatureCaptureType = signatureCaptureType,
                    guarantorPhotoUri = guarantorPhotoUri,
                    precompressedDocs = precompressedDocs
                )
            },
            onCreateAnother = {
                viewModel.clearCreatedCustomerCredentials()
                viewModel.resetCustomerOtpState()
            },
            shopName = businessContact.shopName.ifBlank { "Smart Mobile Finance" }
        )
    }

    topUpPrompt?.let { prompt ->
        ShopkeeperTopUpDialog(
            prompt = prompt,
            onDismiss = { viewModel.dismissTopUpPrompt() },
            onCallAdmin = { phone ->
                launchActivitySafely(context, buildDialIntent(phone)) { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            }
        )
    }

    latestPaymentReceipt?.let { receipt ->
        val receiptText = remember(receipt) {
            InstallmentCalculator.formatWhatsAppPaymentReceipt(receipt)
        }
        AlertDialog(
            onDismissRequest = { viewModel.clearLatestPaymentReceipt() },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("whatsapp_payment_receipt_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Payment Verified",
                    tint = LuxuryEmerald,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "Digital Receipt Ready",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = receiptText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = NeoBankSansFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        )
                    }
                    LuxuryGoldButton(
                        onClick = {
                            launchActivitySafely(
                                context,
                                buildWhatsAppIntent(receipt.customerPhone, receiptText)
                            ) { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("send_whatsapp_receipt_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send WhatsApp Receipt", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Payment Receipt", receiptText))
                            Toast.makeText(context, "Receipt copied to clipboard.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("copy_whatsapp_receipt_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Copy Receipt Text", maxLines = 1)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.clearLatestPaymentReceipt() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Done", maxLines = 1)
                }
            }
        )
    }

    if (showEmiCalculatorDialog) {
        EmiCalculatorDialog(onDismiss = { showEmiCalculatorDialog = false })
    }

    val activeAnnouncement = announcementState
    if (currentRoute == ROUTE_DASHBOARD &&
        activeAnnouncement != null &&
        activeAnnouncement.shouldDisplay &&
        activeAnnouncement.dismissKey != dismissedAnnouncementKey
    ) {
        AdminAnnouncementDialog(
            announcement = activeAnnouncement,
            supportPhone = qrProvisioningConfigState.supportPhone,
            onDismiss = {
                policyStore.saveDismissedAnnouncementVersion(activeAnnouncement.dismissKey)
                dismissedAnnouncementKey = activeAnnouncement.dismissKey
            },
            onUnavailable = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }
}

@Composable
internal fun AdminAnnouncementDialog(
    announcement: AdminAnnouncementConfig,
    supportPhone: String,
    onDismiss: () -> Unit,
    onUnavailable: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val formattedSupport = remember(supportPhone) {
        InstallmentCalculator.formatPakistanPhoneDisplay(supportPhone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_announcement_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = "Announcement",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = announcement.title.ifBlank { "Announcement" },
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("announcement_title")
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = announcement.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("announcement_message")
                )
                OutlinedButton(
                    onClick = {
                        if (formattedSupport.isBlank()) {
                            onUnavailable("Admin WhatsApp number is not configured yet.")
                        } else {
                            val waMsg = "Assalam-o-Alaikum, I am reaching out regarding your announcement: ${announcement.title.ifBlank { "Update" }}."
                            launchActivitySafely(
                                context,
                                buildWhatsAppIntent(formattedSupport, waMsg),
                                onUnavailable
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("announcement_whatsapp_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = LuxuryEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Contact Admin on WhatsApp",
                        color = LuxuryEmerald,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("announcement_ok_btn")
            ) {
                Text("OK / Got It", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    )
}

@Composable
private fun AdminMoreScreen(
    shopName: String,
    onOpenDeviceLock: () -> Unit,
    onOpenGps: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenEmiCalculator: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("admin_more_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "$shopName Tools",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        MoreMenuCard(
            title = "Device Lock & QR",
            subtitle = "QR setup, remote lock/unlock & protection logs",
            icon = Icons.Default.PhonelinkLock,
            tint = MaterialTheme.colorScheme.primary,
            onClick = onOpenDeviceLock,
            testTag = "more_device_lock_btn"
        )
        MoreMenuCard(
            title = "Live GPS",
            subtitle = "Track last reported locations across active handsets",
            icon = Icons.Default.LocationOn,
            tint = LuxuryEmerald,
            onClick = onOpenGps,
            testTag = "more_gps_btn"
        )
        MoreMenuCard(
            title = "Reports & Exports",
            subtitle = "PDF statements, Excel ledger & Khata CSV export",
            icon = Icons.Default.Assessment,
            tint = CobaltBrightBlue,
            onClick = onOpenReports,
            testTag = "more_reports_btn"
        )
        MoreMenuCard(
            title = "Inventory",
            subtitle = "Manage stock handsets, purchase cost & IMEI records",
            icon = Icons.Default.Inventory2,
            tint = MaterialTheme.colorScheme.secondary,
            onClick = onOpenInventory,
            testTag = "more_inventory_btn"
        )
        MoreMenuCard(
            title = "Expenses & Net Profit",
            subtitle = "Shop overheads & true monthly net profit summary",
            icon = Icons.Default.TrendingUp,
            tint = MaterialTheme.colorScheme.error,
            onClick = onOpenExpenses,
            testTag = "more_expenses_btn"
        )
        MoreMenuCard(
            title = "EMI Calculator",
            subtitle = "Quick monthly installment planner for walk-in buyers",
            icon = Icons.Default.Calculate,
            tint = MaterialTheme.colorScheme.primary,
            onClick = onOpenEmiCalculator,
            testTag = "more_emi_btn"
        )
        MoreMenuCard(
            title = "Shop Payment Accounts",
            subtitle = "JazzCash, Easypaisa, Bank IBAN & helpline",
            icon = Icons.Default.AccountBalanceWallet,
            tint = LuxuryEmerald,
            onClick = onOpenAccounts,
            testTag = "more_accounts_btn"
        )
        MoreMenuCard(
            title = "Shopkeeper Profile & Security",
            subtitle = "Plan billing, Shop details, Master PIN & sign out",
            icon = Icons.Default.Settings,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onOpenSettings,
            testTag = "more_settings_btn"
        )
    }
}

@Composable
internal fun ShopkeeperSuspendedScreen(
    shopName: String,
    supportPhone: String,
    onRefreshStatus: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val formattedSupport = remember(supportPhone) {
        InstallmentCalculator.formatPakistanPhoneDisplay(supportPhone)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
            .testTag("shopkeeper_suspended_screen"),
        contentAlignment = Alignment.Center
    ) {
        LuxuryGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = StatusCrimsonAlert.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = "Account Suspended",
                            tint = StatusCrimsonAlert,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Text(
                    text = "Account Suspended — Contact Admin",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = StatusCrimsonAlert,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Your Shopkeeper portal ($shopName) is currently blocked. Please contact the platform administrator to reactivate your account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (formattedSupport.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "ADMIN SUPPORT HELPLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formattedSupport,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("suspended_support_phone")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                launchActivitySafely(context, buildDialIntent(formattedSupport)) { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("suspended_call_admin_btn")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Call Admin", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val msg = "Assalam-o-Alaikum, my Shopkeeper account ($shopName) is showing Account Suspended. Please reactivate it."
                                launchActivitySafely(context, buildWhatsAppIntent(formattedSupport, msg)) { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("suspended_whatsapp_admin_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp", maxLines = 1)
                        }
                    }
                }
                OutlinedButton(
                    onClick = onRefreshStatus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("suspended_refresh_status_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Refresh Account Status", maxLines = 1)
                }
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("suspended_sign_out_btn")
                ) {
                    Text("Sign Out", color = StatusCrimsonAlert)
                }
            }
        }
    }
}

@Composable
internal fun ShopkeeperTopUpDialog(
    prompt: ShopkeeperTopUpPrompt,
    onDismiss: () -> Unit,
    onCallAdmin: (String) -> Unit
) {
    val formattedSupport = remember(prompt.supportPhone) {
        InstallmentCalculator.formatPakistanPhoneDisplay(prompt.supportPhone)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("shopkeeper_topup_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.CreditCard,
                contentDescription = "Top Up Required",
                tint = StatusCrimsonAlert,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = prompt.title,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = prompt.message,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (formattedSupport.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                text = "Top-Up Helpline",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formattedSupport,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (formattedSupport.isNotBlank()) {
                Button(
                    onClick = { onCallAdmin(formattedSupport) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("topup_call_admin_btn")
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Contact Admin", maxLines = 1)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("OK", maxLines = 1)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("topup_dismiss_btn")
            ) {
                Text("Dismiss", maxLines = 1)
            }
        }
    )
}

@Composable
private fun MoreMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    LuxuryGlassCard(
        cornerRadius = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Surface(
            color = Color.Transparent,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = tint.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = tint)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OwnerBiometricVaultOverlay(
    shopName: String,
    masterPinHash: String,
    onUnlocked: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val policyStore = remember(context) { DpcLocalPolicyStore(context.applicationContext) }
    var showPinEntry by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }

    fun triggerBiometric() {
        authError = null
        BiometricAuthHelper.authenticateOwner(
            context = context,
            title = "$shopName Security Lock",
            subtitle = "Verify fingerprint or biometric to unlock Shopkeeper Portal",
            onSuccess = onUnlocked,
            onUsePinFallback = { showPinEntry = true },
            onError = { msg -> authError = msg }
        )
    }

    LaunchedEffect(Unit) {
        triggerBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
            .testTag("owner_biometric_vault_overlay"),
        contentAlignment = Alignment.Center
    ) {
        LuxuryGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Owner Vault Locked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Shopkeeper Vault Locked",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Authenticate with your device biometric or Master PIN to access $shopName.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { triggerBiometric() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("vault_biometric_btn")
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock with Biometrics")
                }

                if (showPinEntry || !BiometricAuthHelper.isBiometricAvailable(context)) {
                    val hasCloudOrLocalPin = masterPinHash.isNotBlank() || policyStore.readSnapshot().hasMasterPinConfigured()
                    if (hasCloudOrLocalPin) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it.filter(Char::isDigit).take(12)
                                authError = null
                            },
                            label = { Text("Shopkeeper Master PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("vault_pin_input")
                        )
                        OutlinedButton(
                            onClick = {
                                val ok = (masterPinHash.isNotBlank() && MasterPinCrypto.verifyPin(pinInput, masterPinHash)) ||
                                    policyStore.verifyStoredMasterPin(pinInput)
                                if (ok) onUnlocked() else authError = "Incorrect Master PIN."
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_pin_unlock_btn")
                        ) {
                            Text("Unlock with Master PIN")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onUnlocked,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Continue (Set Master PIN in Settings)")
                        }
                    }
                } else {
                    TextButton(
                        onClick = { showPinEntry = true },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Use Master PIN Instead")
                    }
                }

                authError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                TextButton(onClick = onSignOut, modifier = Modifier.height(48.dp)) {
                    Text("Sign Out")
                }
            }
        }
    }
}
