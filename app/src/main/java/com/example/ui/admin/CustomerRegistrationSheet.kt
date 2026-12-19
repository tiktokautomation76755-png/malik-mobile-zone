package com.example.ui.admin

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CustomerDocType
import com.example.data.model.DeviceConditionType
import com.example.data.model.InstallmentCalculator
import com.example.data.repository.CustomerAccountCreationResult
import com.example.dca.DeviceCompatibilityChecker
import com.example.ui.components.KycPhotoCaptureCard
import com.example.ui.components.SignatureCaptureType
import com.example.ui.components.SignaturePadCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.LuxuryGoldButton
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.neoBankBorderColor
import com.example.util.SimSmsHelper
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerRegistrationScreen(
    isBusy: Boolean,
    onBack: () -> Unit,
    onSubmit: (
        fullName: String,
        fatherName: String,
        primaryPhone: String,
        secondaryPhone: String?,
        cnicNumber: String,
        address: String,
        emergencyContact: String?,
        customerEmail: String,
        mobileBrand: String,
        mobileModel: String,
        androidVersion: Int,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        dueDayOfMonth: Int,
        gracePeriodDays: Int,
        photoUri: Uri?,
        cnicFrontUri: Uri?,
        cnicBackUri: Uri?
    ) -> Unit,
    onSubmitWithExtras: ((
        fullName: String,
        fatherName: String,
        primaryPhone: String,
        secondaryPhone: String?,
        cnicNumber: String,
        address: String,
        emergencyContact: String?,
        customerEmail: String,
        mobileBrand: String,
        mobileModel: String,
        androidVersion: Int,
        imei1: String,
        imei2: String?,
        serialNumber: String,
        conditionType: DeviceConditionType,
        conditionNotes: String?,
        totalPricePkr: Long,
        downPaymentPkr: Long,
        durationMonths: Int,
        dueDayOfMonth: Int,
        gracePeriodDays: Int,
        photoUri: Uri?,
        cnicFrontUri: Uri?,
        cnicBackUri: Uri?,
        purchaseCostPkr: Long,
        signatureBitmap: Bitmap?,
        saleDateEpochMs: Long,
        firstStartDateEpochMs: Long,
        finalEndDateEpochMs: Long,
        signatureCaptureType: SignatureCaptureType,
        guarantorPhotoUri: Uri?,
        precompressedDocs: Map<CustomerDocType, String>,
        portalPin: String
    ) -> Unit)? = null,
    otpState: CustomerCreationOtpState = CustomerCreationOtpState.Idle,
    onSendOtp: (String) -> Unit = {},
    onResetOtp: () -> Unit = {},
    latestRegistrationResult: CustomerAccountCreationResult? = null,
    onClearRegistrationResult: () -> Unit = {},
    onOpenCustomerProfile: (String) -> Unit = {},
    shopName: String = "Smart Mobile Finance",
    collectors: List<String> = emptyList(),
    onAssignedCollectorSelected: (String) -> Unit = {},
    onLaunchQrEnrollment: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var currentStep by remember { mutableIntStateOf(1) }

    var fullName by remember { mutableStateOf("") }
    var fatherName by remember { mutableStateOf("") }
    var primaryPhone by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var secondaryPhone by remember { mutableStateOf("") }
    var cnicNumber by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var guarantorName by remember { mutableStateOf("") }
    var guarantorPhone by remember { mutableStateOf("") }
    var selectedCollector by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }

    var brandExpanded by remember { mutableStateOf(false) }
    var mobileBrand by remember { mutableStateOf("") }
    var mobileModel by remember { mutableStateOf("") }
    var androidVersionText by remember { mutableStateOf("") }
    var imei1 by remember { mutableStateOf("") }
    var imei2 by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var conditionType by remember { mutableStateOf(DeviceConditionType.NEW) }
    var conditionNotes by remember { mutableStateOf("") }

    var purchaseCostText by remember { mutableStateOf("") }
    var totalPriceText by remember { mutableStateOf("") }
    var downPaymentText by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("") }
    var graceDaysText by remember { mutableStateOf("") }

    var saleDate by remember { mutableStateOf(LocalDate.now()) }
    var saleTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var firstStartDate by remember { mutableStateOf(LocalDate.now().plusMonths(1)) }
    var dueTime by remember { mutableStateOf(LocalTime.of(10, 0)) }
    var finalEndDate by remember {
        mutableStateOf(InstallmentCalculator.defaultFinalInstallmentDate(LocalDate.now().plusMonths(1), 6))
    }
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

    val normalizedPrimaryPreview = remember(primaryPhone) {
        InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
    }
    val phoneIsValid = remember(normalizedPrimaryPreview) {
        InstallmentCalculator.isValidPakistanMobile(normalizedPrimaryPreview)
    }
    val isSendingOtp = otpState is CustomerCreationOtpState.Sending
    val isOtpSent = otpState is CustomerCreationOtpState.CodeSent || otpState is CustomerCreationOtpState.FallbackReady

    val totalPrice = totalPriceText.filter(Char::isDigit).toLongOrNull() ?: 0L
    val downPayment = downPaymentText.filter(Char::isDigit).toLongOrNull() ?: 0L
    val parsedMonths = durationText.filter(Char::isDigit).toIntOrNull() ?: 0
    val androidVer = (androidVersionText.filter(Char::isDigit).toIntOrNull() ?: 14).coerceIn(6, 16)

    val calc = remember(totalPrice, downPayment, parsedMonths, firstStartDate, finalEndDate, dueTime) {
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
    val compat = remember(mobileBrand, mobileModel, androidVer) {
        DeviceCompatibilityChecker.evaluate(mobileBrand, mobileModel, androidVer)
    }

    fun validateStep1(): String? {
        val formattedPrimary = InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
        val cleanEmail = customerEmail.trim()
        return when {
            fullName.trim().length < 2 -> "Enter customer's full name."
            fatherName.trim().length < 2 -> "Enter father's name."
            !InstallmentCalculator.isValidPakistanMobile(formattedPrimary) ->
                "Enter a valid Pakistani mobile (03XXXXXXXXX, 3XXXXXXXXX, or +923XXXXXXXXX)."
            otpCode.isNotBlank() && otpCode.length != 6 ->
                "Enter a full 6-digit Portal PIN / OTP or leave blank to auto-generate."
            !InstallmentCalculator.isValidCnic(cnicNumber) ->
                "Enter a valid 13-digit CNIC (e.g. 35202-1234567-1)."
            cleanEmail.isNotBlank() && !cleanEmail.contains("@") ->
                "Enter a valid customer email or leave it blank."
            address.trim().length < 4 -> "Enter complete address."
            else -> null
        }
    }

    fun validateStep2(): String? {
        val gPhone = guarantorPhone.trim()
        return when {
            gPhone.isNotBlank() && !InstallmentCalculator.isValidPakistanMobile(
                InstallmentCalculator.normalizePakistanE164Phone(gPhone)
            ) -> "Enter a valid +92 mobile number for Guarantor or leave blank."
            mobileBrand.trim().isEmpty() -> "Select or enter mobile brand."
            mobileModel.trim().isEmpty() -> "Enter mobile model."
            !InstallmentCalculator.isValidImeiFormat(imei1) -> "Enter a valid 15-digit numeric IMEI 1."
            imei2.isNotBlank() && !InstallmentCalculator.isValidImeiFormat(imei2) ->
                "IMEI 2 must be 15 numeric digits if provided."
            serialNumber.trim().length < 3 -> "Enter device serial number."
            totalPrice <= 0L || downPayment > totalPrice -> "Verify total price and down payment."
            parsedMonths !in 1..60 -> "Enter installment duration between 1 and 60 months."
            finalEndDate.isBefore(firstStartDate) -> "Final installment date cannot be before start date."
            else -> null
        }
    }

    fun buildEmergencyContactString(): String? {
        val gName = guarantorName.trim()
        val gPhoneRaw = guarantorPhone.trim()
        val gPhoneNorm = if (gPhoneRaw.isNotEmpty() && InstallmentCalculator.isValidPakistanMobile(gPhoneRaw)) {
            InstallmentCalculator.normalizePakistanE164Phone(gPhoneRaw)
        } else {
            gPhoneRaw
        }
        return when {
            gName.isNotEmpty() && gPhoneNorm.isNotEmpty() -> "$gName ($gPhoneNorm)"
            gName.isNotEmpty() -> gName
            gPhoneNorm.isNotEmpty() -> gPhoneNorm
            else -> null
        }
    }

    fun resetForm() {
        currentStep = 1
        fullName = ""
        fatherName = ""
        primaryPhone = ""
        otpCode = ""
        secondaryPhone = ""
        cnicNumber = ""
        address = ""
        guarantorName = ""
        guarantorPhone = ""
        selectedCollector = ""
        customerEmail = ""
        mobileBrand = ""
        mobileModel = ""
        androidVersionText = ""
        imei1 = ""
        imei2 = ""
        serialNumber = ""
        conditionType = DeviceConditionType.NEW
        conditionNotes = ""
        purchaseCostText = ""
        totalPriceText = ""
        downPaymentText = ""
        durationText = ""
        graceDaysText = ""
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
        validationError = null
        credentialsCopied = false
    }

    BackHandler {
        if (latestRegistrationResult == null && currentStep > 1) {
            validationError = null
            currentStep -= 1
        } else {
            onClearRegistrationResult()
            onResetOtp()
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (latestRegistrationResult != null) "Customer Registered" else "New Qist Sale",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (latestRegistrationResult == null && currentStep > 1) {
                                validationError = null
                                currentStep -= 1
                            } else {
                                onClearRegistrationResult()
                                onResetOtp()
                                onBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (latestRegistrationResult != null) {
                val result = latestRegistrationResult
                val pinText = result.portalPin.ifBlank { otpCode.ifBlank { "Issued" } }
                val welcomeMsg = SimSmsHelper.buildCustomerWelcomeSms(
                    shopName = shopName,
                    customerName = fullName.ifBlank { result.customerCode },
                    customerCode = result.customerCode,
                    mobile = result.phone,
                    pinOrPassword = pinText,
                    monthlyEmiPkr = calc?.monthlyInstallmentPkr ?: result.record.monthlyInstallmentPkr,
                    firstDueDateLabel = InstallmentCalculator.formatLocalDate(firstStartDate)
                )
                val shareSummaryText = buildString {
                    appendLine("$shopName — Customer Portal Access")
                    appendLine("Code: ${result.customerCode}")
                    appendLine("Mobile: ${result.phone}")
                    appendLine("6-Digit Portal PIN: $pinText")
                    if (result.email.isNotBlank() && result.password.isNotBlank()) {
                        appendLine("Email: ${result.email}")
                        appendLine("Password: ${result.password}")
                    }
                    if (calc != null) {
                        appendLine("Monthly EMI: ${InstallmentCalculator.formatPkr(calc.monthlyInstallmentPkr)} x ${calc.totalInstallments} months")
                        appendLine("First Due: ${InstallmentCalculator.formatLocalDate(firstStartDate)} (${InstallmentCalculator.formatLocalTime(dueTime)})")
                    }
                }.trim()

                LuxuryGlassCard(
                    cornerRadius = 18.dp,
                    borderColor = LuxuryEmerald.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("registration_success_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = LuxuryEmerald,
                                modifier = Modifier.size(30.dp)
                            )
                            Column {
                                Text(
                                    text = "Customer Registered!",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = LuxuryEmerald
                                )
                                Text(
                                    text = "Khata ledger, installment schedule & portal PIN are active.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, neoBankBorderColor())
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Customer Code: ${result.customerCode}", fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Mobile: ${result.phone}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Text(
                                    text = "6-Digit Portal PIN: $pinText",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = LuxuryEmerald
                                )
                                if (calc != null) {
                                    Text(
                                        text = "Plan: ${InstallmentCalculator.formatPkr(calc.monthlyInstallmentPkr)}/mo × ${calc.totalInstallments} months • Start ${InstallmentCalculator.formatLocalDate(firstStartDate)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        LuxuryGoldButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Customer Portal Credentials", shareSummaryText))
                                credentialsCopied = true
                                Toast.makeText(context, "Credentials copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (credentialsCopied) "Credentials Copied!" else "Copy Portal Credentials", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { dispatchViaOwnSim(result.phone, welcomeMsg) },
                                border = BorderStroke(1.dp, CobaltBrightBlue),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = null, tint = CobaltBrightBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send via My SIM", maxLines = 1, overflow = TextOverflow.Ellipsis, color = CobaltBrightBlue)
                            }
                            OutlinedButton(
                                onClick = {
                                    val waIntent = SimSmsHelper.buildWhatsAppFallbackIntent(result.phone, shareSummaryText)
                                    runCatching { context.startActivity(waIntent) }.onFailure {
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, shareSummaryText)
                                                    },
                                                    "Share Credentials"
                                                )
                                            )
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, LuxuryEmerald),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = LuxuryEmerald, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis, color = LuxuryEmerald)
                            }
                        }

                        Button(
                            onClick = { onLaunchQrEnrollment(result.customerId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("launch_qr_enrollment_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Launch QR Enrollment", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { onOpenCustomerProfile(result.customerId) },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("open_registered_profile_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open Customer Profile", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                resetForm()
                                onClearRegistrationResult()
                                onResetOtp()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Register Another")
                        }
                    }
                }
                return@Column
            }

            // 3-Step Promoter Wizard Stepper Header
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, neoBankBorderColor())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val steps = listOf(
                        1 to "Customer",
                        2 to "Device & Plan",
                        3 to "Agreement"
                    )
                    steps.forEach { (stepNum, stepTitle) ->
                        val isActive = currentStep == stepNum
                        val isDone = currentStep > stepNum
                        val pillColor = when {
                            isActive -> MaterialTheme.colorScheme.primary
                            isDone -> LuxuryEmerald
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val labelColor = when {
                            isActive -> MaterialTheme.colorScheme.primary
                            isDone -> LuxuryEmerald
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    validationError = null
                                    when {
                                        stepNum < currentStep -> currentStep = stepNum
                                        stepNum == 2 && currentStep == 1 -> {
                                            val err = validateStep1()
                                            if (err == null) currentStep = 2 else validationError = err
                                        }
                                        stepNum == 3 && currentStep == 2 -> {
                                            val err = validateStep2()
                                            if (err == null) currentStep = 3 else validationError = err
                                        }
                                        stepNum == 3 && currentStep == 1 -> {
                                            val err1 = validateStep1()
                                            if (err1 != null) {
                                                validationError = err1
                                            } else {
                                                val err2 = validateStep2()
                                                if (err2 != null) {
                                                    validationError = err2
                                                    currentStep = 2
                                                } else {
                                                    currentStep = 3
                                                }
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("reg_stepper_$stepNum"),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(pillColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isDone) "✓" else stepNum.toString(),
                                    color = if (isActive || isDone) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stepTitle,
                                fontSize = 11.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = labelColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "qist_onboarding_wizard_step"
            ) { step ->
                when (step) {
                    1 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("reg_step_1"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Step 1: Customer & KYC Photos",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_full_name")
                            )
                            OutlinedTextField(
                                value = fatherName,
                                onValueChange = { fatherName = it },
                                label = { Text("Father's Name *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_father_name")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = primaryPhone,
                                    onValueChange = { primaryPhone = it },
                                    label = { Text("Primary Mobile (+92) *") },
                                    placeholder = { Text("03001234567") },
                                    supportingText = if (normalizedPrimaryPreview.isNotBlank()) {
                                        { Text("Formatted: $normalizedPrimaryPreview") }
                                    } else null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_primary_phone")
                                )
                                OutlinedButton(
                                    onClick = {
                                        validationError = null
                                        onSendOtp(primaryPhone)
                                    },
                                    enabled = !isBusy && !isSendingOtp && phoneIsValid,
                                    border = BorderStroke(1.dp, if (phoneIsValid) LuxuryEmerald else neoBankBorderColor()),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.height(54.dp).testTag("reg_send_otp_btn")
                                ) {
                                    if (isSendingOtp) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(
                                            Icons.Default.Sms,
                                            contentDescription = null,
                                            tint = if (phoneIsValid) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isOtpSent) "Resend" else "Send OTP",
                                            color = if (phoneIsValid) LuxuryEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "OTP ${otpState.otpCode} sent to ${otpState.phoneE164}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = LuxuryEmerald,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(onClick = { otpCode = otpState.otpCode }) {
                                                Text("Use Code")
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
                                            Text(otpState.reason, style = MaterialTheme.typography.bodySmall)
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
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = secondaryPhone,
                                    onValueChange = { secondaryPhone = it },
                                    label = { Text("Secondary (+92)") },
                                    placeholder = { Text("03XX...") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = otpCode,
                                    onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                                    label = { Text("6-Digit PIN / OTP") },
                                    placeholder = { Text("Auto if blank") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_otp_pin_input")
                                )
                            }

                            OutlinedTextField(
                                value = cnicNumber,
                                onValueChange = { cnicNumber = InstallmentCalculator.formatCnicAuto(it) },
                                label = { Text("CNIC Number (e.g. 35202-1234567-1) *") },
                                placeholder = { Text("35202-1234567-1") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_cnic")
                            )
                            OutlinedTextField(
                                value = customerEmail,
                                onValueChange = { customerEmail = it },
                                label = { Text("Customer Email (Optional for Portal Sign-In)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_email")
                            )
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text("Complete Address *") },
                                modifier = Modifier.fillMaxWidth().testTag("reg_address")
                            )

                            Text("Compressed KYC Photos", style = MaterialTheme.typography.labelLarge)
                            KycPhotoCaptureCard(
                                title = "Customer Photo",
                                slotTag = "customer_photo",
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
                                slotTag = "cnic_front",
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
                                slotTag = "cnic_back",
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

                            validationError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }

                            Button(
                                onClick = {
                                    val err = validateStep1()
                                    if (err != null) {
                                        validationError = err
                                    } else {
                                        validationError = null
                                        currentStep = 2
                                    }
                                },
                                enabled = !isBusy && !isSendingOtp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("reg_step_next_1"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Next: Device & Plan", fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        }
                    }

                    2 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("reg_step_2"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Step 2: Guarantor, Device & Plan (Rs.)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = guarantorName,
                                    onValueChange = { guarantorName = it },
                                    label = { Text("Guarantor Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_guarantor_name")
                                )
                                OutlinedTextField(
                                    value = guarantorPhone,
                                    onValueChange = { guarantorPhone = it },
                                    label = { Text("Guarantor +92 Phone") },
                                    placeholder = { Text("03001234567") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_guarantor_phone")
                                )
                            }

                            KycPhotoCaptureCard(
                                title = "Guarantor Photo",
                                slotTag = "guarantor_photo",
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

                            if (collectors.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Assign Recovery Collector (Optional)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = selectedCollector.isBlank(),
                                            onClick = { selectedCollector = "" },
                                            label = { Text("Shopkeeper") },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        collectors.forEach { collector ->
                                            FilterChip(
                                                selected = selectedCollector == collector,
                                                onClick = { selectedCollector = collector },
                                                label = { Text(collector) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("reg_collector_$collector")
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = neoBankBorderColor())

                            Text(
                                text = "Mobile Hardware Details",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            ExposedDropdownMenuBox(
                                expanded = brandExpanded,
                                onExpandedChange = { brandExpanded = !brandExpanded }
                            ) {
                                OutlinedTextField(
                                    value = mobileBrand,
                                    onValueChange = { mobileBrand = it },
                                    label = { Text("Mobile Brand *") },
                                    placeholder = { Text("e.g. Samsung, Apple, Vivo") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandExpanded) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                                        .fillMaxWidth()
                                        .testTag("reg_brand")
                                )
                                ExposedDropdownMenu(expanded = brandExpanded, onDismissRequest = { brandExpanded = false }) {
                                    DeviceCompatibilityChecker.supportedBrands.forEach { brand ->
                                        DropdownMenuItem(
                                            text = { Text(brand) },
                                            onClick = { mobileBrand = brand; brandExpanded = false }
                                        )
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = mobileModel,
                                    onValueChange = { mobileModel = it },
                                    label = { Text("Model *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(2f).testTag("reg_model")
                                )
                                OutlinedTextField(
                                    value = androidVersionText,
                                    onValueChange = { androidVersionText = it.filter(Char::isDigit).take(2) },
                                    label = { Text("Android OS") },
                                    placeholder = { Text("14") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (mobileBrand.isNotBlank() || mobileModel.isNotBlank()) {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StatusPill(compat.tier.label, statusColorFor(compat.tier.name))
                                            StatusPill(compat.recommendedMethod.label, MaterialTheme.colorScheme.primary)
                                        }
                                        Text(compat.summary, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = imei1,
                                    onValueChange = { imei1 = it.filter(Char::isDigit).take(15) },
                                    label = { Text("IMEI 1 (15 digits) *") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_imei1")
                                )
                                OutlinedTextField(
                                    value = imei2,
                                    onValueChange = { imei2 = it.filter(Char::isDigit).take(15) },
                                    label = { Text("IMEI 2 (Optional)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (imei1.isNotEmpty()) {
                                val validFmt = InstallmentCalculator.isValidImeiFormat(imei1)
                                val validLuhn = InstallmentCalculator.isValidImeiLuhn(imei1)
                                Text(
                                    text = when {
                                        !validFmt -> "IMEI 1: ${imei1.length}/15 digits entered (*#06#)"
                                        validLuhn -> "IMEI 1: Valid 15-digit GSMA Luhn checksum"
                                        else -> "IMEI 1: 15 digits entered (verify GSMA Luhn check digit on box/dialer)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (validLuhn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedTextField(
                                value = serialNumber,
                                onValueChange = { serialNumber = it },
                                label = { Text("Serial Number *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_serial")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DeviceConditionType.entries.forEach { cond ->
                                    FilterChip(
                                        selected = conditionType == cond,
                                        onClick = { conditionType = cond },
                                        label = { Text("${cond.label} Phone") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                            if (conditionType == DeviceConditionType.USED) {
                                OutlinedTextField(
                                    value = conditionNotes,
                                    onValueChange = { conditionNotes = it },
                                    label = { Text("Used Device Condition Notes (Battery, Screen, PTA status)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            HorizontalDivider(color = neoBankBorderColor())

                            Text(
                                text = "Installment Plan & Schedule (Rs.)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = totalPriceText,
                                    onValueChange = { totalPriceText = it.filter(Char::isDigit) },
                                    label = { Text("Total Price (Rs.) *") },
                                    placeholder = { Text("0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_total_price")
                                )
                                OutlinedTextField(
                                    value = downPaymentText,
                                    onValueChange = { downPaymentText = it.filter(Char::isDigit) },
                                    label = { Text("Down Payment *") },
                                    placeholder = { Text("0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_down_payment")
                                )
                            }
                            OutlinedTextField(
                                value = purchaseCostText,
                                onValueChange = { purchaseCostText = it.filter(Char::isDigit) },
                                label = { Text("Shop Purchase Cost (Rs., Optional for Profit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reg_purchase_cost")
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = durationText,
                                    onValueChange = { raw ->
                                        durationText = raw.filter(Char::isDigit).take(2)
                                        val m = durationText.toIntOrNull()
                                        if (!finalEndOverridden && m != null && m in 1..60) {
                                            finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(firstStartDate, m)
                                        }
                                    },
                                    label = { Text("Months *") },
                                    placeholder = { Text("6") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("reg_duration_months")
                                )
                                OutlinedTextField(
                                    value = graceDaysText,
                                    onValueChange = { graceDaysText = it.filter(Char::isDigit).take(2) },
                                    label = { Text("Grace Days") },
                                    placeholder = { Text("3") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 6, 9, 12).forEach { months ->
                                    FilterChip(
                                        selected = parsedMonths == months,
                                        onClick = {
                                            durationText = months.toString()
                                            if (!finalEndOverridden) {
                                                finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(firstStartDate, months)
                                            }
                                        },
                                        label = { Text("${months}m") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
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
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("reg_sale_date_btn")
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
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("reg_sale_time_btn")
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
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("reg_start_date_btn")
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
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("reg_due_time_btn")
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("reg_end_date_btn")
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

                            if (calc != null) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "Auto-Calculated Installment Summary",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text("Financed Balance: ${InstallmentCalculator.formatPkr(calc.financedPrincipalPkr)}")
                                        Text(
                                            "Monthly Installment: ${InstallmentCalculator.formatPkr(calc.monthlyInstallmentPkr)} x ${calc.totalInstallments} months",
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Start: ${InstallmentCalculator.formatLocalDate(firstStartDate)} (${InstallmentCalculator.formatLocalTime(dueTime)}) • End: ${InstallmentCalculator.formatLocalDate(finalEndDate)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            validationError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        validationError = null
                                        currentStep = 1
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(0.9f).height(52.dp).testTag("reg_step_back_2")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Back")
                                }
                                Button(
                                    onClick = {
                                        val err = validateStep2()
                                        if (err != null) {
                                            validationError = err
                                        } else {
                                            validationError = null
                                            currentStep = 3
                                        }
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1.4f).height(52.dp).testTag("reg_step_next_2")
                                ) {
                                    Text("Next: Agreement", fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("reg_step_3"),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Step 3: Agreement, Signature & Confirm",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            LuxuryGlassCard(cornerRadius = 16.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Qist / Installment Agreement Summary",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("Customer: ${fullName.trim()} (${normalizedPrimaryPreview.ifBlank { primaryPhone.trim() }})")
                                    Text("CNIC: $cnicNumber", style = MaterialTheme.typography.bodySmall)
                                    buildEmergencyContactString()?.let { gText ->
                                        Text("Guarantor: $gText", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (selectedCollector.isNotBlank()) {
                                        Text("Assigned Collector: $selectedCollector", style = MaterialTheme.typography.bodySmall)
                                    }
                                    HorizontalDivider(color = neoBankBorderColor())
                                    Text("Device: ${mobileBrand.trim()} ${mobileModel.trim()} • IMEI: $imei1")
                                    Text("Total Price: ${InstallmentCalculator.formatPkr(totalPrice)} • Down Payment: ${InstallmentCalculator.formatPkr(downPayment)}")
                                    if (calc != null) {
                                        Text(
                                            text = "Financed: ${InstallmentCalculator.formatPkr(calc.financedPrincipalPkr)} • ${InstallmentCalculator.formatPkr(calc.monthlyInstallmentPkr)}/mo × ${calc.totalInstallments} months",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "First Due: ${InstallmentCalculator.formatLocalDate(firstStartDate)} (${InstallmentCalculator.formatLocalTime(dueTime)}) • Final End: ${InstallmentCalculator.formatLocalDate(finalEndDate)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Late or defaulted installments may trigger remote device restriction until balance is cleared.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                color = LuxuryEmerald.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verified_agreement_trust_badge")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = LuxuryEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Secure & Encrypted — Verified Installment Agreement",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LuxuryEmerald
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showSignaturePad = !showSignaturePad },
                                enabled = !isBusy && !isSendingOtp,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reg_signature_toggle_btn")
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

                            validationError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        validationError = null
                                        currentStep = 2
                                    },
                                    enabled = !isBusy && !isSendingOtp,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(0.85f).height(52.dp).testTag("reg_step_back_3")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Back")
                                }
                                Button(
                                    onClick = {
                                        val err = validateStep1() ?: validateStep2()
                                        if (err != null) {
                                            validationError = err
                                            return@Button
                                        }
                                        val formattedPrimary = InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
                                        val formattedSecondary = secondaryPhone.trim().takeIf { it.isNotEmpty() }?.let { rawSec ->
                                            if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                                                InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                                            } else {
                                                rawSec
                                            }
                                        }
                                        val cleanEmail = customerEmail.trim()
                                        val resolvedEmergency = buildEmergencyContactString()
                                        validationError = null
                                        onAssignedCollectorSelected(selectedCollector)
                                        val grace = (graceDaysText.filter(Char::isDigit).toIntOrNull() ?: 3).coerceIn(0, 30)
                                        val purchaseCost = purchaseCostText.filter(Char::isDigit).toLongOrNull() ?: 0L
                                        val computedDueDay = firstStartDate.dayOfMonth.coerceIn(1, 28)
                                        val saleEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(saleDate, saleTime)
                                        val firstStartEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(firstStartDate, dueTime)
                                        val finalEndEpoch = InstallmentCalculator.combineDateAndTimeEpochMs(finalEndDate, dueTime)
                                        val ext = onSubmitWithExtras
                                        if (ext != null) {
                                            val preDocs = buildMap {
                                                photoBase64?.let { put(CustomerDocType.CUSTOMER_PHOTO, it) }
                                                cnicFrontBase64?.let { put(CustomerDocType.CNIC_FRONT, it) }
                                                cnicBackBase64?.let { put(CustomerDocType.CNIC_BACK, it) }
                                                guarantorPhotoBase64?.let { put(CustomerDocType.GUARANTOR_PHOTO, it) }
                                            }
                                            ext(
                                                fullName, fatherName, formattedPrimary, formattedSecondary,
                                                cnicNumber, address, resolvedEmergency, cleanEmail,
                                                mobileBrand, mobileModel, androidVer, imei1, imei2.ifBlank { null },
                                                serialNumber, conditionType, conditionNotes.ifBlank { null },
                                                totalPrice, downPayment, parsedMonths, computedDueDay, grace,
                                                photoUri, cnicFrontUri, cnicBackUri,
                                                purchaseCost, signatureBitmap,
                                                saleEpoch, firstStartEpoch, finalEndEpoch, signatureCaptureType,
                                                guarantorPhotoUri, preDocs, otpCode
                                            )
                                        } else {
                                            onSubmit(
                                                fullName, fatherName, formattedPrimary, formattedSecondary,
                                                cnicNumber, address, resolvedEmergency, cleanEmail,
                                                mobileBrand, mobileModel, androidVer, imei1, imei2.ifBlank { null },
                                                serialNumber, conditionType, conditionNotes.ifBlank { null },
                                                totalPrice, downPayment, parsedMonths, computedDueDay, grace,
                                                photoUri, cnicFrontUri, cnicBackUri
                                            )
                                        }
                                    },
                                    enabled = !isBusy && !isSendingOtp,
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .height(52.dp)
                                        .testTag("submit_customer_registration"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Saving to Cloud...")
                                    } else {
                                        Text("Register Customer & Sale", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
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
                                    val m = parsedMonths.takeIf { it in 1..60 } ?: 6
                                    if (!finalEndOverridden) {
                                        finalEndDate = InstallmentCalculator.defaultFinalInstallmentDate(picked, m)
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
