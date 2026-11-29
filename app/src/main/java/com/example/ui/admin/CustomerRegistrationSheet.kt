package com.example.ui.admin

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceConditionType
import com.example.data.model.InstallmentCalculator
import com.example.dca.DeviceCompatibilityChecker
import com.example.ui.components.SignaturePadCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.components.statusColorFor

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
        signatureBitmap: Bitmap?
    ) -> Unit)? = null
) {
    val context = LocalContext.current
    var fullName by remember { mutableStateOf("") }
    var fatherName by remember { mutableStateOf("") }
    var primaryPhone by remember { mutableStateOf("") }
    var secondaryPhone by remember { mutableStateOf("") }
    var cnicNumber by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }

    var brandExpanded by remember { mutableStateOf(false) }
    var mobileBrand by remember { mutableStateOf("Samsung") }
    var mobileModel by remember { mutableStateOf("") }
    var androidVersionText by remember { mutableStateOf("14") }
    var imei1 by remember { mutableStateOf("") }
    var imei2 by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var conditionType by remember { mutableStateOf(DeviceConditionType.NEW) }
    var conditionNotes by remember { mutableStateOf("") }

    var purchaseCostText by remember { mutableStateOf("") }
    var totalPriceText by remember { mutableStateOf("85000") }
    var downPaymentText by remember { mutableStateOf("25000") }
    var durationText by remember { mutableStateOf("6") }
    var dueDayText by remember { mutableStateOf("5") }
    var graceDaysText by remember { mutableStateOf("3") }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var cnicFrontUri by remember { mutableStateOf<Uri?>(null) }
    var cnicBackUri by remember { mutableStateOf<Uri?>(null) }
    var signatureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri
    }
    val cnicFrontPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cnicFrontUri = uri
    }
    val cnicBackPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cnicBackUri = uri
    }

    val totalPrice = totalPriceText.toLongOrNull() ?: 0L
    val downPayment = downPaymentText.toLongOrNull() ?: 0L
    val duration = (durationText.toIntOrNull() ?: 6).coerceIn(1, 60)
    val dueDay = (dueDayText.toIntOrNull() ?: 5).coerceIn(1, 28)
    val androidVer = (androidVersionText.toIntOrNull() ?: 14).coerceIn(6, 16)

    val calc = remember(totalPrice, downPayment, duration, dueDay) {
        InstallmentCalculator.calculatePlan(totalPrice, downPayment, duration, dueDay, System.currentTimeMillis())
    }
    val compat = remember(mobileBrand, mobileModel, androidVer) {
        DeviceCompatibilityChecker.evaluate(mobileBrand, mobileModel, androidVer)
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Register Customer & Sale",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("1. Personal & KYC Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth().testTag("reg_full_name"))
            OutlinedTextField(value = fatherName, onValueChange = { fatherName = it }, label = { Text("Father's Name *") }, modifier = Modifier.fillMaxWidth().testTag("reg_father_name"))
            val normalizedPrimaryPreview = remember(primaryPhone) {
                InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = primaryPhone,
                    onValueChange = { primaryPhone = it },
                    label = { Text("Primary Mobile *") },
                    placeholder = { Text("03001234567 or 3001234567") },
                    supportingText = if (normalizedPrimaryPreview.isNotBlank()) {
                        { Text("OTP Format: $normalizedPrimaryPreview") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f).testTag("reg_primary_phone")
                )
                OutlinedTextField(
                    value = secondaryPhone,
                    onValueChange = { secondaryPhone = it },
                    label = { Text("Secondary Mobile") },
                    placeholder = { Text("03XX...") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = cnicNumber,
                onValueChange = { cnicNumber = it },
                label = { Text("CNIC Number (e.g. 35202-1234567-1) *") },
                modifier = Modifier.fillMaxWidth().testTag("reg_cnic")
            )
            OutlinedTextField(
                value = customerEmail,
                onValueChange = { customerEmail = it },
                label = { Text("Customer Google Email (for Portal Login) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth().testTag("reg_email")
            )
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Complete Address *") }, modifier = Modifier.fillMaxWidth().testTag("reg_address"))
            OutlinedTextField(value = emergencyContact, onValueChange = { emergencyContact = it }, label = { Text("Emergency Contact (Optional)") }, modifier = Modifier.fillMaxWidth())

            Text("KYC Documents & Digital Signature", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Text(if (photoUri != null) " Photo ✓" else " Photo", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { cnicFrontPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null)
                    Text(if (cnicFrontUri != null) " CNIC F ✓" else " CNIC Front", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { cnicBackPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null)
                    Text(if (cnicBackUri != null) " CNIC B ✓" else " CNIC Back", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { showSignaturePad = !showSignaturePad },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = if (signatureBitmap != null) "Signature ✓" else "Add Signature",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            if (showSignaturePad) {
                SignaturePadCard(
                    title = "Customer Agreement Signature (Optional)",
                    onConfirmSignature = { bmp ->
                        signatureBitmap = bmp
                        showSignaturePad = false
                    }
                )
            }

            Spacer(Modifier.height(6.dp))
            Text("2. Mobile Hardware Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            ExposedDropdownMenuBox(expanded = brandExpanded, onExpandedChange = { brandExpanded = !brandExpanded }) {
                OutlinedTextField(
                    value = mobileBrand,
                    onValueChange = { mobileBrand = it },
                    label = { Text("Mobile Brand *") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth()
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
                OutlinedTextField(value = mobileModel, onValueChange = { mobileModel = it }, label = { Text("Model *") }, modifier = Modifier.weight(2f).testTag("reg_model"))
                OutlinedTextField(
                    value = androidVersionText,
                    onValueChange = { androidVersionText = it },
                    label = { Text("Android OS") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Device Compatibility Indicator
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(compat.tier.label, statusColorFor(compat.tier.name))
                        StatusPill(compat.recommendedMethod.label, MaterialTheme.colorScheme.primary)
                    }
                    Text(compat.summary, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = imei1,
                    onValueChange = { imei1 = it.filter(Char::isDigit).take(15) },
                    label = { Text("IMEI 1 (15 digits) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("reg_imei1")
                )
                OutlinedTextField(
                    value = imei2,
                    onValueChange = { imei2 = it.filter(Char::isDigit).take(15) },
                    label = { Text("IMEI 2 (Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
            OutlinedTextField(value = serialNumber, onValueChange = { serialNumber = it }, label = { Text("Serial Number *") }, modifier = Modifier.fillMaxWidth().testTag("reg_serial"))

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
                OutlinedTextField(value = conditionNotes, onValueChange = { conditionNotes = it }, label = { Text("Used Device Condition Notes (Battery, Screen, PTA status)") }, modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(6.dp))
            Text("3. Installment Plan (PKR)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = totalPriceText,
                    onValueChange = { totalPriceText = it },
                    label = { Text("Total Price (PKR) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("reg_total_price")
                )
                OutlinedTextField(
                    value = downPaymentText,
                    onValueChange = { downPaymentText = it },
                    label = { Text("Down Payment *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("reg_down_payment")
                )
            }
            OutlinedTextField(
                value = purchaseCostText,
                onValueChange = { purchaseCostText = it.filter(Char::isDigit) },
                label = { Text("Shop Purchase Cost (PKR, Optional for Profit)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("reg_purchase_cost")
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it },
                    label = { Text("Months *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it },
                    label = { Text("Due Day (1-28)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = graceDaysText,
                    onValueChange = { graceDaysText = it },
                    label = { Text("Grace Days") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Calculated Plan Preview
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Auto-Calculated Installment Summary", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("Financed Balance: ${InstallmentCalculator.formatPkr(calc.financedPrincipalPkr)}")
                    Text("Monthly Installment: ${InstallmentCalculator.formatPkr(calc.monthlyInstallmentPkr)} x ${calc.totalInstallments} months", fontWeight = FontWeight.Bold)
                    Text("Next Due: ${formatDateShort(calc.nextPaymentDateEpochMs)} • Final Date: ${formatDateShort(calc.finalPaymentDateEpochMs)}")
                }
            }

            validationError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = {
                    val formattedPrimary = InstallmentCalculator.normalizePakistanE164Phone(primaryPhone)
                    val formattedSecondary = secondaryPhone.trim().takeIf { it.isNotEmpty() }?.let { rawSec ->
                        if (InstallmentCalculator.isValidPakistanMobile(rawSec)) {
                            InstallmentCalculator.normalizePakistanE164Phone(rawSec)
                        } else rawSec
                    }
                    val err = when {
                        fullName.trim().length < 2 -> "Enter customer's full name."
                        fatherName.trim().length < 2 -> "Enter father's name."
                        !InstallmentCalculator.isValidPakistanMobile(formattedPrimary) -> "Enter a valid Pakistani mobile (03XXXXXXXXX, 3XXXXXXXXX, or +923XXXXXXXXX)."
                        cnicNumber.trim().length < 13 -> "Enter a valid 13-digit CNIC (e.g. 35202-1234567-1)."
                        !customerEmail.contains("@") -> "Enter customer's valid Google email for portal sign-in."
                        address.trim().length < 4 -> "Enter complete address."
                        mobileModel.trim().isEmpty() -> "Enter mobile model."
                        !InstallmentCalculator.isValidImeiFormat(imei1) -> "Enter a valid 15-digit numeric IMEI 1."
                        imei2.isNotBlank() && !InstallmentCalculator.isValidImeiFormat(imei2) -> "IMEI 2 must be 15 numeric digits if provided."
                        serialNumber.trim().length < 3 -> "Enter device serial number."
                        totalPrice <= 0L || downPayment > totalPrice -> "Verify total price and down payment."
                        else -> null
                    }
                    if (err != null) {
                        validationError = err
                    } else {
                        validationError = null
                        val grace = (graceDaysText.toIntOrNull() ?: 3).coerceIn(0, 30)
                        val purchaseCost = purchaseCostText.toLongOrNull() ?: 0L
                        val ext = onSubmitWithExtras
                        if (ext != null) {
                            ext(
                                fullName, fatherName, formattedPrimary, formattedSecondary,
                                cnicNumber, address, emergencyContact.ifBlank { null }, customerEmail,
                                mobileBrand, mobileModel, androidVer, imei1, imei2.ifBlank { null },
                                serialNumber, conditionType, conditionNotes.ifBlank { null },
                                totalPrice, downPayment, duration, dueDay, grace,
                                photoUri, cnicFrontUri, cnicBackUri,
                                purchaseCost, signatureBitmap
                            )
                        } else {
                            onSubmit(
                                fullName, fatherName, formattedPrimary, formattedSecondary,
                                cnicNumber, address, emergencyContact.ifBlank { null }, customerEmail,
                                mobileBrand, mobileModel, androidVer, imei1, imei2.ifBlank { null },
                                serialNumber, conditionType, conditionNotes.ifBlank { null },
                                totalPrice, downPayment, duration, dueDay, grace,
                                photoUri, cnicFrontUri, cnicBackUri
                            )
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_customer_registration"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (isBusy) "Saving to Cloud..." else "Register Customer & Generate Sale")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
