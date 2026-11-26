package com.example.ui.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DcaConfig
import com.example.data.model.DcaLog
import com.example.data.model.DcaProviderType
import com.example.data.remote.DcaProviderDirectory
import com.example.dca.DeviceCompatibilityChecker
import com.example.dca.DeviceControlManager
import com.example.dca.QrProvisioningGenerator
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateTime
import com.example.ui.components.statusColorFor
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.rememberAppHaptic

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceEnrollmentCenterScreen(
    customersState: UiState<List<CustomerRecord>>,
    dcaLogsState: UiState<List<DcaLog>>,
    dcaConfig: DcaConfig?,
    isBusy: Boolean,
    onMarkQrGenerated: (CustomerRecord) -> Unit,
    onEnrollDevice: (CustomerRecord) -> Unit,
    onLockDevice: (CustomerRecord, String) -> Unit,
    onUnlockDevice: (CustomerRecord, String) -> Unit,
    onReleaseDevice: (CustomerRecord) -> Unit,
    onSaveDcaConfig: (DcaProviderType, String, String, Long, Long) -> Unit,
    businessContact: BusinessContactConfig = BusinessContactConfig()
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    val localDpc = remember { DeviceControlManager(context).inspectLocalDpcStatus() }
    val detectedChecksum = remember { QrProvisioningGenerator.computePackageSigningChecksum(context) }
    var activeTab by remember { mutableStateOf("QR") } // QR, COMPATIBILITY, PROVIDERS, LOGS

    // Compatibility Checker state
    var compatBrand by remember { mutableStateOf("Samsung") }
    var brandMenuExpanded by remember { mutableStateOf(false) }
    var compatModel by remember { mutableStateOf("Galaxy A15") }
    var compatAndroidText by remember { mutableStateOf("14") }

    // QR Generator state
    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    var selectedCustomerId by remember(customers) { mutableStateOf(customers.firstOrNull()?.id ?: "") }
    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId } ?: customers.firstOrNull()
    var apkUrl by remember { mutableStateOf("https://smartmobilefinance.pk/app/smart-finance-dpc.apk") }
    var checksumOverride by remember { mutableStateOf("") }
    var wifiSsid by remember { mutableStateOf("") }
    var wifiPass by remember { mutableStateOf("") }

    // Provider Config state
    var selectedProvider by remember(dcaConfig) {
        mutableStateOf(DcaProviderType.fromRaw(dcaConfig?.selectedProvider ?: DcaProviderType.ANDROID_DPC_LOCAL.name))
    }
    var baseUrlInput by remember(dcaConfig) {
        val defaultUrl = BuildConfig.DCA_API_BASE_URL.takeUnless { it == "YOUR_DCA_API_BASE_URL" }.orEmpty()
        mutableStateOf(dcaConfig?.baseUrl ?: defaultUrl)
    }
    var webhookInput by remember(dcaConfig) { mutableStateOf(dcaConfig?.webhookUrl ?: "") }
    var graceInput by remember(dcaConfig) { mutableStateOf((dcaConfig?.defaultGracePeriodDays ?: 3L).toString()) }
    var autoLockInput by remember(dcaConfig) { mutableStateOf((dcaConfig?.autoLockAfterGraceDays ?: 7L).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "dca_header_card", contentType = "header_card") {
            LuxuryGlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Device Control & Enrollment Center", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "This Device (${localDpc.manufacturer} ${localDpc.model}, Android ${localDpc.androidRelease}): " +
                            if (localDpc.isDeviceOwner) "DEVICE OWNER ACTIVE"
                            else if (localDpc.isDeviceAdminActive) "DEVICE ADMIN ACTIVE"
                            else "Standard App Mode (Factory-Reset QR needed for Device Owner)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item(key = "dca_tabs_row", contentType = "tab_row") {
            val dcaTabs = remember { listOf("QR" to "QR Setup", "COMPAT" to "Check Model", "PROVIDERS" to "DCA API", "LOGS" to "Logs") }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    items = dcaTabs,
                    key = { (key, _) -> key },
                    contentType = { "dca_tab_chip" }
                ) { (key, label) ->
                    FilterChip(
                        selected = activeTab == key,
                        onClick = { activeTab = key },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        when (activeTab) {
            "QR" -> {
                item(key = "dca_qr_generator_card", contentType = "qr_generator") {
                    LuxuryGlassCard(cornerRadius = 18.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Factory-Reset Android Enterprise QR Provisioning", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "1. Factory reset the customer's phone before handover.\n" +
                                    "2. On the Android Welcome screen, tap anywhere 6 times.\n" +
                                    "3. Connect Wi-Fi and scan this QR code to install Smart Mobile Finance as authorized Device Owner.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (customers.isNotEmpty()) {
                                var custExpanded by remember { mutableStateOf(false) }
                                ExposedDropdownMenuBox(expanded = custExpanded, onExpandedChange = { custExpanded = !custExpanded }) {
                                    OutlinedTextField(
                                        value = selectedCustomer?.let { "${it.customerCode} - ${it.fullName} (${it.mobileBrand})" } ?: "",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Assign to Customer") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = custExpanded) },
                                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                                    )
                                    ExposedDropdownMenu(expanded = custExpanded, onDismissRequest = { custExpanded = false }) {
                                        customers.forEach { c ->
                                            DropdownMenuItem(
                                                text = { Text("${c.customerCode} - ${c.fullName} (${c.imei1})") },
                                                onClick = { selectedCustomerId = c.id; custExpanded = false }
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = apkUrl,
                                onValueChange = { apkUrl = it },
                                label = { Text("Signed DPC APK Download HTTPS URL") },
                                supportingText = {
                                    Text(
                                        if (apkUrl.trim().startsWith("https://")) {
                                            "Host your signed release APK at this verified HTTPS URL before scanning the QR on a physical device."
                                        } else {
                                            "Warning: Android Enterprise QR provisioning requires a valid https:// APK download URL."
                                        }
                                    )
                                },
                                isError = !apkUrl.trim().startsWith("https://"),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = checksumOverride,
                                onValueChange = { checksumOverride = it },
                                label = { Text("Release APK Signature Checksum Override (Optional)") },
                                supportingText = {
                                    Text("Current build checksum: $detectedChecksum")
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("qr_checksum_input")
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = wifiSsid, onValueChange = { wifiSsid = it }, label = { Text("Shop Wi-Fi SSID (Optional)") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = wifiPass, onValueChange = { wifiPass = it }, label = { Text("Wi-Fi Password") }, modifier = Modifier.weight(1f))
                            }

                            if (selectedCustomer != null) {
                                val qrJson = remember(
                                    selectedCustomer.id,
                                    apkUrl,
                                    checksumOverride,
                                    wifiSsid,
                                    wifiPass,
                                    businessContact
                                ) {
                                    QrProvisioningGenerator.buildAndroidEnterpriseProvisioningJson(
                                        context = context,
                                        customerId = selectedCustomer.id,
                                        customerCode = selectedCustomer.customerCode,
                                        imei1 = selectedCustomer.imei1,
                                        apkDownloadUrl = apkUrl,
                                        wifiSsid = wifiSsid,
                                        wifiPassword = wifiPass,
                                        overrideSignatureChecksum = checksumOverride,
                                        masterPinHash = businessContact.masterPinHash,
                                        shopName = businessContact.shopName,
                                        adminPhone = businessContact.ownerPhone
                                    )
                                }
                                val qrBitmap = remember(qrJson) { QrProvisioningGenerator.generateQrBitmap(qrJson, 560) }
                                if (qrBitmap != null) {
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    ) {
                                        Image(
                                            bitmap = qrBitmap,
                                            contentDescription = "Android Enterprise Enrollment QR Code",
                                            modifier = Modifier
                                                .size(220.dp)
                                                .padding(12.dp)
                                        )
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { onMarkQrGenerated(selectedCustomer) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.QrCode2, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Log QR Ready")
                                    }
                                    Button(
                                        onClick = { onEnrollDevice(selectedCustomer) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Enrolled")
                                    }
                                }
                            }
                        }
                    }
                }
                items(
                    items = customers,
                    key = { "dca_cust_${it.id}" },
                    contentType = { "dca_customer_card" }
                ) { cust ->
                    LuxuryGlassCard(cornerRadius = 16.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cust.customerCode} • ${cust.mobileBrand} ${cust.mobileModel}", fontWeight = FontWeight.Bold)
                                StatusPill(cust.deviceLockStatus, statusColorFor(cust.deviceLockStatus))
                            }
                            Text("IMEI: ${cust.imei1} • ${cust.compatibilityTier}", style = MaterialTheme.typography.labelSmall)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.heavyAction()
                                        onLockDevice(cust, "Manual Admin lock")
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lock", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.heavyAction()
                                        onUnlockDevice(cust, "Manual Admin unlock")
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Unlock", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.heavyAction()
                                        onReleaseDevice(cust)
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Release", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            "COMPAT" -> {
                item(key = "dca_compat_checker_card", contentType = "compat_checker") {
                    val assessment = DeviceCompatibilityChecker.evaluate(
                        compatBrand,
                        compatModel,
                        compatAndroidText.toIntOrNull() ?: 14
                    )
                    LuxuryGlassCard(cornerRadius = 18.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Honest OEM & Android Enterprise Compatibility Check", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            ExposedDropdownMenuBox(expanded = brandMenuExpanded, onExpandedChange = { brandMenuExpanded = !brandMenuExpanded }) {
                                OutlinedTextField(
                                    value = compatBrand,
                                    onValueChange = { compatBrand = it },
                                    label = { Text("Manufacturer / Brand") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandMenuExpanded) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth()
                                )
                                ExposedDropdownMenu(expanded = brandMenuExpanded, onDismissRequest = { brandMenuExpanded = false }) {
                                    DeviceCompatibilityChecker.supportedBrands.forEach { b ->
                                        DropdownMenuItem(text = { Text(b) }, onClick = { compatBrand = b; brandMenuExpanded = false })
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = compatModel, onValueChange = { compatModel = it }, label = { Text("Model") }, modifier = Modifier.weight(2f))
                                OutlinedTextField(
                                    value = compatAndroidText,
                                    onValueChange = { compatAndroidText = it },
                                    label = { Text("Android Ver") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(assessment.tier.label, statusColorFor(assessment.tier.name))
                                StatusPill(assessment.recommendedMethod.label, MaterialTheme.colorScheme.primary)
                            }
                            Text(assessment.summary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            if (assessment.capabilities.isNotEmpty()) {
                                Text("Verified Capabilities:", style = MaterialTheme.typography.labelLarge)
                                assessment.capabilities.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            }
                            Text("Technical Limitations:", style = MaterialTheme.typography.labelLarge)
                            assessment.limitations.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            Text("Reseller / OEM Approval Requirements:", style = MaterialTheme.typography.labelLarge)
                            assessment.externalRequirements.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }

            "PROVIDERS" -> {
                item(key = "dca_provider_config_card", contentType = "provider_config") {
                    LuxuryGlassCard(cornerRadius = 18.dp) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Active DCA / MDM Provider Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val hasConfiguredKey = BuildConfig.DCA_API_KEY.isNotBlank() && BuildConfig.DCA_API_KEY != "YOUR_DCA_API_KEY"
                            Text(
                                text = "API Key Secret Status: " + if (hasConfiguredKey) {
                                    "Configured via AI Studio Secrets"
                                } else {
                                    "Not set (using built-in Android Enterprise Local DPC; add DCA_API_KEY & DCA_API_BASE_URL in Secrets for commercial API)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                DcaProviderType.entries.forEach { prov ->
                                    FilterChip(
                                        selected = selectedProvider == prov,
                                        onClick = { selectedProvider = prov },
                                        label = { Text(prov.label) },
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    )
                                }
                            }
                            OutlinedTextField(value = baseUrlInput, onValueChange = { baseUrlInput = it }, label = { Text("External DCA Base HTTPS URL") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = webhookInput, onValueChange = { webhookInput = it }, label = { Text("Cloud Function Webhook Receiver URL") }, modifier = Modifier.fillMaxWidth())
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = graceInput, onValueChange = { graceInput = it }, label = { Text("Default Grace (Days)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = autoLockInput, onValueChange = { autoLockInput = it }, label = { Text("Auto-Lock Day") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            Button(
                                onClick = {
                                    onSaveDcaConfig(
                                        selectedProvider,
                                        baseUrlInput,
                                        webhookInput,
                                        graceInput.toLongOrNull() ?: 3L,
                                        autoLockInput.toLongOrNull() ?: 7L
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_dca_config_btn")
                            ) {
                                Icon(Icons.Default.CloudSync, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Save DCA Integration Settings")
                            }
                        }
                    }
                }
                items(
                    items = DcaProviderDirectory.providers,
                    key = { it.name },
                    contentType = { "provider_profile" }
                ) { profile ->
                    LuxuryGlassCard(cornerRadius = 16.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Pakistan: ${profile.pakistanAvailability}", style = MaterialTheme.typography.bodyMedium)
                            Text("Brands: ${profile.brandSupport}", style = MaterialTheme.typography.bodyMedium)
                            Text("Enrollment: ${profile.enrollmentMethods}", style = MaterialTheme.typography.bodyMedium)
                            Text("Uninstall Protection: ${profile.uninstallProtection}", style = MaterialTheme.typography.bodyMedium)
                            Text("API/Webhooks: ${profile.apiAndWebhooks}", style = MaterialTheme.typography.bodyMedium)
                            Text("Pricing: ${profile.estimatedPricing}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text("Requirements: ${profile.minimumRequirements}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            "LOGS" -> {
                val logs = (dcaLogsState as? UiState.Success)?.data ?: emptyList()
                if (logs.isEmpty()) {
                    item(key = "dca_logs_empty", contentType = "empty_state") {
                        Text("No DCA commands logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(
                        items = logs,
                        key = { it.id },
                        contentType = { "dca_log_card" }
                    ) { log ->
                        LuxuryGlassCard(cornerRadius = 16.dp) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${log.customerCode} • ${log.action}", fontWeight = FontWeight.Bold)
                                    StatusPill(log.status, statusColorFor(log.status))
                                }
                                Text("${log.provider} • IMEI ${log.imei1}", style = MaterialTheme.typography.labelSmall)
                                Text(log.details, style = MaterialTheme.typography.bodyMedium)
                                Text(formatDateTime((log.createdAt?.seconds ?: 0L) * 1000L), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
