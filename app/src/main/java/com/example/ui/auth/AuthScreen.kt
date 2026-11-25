package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.subtlePressScale
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

enum class LoginRoleHint { ADMIN, CUSTOMER }

private const val PLACEHOLDER_CLIENT_ID = "placeholder-client-id.apps.googleusercontent.com"
private const val CREDENTIAL_TIMEOUT_MS = 25_000L
private const val FIREBASE_AUTH_TIMEOUT_MS = 20_000L

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveWebClientId(context: Context): String? {
    val candidateResIds = listOf(
        R.string.default_web_client_id,
        R.string.firebase_web_client_id,
        R.string.firebase_fallback_web_client_id
    )
    for (resId in candidateResIds) {
        val value = runCatching { context.getString(resId).trim() }.getOrNull()
        if (!value.isNullOrBlank() && value != PLACEHOLDER_CLIENT_ID) {
            return value
        }
    }
    return null
}

private fun formatExceptionMessage(prefix: String, error: Throwable): String {
    val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
    return "$prefix: $detail"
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
    if (clientId == null) {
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
    onAuthCancelled: (String?) -> Unit = {}
) {
    if (!FirebaseInitializer.ensureInitialized(context)) {
        onAuthError("Firebase is not initialized yet. Please restart the app.")
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In configuration missing: valid Web Client ID not found.")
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
            } catch (primaryError: NoCredentialException) {
                Log.w("Auth", "Primary Google sign-in returned NoCredentialException; trying fallback Google ID option", primaryError)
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
            } catch (primaryError: GetCredentialException) {
                Log.w("Auth", "Primary GetSignInWithGoogleOption failed (${primaryError.javaClass.simpleName}); trying fallback Google ID option", primaryError)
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
                withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
            val msg = if (detail != null) {
                "Google Sign-In cancelled ($detail). Verify a Google account is active on this device and the app SHA-1 is added in Firebase, or use Email & Password below."
            } else {
                "Google Sign-In cancelled. Ensure a Google account is signed in on this device or use Email & Password below."
            }
            onAuthCancelled(msg)
        } catch (e: NoCredentialException) {
            Log.e("Auth", "No Google credentials available", e)
            onAuthError(
                formatExceptionMessage(
                    "No Google account credential available on this device (try adding a Google account or using Email & Password below)",
                    e
                )
            )
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager error", e)
            onAuthError(formatExceptionMessage("Google Sign-In failed (${e.javaClass.simpleName})", e))
        } catch (e: TimeoutCancellationException) {
            Log.e("Auth", "Google Sign-In timed out", e)
            onAuthError("Google Sign-In timed out waiting for Google Play Services. Check network/Play Services or use Email & Password below.")
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "Firebase Auth signInWithCredential failed (${e.errorCode})", e)
            onAuthError("Firebase Authentication failed (${e.errorCode}): ${e.localizedMessage ?: "Sign-in rejected"}")
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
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
    scope: CoroutineScope
) {
    val trimmedEmail = email.trim()
    if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (password.isEmpty()) {
        onAuthError("Please enter your password.")
        return
    }
    if (!FirebaseInitializer.ensureInitialized(context)) {
        onAuthError("Firebase is not initialized yet. Please restart the app.")
        return
    }

    scope.launch {
        try {
            withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                FirebaseAuth.getInstance()
                    .signInWithEmailAndPassword(trimmedEmail, password)
                    .await()
            }
            onAuthSuccess()
        } catch (e: TimeoutCancellationException) {
            Log.e("Auth", "Email/Password sign-in timed out", e)
            onAuthError("Sign-in timed out. Please check your internet connection and try again.")
        } catch (e: FirebaseAuthException) {
            Log.e("Auth", "Email/Password sign-in failed (${e.errorCode})", e)
            onAuthError("Sign-in failed (${e.errorCode}): ${e.localizedMessage ?: "Invalid credentials"}")
        } catch (e: Exception) {
            Log.e("Auth", "Email/Password sign-in error", e)
            onAuthError(formatExceptionMessage("Email sign-in failed", e))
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
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedHint by remember { mutableStateOf(LoginRoleHint.ADMIN) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var isEmailLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val isBusy = isGoogleLoading || isEmailLoading

    fun surfaceError(message: String) {
        errorMessage = message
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
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Hero Banner
                Box(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .height(210.dp)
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
                                    colors = listOf(Color(0x550B3B2E), Color(0xDD0B3B2E))
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiary,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "PAKISTAN INSTALLMENT & DCA PLATFORM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF231800),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Smart Mobile Finance",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Unified portal for Business Owners & Financed Customers",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD5F2E5)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Card(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Select Sign-In Portal",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = selectedHint == LoginRoleHint.ADMIN,
                                onClick = { selectedHint = LoginRoleHint.ADMIN },
                                label = { Text("Admin Owner") },
                                leadingIcon = {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .subtlePressScale()
                                    .testTag("role_hint_admin")
                            )
                            FilterChip(
                                selected = selectedHint == LoginRoleHint.CUSTOMER,
                                onClick = { selectedHint = LoginRoleHint.CUSTOMER },
                                label = { Text("Customer") },
                                leadingIcon = {
                                    Icon(Icons.Default.PhoneAndroid, contentDescription = null)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .subtlePressScale()
                                    .testTag("role_hint_customer")
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selectedHint == LoginRoleHint.ADMIN) {
                                        Icons.Default.VerifiedUser
                                    } else {
                                        Icons.Default.Lock
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = if (selectedHint == LoginRoleHint.ADMIN) {
                                        "Business owners sign in with their authorized Google or Email account. Permissions are strictly verified by Firestore security rules."
                                    } else {
                                        "Customers sign in using the Gmail or Email registered on their installment contract. You can only view your own installments, agreement, and device status."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                errorMessage = null
                                isGoogleLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isGoogleLoading = false
                                        onAuthSuccess()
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
                                    }
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .subtlePressScale()
                                .testTag("google_sign_in_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isGoogleLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Signing in with Google...")
                            } else {
                                Text(
                                    text = "Sign in with Google",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f))
                            Text(
                                text = "OR EMAIL BACKUP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f))
                        }

                        val submitEmailSignIn = {
                            focusManager.clearFocus()
                            errorMessage = null
                            isEmailLoading = true
                            onEmailPasswordSignInClicked(
                                context = context,
                                email = emailInput,
                                password = passwordInput,
                                onAuthSuccess = {
                                    isEmailLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isEmailLoading = false
                                    surfaceError(msg)
                                },
                                scope = scope
                            )
                        }

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Email Address") },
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
                            label = { Text("Password") },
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
                                onDone = { submitEmailSignIn() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_sign_in_input")
                        )

                        OutlinedButton(
                            onClick = submitEmailSignIn,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .subtlePressScale()
                                .testTag("email_sign_in_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isEmailLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Signing in...")
                            } else {
                                Text(
                                    text = "Sign in with Email & Password",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }

                        Text(
                            text = "Role routing is enforced automatically by Cloud Firestore backend rules after authentication.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
