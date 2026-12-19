package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.FirebaseInitializer
import com.example.R
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.FinanceRepository
import com.example.data.repository.OtpDispatchResult
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.CrispOffWhite
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.PlatinumBlueTint
import com.example.ui.theme.RoyalCobaltBlue
import com.example.ui.theme.ThemeToggleIconButton
import com.example.ui.theme.neoBankBorderColor
import com.example.ui.theme.subtlePressScale
import com.example.util.SimSmsHelper
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

enum class LoginRoleHint { ADMIN, CUSTOMER }
private enum class AdminAuthMode { SIGN_IN, CREATE_ACCOUNT }
private enum class CustomerAuthMode { PHONE_OTP, EMAIL_PASSWORD }

private const val PLACEHOLDER_CLIENT_ID = "placeholder-client-id.apps.googleusercontent.com"
private const val CREDENTIAL_TIMEOUT_MS = 25_000L
private const val FIREBASE_AUTH_TIMEOUT_MS = 20_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveWebClientId(context: Context): String {
    val value = runCatching { context.getString(R.string.default_web_client_id).trim() }.getOrNull()
    return if (!value.isNullOrBlank() && value != PLACEHOLDER_CLIENT_ID) {
        value
    } else {
        FirebaseInitializer.DEFAULT_WEB_CLIENT_ID
    }
}

private fun formatExceptionMessage(prefix: String, error: Throwable): String {
    val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
    return "$prefix: $detail"
}

internal fun mapFirebaseAuthError(error: FirebaseAuthException, isCreateAccount: Boolean = false): String {
    return when (error.errorCode) {
        "ERROR_INVALID_CREDENTIAL",
        "ERROR_WRONG_PASSWORD",
        "ERROR_USER_NOT_FOUND" -> {
            "Incorrect email or password. Check your spelling, use 'Forgot Password?' to reset it, or sign in with Google if you registered using Google."
        }
        "ERROR_INVALID_EMAIL" -> "Please enter a valid email address."
        "ERROR_USER_DISABLED" -> "This account has been disabled. Please contact support."
        "ERROR_EMAIL_ALREADY_IN_USE" -> {
            if (isCreateAccount) {
                "An account with this email already exists. Switch to Sign In or use Forgot Password."
            } else {
                "This email is already registered with another sign-in method."
            }
        }
        "ERROR_WEAK_PASSWORD" -> "Password must be at least 6 characters."
        "ERROR_TOO_MANY_REQUESTS" -> "Too many failed attempts. Please wait a few minutes or reset your password."
        "ERROR_OPERATION_NOT_ALLOWED" -> "Email & Password sign-in is disabled. Please use Sign in with Google."
        "ERROR_NETWORK_REQUEST_FAILED" -> "Network error. Please check your internet connection and try again."
        else -> error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: if (isCreateAccount) "Could not create shop account." else "Invalid email or password."
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (!FirebaseInitializer.ensureInitialized(context)) {
        onUnauthenticated()
        return
    }
    if (runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isBlank()) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val activityOrContext = context.findActivity() ?: context
            val cred = withTimeout(10_000L) {
                credentialManager.getCredential(activityOrContext, request).credential
            }
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                }
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {},
    ensureAdminUpsert: Boolean = false
) {
    if (!FirebaseInitializer.ensureInitialized(context)) {
        onAuthError("Cloud sign-in service is starting. Please try again.")
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In configuration missing.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activityOrContext = context.findActivity() ?: context
            val credential = try {
                withTimeout(CREDENTIAL_TIMEOUT_MS) {
                    credentialManager.getCredential(activityOrContext, primaryRequest).credential
                }
            } catch (primaryError: GetCredentialCancellationException) {
                throw primaryError
            } catch (_: NoCredentialException) {
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                withTimeout(CREDENTIAL_TIMEOUT_MS) {
                    credentialManager.getCredential(activityOrContext, fallbackRequest).credential
                }
            } catch (_: GetCredentialException) {
                val fallbackOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(fallbackOption)
                    .build()
                withTimeout(CREDENTIAL_TIMEOUT_MS) {
                    credentialManager.getCredential(activityOrContext, fallbackRequest).credential
                }
            }

            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val result = withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                }
                if (ensureAdminUpsert) {
                    val user = result.user ?: FirebaseAuth.getInstance().currentUser
                    if (user != null) {
                        val displayName = user.displayName?.takeIf { it.isNotBlank() }
                            ?: FinanceRepository.DEFAULT_ADMIN_DISPLAY_NAME
                        FinanceRepository(context.applicationContext).upsertOwnerAdmin(
                            uid = user.uid,
                            email = user.email.orEmpty(),
                            displayName = displayName,
                            shopName = displayName
                        )
                    }
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled: ${e.message}", e)
            onAuthCancelled("Google Sign-In cancelled.")
        } catch (_: NoCredentialException) {
            onAuthError("No Google account found on this device. Please sign in with Email & Password.")
        } catch (e: GetCredentialException) {
            onAuthError(formatExceptionMessage("Google Sign-In failed", e))
        } catch (_: TimeoutCancellationException) {
            onAuthError("Google Sign-In timed out. Check network or sign in with Email & Password.")
        } catch (e: FirebaseAuthException) {
            onAuthError(mapFirebaseAuthError(e))
        } catch (e: Exception) {
            onAuthError(formatExceptionMessage("Google Sign-In failed", e))
        }
    }
}

fun onEmailPasswordSignInClicked(
    context: Context,
    email: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    ensureAdminUpsert: Boolean = false
) {
    val trimmedEmail = email.trim().lowercase(Locale.ROOT)
    if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.isEmpty()) {
        onAuthError("Please enter your password.")
        return
    }
    val auth = FirebaseInitializer.getAuthOrNull(context)
    if (auth == null) {
        onAuthError("Cloud sign-in service is starting. Please try again.")
        return
    }

    scope.launch {
        try {
            val result = withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                auth.signInWithEmailAndPassword(trimmedEmail, password)
                    .await()
            }
            if (ensureAdminUpsert) {
                val user = result.user ?: auth.currentUser
                if (user != null) {
                    val displayName = user.displayName?.takeIf { it.isNotBlank() }
                        ?: FinanceRepository.DEFAULT_ADMIN_DISPLAY_NAME
                    FinanceRepository(context.applicationContext).upsertOwnerAdmin(
                        uid = user.uid,
                        email = user.email ?: trimmedEmail,
                        displayName = displayName
                    )
                }
            }
            onAuthSuccess()
        } catch (_: TimeoutCancellationException) {
            onAuthError("Sign-in timed out. Please check your internet connection.")
        } catch (e: FirebaseAuthException) {
            onAuthError(mapFirebaseAuthError(e))
        } catch (e: Exception) {
            onAuthError(formatExceptionMessage("Email sign-in failed", e))
        }
    }
}

fun onPasswordResetClicked(
    context: Context,
    email: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit,
    scope: CoroutineScope
) {
    val trimmedEmail = email.trim().lowercase(Locale.ROOT)
    if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
        onError("Enter your email address above first, then tap Forgot Password.")
        return
    }
    val auth = FirebaseInitializer.getAuthOrNull(context)
    if (auth == null) {
        onError("Cloud sign-in service is starting. Please try again.")
        return
    }

    scope.launch {
        try {
            withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                auth.sendPasswordResetEmail(trimmedEmail).await()
            }
            onSuccess("If an account exists for $trimmedEmail, a password reset link has been sent to your email.")
        } catch (_: TimeoutCancellationException) {
            onError("Password reset request timed out. Please check your internet connection.")
        } catch (e: FirebaseAuthException) {
            onError(mapFirebaseAuthError(e))
        } catch (e: Exception) {
            onError(formatExceptionMessage("Could not send reset email", e))
        }
    }
}

fun onCreateAdminAccountClicked(
    context: Context,
    email: String,
    password: String,
    shopName: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val trimmedShop = shopName.trim()
    val trimmedEmail = email.trim().lowercase(Locale.ROOT)
    if (trimmedShop.isEmpty()) {
        onAuthError("Please enter your shop name.")
        return
    }
    if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.length < 6) {
        onAuthError("Password must be at least 6 characters.")
        return
    }
    val auth = FirebaseInitializer.getAuthOrNull(context)
    if (auth == null) {
        onAuthError("Cloud sign-in service is starting. Please try again.")
        return
    }

    scope.launch {
        try {
            val authResult = withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                auth.createUserWithEmailAndPassword(trimmedEmail, password)
                    .await()
            }
            val uid = authResult.user?.uid
                ?: auth.currentUser?.uid
                ?: throw IllegalStateException("Shop account created without UID.")
            FinanceRepository(context.applicationContext).upsertOwnerAdmin(
                uid = uid,
                email = trimmedEmail,
                displayName = trimmedShop,
                shopName = trimmedShop
            )
            onAuthSuccess()
        } catch (_: TimeoutCancellationException) {
            onAuthError("Account creation timed out. Please check your internet connection.")
        } catch (e: FirebaseAuthException) {
            onAuthError(mapFirebaseAuthError(e, isCreateAccount = true))
        } catch (e: Exception) {
            onAuthError(formatExceptionMessage("Could not create shop account", e))
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit = {},
    onPortalHintSelected: (LoginRoleHint, String) -> Unit = { _, _ -> },
    onAuthSuccessWithHint: (LoginRoleHint, String) -> Unit = { _, _ -> onAuthSuccess() }
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val isDark = LocalIsDarkTheme.current

    var selectedHint by remember { mutableStateOf(LoginRoleHint.ADMIN) }
    var adminAuthMode by remember { mutableStateOf(AdminAuthMode.SIGN_IN) }
    var customerAuthMode by remember { mutableStateOf(CustomerAuthMode.PHONE_OTP) }

    var shopNameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var customerPhoneInput by remember { mutableStateOf("") }
    var customerOtpCode by remember { mutableStateOf("") }
    var customerSentPhoneE164 by remember { mutableStateOf("") }
    var showPinRequestHelp by remember { mutableStateOf(false) }

    var isGoogleLoading by remember { mutableStateOf(false) }
    var isEmailLoading by remember { mutableStateOf(false) }
    var isOtpSending by remember { mutableStateOf(false) }
    var isOtpVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val isBusy = isGoogleLoading || isEmailLoading || isOtpSending || isOtpVerifying

    fun surfaceError(message: String) {
        errorMessage = message
        statusMessage = null
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        scope.launch {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Long
            )
        }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SMART MOBILE FINANCE",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ThemeToggleIconButton()
                }

                Spacer(Modifier.height(10.dp))

                // Royal Cobalt & Midnight Navy Hero Card
                Box(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .height(186.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_finance_hero_1795438940172),
                        contentDescription = "Smart Mobile Finance brand banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0x88050A18), Color(0xEC050A18))
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart)
                        ) {
                            Text(
                                text = "Smart Mobile Finance",
                                style = MaterialTheme.typography.headlineMedium,
                                color = CrispOffWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Installment Management & Device Protection",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PlatinumBlueTint
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                LuxuryGlassCard(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    cornerRadius = 24.dp,
                    borderColor = neoBankBorderColor(isDark)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Sign In",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        // Shopkeeper vs Customer Switcher
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = selectedHint == LoginRoleHint.ADMIN,
                                onClick = {
                                    selectedHint = LoginRoleHint.ADMIN
                                    errorMessage = null
                                    statusMessage = null
                                },
                                label = {
                                    Text(
                                        "Shopkeeper",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selectedHint == LoginRoleHint.ADMIN,
                                    selectedBorderColor = RoyalCobaltBlue
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .subtlePressScale()
                                    .testTag("role_hint_admin")
                            )
                            FilterChip(
                                selected = selectedHint == LoginRoleHint.CUSTOMER,
                                onClick = {
                                    selectedHint = LoginRoleHint.CUSTOMER
                                    adminAuthMode = AdminAuthMode.SIGN_IN
                                    errorMessage = null
                                    statusMessage = null
                                },
                                label = {
                                    Text(
                                        "Customer",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.PhoneAndroid, contentDescription = null)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = LuxuryEmerald,
                                    selectedLeadingIconColor = LuxuryEmerald
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selectedHint == LoginRoleHint.CUSTOMER,
                                    selectedBorderColor = LuxuryEmerald
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .subtlePressScale()
                                    .testTag("role_hint_customer")
                            )
                        }

                        // Sub-switcher: Sign In / Create Shop Account (Owner) OR Mobile OTP / Email (Customer)
                        AnimatedContent(
                            targetState = selectedHint,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "portal_mode_switcher"
                        ) { hint ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, neoBankBorderColor(isDark))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (hint == LoginRoleHint.ADMIN) {
                                        val isSignIn = adminAuthMode == AdminAuthMode.SIGN_IN
                                        Surface(
                                            color = if (isSignIn) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !isBusy) {
                                                    adminAuthMode = AdminAuthMode.SIGN_IN
                                                    errorMessage = null
                                                    statusMessage = null
                                                }
                                                .testTag("admin_mode_sign_in")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Sign In",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSignIn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Surface(
                                            color = if (!isSignIn) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !isBusy) {
                                                    adminAuthMode = AdminAuthMode.CREATE_ACCOUNT
                                                    errorMessage = null
                                                    statusMessage = null
                                                }
                                                .testTag("admin_mode_create_account")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Create Shop Account",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (!isSignIn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else {
                                        val isPhoneOtp = customerAuthMode == CustomerAuthMode.PHONE_OTP
                                        Surface(
                                            color = if (isPhoneOtp) LuxuryEmerald else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !isBusy) {
                                                    customerAuthMode = CustomerAuthMode.PHONE_OTP
                                                    errorMessage = null
                                                    statusMessage = null
                                                }
                                                .testTag("customer_mode_phone_otp")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Mobile (+92) & PIN",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (isPhoneOtp) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Surface(
                                            color = if (!isPhoneOtp) LuxuryEmerald else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(enabled = !isBusy) {
                                                    customerAuthMode = CustomerAuthMode.EMAIL_PASSWORD
                                                    errorMessage = null
                                                    statusMessage = null
                                                }
                                                .testTag("customer_mode_email")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "Email & Password",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (!isPhoneOtp) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedHint == LoginRoleHint.CUSTOMER) {
                            Text(
                                text = "Sign in with your +92 mobile & 6-digit Portal PIN (or Email) created by your Shopkeeper.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Manage installment plans, device locks, and your Shopkeeper Token or Monthly billing balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        errorMessage?.let { msg ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("auth_error_banner")
                            ) {
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }

                        statusMessage?.let { msg ->
                            Surface(
                                color = LuxuryEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = msg,
                                    color = LuxuryEmerald,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }

                        val submitEmailAction = {
                            focusManager.clearFocus()
                            errorMessage = null
                            statusMessage = null
                            isEmailLoading = true
                            val targetHint = selectedHint
                            val targetShopName = if (targetHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT) {
                                shopNameInput.trim()
                            } else ""
                            onPortalHintSelected(targetHint, targetShopName)
                            if (targetHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT) {
                                onCreateAdminAccountClicked(
                                    context = context,
                                    email = emailInput,
                                    password = passwordInput,
                                    shopName = targetShopName,
                                    onAuthSuccess = {
                                        isEmailLoading = false
                                        onAuthSuccessWithHint(LoginRoleHint.ADMIN, targetShopName)
                                    },
                                    onAuthError = { msg ->
                                        isEmailLoading = false
                                        surfaceError(msg)
                                    },
                                    scope = scope
                                )
                            } else {
                                onEmailPasswordSignInClicked(
                                    context = context,
                                    email = emailInput,
                                    password = passwordInput,
                                    onAuthSuccess = {
                                        isEmailLoading = false
                                        onAuthSuccessWithHint(targetHint, targetShopName)
                                    },
                                    onAuthError = { msg ->
                                        isEmailLoading = false
                                        surfaceError(msg)
                                    },
                                    scope = scope,
                                    ensureAdminUpsert = (targetHint == LoginRoleHint.ADMIN)
                                )
                            }
                        }

                        val submitPhonePinSignIn: () -> Unit = {
                            focusManager.clearFocus()
                            errorMessage = null
                            val normalizedPhone = InstallmentCalculator.normalizePakistanE164Phone(customerPhoneInput)
                            val pin = customerOtpCode.filter(Char::isDigit).take(6)
                            val auth = FirebaseInitializer.getAuthOrNull(context)
                            if (!InstallmentCalculator.isValidPakistanMobile(normalizedPhone)) {
                                surfaceError("Enter a valid Pakistani mobile number (+92 3XX XXXXXXX).")
                            } else if (pin.length != 6) {
                                surfaceError("Enter the 6-digit Portal PIN / OTP given by your Shopkeeper.")
                            } else if (auth == null) {
                                surfaceError("Cloud sign-in service is starting. Please try again.")
                            } else {
                                isOtpVerifying = true
                                onPortalHintSelected(LoginRoleHint.CUSTOMER, "")
                                scope.launch {
                                    try {
                                        val portalEmail = InstallmentCalculator.buildPhonePortalEmail(normalizedPhone)
                                        val portalSecret = InstallmentCalculator.derivePortalAuthSecret(pin)
                                        withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                                            auth.signInWithEmailAndPassword(portalEmail, portalSecret)
                                                .await()
                                        }
                                        isOtpVerifying = false
                                        onAuthSuccessWithHint(LoginRoleHint.CUSTOMER, "")
                                    } catch (_: TimeoutCancellationException) {
                                        isOtpVerifying = false
                                        surfaceError("Sign-in timed out. Please check your internet connection.")
                                    } catch (e: FirebaseAuthException) {
                                        isOtpVerifying = false
                                        Log.w("Auth", "Customer PIN sign-in failed: ${e.errorCode}")
                                        surfaceError("Invalid mobile number or 6-digit Portal PIN. Confirm your PIN with your Shopkeeper, or sign in with Email & Password if your account has a password.")
                                    } catch (e: Exception) {
                                        isOtpVerifying = false
                                        Log.w("Auth", "Customer PIN sign-in error: ${e.message}")
                                        surfaceError("Invalid mobile number or 6-digit Portal PIN. Confirm your PIN with your Shopkeeper.")
                                    }
                                }
                            }
                        }

                        if (selectedHint == LoginRoleHint.CUSTOMER && customerAuthMode == CustomerAuthMode.PHONE_OTP) {
                            val normalizedPreview = remember(customerPhoneInput) {
                                InstallmentCalculator.normalizePakistanE164Phone(customerPhoneInput)
                            }
                            OutlinedTextField(
                                value = customerPhoneInput,
                                onValueChange = {
                                    customerPhoneInput = it
                                    errorMessage = null
                                },
                                label = { Text("Mobile Number (+92 3XX XXXXXXX)") },
                                placeholder = { Text("03001234567 or +923001234567") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("customer_phone_input")
                            )
                            if (normalizedPreview.isNotBlank()) {
                                Text(
                                    text = "Format: $normalizedPreview",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (InstallmentCalculator.isValidPakistanMobile(normalizedPreview)) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    statusMessage = null
                                    showPinRequestHelp = false
                                    if (!FirebaseInitializer.ensureInitialized(context)) {
                                        surfaceError("Cloud verification service is starting. Please try again.")
                                        return@OutlinedButton
                                    }
                                    val phoneE164ToSend = normalizedPreview.ifBlank {
                                        InstallmentCalculator.normalizePakistanE164Phone(customerPhoneInput)
                                    }
                                    if (!InstallmentCalculator.isValidPakistanMobile(phoneE164ToSend)) {
                                        surfaceError("Enter a valid Pakistani mobile number (+92 3XX XXXXXXX).")
                                        return@OutlinedButton
                                    }
                                    customerPhoneInput = phoneE164ToSend
                                    isOtpSending = true
                                    scope.launch {
                                        val res = FinanceRepository(context.applicationContext).dispatchTier1OtpWithFallback(
                                            rawPhone = phoneE164ToSend,
                                            shopName = "Smart Mobile Finance",
                                            timeoutMs = 10_000L
                                        )
                                        isOtpSending = false
                                        customerSentPhoneE164 = phoneE164ToSend
                                        when (res) {
                                            is OtpDispatchResult.GatewaySent -> {
                                                statusMessage = "SMS notification dispatched for ${res.phoneE164}. Enter your 6-digit Portal PIN from your Shopkeeper."
                                            }
                                            is OtpDispatchResult.FallbackRequired -> {
                                                showPinRequestHelp = true
                                                statusMessage = "Enter the 6-digit Portal PIN given by your Shopkeeper (or tap Request PIN on WhatsApp below)."
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy && InstallmentCalculator.isValidPakistanMobile(customerPhoneInput),
                                border = BorderStroke(1.dp, LuxuryEmerald),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("customer_send_otp_button")
                            ) {
                                if (isOtpSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = LuxuryEmerald
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Requesting OTP / PIN...", color = LuxuryEmerald)
                                } else {
                                    Icon(Icons.Default.Sms, contentDescription = null, tint = LuxuryEmerald)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (customerSentPhoneE164.isBlank()) "Request OTP / Portal PIN" else "Resend Request",
                                        fontWeight = FontWeight.SemiBold,
                                        color = LuxuryEmerald
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showPinRequestHelp) {
                                OutlinedButton(
                                    onClick = {
                                        val waMsg = "Assalam-o-Alaikum, please send my 6-digit Smart Mobile Finance Portal PIN for ${normalizedPreview.ifBlank { customerPhoneInput }}."
                                        val intent = SimSmsHelper.buildWhatsAppFallbackIntent("", waMsg)
                                        runCatching { context.startActivity(intent) }.onFailure {
                                            Toast.makeText(context, "WhatsApp not installed.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Ask Shopkeeper for PIN on WhatsApp", color = LuxuryEmerald, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            OutlinedTextField(
                                value = customerOtpCode,
                                onValueChange = {
                                    customerOtpCode = it.filter { ch -> ch.isDigit() }.take(6)
                                    errorMessage = null
                                },
                                label = { Text("6-Digit Portal PIN / OTP") },
                                placeholder = { Text("Enter 6-digit PIN from Shopkeeper") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submitPhonePinSignIn() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("customer_otp_input")
                            )

                            LuxuryGoldButton(
                                onClick = submitPhonePinSignIn,
                                enabled = !isBusy && InstallmentCalculator.isValidPakistanMobile(customerPhoneInput) && customerOtpCode.length == 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("customer_verify_otp_button")
                            ) {
                                if (isOtpVerifying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Signing In...", fontWeight = FontWeight.Bold)
                                } else {
                                    Text(
                                        text = "Verify & Sign In",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            AnimatedVisibility(
                                visible = selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT
                            ) {
                                OutlinedTextField(
                                    value = shopNameInput,
                                    onValueChange = { shopNameInput = it },
                                    label = { Text("Shop Name") },
                                    placeholder = { Text("e.g. Apex Mobile Center") },
                                    leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                                    singleLine = true,
                                    enabled = !isBusy,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_display_name_input")
                                )
                            }

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = {
                                    Text(
                                        if (selectedHint == LoginRoleHint.CUSTOMER) "Customer Email"
                                        else "Email Address"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_sign_in_input")
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = {
                                    Text(
                                        if (selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT) {
                                            "Password (min 6 characters)"
                                        } else {
                                            "Password"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { passwordVisible = !passwordVisible },
                                        modifier = Modifier.testTag("toggle_password_visibility_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitEmailAction() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("password_sign_in_input")
                            )

                            if (!(selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            focusManager.clearFocus()
                                            errorMessage = null
                                            statusMessage = null
                                            isEmailLoading = true
                                            onPasswordResetClicked(
                                                context = context,
                                                email = emailInput,
                                                onSuccess = { msg ->
                                                    isEmailLoading = false
                                                    statusMessage = msg
                                                    errorMessage = null
                                                },
                                                onError = { msg ->
                                                    isEmailLoading = false
                                                    surfaceError(msg)
                                                },
                                                scope = scope
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("forgot_password_button")
                                    ) {
                                        Text(
                                            text = "Forgot Password?",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            LuxuryGoldButton(
                                onClick = submitEmailAction,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("email_sign_in_button")
                            ) {
                                if (isEmailLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = if (selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT) {
                                            "Creating Account..."
                                        } else {
                                            "Signing In..."
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Text(
                                        text = when {
                                            selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT ->
                                                "Create Shop Account"
                                            selectedHint == LoginRoleHint.CUSTOMER ->
                                                "Sign In to Customer Portal"
                                            else ->
                                                "Sign In"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (!(selectedHint == LoginRoleHint.ADMIN && adminAuthMode == AdminAuthMode.CREATE_ACCOUNT)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = neoBankBorderColor(isDark))
                                Text(
                                    text = "OR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(modifier = Modifier.weight(1f), color = neoBankBorderColor(isDark))
                            }

                            OutlinedButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    statusMessage = null
                                    isGoogleLoading = true
                                    val targetHint = selectedHint
                                    onPortalHintSelected(targetHint, "")
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isGoogleLoading = false
                                            onAuthSuccessWithHint(targetHint, "")
                                        },
                                        onAuthError = { msg ->
                                            isGoogleLoading = false
                                            surfaceError(msg)
                                        },
                                        scope = scope,
                                        onAuthCancelled = { msg ->
                                            isGoogleLoading = false
                                            if (!msg.isNullOrBlank()) {
                                                surfaceError(msg)
                                            }
                                        },
                                        ensureAdminUpsert = (targetHint == LoginRoleHint.ADMIN)
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .subtlePressScale()
                                    .testTag("google_sign_in_button"),
                                border = BorderStroke(1.dp, CobaltBrightBlue.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (isGoogleLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Connecting Google...")
                                } else {
                                    Text(
                                        text = "Sign in with Google",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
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
