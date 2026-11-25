package com.example

import android.Manifest
import android.app.Activity
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.UserRole
import com.example.data.repository.FinanceRepository
import com.example.dca.DpcLocalPolicyStore
import com.example.notifications.NotificationHelper
import com.example.ui.admin.AdminShell
import com.example.ui.admin.AdminViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.ExitConfirmationDialog
import com.example.ui.customer.CustomerPortalScreen
import com.example.ui.customer.CustomerViewModel
import com.example.ui.customer.UnlinkedCustomerScreen
import com.example.ui.lock.DeviceLockOverlay
import com.example.ui.theme.AppMotion
import com.example.ui.theme.BrandLoadingView
import com.example.ui.theme.SmartMobileFinanceTheme
import com.example.worker.InstallmentCheckWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            FirebaseInitializer.ensureInitialized(applicationContext)
        } catch (e: Exception) {
            Log.e("MainActivity", "Firebase startup initialization failed: ${e.message}", e)
        }
        try {
            enableEdgeToEdge()
        } catch (e: Exception) {
            Log.w("MainActivity", "enableEdgeToEdge skipped: ${e.message}")
        }
        try {
            NotificationHelper.ensureChannels(this)
        } catch (e: Exception) {
            Log.w("MainActivity", "Notification channel setup skipped: ${e.message}")
        }
        try {
            InstallmentCheckWorker.scheduleDailyCheck(this)
        } catch (e: Exception) {
            Log.w("MainActivity", "InstallmentCheckWorker scheduling skipped: ${e.message}")
        }
        setContent {
            SmartMobileFinanceTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SmartMobileFinanceRoot()
                }
            }
        }
    }
}

@Composable
private fun SmartMobileFinanceRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseReady = remember(context) { FirebaseInitializer.ensureInitialized(context.applicationContext) }
    val firebaseAuth = remember(firebaseReady) {
        if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
    }
    if (firebaseAuth == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Unable to initialize cloud authentication services. Please reinstall or check Firebase configuration.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val credentialManager = remember(context) { CredentialManager.create(context) }
    val policyStore = remember(context) { DpcLocalPolicyStore(context.applicationContext) }

    var policySnapshot by remember { mutableStateOf(policyStore.readSnapshot()) }
    DisposableEffect(policyStore) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            policySnapshot = policyStore.readSnapshot()
        }
        policyStore.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { policyStore.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth.currentUser) }
    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    var showRootExitDialog by remember { mutableStateOf(false) }

    if (showRootExitDialog) {
        ExitConfirmationDialog(
            onConfirmExit = {
                showRootExitDialog = false
                (context as? Activity)?.finish()
            },
            onDismiss = { showRootExitDialog = false }
        )
    }

    if (policySnapshot.userRole == UserRole.CUSTOMER.name && policySnapshot.shouldEnforceLock()) {
        DeviceLockOverlay(
            snapshot = policySnapshot,
            onUnlocked = { policySnapshot = policyStore.readSnapshot() }
        )
        return
    }

    AnimatedContent(
        targetState = user,
        transitionSpec = { AppMotion.rootContentEnter(this) togetherWith AppMotion.rootContentExit(this) },
        label = "auth_root_transition"
    ) { activeUser ->
        if (activeUser == null) {
            BackHandler { showRootExitDialog = true }
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            key(activeUser.uid) {
                val repository = remember(activeUser.uid) { FinanceRepository(context.applicationContext) }
                var roleState by remember { mutableStateOf<RoleResolutionState>(RoleResolutionState.Loading) }
                var retryTrigger by remember { mutableIntStateOf(0) }

                LaunchedEffect(activeUser.uid, retryTrigger) {
                    roleState = RoleResolutionState.Loading
                    repository.resolveUserRole()
                        .onSuccess { (role, customer) ->
                            policyStore.setUserRole(role)
                            if (role == UserRole.ADMIN) {
                                policyStore.setLocalAutoLocked(false, 0L)
                            } else if (role == UserRole.CUSTOMER && customer != null) {
                                policyStore.syncCustomerRecord(customer)
                            }
                            roleState = RoleResolutionState.Resolved(role)
                        }
                        .onFailure { err ->
                            roleState = RoleResolutionState.Error(err.localizedMessage ?: "Failed verifying account role.")
                        }
                }

                AnimatedContent(
                    targetState = roleState,
                    transitionSpec = { AppMotion.rootContentEnter(this) togetherWith AppMotion.rootContentExit(this) },
                    label = "role_resolution_transition"
                ) { resolved ->
                    when (resolved) {
                        is RoleResolutionState.Loading -> {
                            BrandLoadingView(message = "Verifying role permissions...")
                        }
                        is RoleResolutionState.Error -> {
                            BackHandler { showRootExitDialog = true }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .safeDrawingPadding()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = resolved.message,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(onClick = { retryTrigger++ }) {
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = { signOutUser(credentialManager, scope) }
                                    ) {
                                        Text("Sign Out")
                                    }
                                }
                            }
                        }
                        is RoleResolutionState.Resolved -> {
                            var requestedNotificationPerm by rememberSaveable(activeUser.uid) { mutableStateOf(false) }
                            when (resolved.role) {
                                UserRole.ADMIN -> {
                                    LaunchedEffect(activeUser.uid) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !NotificationHelper.hasNotificationPermission(context) &&
                                            !requestedNotificationPerm
                                        ) {
                                            requestedNotificationPerm = true
                                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        InstallmentCheckWorker.triggerImmediateCheck(context.applicationContext)
                                    }
                                    val adminViewModel: AdminViewModel = viewModel(
                                        key = "admin_${activeUser.uid}",
                                        factory = object : ViewModelProvider.Factory {
                                            @Suppress("UNCHECKED_CAST")
                                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                                return AdminViewModel(repository) as T
                                            }
                                        }
                                    )
                                    AdminShell(
                                        viewModel = adminViewModel,
                                        adminEmail = activeUser.email.orEmpty(),
                                        onSignOut = { signOutUser(credentialManager, scope) },
                                        adminUid = activeUser.uid
                                    )
                                }
                                UserRole.CUSTOMER -> {
                                    LaunchedEffect(activeUser.uid) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !NotificationHelper.hasNotificationPermission(context) &&
                                            !requestedNotificationPerm
                                        ) {
                                            requestedNotificationPerm = true
                                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        InstallmentCheckWorker.triggerImmediateCheck(context.applicationContext)
                                    }
                                    val customerViewModel: CustomerViewModel = viewModel(
                                        key = "customer_${activeUser.uid}",
                                        factory = object : ViewModelProvider.Factory {
                                            @Suppress("UNCHECKED_CAST")
                                            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                                return CustomerViewModel(repository, activeUser.uid) as T
                                            }
                                        }
                                    )
                                    CustomerPortalScreen(
                                        viewModel = customerViewModel,
                                        onSignOut = { signOutUser(credentialManager, scope) }
                                    )
                                }
                                UserRole.UNLINKED_CUSTOMER -> {
                                    BackHandler { showRootExitDialog = true }
                                    UnlinkedCustomerScreen(
                                        signedInEmail = activeUser.email ?: "(No email on Google account)",
                                        onRetryLookup = { retryTrigger++ },
                                        onSignOut = { signOutUser(credentialManager, scope) },
                                        accountUid = activeUser.uid,
                                        isSuspended = false
                                    )
                                }
                                UserRole.PORTAL_SUSPENDED -> {
                                    BackHandler { showRootExitDialog = true }
                                    UnlinkedCustomerScreen(
                                        signedInEmail = activeUser.email ?: "(No email on Google account)",
                                        onRetryLookup = { retryTrigger++ },
                                        onSignOut = { signOutUser(credentialManager, scope) },
                                        accountUid = activeUser.uid,
                                        isSuspended = true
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

private sealed interface RoleResolutionState {
    data object Loading : RoleResolutionState
    data class Resolved(val role: UserRole) : RoleResolutionState
    data class Error(val message: String) : RoleResolutionState
}
