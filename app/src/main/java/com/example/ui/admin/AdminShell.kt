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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.ContactAndPaymentScreen
import com.example.ui.components.ExitConfirmationDialog
import com.example.ui.theme.AppMotion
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

private data class AdminNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val adminNavItems = listOf(
    AdminNavItem(ROUTE_DASHBOARD, "Home", Icons.Default.Dashboard, "nav_admin_dashboard"),
    AdminNavItem(ROUTE_CUSTOMERS, "Customers", Icons.Default.Group, "nav_admin_customers"),
    AdminNavItem(ROUTE_PAYMENTS, "Payments", Icons.Default.Payments, "nav_admin_payments"),
    AdminNavItem(ROUTE_DCA_CENTER, "DCA", Icons.Default.PhonelinkLock, "nav_admin_dca"),
    AdminNavItem(ROUTE_GPS_FLEET, "GPS", Icons.Default.LocationOn, "nav_admin_gps")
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
    val selectedCustomerDocs by viewModel.selectedCustomerDocs.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showExitDialog by remember { mutableStateOf(false) }
    var paymentsTabRequest by remember { mutableStateOf<String?>(null) }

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
        ROUTE_PAYMENTS,
        ROUTE_DCA_CENTER,
        ROUTE_GPS_FLEET,
        ROUTE_REPORTS,
        ROUTE_NOTIFICATIONS
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                if (showChromeBars) {
                    TopAppBar(
                        title = {
                            Text(
                                text = businessContact.shopName.ifBlank { "Malik Mobile Zone" },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        actions = {
                            IconButton(
                                onClick = { navController.navigate(ROUTE_CONTACT_US) { launchSingleTop = true } },
                                modifier = Modifier.testTag("topbar_contact_btn")
                            ) {
                                Icon(Icons.Default.ContactPhone, contentDescription = "Contact Us & Payments")
                            }
                            IconButton(
                                onClick = { navController.navigate(ROUTE_REPORTS) { launchSingleTop = true } },
                                modifier = Modifier.testTag("topbar_reports_btn")
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = "Reports & Storage")
                            }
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
                                Icon(Icons.Default.Settings, contentDescription = "Admin Profile & Settings")
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("admin_sign_out_btn")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Sign Out ($adminEmail)"
                                )
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showChromeBars && !useRail) {
                    NavigationBar {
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
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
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
                    NavigationRail {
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
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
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
                                        viewModel.executeRemoteLock(context, cust, "One-tap Admin Dashboard lock")
                                    } else {
                                        viewModel.executeRemoteUnlock(cust, "One-tap Admin Dashboard unlock")
                                    }
                                },
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(ROUTE_CUSTOMERS) {
                            CustomerManagementScreen(
                                customersState = customersState,
                                onOpenRegister = { navController.navigate(ROUTE_REGISTER_CUSTOMER) },
                                onSelectCustomer = { cust -> navController.navigate("$ROUTE_CUSTOMER_DETAIL/${cust.id}") }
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
                                        onRegistered = { newId ->
                                            navController.popBackStack()
                                            navController.navigate("$ROUTE_CUSTOMER_DETAIL/$newId")
                                        }
                                    )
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
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                            )
                        }
                        composable(ROUTE_DCA_CENTER) {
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
                                businessContact = businessContact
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
                                onActionMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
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
                                }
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
                                onSaveStaffAdmin = viewModel::saveStaffAdmin,
                                onRevokeStaffAdmin = viewModel::revokeStaffAdmin,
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
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
