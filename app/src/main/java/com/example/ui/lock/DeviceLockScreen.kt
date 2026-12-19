package com.example.ui.lock

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.FinanceRepository
import com.example.dca.DeviceControlManager
import com.example.dca.DpcActionResult
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.LocalPolicySnapshot
import com.example.ui.components.ShopLogoBadge
import com.example.ui.components.launchActivitySafely
import com.example.ui.theme.CrispMint
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SkyCobalt
import com.example.ui.theme.SmartMobileFinanceTheme
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.rememberAppHaptic
import com.example.ui.theme.subtlePressScale
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.catch

class DeviceLockActivity : ComponentActivity() {

    private lateinit var policyStore: DpcLocalPolicyStore
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        policyStore = DpcLocalPolicyStore(this)
        if (!policyStore.readSnapshot().shouldEnforceLock()) {
            finish()
            return
        }

        ensureLockTaskStarted()

        setContent {
            SmartMobileFinanceTheme {
                var snapshot by remember { mutableStateOf(policyStore.readSnapshot()) }
                val context = LocalContext.current

                // Observe local policy updates (including Master PIN unlock)
                LaunchedEffect(Unit) {
                    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                        val updated = policyStore.readSnapshot()
                        snapshot = updated
                        if (!updated.shouldEnforceLock()) {
                            releaseLockTaskAndFinish()
                        }
                    }
                    prefListener = listener
                    policyStore.prefs.registerOnSharedPreferenceChangeListener(listener)
                }

                // Observe live Firestore customer & business settings so payment/unlock auto-releases LockTask
                val uid = Firebase.auth.currentUser?.uid
                var customerOwnerUid by remember { mutableStateOf("") }
                LaunchedEffect(uid) {
                    if (!uid.isNullOrBlank()) {
                        val repo = FinanceRepository(context.applicationContext)
                        repo.observeCustomerByUid(uid)
                            .catch { /* keep cached offline values */ }
                            .collect { customer ->
                                if (customer != null) {
                                    customerOwnerUid = customer.ownerUid
                                    policyStore.syncCustomerRecord(customer)
                                    val updated = policyStore.readSnapshot()
                                    snapshot = updated
                                    if (!updated.shouldEnforceLock()) {
                                        releaseLockTaskAndFinish()
                                    }
                                }
                            }
                    }
                }
                LaunchedEffect(customerOwnerUid) {
                    if (customerOwnerUid.isNotBlank()) {
                        val repo = FinanceRepository(context.applicationContext)
                        repo.observeCustomerShopContact(customerOwnerUid)
                            .catch { /* keep cached offline values */ }
                            .collect { cfg ->
                                policyStore.syncBusinessContact(cfg)
                                snapshot = policyStore.readSnapshot()
                            }
                    }
                }

                DeviceLockOverlay(
                    snapshot = snapshot,
                    onUnlocked = { releaseLockTaskAndFinish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!policyStore.readSnapshot().shouldEnforceLock()) {
            isForegroundActive = false
            releaseLockTaskAndFinish()
        } else {
            isForegroundActive = true
            ensureLockTaskStarted()
        }
    }

    override fun onPause() {
        isForegroundActive = false
        super.onPause()
    }

    override fun onDestroy() {
        isForegroundActive = false
        prefListener?.let { policyStore.prefs.unregisterOnSharedPreferenceChangeListener(it) }
        super.onDestroy()
    }

    private fun ensureLockTaskStarted() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isPermitted = try {
            dpm?.isLockTaskPermitted(packageName) == true
        } catch (_: Exception) {
            false
        }
        val alreadyLocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        } else {
            @Suppress("DEPRECATION")
            am?.isInLockTaskMode == true
        }
        if (isPermitted && !alreadyLocked) {
            try {
                startLockTask()
            } catch (_: Exception) {
            }
        }
    }

    private fun releaseLockTaskAndFinish() {
        isForegroundActive = false
        try {
            stopLockTask()
        } catch (_: Exception) {
        }
        finish()
    }

    companion object {
        @Volatile
        var isForegroundActive: Boolean = false
    }
}

@Composable
fun DeviceLockOverlay(
    snapshot: LocalPolicySnapshot,
    onUnlocked: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    var showPinDialog by remember { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    // Un-dismissible back press while locked
    BackHandler(enabled = true) { /* Blocked while device is locked */ }

    val overdueAmount = snapshot.computeEffectiveOverdueAmount()
    val shopDisplay = buildString {
        append(snapshot.shopName.ifBlank { "Smart Mobile Finance" })
        if (snapshot.adminOwnerName.isNotBlank()) {
            append(" • ")
            append(snapshot.adminOwnerName)
        }
    }
    val adminPhone = InstallmentCalculator.formatPakistanPhoneDisplay(snapshot.adminPhone)

    val pulseTransition = rememberInfiniteTransition(label = "lock_pulse")
    val lockScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lock_icon_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianBg, Color(0xFF280B10), ObsidianBg)
                )
            )
            .safeDrawingPadding()
            .padding(20.dp)
            .testTag("device_lock_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .border(1.dp, ObsidianOutline, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = StatusCrimsonAlert.copy(alpha = 0.2f),
                    modifier = Modifier
                        .size(76.dp)
                        .graphicsLayer {
                            scaleX = lockScale
                            scaleY = lockScale
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Device locked",
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.lock_screen_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = snapshot.lockMessage.ifBlank { stringResource(R.string.lock_screen_warning) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1DDE0),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("lock_screen_message")
                )

                Surface(
                    color = Color(0xFF331015),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StatusCrimsonAlert.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "OVERDUE AMOUNT",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFCA5A5)
                        )
                        Text(
                            text = InstallmentCalculator.formatPkr(overdueAmount),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = NeoBankSansFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.testTag("lock_overdue_amount")
                        )
                    }
                }

                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SkyCobalt.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (snapshot.shopLogoBase64.isNotBlank()) {
                            ShopLogoBadge(
                                logoBase64 = snapshot.shopLogoBase64,
                                contentDescription = "Shop Logo",
                                size = 52.dp,
                                cornerRadius = 14.dp,
                                containerColor = ObsidianSurface,
                                iconTint = SkyCobalt,
                                modifier = Modifier.testTag("lock_shop_logo")
                            )
                        }
                        Text(
                            text = shopDisplay,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (adminPhone.isNotBlank()) "Shopkeeper Phone: $adminPhone" else "Contact your shopkeeper to restore device access",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = NeoBankSansFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SkyCobalt,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                actionFeedback?.let { msg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = SkyCobalt, modifier = Modifier.size(16.dp))
                        Text(msg, color = SkyCobalt, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (adminPhone.isNotBlank()) {
                    Button(
                        onClick = {
                            haptic.heavyAction()
                            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$adminPhone")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            launchActivitySafely(context, dialIntent) { err ->
                                actionFeedback = err
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrispMint,
                            contentColor = Color(0xFF022C22)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .subtlePressScale()
                            .testTag("lock_call_admin_btn")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.lock_screen_call_admin)} ($adminPhone)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = {
                        haptic.tap()
                        showPinDialog = true
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("lock_admin_pin_btn")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = SkyCobalt, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Shopkeeper Master PIN Unlock", color = Color(0xFFD5E2E5))
                }
            }
        }
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            modifier = Modifier.testTag("lock_pin_dialog"),
            title = { Text("Shopkeeper Master PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Authorized shopkeeper only. Enter your configured Master PIN to unlock this device offline.",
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_pin_input")
                    )
                    pinError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptic.heavyAction()
                        when (val res = DeviceControlManager(context).verifyMasterPinAndBypass(pinInput)) {
                            is DpcActionResult.Applied -> {
                                showPinDialog = false
                                onUnlocked()
                            }
                            is DpcActionResult.Failed -> pinError = res.message
                            is DpcActionResult.RequiresProvisioning -> pinError = res.message
                        }
                    },
                    modifier = Modifier.testTag("lock_pin_confirm_btn")
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
