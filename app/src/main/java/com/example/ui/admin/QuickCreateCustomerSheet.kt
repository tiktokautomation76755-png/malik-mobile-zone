package com.example.ui.admin

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomerDocType
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.CustomerAccountCreationResult
import com.example.ui.components.KycPhotoCaptureCard
import com.example.ui.components.SignatureCaptureType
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
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.neoBankBorderColor
import com.example.util.SimSmsHelper
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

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
    onSendOtp: (String) -> Unit = {},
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
        signatureBitmap: Bitmap?,
        saleDateEpochMs: Long,
        firstDueEpochMs: Long,
        finalDueEpochMs: Long,
        signatureCaptureType: SignatureCaptureType,
        guarantorPhotoUri: Uri?,
        precompressedDocs: Map<CustomerDocType, String>
    ) -> Unit,
    onCreateAnother: () -> Unit,
    shopName: String = "Smart Mobile Finance"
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
    var graceDaysInput by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(true) }
    var mobileModel by remember { mutableStateOf("") }
    var imei by remember { mutableStateOf("") }
    var purchaseCostInput by remember { mutableStateOf("") }
    var totalPriceInput by remember { mutableStateOf("") }
    var downPaymentInput by remember { mutableStateOf("") }
    var durationMonthsInput by remember { mutableStateOf("") }

    var saleDate by remember { mutableStateOf(LocalDate.now()) }
    var saleTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var firstStartDate by remember { mutableStateOf(LocalDate.now().plusMonths(1)) }
    var dueTime by remember { mutableStateOf(LocalTime.of(10, 0)) }
    var finalEndDate by remember { mutableStateOf(InstallmentCalculator.defaultFinalInstallmentDate(LocalDate.now().plusMonths(1), 6)) }
    var finalEndOverridden by remember { mutableStateOf(false) }

    var activeDatePicker by remember { mutableStateOf<String?>(null) } // SALE, START, END
    var activeTimePicker by remember { mutableStateOf<String?>(null) } // SALE_TIME, DUE_TIME

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var photoBase64 by remember { mutableStateOf<String?>(null) }
    var cnicFrontUri by remember { mutableStateOf<Uri?>(null) }
    var cnicFrontBase64 by remember { mutableStateOf<String?>(null) }
    var cnicBackUri by remember { mutableStateOf<Uri?>(null) }
    var cnicBackBase64 by remember { mutableStateOf<String?>(null) }
    var guarantorPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var guarantorPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var signatureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var signatureCaptureType by remember { mutableStateOf(SignatureCaptureType.SIGNATURE) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var credentialsCopied by remember { mutableStateOf(false) }

    var pendingSmsTargetPhone by remember { mutableStateOf("") }
    var pendingSmsMessage by remember { mutableStateOf("") }
    val sendSmsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val p = pendingSmsTargetPhone
        val msg = pendingSmsMessage
        if (p.isNotBlank() && msg.isNotBlank()) {
            if (granted) {
                SimSmsHelper.sendDirectSimSms(context, p, msg)
                    .onSuccess { Toast.makeText(context, "SMS sent from your SIM.", Toast.LENGTH_SHORT).show() }
                    .onFailure {
                        runCatching { context.startActivity(SimSmsHelper.buildSmsComposerIntent(p, msg)) }
                    }
            } else {
                runCatching { context.startActivity(SimSmsHelper.buildSmsComposerIntent(p, msg)) }
            }
        }
    }

    fun dispatchViaOwnSim(targetPhone: String, message: String) {
        if (SimSmsHelper.hasSendSmsPermission(context)) {
            SimSmsHelper.sendDirectSimSms(context, targetPhone, message)
                .onSuccess { Toast.makeText(context, "SMS sent from your SIM.", Toast.LENGTH_SHORT).show() }
                .onFailure {
                    runCatching { context.startActivity(SimSmsHelper.buildSmsComposerIntent(targetPhone, message)) }
                }
        } else {
            pendingSmsTargetPhone = targetPhone
            pendingSmsMessage = message
            sendSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
        }
    }

    val normalizedPhone = remember(phone) {
        InstallmentCalculator.normalizePakistanE164Phone(phone)
    }
    val phoneIsValid = remember(normalizedPhone) {
        InstallmentCalculator.isValidPakistanMobile(normalizedPhone)
    }
    val isSendingOtp = otpState is CustomerCreationOtpState.Sending
    val isOtpSent = otpState is CustomerCreationOtpState.CodeSent || otpState is CustomerCreationOtpState.FallbackReady

    val totalPrice = totalPriceInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val downPayment = downPaymentInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val parsedMonths = durationMonthsInput.filter { it.isDigit() }.toIntOrNull() ?: 0
    val previewPlan = remember(totalPrice, downPayment, parsedMonths, firstStartDate, finalEndDate, dueTime) {
        if (totalPrice > 0L && downPayment <= totalPrice && parsedMonths in 1..60) {
            InstallmentCalculator.calculatePlanWithExplicitDates(
                totalPricePkr = totalPrice,
                downPaymentPkr = downPayment,
                durationMonths = parsedMonths,
                firstStartDate = firstStartDate,
                finalEndDate = finalEndDate,
                dueTime = dueTime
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
                        text = if (createdResult == null) "Add Verified Customer" else "Customer Account Created",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (createdResult == null) {
                            "Send OTP / Portal PIN, set exact schedule dates, and create customer account."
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
                    val effectivePin = result.portalPin.ifBlank { otpCode }
                    val welcomeText = remember(result, effectivePin) {
                        SimSmsHelper.buildCustomerWelcomeSms(
                            shopName = shopName,
                            customerName = result.record.fullName,
                            customerCode = result.customerCode,
                            mobile = result.phone,
                            pinOrPassword = effectivePin.ifBlank { result.password },
                            monthlyEmiPkr = result.record.monthlyInstallmentPkr,
                            firstDueDateLabel = InstallmentCalculator.formatLocalDate(
                                InstallmentCalculator.epochMsToLocalDate(result.record.nextPaymentDateEpochMs)
                            )
                        )
                    }
                    val shareSummaryText = remember(result, welcomeText) {
                        val (zaminName, zaminPhone) = InstallmentCalculator.parseGuarantorContact(result.record.emergencyContact)
                        buildString {
                            appendLine(welcomeText)
                            appendLine("CNIC: ${result.record.cnicNumber}")
                            if (zaminName.isNotBlank()) {
                                val zaminLine = if (zaminPhone.isNotBlank()) "$zaminName ($zaminPhone)" else zaminName
                                appendLine("Guarantor (Zamin): $zaminLine")
                            }
                            appendLine("Device: ${result.record.mobileBrand} ${result.record.mobileModel} • IMEI: ${result.record.imei1}")
                            appendLine("End Date: ${InstallmentCalculator.formatLocalDate(InstallmentCalculator.epochMsToLocalDate(result.record.finalPaymentDateEpochMs))}")
                            if (result.email.isNotBlank() && result.password.isNotBlank()) {
                                appendLine("Email Login: ${result.email} / ${result.password}")
                            }
                        }.trim()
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
                                            Text("MONTHLY QIST", style = MaterialTheme.typography.labelSmall, color = SlateMutedText)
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
                                                    text = "CUSTOMER PORTAL ACCESS",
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
                                                        text = "Active",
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
                                            if (effectivePin.isNotBlank()) {
                                                Text(
                                                    text = "Portal PIN: $effectivePin",
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = NeoBankSansFontFamily,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    color = LuxuryEmerald
                                                )
                                            }
                                            if (result.email.isNotBlank() && result.password.isNotBlank()) {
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { dispatchViaOwnSim(result.phone, welcomeText) },
                                border = BorderStroke(1.dp, CobaltBrightBlue),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, tint = CobaltBrightBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send via SIM", fontWeight = FontWeight.SemiBold, color = CobaltBrightBlue)
                            }
                            OutlinedButton(
                                onClick = {
                                    val waIntent = SimSmsHelper.buildWhatsAppFallbackIntent(result.phone, shareSummaryText)
                                    try {
                                        context.startActivity(waIntent)
                                    } catch (_: Exception) {
                                        runCatching {
                                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareSummaryText)
                                            }, "Share Credentials"))
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, LuxuryEmerald),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("share_whatsapp_credentials_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = LuxuryEmerald, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WhatsApp", fontWeight = FontWeight.SemiBold, color = LuxuryEmerald)
                            }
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
                                    graceDaysInput = ""
                                    email = ""
                                    password = ""
                                    mobileModel = ""
                                    imei = ""
                                    totalPriceInput = ""
                                    downPaymentInput = ""
                                    purchaseCostInput = ""
                                    durationMonthsInput = ""
                                    saleDate = LocalDate.now()
                                    saleTime = LocalTime.now().withSecond(0).withNano(0)
                                    firstStartDate = saleDate.plusMonths(1)
                                    dueTime = LocalTime.of(10, 0)
                                    finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(firstStartDate, 6)
                                    finalEndOverridden = false
                                    photoUri = null
                                    photoBase64 = null
                                    cnicFrontUri = null
                                    cnicFrontBase64 = null
                                    cnicBackUri = null
                                    cnicBackBase64 = null
                                    guarantorPhotoUri = null
                                    guarantorPhotoBase64 = null
                                    signatureBitmap = null
                                    signatureCaptureType = SignatureCaptureType.SIGNATURE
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
                            label = { Text("Customer Full Name *") },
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
                                label = { Text("Mobile (+92 / 03XX) *") },
                                placeholder = { Text("03001234567") },
                                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy && !isSendingOtp,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f).testTag("quick_create_phone_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    validationError = null
                                    onSendOtp(phone)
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Text(
                                            text = "Sending via Master OTP Gateway (10s auto-fallback to SIM/WhatsApp)...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            is CustomerCreationOtpState.CodeSent -> {
                                Surface(
                                    color = LuxuryEmerald.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "OTP dispatched to ${otpState.phoneE164}. Customer enters this 6-digit PIN:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LuxuryEmerald,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Code: ${otpState.otpCode}",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = LuxuryEmerald
                                            )
                                            TextButton(onClick = { otpCode = otpState.otpCode }) {
                                                Text("Use Code")
                                            }
                                        }
                                    }
                                }
                            }
                            is CustomerCreationOtpState.FallbackReady -> {
                                Surface(
                                    color = StatusAmberDue.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StatusAmberDue.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("otp_fallback_card")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = otpState.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "6-Digit Code: ${otpState.otpCode}",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            TextButton(onClick = { otpCode = otpState.otpCode }) {
                                                Text("Use Code")
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { dispatchViaOwnSim(otpState.phoneE164, otpState.messageText) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("My SIM", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val wa = SimSmsHelper.buildWhatsAppFallbackIntent(otpState.phoneE164, otpState.messageText)
                                                    runCatching { context.startActivity(wa) }.onFailure {
                                                        Toast.makeText(context, "WhatsApp not installed.", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("WhatsApp", maxLines = 1)
                                            }
                                        }
                                    }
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

                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("6-Digit OTP / Portal PIN *") },
                            placeholder = { Text("Enter sent OTP or custom 6-digit PIN") },
                            leadingIcon = { Icon(Icons.Default.Sms, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_otp_input")
                        )

                        OutlinedTextField(
                            value = cnicNumber,
                            onValueChange = { cnicNumber = InstallmentCalculator.formatCnicAuto(it) },
                            label = { Text("Customer CNIC (13 digits) *") },
                            placeholder = { Text("35202-1234567-1") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                                label = { Text("Guarantor (Zamin) *") },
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
                            onValueChange = {
                                email = it
                                if (it.isNotBlank() && password.isBlank()) {
                                    password = generateReadablePassword()
                                }
                            },
                            label = { Text("Customer Email (Optional for Email sign-in)") },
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
                                label = { Text("Email Password (min 6 chars)") },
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
                            label = { Text("Mobile Brand & Model *") },
                            placeholder = { Text("e.g. Samsung Galaxy A55") },
                            leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                            singleLine = true,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("quick_create_model_input")
                        )

                        OutlinedTextField(
                            value = imei,
                            onValueChange = { imei = it.filter { ch -> ch.isDigit() }.take(15) },
                            label = { Text("IMEI Number (15 digits) *") },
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
                                label = { Text("Total Price (PKR) *") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_price_input")
                            )
                            OutlinedTextField(
                                value = downPaymentInput,
                                onValueChange = { downPaymentInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Down Payment *") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_down_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = durationMonthsInput,
                                onValueChange = { raw ->
                                    durationMonthsInput = raw.filter(Char::isDigit).take(2)
                                    val m = durationMonthsInput.toIntOrNull()
                                    if (!finalEndOverridden && m != null && m in 1..60) {
                                        finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(firstStartDate, m)
                                    }
                                },
                                label = { Text("Months *") },
                                placeholder = { Text("6") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_months_input")
                            )
                            OutlinedTextField(
                                value = graceDaysInput,
                                onValueChange = { graceDaysInput = it.filter(Char::isDigit).take(2) },
                                label = { Text("Grace Days") },
                                placeholder = { Text("3") },
                                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("quick_create_grace_days_input")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 6, 9, 12).forEach { months ->
                                FilterChip(
                                    selected = parsedMonths == months,
                                    onClick = {
                                        durationMonthsInput = months.toString()
                                        if (!finalEndOverridden) {
                                            finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(firstStartDate, months)
                                        }
                                    },
                                    label = { Text("${months}m") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            text = "Schedule Dates & Handover Time",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activeDatePicker = "SALE" },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("quick_create_sale_date_btn")
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "Sale Date",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = InstallmentCalculator.formatLocalDate(saleDate),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { activeTimePicker = "SALE_TIME" },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("quick_create_sale_time_btn")
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "Sale Time",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = InstallmentCalculator.formatLocalTime(saleTime),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { activeDatePicker = "START" },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("quick_create_start_date_btn")
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "First Due Date",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = InstallmentCalculator.formatLocalDate(firstStartDate),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { activeTimePicker = "DUE_TIME" },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("quick_create_due_time_btn")
                            ) {
                                Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "Due Time",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = InstallmentCalculator.formatLocalTime(dueTime),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { activeDatePicker = "END" },
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("quick_create_end_date_btn")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Final End Date:",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = InstallmentCalculator.formatLocalDate(finalEndDate),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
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

                        Text(
                            text = "Optional KYC Photos, Signature & Thumb Impression",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        KycPhotoCaptureCard(
                            title = "Customer Photo",
                            slotTag = "quick_customer_photo",
                            icon = Icons.Default.CameraAlt,
                            selectedUri = photoUri,
                            compressedBase64 = photoBase64,
                            enabled = !isBusy && !isSendingOtp,
                            onImageCaptured = { uri, b64 ->
                                photoUri = uri
                                photoBase64 = b64
                            },
                            onRemoveImage = {
                                photoUri = null
                                photoBase64 = null
                            }
                        )
                        KycPhotoCaptureCard(
                            title = "CNIC Front",
                            slotTag = "quick_cnic_front",
                            icon = Icons.Default.Badge,
                            selectedUri = cnicFrontUri,
                            compressedBase64 = cnicFrontBase64,
                            enabled = !isBusy && !isSendingOtp,
                            onImageCaptured = { uri, b64 ->
                                cnicFrontUri = uri
                                cnicFrontBase64 = b64
                            },
                            onRemoveImage = {
                                cnicFrontUri = null
                                cnicFrontBase64 = null
                            }
                        )
                        KycPhotoCaptureCard(
                            title = "CNIC Back",
                            slotTag = "quick_cnic_back",
                            icon = Icons.Default.Badge,
                            selectedUri = cnicBackUri,
                            compressedBase64 = cnicBackBase64,
                            enabled = !isBusy && !isSendingOtp,
                            onImageCaptured = { uri, b64 ->
                                cnicBackUri = uri
                                cnicBackBase64 = b64
                            },
                            onRemoveImage = {
                                cnicBackUri = null
                                cnicBackBase64 = null
                            }
                        )
                        KycPhotoCaptureCard(
                            title = "Guarantor Photo",
                            slotTag = "quick_guarantor_photo",
                            icon = Icons.Default.VerifiedUser,
                            selectedUri = guarantorPhotoUri,
                            compressedBase64 = guarantorPhotoBase64,
                            enabled = !isBusy && !isSendingOtp,
                            onImageCaptured = { uri, b64 ->
                                guarantorPhotoUri = uri
                                guarantorPhotoBase64 = b64
                            },
                            onRemoveImage = {
                                guarantorPhotoUri = null
                                guarantorPhotoBase64 = null
                            }
                        )
                        OutlinedButton(
                            onClick = { showSignaturePad = !showSignaturePad },
                            enabled = !isBusy && !isSendingOtp,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_create_signature_toggle_btn")
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    signatureBitmap == null -> "Capture Signature or Thumb (Angootha)"
                                    signatureCaptureType == SignatureCaptureType.THUMBPRINT -> "Thumb Impression Ready ✓"
                                    else -> "Digital Signature Ready ✓"
                                },
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        AnimatedVisibility(visible = showSignaturePad) {
                            SignaturePadCard(
                                title = "Agreement Verification (Signature or Angootha)",
                                customerCnic = cnicNumber,
                                onConfirmSignature = { bmp ->
                                    signatureBitmap = bmp
                                    signatureCaptureType = SignatureCaptureType.SIGNATURE
                                    showSignaturePad = false
                                },
                                onConfirmCapture = { bmp, captureType ->
                                    signatureBitmap = bmp
                                    signatureCaptureType = captureType
                                    showSignaturePad = false
                                }
                            )
                        }

                        if (previewPlan != null) {
                            LuxuryGlassCard(
                                containerColor = if (isDark) Color(0xFF0A1124) else MaterialTheme.colorScheme.surfaceVariant,
                                borderColor = CobaltBrightBlue.copy(alpha = 0.45f)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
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
                                                text = "MONTHLY QIST ($parsedMonths MO)",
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
                                    Text(
                                        text = "Start: ${InstallmentCalculator.formatLocalDate(firstStartDate)} (${InstallmentCalculator.formatLocalTime(dueTime)}) • End: ${InstallmentCalculator.formatLocalDate(finalEndDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
                                val cleanOtp = otpCode.filter(Char::isDigit).take(6)
                                val safeGraceDays = (graceDaysInput.toLongOrNull() ?: 3L).coerceIn(0L, 30L)
                                validationError = when {
                                    cleanName.isBlank() -> "Enter customer full name."
                                    !phoneIsValid -> "Enter a valid Pakistani mobile number (+92 3XX XXXXXXX)."
                                    cleanOtp.length != 6 -> "Enter the 6-digit OTP / Portal PIN code first."
                                    !InstallmentCalculator.isValidCnic(cleanCnic) -> "Enter a valid 13-digit CNIC (XXXXX-XXXXXXX-X)."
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
                                    parsedMonths !in 1..60 -> "Enter installment duration between 1 and 60 months."
                                    finalEndDate.isBefore(firstStartDate) -> "Final installment date cannot be before start date."
                                    else -> null
                                }
                                if (validationError == null) {
                                    val purchaseCost = purchaseCostInput.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    val saleEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(saleDate, saleTime)
                                    val firstDueEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(firstStartDate, dueTime)
                                    val finalDueEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(finalEndDate, dueTime)
                                    val preDocs = buildMap {
                                        photoBase64?.let { put(CustomerDocType.CUSTOMER_PHOTO, it) }
                                        cnicFrontBase64?.let { put(CustomerDocType.CNIC_FRONT, it) }
                                        cnicBackBase64?.let { put(CustomerDocType.CNIC_BACK, it) }
                                        guarantorPhotoBase64?.let { put(CustomerDocType.GUARANTOR_PHOTO, it) }
                                    }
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
                                        parsedMonths,
                                        cleanCnic,
                                        cleanGuarantorName,
                                        cleanGuarantorPhone,
                                        safeGraceDays,
                                        purchaseCost,
                                        photoUri,
                                        cnicFrontUri,
                                        cnicBackUri,
                                        signatureBitmap,
                                        saleEpoch,
                                        firstDueEpoch,
                                        finalDueEpoch,
                                        signatureCaptureType,
                                        guarantorPhotoUri,
                                        preDocs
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
                                Text("Creating Account...", fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = "Create Customer Account",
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

    activeDatePicker?.let { mode ->
        val initialLocal = when (mode) {
            "SALE" -> saleDate
            "START" -> firstStartDate
            else -> finalEndDate
        }
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = initialLocal.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ms = dateState.selectedDateMillis
                        if (ms != null) {
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            when (mode) {
                                "SALE" -> saleDate = picked
                                "START" -> {
                                    firstStartDate = picked
                                    if (!finalEndOverridden && parsedMonths in 1..60) {
                                        finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(picked, parsedMonths)
                                    }
                                }
                                "END" -> {
                                    finalEndDate = picked
                                    finalEndOverridden = true
                                }
                            }
                        }
                        activeDatePicker = null
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePicker = null }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    activeTimePicker?.let { mode ->
        val initTime = if (mode == "SALE_TIME") saleTime else dueTime
        val timeState = rememberTimePickerState(
            initialHour = initTime.hour,
            initialMinute = initTime.minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = { Text(if (mode == "SALE_TIME") "Handover Time" else "Installment Due Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedTime = LocalTime.of(timeState.hour, timeState.minute)
                        if (mode == "SALE_TIME") saleTime = pickedTime else dueTime = pickedTime
                        activeTimePicker = null
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) { Text("Cancel") }
            }
        )
    }
}
