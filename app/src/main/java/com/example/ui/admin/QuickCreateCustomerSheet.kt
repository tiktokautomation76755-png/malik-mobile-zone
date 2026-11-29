package com.example.ui.admin

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.CustomerAccountCreationResult
import com.example.ui.components.SignaturePadCard
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.CrispOffWhite
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.PlatinumBlueTint
import com.example.ui.theme.SkyCobalt
import com.example.ui.theme.SlateCardGradient
import com.example.ui.theme.SlateMutedText
import com.example.ui.theme.neoBankBorderColor

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun generateReadablePassword(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
    return "SMF@" + (1..6).map { chars.random() }.joinToString("")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickCreateCustomerSheet(
    isBusy: Boolean,
    otpState: CustomerCreationOtpState = CustomerCreationOtpState.Idle,
    createdResult: CustomerAccountCreationResult?,
    onDismiss: () -> Unit,
    onSendOtp: (Activity, String) -> Unit = { _, _ -> },
    onVerifyAndCreate: (
        fullName: String,
        phone: String,
        otpCode: String,
        email: String,
        password: String,
        mobileBrandModel: String,
        imei: String,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        cnicNumber: String,
        guarantorName: String,
        guarantorPhone: String,
        gracePeriodDays: Long,
        purchaseCostPkr: Long,
        photoUri: Uri?,
        cnicFrontUri: Uri?,
        cnicBackUri: Uri?,
        signatureBitmap: Bitmap?
    ) -> Unit,
    onCreateAnother: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var cnicNumber by remember { mutableStateOf("") }
    var guarantorName by remember { mutableStateOf("") }
    var guarantorPhone by remember { mutableStateOf("") }
    var graceDaysInput by remember { mutableStateOf("3") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf(generateReadablePassword()) }
    var passwordVisible by remember { mutableStateOf(true) }
    var mobileModel by remember { mutableStateOf("") }
    var imei by remember { mutableStateOf("") }
    var purchaseCostInput by remember { mutableStateOf("") }
    var totalPriceInput by remember { mutableStateOf("") }
    var downPaymentInput by remember { mutableStateOf("") }
    var selectedMonths by remember { mutableIntStateOf(6) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var cnicFrontUri by remember { mutableStateOf<Uri?>(null) }
    var cnicBackUri by remember { mutableStateOf<Uri?>(null) }
    var signatureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var credentialsCopied by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri
    }
    val cnicFrontPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cnicFrontUri = uri
    }
    val cnicBackPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cnicBackUri = uri
    }

    val normalizedPhone = remember(phone) {
        InstallmentCalculator.normalizePakistanE164Phone(phone)
    }
    val phoneIsValid = remember(normalizedPhone) {
        InstallmentCalculator.isValidPakistanMobile(normalizedPhone)
    }
    val isSendingOtp = otpState is CustomerCreationOtpState.Sending
    val isOtpSent = otpState is CustomerCreationOtpState.CodeSent
    val isOtpAutoVerified = otpState is CustomerCreationOtpState.Verified

    val totalPrice = totalPriceInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val downPayment = downPaymentInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val saleTimestamp = remember { System.currentTimeMillis() }
    val previewPlan = remember(totalPrice, downPayment, selectedMonths) {
        if (totalPrice > 0L && downPayment <= totalPrice) {
            InstallmentCalculator.calculatePlan(
                totalPricePkr = totalPrice,
                downPaymentPkr = downPayment,
                durationMonths = selectedMonths,
                dueDayOfMonth = 5,
                saleDateEpochMs = saleTimestamp
            )
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy && !isSendingOtp) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (createdResult == null) "Add Verified Customer" else "Verified Customer Account Created",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (createdResult == null) {
                            "Verify customer +92 mobile with SMS OTP and issue contract."
                        } else {
                            "Share login details with the customer for their portal."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { if (!isBusy && !isSendingOtp) onDismiss() },
                    modifier = Modifier.testTag("quick_create_close_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            AnimatedContent(
                targetState = createdResult,
                label = "quick_create_sheet_content"
            ) { result ->
                if (result != null) {
                    val shareSummaryText = remember(result) {
                        val (zaminName, zaminPhone) = InstallmentCalculator.parseGuarantorContact(result.record.emergencyContact)
                        buildString {
                            appendLine("Smart Mobile Finance - Customer Account")
                            appendLine("Customer: ${result.record.fullName} (${result.customerCode})")
                            appendLine("CNIC: ${result.record.cnicNumber}")
                            appendLine("Mobile (OTP Verified): ${result.phone}")
                            if (zaminName.isNotBlank()) {
                                val zaminLine = if (zaminPhone.isNotBlank()) "$zaminName ($zaminPhone)" else zaminName
                                appendLine("Guarantor (Zamin): $zaminLine")
                            }
                            appendLine("Device: ${result.record.mobileBrand} ${result.record.mobileModel}")
                            appendLine("IMEI: ${result.record.imei1}")
                            appendLine("Monthly EMI: ${InstallmentCalculator.formatPkr(result.record.monthlyInstallmentPkr)} x ${result.record.totalInstallments}m")
                            appendLine("Auto-Lock Grace: ${result.record.gracePeriodDays} day(s)")
                            if (result.email.isNotBlank()) {
                                appendLine("Email: ${result.email}")
                                append("Password: ${result.password}")
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(SlateCardGradient)
                                .padding(1.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(21.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, CobaltBrightBlue.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SlateCardGradient)
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = LuxuryEmerald
                                        )
                                        Text(
                                            text = "${result.record.fullName} • ${result.customerCode}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PlatinumBlueTint
                                        )
                                    }
                                    Text(
                                        text = "${result.record.mobileBrand} ${result.record.mobileModel} • IMEI ${result.record.imei1}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMutedText
                                    )
                                    HorizontalDivider(color = neoBankBorderColor(true))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("REMAINING BALANCE", style = MaterialTheme.typography.labelSmall, color = SlateMutedText)
                                            Text(
                                                text = InstallmentCalculator.formatPkr(result.record.remainingBalancePkr),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = CrispOffWhite
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("MONTHLY EMI", style = MaterialTheme.typography.labelSmall, color = SlateMutedText)
                                            Text(
                                                text = "${InstallmentCalculator.formatPkr(result.record.monthlyInstallmentPkr)} x ${result.record.totalInstallments}m",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = SkyCobalt
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = neoBankBorderColor(true))

                                    Surface(
                                        color = DeepSpaceNavy,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, neoBankBorderColor(true)),
                                        modifier = Modifier.testTag("copy_login_credentials_card")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "CUSTOMER CREDENTIALS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SkyCobalt
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Verified,
                                                        contentDescription = null,
                                                        tint = LuxuryEmerald,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Phone Verified",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LuxuryEmerald,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Mobile: ${result.phone}",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = CrispOffWhite
                                            )
                                            if (result.email.isNotBlank()) {
                                                Text(
                                                    text = "Email: ${result.email}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = CrispOffWhite
                                                )
                                                Text(
                                                    text = "Password: ${result.password}",
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontFamily = NeoBankSansFontFamily,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = CrispOffWhite
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        LuxuryGoldButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Customer Login Credentials", shareSummaryText))
                                credentialsCopied = true
                                Toast.makeText(context, "Credentials copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("copy_login_credentials_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (credentialsCopied) "Credentials Copied!" else "Copy Credentials",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareSummaryText)
                                }
                                val waIntent = Intent(sendIntent).apply { setPackage("com.whatsapp") }
                                try {
                                    context.startActivity(waIntent)
                                } catch (_: Exception) {
                                    runCatching {
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Customer Credentials"))
                                    }.onFailure {
                                        Toast.makeText(context, "No sharing app found on this device.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, LuxuryEmerald),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("share_whatsapp_credentials_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = LuxuryEmerald)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Share on WhatsApp",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = LuxuryEmerald
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    fullName = ""
                                    phone = ""
                                    otpCode = ""
                                    cnicNumber = ""
                                    guarantorName = ""
                                    guarantorPhone = ""
                                    graceDaysInput = "3"
                                    email = ""
                                    password = generateReadablePassword()
                                    mobileModel = ""
                                    imei = ""
                                    totalPriceInput = ""
                                    downPaymentInput = ""
                                    purchaseCostInput = ""
                                    photoUri = null
                                    cnicFrontUri = null
                                    cnicBackUri = null
                                    signatureBitmap = null
                                    showSignaturePad = false
                                    credentialsCopied = false
                                    validationError = null
                                    onCreateAnother()
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Add Another")
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Done")
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        validationError?.let { err ->
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Customer Full Name") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = {
                                    phone = it
                                    validationError = null
                                },
                                label = { Text("Mobile (+92 / 03XX)") },
                                placeholder = { Text("03001234567") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy && !isSendingOtp,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f).testTag("quick_create_phone_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val activity = context.findActivity()
                                    if (activity == null) {
                                        validationError = "Unable to request OTP from this screen."
                                    } else {
                                        validationError = null
                                        onSendOtp(activity, phone)
                                    }
                                },
                                enabled = !isBusy && !isSendingOtp && phoneIsValid,
                                border = BorderStroke(1.dp, if (phoneIsValid) LuxuryEmerald else neoBankBorderColor(isDark)),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("quick_create_send_otp_btn")
                            ) {
                                if (isSendingOtp) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Default.Sms,
                                        contentDescription = null,
                                        tint = if (phoneIsValid) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isOtpSent) "Resend" else "Send OTP",
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (phoneIsValid) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (normalizedPhone.isNotBlank()) {
                            Text(
                                text = "Formatted Mobile: $normalizedPhone",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NeoBankSansFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (phoneIsValid) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        when (otpState) {
                            is CustomerCreationOtpState.Sending -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = "Sending SMS verification code...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                                    )
                                }
                            }
                            is CustomerCreationOtpState.CodeSent -> {
                                Surface(
                                    color = LuxuryEmerald.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "OTP sent to ${otpState.phoneE164}. Enter the 6-digit code below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LuxuryEmerald,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                                    )
                                }
                            }
                            is CustomerCreationOtpState.Verified -> {
                                Surface(
                                    color = LuxuryEmerald.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, LuxuryEmerald)
                                ) {
                                    Text(
                                        text = "Phone ${otpState.phoneE164} auto-verified. Ready to create account.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LuxuryEmerald,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                                    )
                                }
                            }
                            is CustomerCreationOtpState.Error -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = otpState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                                    )
                                }
                            }
                            CustomerCreationOtpState.Idle -> Unit
                        }

                        AnimatedVisibility(visible = !isOtpAutoVerified) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("6-Digit OTP Code") },
                                leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().testTag("quick_create_otp_input")
                            )
                        }

                        OutlinedTextField(
                            value = cnicNumber,
                            onValueChange = { cnicNumber = it.take(18) },
                            label = { Text("Customer CNIC Number *") },
                            placeholder = { Text("35202-1234567-1") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_cnic_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = guarantorName,
                                onValueChange = { guarantorName = it },
                                label = { Text("Guarantor (Zamin) Name *") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).testTag("quick_create_guarantor_name_input")
                            )
                            OutlinedTextField(
                                value = guarantorPhone,
                                onValueChange = { guarantorPhone = it },
                                label = { Text("Zamin Phone *") },
                                placeholder = { Text("03XX...") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f).testTag("quick_create_guarantor_phone_input")
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Customer Email (optional for Email login)") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_email_input")
                        )

                        AnimatedVisibility(visible = email.isNotBlank()) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Portal Password (min 6 chars)") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    Row {
                                        TextButton(
                                            onClick = { password = generateReadablePassword() },
                                            enabled = !isBusy
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = "Generate password", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Auto")
                                        }
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                            )
                                        }
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("quick_create_password_input")
                            )
                        }

                        OutlinedTextField(
                            value = mobileModel,
                            onValueChange = { mobileModel = it },
                            label = { Text("Mobile Brand & Model (e.g. Samsung A55)") },
                            leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_model_input")
                        )

                        OutlinedTextField(
                            value = imei,
                            onValueChange = { imei = it.filter { ch -> ch.isDigit() }.take(15) },
                            label = { Text("IMEI Number (15 digits)") },
                            leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_imei_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = totalPriceInput,
                                onValueChange = { totalPriceInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Total Price (PKR)") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_price_input")
                            )
                            OutlinedTextField(
                                value = downPaymentInput,
                                onValueChange = { downPaymentInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Down Payment") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_down_input")
                            )
                        }

                        Text(
                            text = "Monthly Installments",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 6, 9, 12).forEach { months ->
                                FilterChip(
                                    selected = selectedMonths == months,
                                    onClick = { selectedMonths = months },
                                    label = { Text("${months}m") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = purchaseCostInput,
                            onValueChange = { purchaseCostInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Purchase Cost (PKR, Optional for Profit)") },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_cost_input")
                        )

                        OutlinedTextField(
                            value = graceDaysInput,
                            onValueChange = { graceDaysInput = it.filter(Char::isDigit).take(2) },
                            label = { Text("Auto-Lock Grace Days (default 3)") },
                            leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_grace_days_input")
                        )

                        Text(
                            text = "Optional KYC Photos & Signature",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                enabled = !isBusy,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (photoUri != null) "Photo ✓" else "Photo")
                            }
                            OutlinedButton(
                                onClick = { cnicFrontPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                enabled = !isBusy,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (cnicFrontUri != null) "CNIC F ✓" else "CNIC Front")
                            }
                            OutlinedButton(
                                onClick = { cnicBackPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                enabled = !isBusy,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(if (cnicBackUri != null) "CNIC B ✓" else "CNIC Back")
                            }
                            OutlinedButton(
                                onClick = { showSignaturePad = !showSignaturePad },
                                enabled = !isBusy,
                                modifier = Modifier.height(48.dp).testTag("quick_create_signature_toggle_btn")
                            ) {
                                Text(if (signatureBitmap != null) "Signature ✓" else "Sign Agreement")
                            }
                        }
                        AnimatedVisibility(visible = showSignaturePad) {
                            SignaturePadCard(
                                title = "Customer Signature (Optional)",
                                onConfirmSignature = { bmp ->
                                    signatureBitmap = bmp
                                    showSignaturePad = false
                                }
                            )
                        }

                        if (previewPlan != null) {
                            LuxuryGlassCard(
                                containerColor = if (isDark) Color(0xFF0A1124) else MaterialTheme.colorScheme.surfaceVariant,
                                borderColor = CobaltBrightBlue.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "REMAINING BALANCE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = InstallmentCalculator.formatPkr(previewPlan.financedPrincipalPkr),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "MONTHLY EMI ($selectedMonths MO)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = InstallmentCalculator.formatPkr(previewPlan.monthlyInstallmentPkr),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        LuxuryGoldButton(
                            onClick = {
                                val cleanName = fullName.trim()
                                val cleanCnic = cnicNumber.trim()
                                val cleanGuarantorName = guarantorName.trim()
                                val cleanGuarantorPhone = guarantorPhone.trim()
                                val cleanEmail = email.trim()
                                val cleanModel = mobileModel.trim()
                                val cleanImei = imei.trim()
                                val cleanOtp = otpCode.trim()
                                val safeGraceDays = (graceDaysInput.toLongOrNull() ?: 3L).coerceIn(0L, 30L)
                                validationError = when {
                                    cleanName.isBlank() -> "Enter customer full name."
                                    !phoneIsValid -> "Enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
                                    !isOtpAutoVerified && (!isOtpSent || cleanOtp.length < 6) ->
                                        "Tap Send OTP and enter the 6-digit SMS code first."
                                    cleanCnic.length < 5 -> "Enter customer CNIC number."
                                    cleanGuarantorName.isBlank() || cleanGuarantorPhone.length < 7 ->
                                        "Enter Guarantor (Zamin) name and phone number."
                                    cleanEmail.isNotBlank() && !cleanEmail.contains("@") ->
                                        "Enter a valid customer email or leave it blank."
                                    cleanEmail.isNotBlank() && password.length < 6 ->
                                        "Password must be at least 6 characters."
                                    cleanModel.isBlank() -> "Enter mobile brand and model."
                                    cleanImei.length < 14 -> "Enter a valid 15-digit IMEI number."
                                    totalPrice <= 0L -> "Enter total mobile price in PKR."
                                    downPayment > totalPrice -> "Down payment cannot exceed total price."
                                    else -> null
                                }
                                if (validationError == null) {
                                    val purchaseCost = purchaseCostInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    onVerifyAndCreate(
                                        cleanName,
                                        normalizedPhone,
                                        cleanOtp,
                                        cleanEmail,
                                        password,
                                        cleanModel,
                                        cleanImei,
                                        totalPrice,
                                        downPayment,
                                        selectedMonths,
                                        cleanCnic,
                                        cleanGuarantorName,
                                        cleanGuarantorPhone,
                                        safeGraceDays,
                                        purchaseCost,
                                        photoUri,
                                        cnicFrontUri,
                                        cnicBackUri,
                                        signatureBitmap
                                    )
                                }
                            },
                            enabled = !isBusy && !isSendingOtp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("quick_create_submit_btn")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Verifying & Creating...", fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = "Verify OTP & Create Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
