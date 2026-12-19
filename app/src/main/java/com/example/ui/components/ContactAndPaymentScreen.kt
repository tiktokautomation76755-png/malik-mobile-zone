package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MobileFriendly
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import com.example.data.model.BusinessContactConfig
import com.example.ui.theme.HeroPortfolioGradient
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.SkyCobalt
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.ThemeToggleIconButton
import com.example.ui.theme.subtlePressScale
import kotlinx.coroutines.delay

object BusinessContactInfo {
    const val OWNER_NAME = ""
    const val OWNER_PHONE = ""

    const val JAZZCASH_PROVIDER = "JazzCash"
    const val JAZZCASH_TITLE = ""
    const val JAZZCASH_NUMBER = ""

    const val EASYPAISA_PROVIDER = "Easypaisa"
    const val EASYPAISA_TITLE = ""
    const val EASYPAISA_NUMBER = ""

    fun buildDialOwnerIntent(phone: String = OWNER_PHONE): Intent =
        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))

    fun copyAccountNumber(context: Context, label: String, number: String): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, number))
        return true
    }
}

private val JazzCashCrimson = Color(0xFFB71C1C)
private val EasypaisaEmerald = Color(0xFF008F4C)
private val BankNavyGold = Color(0xFF1E3A8A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactAndPaymentScreen(
    onBack: () -> Unit,
    onShowConfirmation: (String) -> Unit,
    showTopBar: Boolean = true,
    contactConfig: BusinessContactConfig = BusinessContactConfig(),
    onEditContactInfo: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    var copiedBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        visible = true
    }

    BackHandler(onBack = onBack)

    LaunchedEffect(copiedBanner) {
        if (copiedBanner != null) {
            delay(2500L)
            copiedBanner = null
        }
    }

    val content: @Composable (PaddingValues) -> Unit = { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 600.dp

            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
            ) {
                AnimatedVisibility(visible = copiedBanner != null) {
                    Surface(
                        color = StatusVerifiedGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("copy_confirmation_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusVerifiedGreen
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = copiedBanner.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusVerifiedGreen
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("contact_us_screen"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Hero Banner
                    item(key = "contact_hero_banner", contentType = "hero") {
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(260)) + slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 6 }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(HeroPortfolioGradient)
                                        .padding(20.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            color = Color.White.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = "SHOP SUPPORT & PAYMENT ACCOUNTS",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (contactConfig.shopLogoBase64.isNotBlank()) {
                                                ShopLogoBadge(
                                                    logoBase64 = contactConfig.shopLogoBase64,
                                                    contentDescription = "Shop Logo",
                                                    size = 48.dp,
                                                    cornerRadius = 12.dp,
                                                    containerColor = Color.White.copy(alpha = 0.2f),
                                                    iconTint = Color.White
                                                )
                                            }
                                            Text(
                                                text = contactConfig.shopName.ifBlank { "Smart Mobile Finance" },
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Text(
                                            text = "Contact your shop owner directly or send your installment using the verified mobile wallet or bank accounts below.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Owner Information Card
                    item(key = "contact_owner_card", contentType = "owner_card") {
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(320)) + slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 5 }
                        ) {
                            LuxuryGlassCard(cornerRadius = 20.dp) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = "Business Owner",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = "Shopkeeper Contact",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = contactConfig.ownerName.ifBlank { "Shopkeeper" },
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        StatusPill(
                                            label = if (contactConfig.ownerPhone.isNotBlank()) "Verified" else "Setup Needed",
                                            color = if (contactConfig.ownerPhone.isNotBlank()) StatusVerifiedGreen else SkyCobalt
                                        )
                                    }

                                    HorizontalDivider()

                                    val activeOwnerPhone = com.example.data.model.InstallmentCalculator.formatPakistanPhoneDisplay(contactConfig.ownerPhone)
                                    if (activeOwnerPhone.isNotEmpty()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    launchActivitySafely(
                                                        context,
                                                        BusinessContactInfo.buildDialOwnerIntent(activeOwnerPhone)
                                                    ) { onShowConfirmation(it) }
                                                }
                                                .subtlePressScale()
                                                .testTag("contact_owner_number_row")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Direct Mobile Number (Tap to Call)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = activeOwnerPhone,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        launchActivitySafely(
                                                            context,
                                                            BusinessContactInfo.buildDialOwnerIntent(activeOwnerPhone)
                                                        ) { onShowConfirmation(it) }
                                                    },
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .subtlePressScale()
                                                        .testTag("contact_owner_call_btn"),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(Icons.Default.Call, contentDescription = "Call Owner", modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Call Now")
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Shop phone number has not been configured by the shopkeeper yet.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section Title for Official Payment Wallets
                    item(key = "contact_wallets_header", contentType = "section_header") {
                        Text(
                            text = "Official Installment Payment Accounts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // JazzCash & Easypaisa Separate Cards
                    item(key = "contact_wallets_cards", contentType = "wallet_cards") {
                        val activeJazzTitle = contactConfig.jazzCashTitle.trim()
                        val activeJazzNumber = com.example.data.model.InstallmentCalculator.formatPakistanPhoneDisplay(contactConfig.jazzCashNumber)
                        val activeEasyTitle = contactConfig.easyPaisaTitle.trim()
                        val activeEasyNumber = com.example.data.model.InstallmentCalculator.formatPakistanPhoneDisplay(contactConfig.easyPaisaNumber)

                        val onCopyJazzCash = {
                            if (activeJazzNumber.isNotBlank()) {
                                BusinessContactInfo.copyAccountNumber(
                                    context = context,
                                    label = "JazzCash Account Number",
                                    number = activeJazzNumber
                                )
                                val msg = "JazzCash account number copied: $activeJazzNumber"
                                copiedBanner = msg
                                onShowConfirmation(msg)
                            }
                        }
                        val onCopyEasypaisa = {
                            if (activeEasyNumber.isNotBlank()) {
                                BusinessContactInfo.copyAccountNumber(
                                    context = context,
                                    label = "Easypaisa Account Number",
                                    number = activeEasyNumber
                                )
                                val msg = "Easypaisa account number copied: $activeEasyNumber"
                                copiedBanner = msg
                                onShowConfirmation(msg)
                            }
                        }

                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                DigitalWalletPaymentCard(
                                    providerName = BusinessContactInfo.JAZZCASH_PROVIDER,
                                    accountTitle = activeJazzTitle,
                                    accountNumber = activeJazzNumber,
                                    accentColor = JazzCashCrimson,
                                    icon = Icons.Default.AccountBalanceWallet,
                                    copyButtonTag = "copy_jazzcash_btn",
                                    cardTag = "jazzcash_payment_card",
                                    onCopy = onCopyJazzCash,
                                    modifier = Modifier.weight(1f)
                                )
                                DigitalWalletPaymentCard(
                                    providerName = BusinessContactInfo.EASYPAISA_PROVIDER,
                                    accountTitle = activeEasyTitle,
                                    accountNumber = activeEasyNumber,
                                    accentColor = EasypaisaEmerald,
                                    icon = Icons.Default.MobileFriendly,
                                    copyButtonTag = "copy_easypaisa_btn",
                                    cardTag = "easypaisa_payment_card",
                                    onCopy = onCopyEasypaisa,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                DigitalWalletPaymentCard(
                                    providerName = BusinessContactInfo.JAZZCASH_PROVIDER,
                                    accountTitle = activeJazzTitle,
                                    accountNumber = activeJazzNumber,
                                    accentColor = JazzCashCrimson,
                                    icon = Icons.Default.AccountBalanceWallet,
                                    copyButtonTag = "copy_jazzcash_btn",
                                    cardTag = "jazzcash_payment_card",
                                    onCopy = onCopyJazzCash
                                )
                                DigitalWalletPaymentCard(
                                    providerName = BusinessContactInfo.EASYPAISA_PROVIDER,
                                    accountTitle = activeEasyTitle,
                                    accountNumber = activeEasyNumber,
                                    accentColor = EasypaisaEmerald,
                                    icon = Icons.Default.MobileFriendly,
                                    copyButtonTag = "copy_easypaisa_btn",
                                    cardTag = "easypaisa_payment_card",
                                    onCopy = onCopyEasypaisa
                                )
                            }
                        }
                    }

                    // Bank / IBAN Account Card
                    if (contactConfig.bankName.isNotBlank() || contactConfig.bankIban.isNotBlank()) {
                        item(key = "contact_bank_card", contentType = "bank_card") {
                            val iban = contactConfig.bankIban.trim()
                            DigitalWalletPaymentCard(
                                providerName = contactConfig.bankName.ifBlank { "Bank Transfer / IBAN" },
                                accountTitle = contactConfig.bankAccountTitle.ifBlank { contactConfig.ownerName },
                                accountNumber = iban,
                                accentColor = BankNavyGold,
                                icon = Icons.Default.AccountBalanceWallet,
                                copyButtonTag = "copy_bank_btn",
                                cardTag = "bank_payment_card",
                                badgeLabel = "Bank / IBAN",
                                copyLabel = "Copy Account / IBAN",
                                onCopy = {
                                    if (iban.isNotBlank()) {
                                        BusinessContactInfo.copyAccountNumber(
                                            context = context,
                                            label = "Bank Account / IBAN",
                                            number = iban
                                        )
                                        val msg = "Bank account / IBAN copied: $iban"
                                        copiedBanner = msg
                                        onShowConfirmation(msg)
                                    }
                                }
                            )
                        }
                    }

                    // Helpful Payment Verification Note
                    item(key = "contact_verification_note", contentType = "info_banner") {
                        val activePhone = com.example.data.model.InstallmentCalculator.formatPakistanPhoneDisplay(contactConfig.ownerPhone)
                        val note = contactConfig.supportNote.ifBlank {
                            "After transferring an installment, upload your payment receipt screenshot inside the Payments tab for quick shopkeeper verification."
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (activePhone.isNotBlank()) "$note (Shopkeeper Contact: $activePhone)" else note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTopBar) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Contact Us & Payments", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("contact_us_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        ThemeToggleIconButton()
                        if (onEditContactInfo != null) {
                            IconButton(
                                onClick = onEditContactInfo,
                                modifier = Modifier.testTag("contact_us_admin_edit_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Contact & Payment Info")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            content(padding)
        }
    } else {
        content(PaddingValues(0.dp))
    }
}

@Composable
private fun DigitalWalletPaymentCard(
    providerName: String,
    accountTitle: String,
    accountNumber: String,
    accentColor: Color,
    icon: ImageVector,
    copyButtonTag: String,
    cardTag: String,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    badgeLabel: String = "Mobile Wallet",
    copyLabel: String = "Copy $providerName Number"
) {
    val hasNumber = accountNumber.isNotBlank()
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag(cardTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentColor.copy(alpha = 0.12f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = providerName,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = providerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                StatusPill(badgeLabel, accentColor)
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(
                        text = "Account Title",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = accountTitle.ifBlank { "Not configured" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column {
                    Text(
                        text = "Account Number",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = accountNumber.ifBlank { "Not configured by shopkeeper" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasNumber) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onCopy,
                    enabled = hasNumber,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .subtlePressScale()
                        .testTag(copyButtonTag),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentColor.copy(alpha = 0.14f),
                        contentColor = accentColor
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = copyLabel, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(copyLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
