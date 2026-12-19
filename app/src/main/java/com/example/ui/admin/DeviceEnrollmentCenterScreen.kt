package com.example.ui.admin

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AppReleaseInfo
import com.example.data.model.BusinessContactConfig
import com.example.data.model.CustomerRecord
import com.example.data.model.DcaConfig
import com.example.data.model.DcaLog
import com.example.data.model.DcaProviderType
import com.example.data.model.QrProvisioningConfig
import com.example.data.remote.DcaProviderDirectory
import com.example.dca.DeviceCompatibilityChecker
import com.example.dca.DeviceControlManager
import com.example.dca.DpcLocalPolicyStore
import com.example.dca.QrProvisioningGenerator
import com.example.export.ReportExporter
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateTime
import com.example.ui.components.launchActivitySafely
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
    businessContact: BusinessContactConfig = BusinessContactConfig(),
    latestRelease: AppReleaseInfo? = null,
    qrProvisioningConfig: QrProvisioningConfig = QrProvisioningConfig(),
    onSaveQrProvisioningConfig: (QrProvisioningConfig) -> Unit = {},
    initialCustomerId: String = ""
) {
    val context = LocalContext.current
    val haptic = rememberAppHaptic()
    val policyStore = remember(context) { DpcLocalPolicyStore(context.applicationContext) }
    val localDpc = remember { DeviceControlManager(context).inspectLocalDpcStatus() }
    val detectedSignatureChecksum = remember { QrProvisioningGenerator.computePackageSigningChecksum(context) }
    val detectedPackageChecksum = remember { QrProvisioningGenerator.computeInstalledApkPackageChecksum(context) }
    var activeTab by remember { mutableStateOf("QR") } // QR, COMPATIBILITY, PROVIDERS, LOGS

    // Compatibility Checker state
    var compatBrand by remember { mutableStateOf("Samsung") }
    var brandMenuExpanded by remember { mutableStateOf(false) }
    var compatModel by remember { mutableStateOf("Galaxy A15") }
    var compatAndroidText by remember { mutableStateOf("14") }

    // QR Generator state (persisted via SharedPreferences + Firestore, defaulting to GitHub release APK)
    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    var selectedCustomerId by remember(customers, initialCustomerId) {
        mutableStateOf(
            initialCustomerId.takeIf { id -> id.isNotBlank() && customers.any { it.id == id } }
                ?: initialCustomerId.takeIf { it.isNotBlank() }
                ?: customers.firstOrNull()?.id
                ?: ""
        )
    }
    LaunchedEffect(initialCustomerId, customers) {
        if (initialCustomerId.isNotBlank() && customers.any { it.id == initialCustomerId }) {
            selectedCustomerId = initialCustomerId
        }
    }
    val selectedCustomer = customers.firstOrNull { it.id == selectedCustomerId } ?: customers.firstOrNull()
    val defaultGithubUrl = QrProvisioningGenerator.DEFAULT_APK_DOWNLOAD_URL
    val initialPersistedQr = remember {
        if (qrProvisioningConfig.updatedAtEpochMs > 0L) qrProvisioningConfig else policyStore.readQrProvisioningConfig()
    }
    var hasEditedQrFields by remember { mutableStateOf(false) }
    var lastSyncedReleaseUrl by remember { mutableStateOf("") }
    var lastSyncedReleaseChecksum by remember { mutableStateOf("") }
    var apkUrl by remember {
        mutableStateOf(
            initialPersistedQr.apkDownloadUrl.takeIf { it.isNotBlank() }
                ?: latestRelease?.apkUrl?.takeIf { it.isNotBlank() }
                ?: defaultGithubUrl
        )
    }
    var checksumOverride by remember {
        mutableStateOf(
            initialPersistedQr.checksum.ifBlank { latestRelease?.apkChecksum.orEmpty() }
        )
    }
    var usePackageChecksum by remember { mutableStateOf(initialPersistedQr.usePackageChecksum) }
    var wifiSsid by remember { mutableStateOf(initialPersistedQr.wifiSsid) }
    var wifiPass by remember { mutableStateOf(initialPersistedQr.wifiPassword) }
    var pendingReleaseCustomer by remember { mutableStateOf<CustomerRecord?>(null) }

    LaunchedEffect(qrProvisioningConfig) {
        if (qrProvisioningConfig.updatedAtEpochMs > 0L && !hasEditedQrFields) {
            apkUrl = qrProvisioningConfig.apkDownloadUrl.ifBlank { defaultGithubUrl }
            checksumOverride = qrProvisioningConfig.checksum
            usePackageChecksum = qrProvisioningConfig.usePackageChecksum
            wifiSsid = qrProvisioningConfig.wifiSsid
            wifiPass = qrProvisioningConfig.wifiPassword
        }
    }
    LaunchedEffect(latestRelease) {
        val hasSavedCustomQr = qrProvisioningConfig.updatedAtEpochMs > 0L || policyStore.readQrProvisioningConfig().updatedAtEpochMs > 0L
        if (!hasSavedCustomQr && !hasEditedQrFields) {
            val remoteUrl = latestRelease?.apkUrl?.trim().orEmpty()
            if (remoteUrl.isNotBlank() && (apkUrl.isBlank() || apkUrl == defaultGithubUrl || apkUrl == lastSyncedReleaseUrl)) {
                apkUrl = remoteUrl
                lastSyncedReleaseUrl = remoteUrl
            }
            val remoteChecksum = latestRelease?.apkChecksum?.trim().orEmpty()
            if (remoteChecksum.isNotBlank() && (checksumOverride.isBlank() || checksumOverride == lastSyncedReleaseChecksum)) {
                checksumOverride = remoteChecksum
                lastSyncedReleaseChecksum = remoteChecksum
            }
        }
    }

    val buildCurrentQrConfig = {
        QrProvisioningConfig(
            apkDownloadUrl = apkUrl.trim().ifBlank { defaultGithubUrl },
            checksum = checksumOverride.trim(),
            usePackageChecksum = usePackageChecksum,
            wifiSsid = wifiSsid.trim(),
            wifiPassword = wifiPass,
            updatedAtEpochMs = System.currentTimeMillis()
        )
    }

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
            val dcaTabs = remember { listOf("QR" to "QR Setup", "COMPAT" to "Check Model", "PROVIDERS" to "Protection", "LOGS" to "Logs") }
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
                    val qrCustomerId = selectedCustomer?.id ?: "SHOP_TEMPLATE"
                    val qrCustomerCode = selectedCustomer?.customerCode
                        ?: businessContact.shopName.ifBlank { "SMART-FINANCE-SHOP" }
                    val qrImei1 = selectedCustomer?.imei1 ?: "TEMPLATE_PROVISIONING"
                    val qrJson = remember(
                        qrCustomerId,
                        qrCustomerCode,
                        qrImei1,
                        apkUrl,
                        checksumOverride,
                        usePackageChecksum,
                        wifiSsid,
                        wifiPass,
                        businessContact
                    ) {
                        QrProvisioningGenerator.buildAndroidEnterpriseProvisioningJson(
                            context = context,
                            customerId = qrCustomerId,
                            customerCode = qrCustomerCode,
                            imei1 = qrImei1,
                            apkDownloadUrl = apkUrl,
                            wifiSsid = wifiSsid,
                            wifiPassword = wifiPass,
                            overrideSignatureChecksum = if (!usePackageChecksum) checksumOverride else "",
                            masterPinHash = businessContact.masterPinHash,
                            shopName = businessContact.shopName,
                            adminPhone = businessContact.ownerPhone,
                            overridePackageChecksum = if (usePackageChecksum) checksumOverride else "",
                            usePackageChecksum = usePackageChecksum
                        )
                    }
                    val qrBitmap = remember(qrJson) { QrProvisioningGenerator.generateQrBitmap(qrJson, 560) }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LuxuryGlassCard(cornerRadius = 18.dp) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Zero-Touch QR Device Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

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

                                if (qrBitmap != null) {
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    ) {
                                        Image(
                                            bitmap = qrBitmap,
                                            contentDescription = "Customer Device Enrollment QR Code",
                                            modifier = Modifier
                                                .size(220.dp)
                                                .padding(12.dp)
                                                .testTag("device_owner_qr_image")
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptic.tap()
                                            policyStore.saveQrProvisioningConfig(buildCurrentQrConfig())
                                            ReportExporter.saveQrCodePng(context, qrBitmap, qrCustomerCode)
                                                .onSuccess { file ->
                                                    val chooser = ReportExporter.buildShareChooserIntent(
                                                        context = context,
                                                        file = file,
                                                        mimeType = "image/png",
                                                        title = "Share Device Owner QR"
                                                    )
                                                    launchActivitySafely(context, chooser) { msg ->
                                                        Toast.makeText(context, "$msg (Saved as ${file.name})", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Failed saving QR image.", Toast.LENGTH_SHORT).show()
                                                }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("share_save_qr_btn")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share / Save QR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                if (selectedCustomer != null) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                policyStore.saveQrProvisioningConfig(buildCurrentQrConfig())
                                                onMarkQrGenerated(selectedCustomer)
                                            },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Log QR Ready", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(
                                            onClick = { onEnrollDevice(selectedCustomer) },
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Mark Enrolled", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "Scan this QR after factory reset to enroll a device. Add a customer anytime to link it to a client.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        LuxuryGlassCard(cornerRadius = 18.dp) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "3-Step Customer Handset Provisioning",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text("1. Factory reset the new customer phone before handover.", style = MaterialTheme.typography.bodySmall)
                                        Text("2. Tap the Android Welcome screen 6 times & connect Wi-Fi.", style = MaterialTheme.typography.bodySmall)
                                        Text("3. Scan the QR code above to install & activate device protection.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                OutlinedTextField(
                                    value = apkUrl,
                                    onValueChange = {
                                        apkUrl = it
                                        hasEditedQrFields = true
                                    },
                                    label = { Text("App Download Link (HTTPS)") },
                                    supportingText = {
                                        Text(
                                            if (apkUrl.trim().startsWith("https://")) {
                                                "Permanent HTTPS link saved for zero-touch APK download."
                                            } else {
                                                "Enter a valid https:// app download link."
                                            }
                                        )
                                    },
                                    isError = !apkUrl.trim().startsWith("https://"),
                                    modifier = Modifier.fillMaxWidth().testTag("qr_apk_url_input")
                                )

                                Text(
                                    text = "APK Verification Checksum Mode",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = !usePackageChecksum,
                                        onClick = {
                                            usePackageChecksum = false
                                            hasEditedQrFields = true
                                        },
                                        label = { Text("Signing Key Checksum") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("qr_mode_signature_chip")
                                    )
                                    FilterChip(
                                        selected = usePackageChecksum,
                                        onClick = {
                                            usePackageChecksum = true
                                            hasEditedQrFields = true
                                        },
                                        label = { Text("APK Package SHA-256") },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("qr_mode_package_chip")
                                    )
                                }

                                OutlinedTextField(
                                    value = checksumOverride,
                                    onValueChange = {
                                        checksumOverride = it
                                        hasEditedQrFields = true
                                    },
                                    label = {
                                        Text(
                                            if (usePackageChecksum) "APK File SHA-256 Checksum (Recommended for Release)"
                                            else "Signing Certificate Checksum (Optional)"
                                        )
                                    },
                                    supportingText = {
                                        val autoLabel = if (usePackageChecksum) {
                                            if (detectedPackageChecksum.isNotBlank()) {
                                                "Detected installed APK SHA-256: $detectedPackageChecksum (Hex/Base64 auto-normalized)"
                                            } else {
                                                "Paste the GitHub Release app-release.apk SHA-256 (hex or URL-safe Base64) to prevent reset."
                                            }
                                        } else {
                                            "Detected signing key: $detectedSignatureChecksum (Hex/Base64 auto-normalized)"
                                        }
                                        Text(autoLabel)
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("qr_checksum_input")
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = wifiSsid,
                                        onValueChange = {
                                            wifiSsid = it
                                            hasEditedQrFields = true
                                        },
                                        label = { Text("Shop Wi-Fi Name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("qr_wifi_ssid_input")
                                    )
                                    OutlinedTextField(
                                        value = wifiPass,
                                        onValueChange = {
                                            wifiPass = it
                                            hasEditedQrFields = true
                                        },
                                        label = { Text("Wi-Fi Password") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("qr_wifi_password_input")
                                    )
                                }
                                Button(
                                    onClick = {
                                        haptic.tap()
                                        val cfg = buildCurrentQrConfig()
                                        apkUrl = cfg.apkDownloadUrl
                                        checksumOverride = cfg.checksum
                                        wifiSsid = cfg.wifiSsid
                                        policyStore.saveQrProvisioningConfig(cfg)
                                        hasEditedQrFields = false
                                        onSaveQrProvisioningConfig(cfg)
                                        Toast.makeText(context, "QR URL & Wi-Fi settings saved.", Toast.LENGTH_SHORT).show()
                                    },
                                    enabled = !isBusy && apkUrl.trim().startsWith("https://"),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("save_qr_config_btn")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save Permanent QR & Wi-Fi Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    modifier = Modifier.heightIn(min = 48.dp)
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
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Unlock", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.heavyAction()
                                        pendingReleaseCustomer = cust
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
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
                            Text("Phone Model Compatibility Check", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                            Text("Device Protection & Lock Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val hasConfiguredKey = BuildConfig.DCA_API_KEY.isNotBlank() && BuildConfig.DCA_API_KEY != "YOUR_DCA_API_KEY"
                            Text(
                                text = "Protection Mode: " + if (hasConfiguredKey) {
                                    "External Cloud Lock Server Connected"
                                } else {
                                    "Built-in Android Device Protection Active (Ready to Use)"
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
                            OutlinedTextField(value = baseUrlInput, onValueChange = { baseUrlInput = it }, label = { Text("External Lock Server URL (Optional)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = webhookInput, onValueChange = { webhookInput = it }, label = { Text("Status Webhook URL (Optional)") }, modifier = Modifier.fillMaxWidth())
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
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_dca_config_btn")
                            ) {
                                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Protection Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        LuxuryGlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("No device control commands logged yet.", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Lock, unlock, enrollment, and release actions will appear here for full shop auditability.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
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

    pendingReleaseCustomer?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingReleaseCustomer = null },
            modifier = Modifier.testTag("release_delete_confirm_dialog"),
            title = { Text("Clear & Release Device", fontWeight = FontWeight.Bold) },
            text = {
                Text("Release phone & permanently delete customer photos/records to free storage?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingReleaseCustomer = null
                        onReleaseDevice(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("release_delete_confirm_btn")
                ) {
                    Text("Release & Delete", maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingReleaseCustomer = null },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("release_delete_cancel_btn")
                ) {
                    Text("Cancel", maxLines = 1)
                }
            }
        )
    }
}
