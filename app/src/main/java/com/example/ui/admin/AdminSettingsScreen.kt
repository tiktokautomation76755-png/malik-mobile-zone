package com.example.ui.admin

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminUser
import com.example.data.model.BusinessContactConfig
import com.example.data.model.ShopReminderSettings
import com.example.data.repository.FinanceRepository
import com.example.dca.DpcLocalPolicyStore
import com.example.ui.components.StatusPill
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen
import com.example.update.InAppUpdateManager
import com.example.util.SimSmsHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminSettingsScreen(
    currentAdminUid: String,
    currentAdminEmail: String,
    adminsState: UiState<List<AdminUser>>,
    businessContact: BusinessContactConfig,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveOwnProfile: (uid: String, displayName: String, email: String) -> Unit,
    onSaveBusinessContact: (BusinessContactConfig) -> Unit,
    onSaveMasterPin: (String) -> Unit = {},
    onSaveStaffAdmin: (targetUid: String, email: String, displayName: String, role: String) -> Unit,
    onRevokeStaffAdmin: (AdminUser) -> Unit,
    onOpenContactPreview: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenAuditLogs: () -> Unit,
    onOpenDcaConfig: () -> Unit,
    onSignOut: () -> Unit = {},
    shopReminderSettings: ShopReminderSettings? = null,
    onSaveShopReminderSettings: (ShopReminderSettings) -> Unit = {},
    isCentralSmsGatewayActive: Boolean = false,
    onToggleCentralSmsGateway: (Boolean) -> Boolean = { false }
) {
    val admins = (adminsState as? UiState.Success)?.data ?: emptyList()
    val currentAdmin = admins.firstOrNull {
        (currentAdminUid.isNotBlank() && it.uid == currentAdminUid) ||
            (currentAdminEmail.isNotBlank() && it.email.equals(currentAdminEmail, ignoreCase = true))
    }
    val isBootstrappedOwner = currentAdminEmail.equals(FinanceRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
    val effectiveRole = when {
        isBootstrappedOwner -> "OWNER"
        currentAdmin != null -> currentAdmin.role
        else -> "STAFF"
    }
    val isOwnerRole = effectiveRole == "OWNER" || isBootstrappedOwner

    var profileName by remember(currentAdmin?.displayName) {
        mutableStateOf(currentAdmin?.displayName?.ifBlank { "Business Owner" } ?: "Business Owner")
    }
    var profileError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    var shopName by remember(businessContact) { mutableStateOf(businessContact.shopName) }
    var ownerName by remember(businessContact) { mutableStateOf(businessContact.ownerName) }
    var ownerPhone by remember(businessContact) { mutableStateOf(businessContact.ownerPhone) }
    var jazzTitle by remember(businessContact) { mutableStateOf(businessContact.jazzCashTitle) }
    var jazzNumber by remember(businessContact) { mutableStateOf(businessContact.jazzCashNumber) }
    var easyTitle by remember(businessContact) { mutableStateOf(businessContact.easyPaisaTitle) }
    var easyNumber by remember(businessContact) { mutableStateOf(businessContact.easyPaisaNumber) }
    var bankName by remember(businessContact) { mutableStateOf(businessContact.bankName) }
    var bankAccountTitle by remember(businessContact) { mutableStateOf(businessContact.bankAccountTitle) }
    var bankIban by remember(businessContact) { mutableStateOf(businessContact.bankIban) }
    var biometricLockEnabled by remember(businessContact.biometricLockEnabled) {
        mutableStateOf(businessContact.biometricLockEnabled || DpcLocalPolicyStore(context).isBiometricOwnerLockEnabled())
    }
    var supportNote by remember(businessContact) { mutableStateOf(businessContact.supportNote) }
    var contactError by remember { mutableStateOf<String?>(null) }

    var newMasterPin by remember { mutableStateOf("") }
    var confirmMasterPin by remember { mutableStateOf("") }
    var masterPinError by remember { mutableStateOf<String?>(null) }

    val initialReminderSettings = remember(context, shopReminderSettings) {
        shopReminderSettings ?: DpcLocalPolicyStore(context).readShopReminderSettings()
    }
    var reminderPhone by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.shopContactPhone.ifBlank { businessContact.ownerPhone })
    }
    var autoSimReminders by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.autoSendSimReminders)
    }
    var whatsappRemindersEnabled by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.whatsappRemindersEnabled)
    }
    var remindDaysBefore by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.remindDaysBeforeDue)
    }
    var remindOnDueDate by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.remindOnDueDate)
    }
    var remindOnOverdue by remember(initialReminderSettings) {
        mutableStateOf(initialReminderSettings.remindOnOverdue)
    }

    val isMasterAppOwner = remember(currentAdminEmail) {
        InAppUpdateManager.isMasterAppOwner(currentAdminEmail)
    }
    var centralGatewayActive by remember(isCentralSmsGatewayActive) {
        mutableStateOf(isCentralSmsGatewayActive)
    }
    var pendingSmsAction by remember { mutableStateOf<String?>(null) }
    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        when (pendingSmsAction) {
            "SIM_REMINDER" -> {
                autoSimReminders = granted
            }
            "MASTER_GATEWAY" -> {
                centralGatewayActive = if (granted) onToggleCentralSmsGateway(true) else false
            }
        }
        pendingSmsAction = null
    }

    var showAddStaffDialog by remember { mutableStateOf(false) }
    var revokeTarget by remember { mutableStateOf<AdminUser?>(null) }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin Profile & Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_settings_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("admin_settings_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Admin Profile Card
            item(key = "settings_admin_profile", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Admin Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            StatusPill(effectiveRole, if (isOwnerRole) StatusVerifiedGreen else StatusAmberDue)
                        }
                        Text("Signed-in Email: ${currentAdminEmail.ifBlank { "Shop Administrator" }}", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = profileName,
                            onValueChange = { profileName = it },
                            label = { Text("Admin Display Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_profile_name_input")
                        )
                        profileError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                if (profileName.trim().length < 2) {
                                    profileError = "Enter at least 2 characters for display name."
                                } else {
                                    profileError = null
                                    val uidToUse = currentAdmin?.uid?.ifBlank { currentAdminUid } ?: currentAdminUid
                                    onSaveOwnProfile(uidToUse, profileName, currentAdminEmail)
                                }
                            },
                            enabled = !isBusy && (currentAdminUid.isNotBlank() || currentAdmin != null),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_admin_profile_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 2. Contact Us & Official Payment Accounts Management
            item(key = "settings_business_contact", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ContactPhone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Contact Us & Payment Accounts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onOpenContactPreview) {
                                Text("Preview")
                            }
                        }
                        Text(
                            "Changes saved here sync in real time to both Admin and Customer Contact Us & Installment Payment screens.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = shopName,
                            onValueChange = { shopName = it },
                            label = { Text("Shop / Business Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_shop_name_input")
                        )
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("Owner Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_owner_name_input")
                        )
                        OutlinedTextField(
                            value = ownerPhone,
                            onValueChange = { ownerPhone = it },
                            label = { Text("Owner Mobile Number *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_owner_phone_input")
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = jazzTitle,
                                onValueChange = { jazzTitle = it },
                                label = { Text("JazzCash Title *") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_jazz_title_input")
                            )
                            OutlinedTextField(
                                value = jazzNumber,
                                onValueChange = { jazzNumber = it },
                                label = { Text("JazzCash Number *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_jazz_number_input")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = easyTitle,
                                onValueChange = { easyTitle = it },
                                label = { Text("Easypaisa Title *") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_easy_title_input")
                            )
                            OutlinedTextField(
                                value = easyNumber,
                                onValueChange = { easyNumber = it },
                                label = { Text("Easypaisa Number *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_easy_number_input")
                            )
                        }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bank Transfer / IBAN (Optional)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = bankName,
                                onValueChange = { bankName = it },
                                label = { Text("Bank Name") },
                                placeholder = { Text("Meezan / HBL") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_bank_name_input")
                            )
                            OutlinedTextField(
                                value = bankAccountTitle,
                                onValueChange = { bankAccountTitle = it },
                                label = { Text("Account Title") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_bank_title_input")
                            )
                        }
                        OutlinedTextField(
                            value = bankIban,
                            onValueChange = { bankIban = it },
                            label = { Text("Bank Account / IBAN Number") },
                            placeholder = { Text("PK00MEZN000...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_bank_iban_input")
                        )
                        OutlinedTextField(
                            value = supportNote,
                            onValueChange = { supportNote = it },
                            label = { Text("Payment Instructions / Note") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("settings_support_note_input")
                        )
                        contactError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                val jazzPartial = (jazzTitle.isNotBlank() && jazzNumber.isBlank()) || (jazzNumber.isNotBlank() && jazzTitle.isBlank())
                                val easyPartial = (easyTitle.isNotBlank() && easyNumber.isBlank()) || (easyNumber.isNotBlank() && easyTitle.isBlank())
                                val err = when {
                                    shopName.isNotBlank() && shopName.trim().length < 2 -> "Enter valid Shop Name."
                                    ownerName.isNotBlank() && ownerName.trim().length < 2 -> "Enter valid Owner Name."
                                    ownerPhone.isNotBlank() && ownerPhone.trim().length < 7 -> "Enter valid Owner Phone."
                                    jazzPartial || (jazzNumber.isNotBlank() && jazzNumber.trim().length < 7) -> "Enter both JazzCash Title and valid Number."
                                    easyPartial || (easyNumber.isNotBlank() && easyNumber.trim().length < 7) -> "Enter both Easypaisa Title and valid Number."
                                    else -> null
                                }
                                if (err != null) {
                                    contactError = err
                                } else {
                                    contactError = null
                                    onSaveBusinessContact(
                                        businessContact.copy(
                                            shopName = shopName.trim(),
                                            ownerName = ownerName.trim(),
                                            ownerPhone = ownerPhone.trim(),
                                            jazzCashTitle = jazzTitle.trim(),
                                            jazzCashNumber = jazzNumber.trim(),
                                            easyPaisaTitle = easyTitle.trim(),
                                            easyPaisaNumber = easyNumber.trim(),
                                            bankName = bankName.trim(),
                                            bankAccountTitle = bankAccountTitle.trim(),
                                            bankIban = bankIban.trim(),
                                            biometricLockEnabled = biometricLockEnabled,
                                            supportNote = supportNote.trim()
                                        )
                                    )
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_contact_settings_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Payment Accounts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 2a-bis. Biometric Owner Portal Lock
            item(key = "settings_biometric_lock", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Biometric Shop Owner Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Require Fingerprint / Face / Device PIN to open the Shop Owner dashboard on launch.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = biometricLockEnabled,
                            onCheckedChange = { enabled ->
                                biometricLockEnabled = enabled
                                DpcLocalPolicyStore(context).setBiometricOwnerLockEnabled(enabled)
                                onSaveBusinessContact(
                                    businessContact.copy(
                                        shopName = shopName.trim(),
                                        ownerName = ownerName.trim(),
                                        ownerPhone = ownerPhone.trim(),
                                        jazzCashTitle = jazzTitle.trim(),
                                        jazzCashNumber = jazzNumber.trim(),
                                        easyPaisaTitle = easyTitle.trim(),
                                        easyPaisaNumber = easyNumber.trim(),
                                        bankName = bankName.trim(),
                                        bankAccountTitle = bankAccountTitle.trim(),
                                        bankIban = bankIban.trim(),
                                        biometricLockEnabled = enabled,
                                        supportNote = supportNote.trim()
                                    )
                                )
                            },
                            modifier = Modifier.testTag("settings_biometric_switch")
                        )
                    }
                }
            }

            // 2b. Admin Master Security PIN (Device Owner & Offline Lock Bypass)
            item(key = "settings_master_pin", contentType = "settings_card") {
                val hasPin = businessContact.masterPinHash.contains('$')
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Admin Master Security PIN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            StatusPill(
                                label = if (hasPin) "CONFIGURED" else "NOT SET",
                                color = if (hasPin) StatusVerifiedGreen else StatusAmberDue
                            )
                        }
                        Text(
                            "Required to unlock overdue customer phones offline or release protection once remaining balance reaches PKR 0.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = newMasterPin,
                            onValueChange = {
                                newMasterPin = it.filter { ch -> ch.isDigit() }.take(12)
                                masterPinError = null
                            },
                            label = { Text(if (hasPin) "New Master PIN (4–12 digits)" else "Set Master PIN (4–12 digits)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("master_pin_input")
                        )
                        OutlinedTextField(
                            value = confirmMasterPin,
                            onValueChange = {
                                confirmMasterPin = it.filter { ch -> ch.isDigit() }.take(12)
                                masterPinError = null
                            },
                            label = { Text("Confirm Master PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("master_pin_confirm_input")
                        )
                        masterPinError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                when {
                                    newMasterPin.length !in 4..12 -> masterPinError = "Enter 4 to 12 numeric digits."
                                    newMasterPin != confirmMasterPin -> masterPinError = "Master PIN entries do not match."
                                    else -> {
                                        masterPinError = null
                                        onSaveMasterPin(newMasterPin)
                                        newMasterPin = ""
                                        confirmMasterPin = ""
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_master_pin_btn")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (hasPin) "Update Master PIN" else "Set Master PIN", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 2c. Shop Reminder Settings (Per-Shop SIM & WhatsApp)
            item(key = "settings_shop_reminders", contentType = "settings_card") {
                LuxuryGlassCard(
                    cornerRadius = 18.dp,
                    modifier = Modifier.testTag("shop_reminder_settings_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Shop Reminder Settings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            StatusPill(
                                label = if (autoSimReminders) "SIM AUTO" else "WHATSAPP / MANUAL",
                                color = if (autoSimReminders) StatusVerifiedGreen else StatusAmberDue
                            )
                        }
                        Text(
                            text = "Send installment due reminders from this shop's SIM card or 1-tap WhatsApp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = reminderPhone,
                            onValueChange = { reminderPhone = it },
                            label = { Text("Shop Reminder Contact Phone") },
                            placeholder = { Text("03001234567") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("shop_reminder_phone_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-Send Reminders via My SIM", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Uses this shop phone's SIM SMS allowance automatically for due & overdue dates.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = autoSimReminders,
                                onCheckedChange = { enabled ->
                                    if (enabled && !SimSmsHelper.hasSendSmsPermission(context)) {
                                        pendingSmsAction = "SIM_REMINDER"
                                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                    } else {
                                        autoSimReminders = enabled
                                    }
                                },
                                modifier = Modifier.testTag("auto_sim_reminders_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("1-Tap WhatsApp Reminders", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Include formatted Urdu + English WhatsApp quick-share actions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = whatsappRemindersEnabled,
                                onCheckedChange = { whatsappRemindersEnabled = it },
                                modifier = Modifier.testTag("whatsapp_reminders_switch")
                            )
                        }
                        Text("Remind Before Due Date (Days)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 1, 2, 3, 5, 7).forEach { days ->
                                FilterChip(
                                    selected = remindDaysBefore == days,
                                    onClick = { remindDaysBefore = days },
                                    label = { Text(if (days == 0) "Same Day" else "${days}d") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Remind on Due Date", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = remindOnDueDate, onCheckedChange = { remindOnDueDate = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Remind on Overdue", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = remindOnOverdue, onCheckedChange = { remindOnOverdue = it })
                        }
                        Button(
                            onClick = {
                                onSaveShopReminderSettings(
                                    ShopReminderSettings(
                                        shopContactPhone = reminderPhone.trim(),
                                        autoSendSimReminders = autoSimReminders,
                                        whatsappRemindersEnabled = whatsappRemindersEnabled,
                                        remindDaysBeforeDue = remindDaysBefore,
                                        remindOnDueDate = remindOnDueDate,
                                        remindOnOverdue = remindOnOverdue
                                    )
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_shop_reminder_settings_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Reminder Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (isMasterAppOwner) {
                item(key = "settings_central_sms_gateway", contentType = "settings_card") {
                    LuxuryGlassCard(
                        cornerRadius = 18.dp,
                        modifier = Modifier.testTag("master_sms_gateway_card")
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Master App Owner Central SMS Gateway",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                StatusPill(
                                    label = if (centralGatewayActive) "ONLINE" else "OFFLINE",
                                    color = if (centralGatewayActive) StatusVerifiedGreen else StatusAmberDue
                                )
                            }
                            Text(
                                text = "When enabled on your master device, queued customer OTP & portal PIN SMS requests from registered shops dispatch automatically via your SIM.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Run Central OTP SMS Relay", fontWeight = FontWeight.SemiBold)
                                Switch(
                                    checked = centralGatewayActive,
                                    onCheckedChange = { enabled ->
                                        if (enabled && !SimSmsHelper.hasSendSmsPermission(context)) {
                                            pendingSmsAction = "MASTER_GATEWAY"
                                            smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                        } else {
                                            centralGatewayActive = onToggleCentralSmsGateway(enabled)
                                        }
                                    },
                                    modifier = Modifier.testTag("master_sms_gateway_switch")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Role-Based Permissions & Secure Admin Access
            item(key = "settings_role_access", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Role-Based Admin Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            if (isOwnerRole) {
                                FilledTonalButton(
                                    onClick = { showAddStaffDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_staff_admin_btn")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Staff", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                text = "Owners manage shop settings and staff permissions; Staff members handle daily customers and collections.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        if (admins.isEmpty()) {
                            Text(
                                "Primary Owner: ${FinanceRepository.BOOTSTRAPPED_ADMIN_EMAIL} (OWNER)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            admins.forEach { admin ->
                                HorizontalDivider()
                                val isPrimaryOwner = admin.email.equals(FinanceRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = admin.displayName.ifBlank { "Administrator" },
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = admin.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        StatusPill(
                                            label = if (isPrimaryOwner) "PRIMARY OWNER" else admin.role,
                                            color = if (admin.role == "OWNER") StatusVerifiedGreen else StatusAmberDue
                                        )
                                    }
                                    if (isOwnerRole && !isPrimaryOwner && admin.uid != currentAdminUid) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    val nextRole = if (admin.role == "OWNER") "STAFF" else "OWNER"
                                                    onSaveStaffAdmin(admin.uid, admin.email, admin.displayName, nextRole)
                                                },
                                                enabled = !isBusy,
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(if (admin.role == "OWNER") "Set Staff" else "Set Owner", maxLines = 1)
                                            }
                                            IconButton(
                                                onClick = { revokeTarget = admin },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("revoke_admin_${admin.uid}")
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = "Revoke ${admin.email}",
                                                    tint = StatusCrimsonAlert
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

            // 4. Quick Navigation Shortcuts (Zero duplicate screens)
            item(key = "settings_shortcuts", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Administration & Audit Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenAuditLogs,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Audit Logs", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenReports,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reports", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenDcaConfig,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PhonelinkLock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Device Control & QR Setup", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // 5. Account Session / Sign Out
            item(key = "settings_sign_out", contentType = "settings_card") {
                LuxuryGlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Account Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Sign out of your Shop Owner session on this phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCrimsonAlert),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_sign_out_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showAddStaffDialog) {
        var staffUid by remember { mutableStateOf("") }
        var staffEmail by remember { mutableStateOf("") }
        var staffName by remember { mutableStateOf("") }
        var staffRole by remember { mutableStateOf("STAFF") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddStaffDialog = false },
            modifier = Modifier.testTag("add_staff_dialog"),
            title = { Text("Authorize Staff / Co-Admin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Ask the staff member to sign in once with Google to view their Staff Account ID on the linking screen, then enter it below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = staffUid,
                        onValueChange = { staffUid = it },
                        label = { Text("Staff Account ID *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_uid_input")
                    )
                    OutlinedTextField(
                        value = staffEmail,
                        onValueChange = { staffEmail = it },
                        label = { Text("Verified Google Email *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_email_input")
                    )
                    OutlinedTextField(
                        value = staffName,
                        onValueChange = { staffName = it },
                        label = { Text("Display Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("STAFF", "OWNER").forEach { r ->
                            FilterChip(
                                selected = staffRole == r,
                                onClick = { staffRole = r },
                                label = { Text(r) }
                            )
                        }
                    }
                    err?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            staffUid.trim().length < 4 -> err = "Enter valid Staff Account ID."
                            !staffEmail.contains("@") -> err = "Enter valid Google Email."
                            staffName.trim().length < 2 -> err = "Enter display name."
                            else -> {
                                showAddStaffDialog = false
                                onSaveStaffAdmin(staffUid, staffEmail, staffName, staffRole)
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_staff_btn")
                ) { Text("Grant Access") }
            },
            dismissButton = {
                TextButton(onClick = { showAddStaffDialog = false }) { Text("Cancel") }
            }
        )
    }

    revokeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("Revoke Admin Access?") },
            text = {
                Text("Remove ${target.displayName} (${target.email}) from Admin access? Historical audit logs remain preserved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        revokeTarget = null
                        onRevokeStaffAdmin(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCrimsonAlert)
                ) { Text("Revoke") }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text("Cancel") }
            }
        )
    }
}
