package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CustomerRecord
import com.example.data.model.InstallmentCalculator
import com.example.ui.theme.CrispMint
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusSlateReleased
import com.example.ui.theme.StatusVerifiedGreen
import com.example.util.ImageCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val shortDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM yyyy", Locale.US)
}

private val dateTimeFormat = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
}

fun formatDateShort(epochMs: Long): String =
    if (epochMs <= 0L) "N/A" else shortDateFormat.get()?.format(Date(epochMs)) ?: "N/A"

fun formatDateTime(epochMs: Long): String =
    if (epochMs <= 0L) "Never" else dateTimeFormat.get()?.format(Date(epochMs)) ?: "Never"

fun formatDueCountdown(
    nextDueEpochMs: Long,
    gracePeriodDays: Long,
    remainingBalancePkr: Long,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (remainingBalancePkr <= 0L) return "PAID IN FULL"
    if (nextDueEpochMs <= 0L) return "SCHEDULE PENDING"
    val diffMs = nextDueEpochMs - nowMs
    val hourMs = 60L * 60L * 1000L
    val dayMs = 24L * hourMs
    return when {
        diffMs > 0L -> {
            val days = diffMs / dayMs
            val hours = (diffMs % dayMs) / hourMs
            if (days > 0L) "DUE IN ${days}D ${hours}H" else "DUE IN ${hours.coerceAtLeast(1L)}H"
        }
        else -> {
            val pastMs = abs(diffMs)
            val graceEndMs = gracePeriodDays.coerceAtLeast(0L) * dayMs
            if (pastMs <= graceEndMs) {
                val leftDays = ((graceEndMs - pastMs) / dayMs).coerceAtLeast(0L)
                val leftHours = ((graceEndMs - pastMs) % dayMs) / hourMs
                "GRACE ${leftDays}D ${leftHours}H LEFT"
            } else {
                val overdueDays = ((pastMs - graceEndMs) / dayMs).coerceAtLeast(1L)
                "OVERDUE ${overdueDays}D"
            }
        }
    }
}

fun normalizePakistanWhatsAppNumber(rawPhone: String): String {
    val digits = rawPhone.filter(Char::isDigit)
    return when {
        digits.startsWith("92") && digits.length >= 11 -> digits
        digits.startsWith("0") && digits.length >= 10 -> "92${digits.drop(1)}"
        digits.length == 10 && digits.startsWith("3") -> "92$digits"
        else -> digits
    }
}

fun buildWhatsAppIntent(rawPhone: String, message: String): Intent {
    val waNumber = normalizePakistanWhatsAppNumber(rawPhone)
    val encoded = Uri.encode(message)
    val uri = Uri.parse("https://wa.me/$waNumber?text=$encoded")
    return Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

fun buildDialIntent(rawPhone: String): Intent {
    return Intent(Intent.ACTION_DIAL, Uri.parse("tel:${rawPhone.trim()}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

fun launchActivitySafely(
    context: Context,
    intent: Intent,
    onUnavailable: ((String) -> Unit)? = null
): Boolean {
    return try {
        val safeIntent = if (context !is android.app.Activity) {
            Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            intent
        }
        context.startActivity(safeIntent)
        true
    } catch (_: ActivityNotFoundException) {
        onUnavailable?.invoke("No compatible app is installed on this device to open this action.")
        false
    } catch (_: SecurityException) {
        onUnavailable?.invoke("Permission denied launching external application.")
        false
    } catch (_: Exception) {
        onUnavailable?.invoke("Unable to open this external action on this device.")
        false
    }
}

@Composable
fun KpiStatCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

fun statusColorFor(status: String): Color = when (status.uppercase(Locale.ROOT)) {
    "ACTIVE", "UNLOCKED", "VERIFIED", "ENROLLED", "FULLY_SUPPORTED", "COMPLETED", "DISPUTE_RESOLVED", "DISPUTE_REVIEWED" -> StatusVerifiedGreen
    "OVERDUE", "LOCKED", "NOT_SUPPORTED", "FAILED", "DISPUTE_REVIEW" -> StatusCrimsonAlert
    "PENDING", "PENDING_VERIFICATION", "QR_GENERATED", "PARTIALLY_SUPPORTED", "PENDING_LOCK", "PENDING_UNLOCK" -> StatusAmberDue
    else -> StatusSlateReleased
}

@Composable
fun Base64ImagePreview(
    base64Data: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val trimmed = base64Data.trim()
    val isRemoteUrl = remember(trimmed) { ImageCompressor.isHttpUrl(trimmed) }
    val decodedInline = remember(trimmed, isRemoteUrl) {
        if (trimmed.isBlank() || isRemoteUrl) null
        else ImageCompressor.decodeBase64ToBitmap(trimmed, ImageCompressor.DEFAULT_MAX_LONGEST_EDGE_PX)?.asImageBitmap()
    }
    var remoteBitmap by remember(trimmed) { mutableStateOf<ImageBitmap?>(null) }
    var isLoadingRemote by remember(trimmed) { mutableStateOf(isRemoteUrl) }

    androidx.compose.runtime.LaunchedEffect(trimmed, isRemoteUrl) {
        if (!isRemoteUrl) {
            remoteBitmap = null
            isLoadingRemote = false
            return@LaunchedEffect
        }
        isLoadingRemote = true
        remoteBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(trimmed).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                }
                try {
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        isLoadingRemote = false
    }

    val bitmap = decodedInline ?: remoteBitmap
    when {
        bitmap != null -> {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }
        isLoadingRemote -> {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
        else -> {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (trimmed.isBlank()) "No Image" else "Image Unavailable",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun FullScreenKycImageDialog(
    title: String,
    base64Data: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg.copy(alpha = 0.96f))
                .padding(16.dp)
                .testTag("kyc_fullscreen_viewer")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pinch or drag to inspect KYC document",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAccent
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_kyc_viewer_btn")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close document viewer", tint = Color.White)
                }
            }

            Base64ImagePreview(
                base64Data = base64Data,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .align(Alignment.Center)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                Offset(offset.x + pan.x, offset.y + pan.y)
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
    }
}

@Composable
fun GpsCoordinateRadarCard(
    latitude: Double?,
    longitude: Double?,
    accuracyMeters: Double?,
    isSharingActive: Boolean,
    lastUpdatedMs: Long?,
    modifier: Modifier = Modifier
) {
    val hasCoords = latitude != null && longitude != null
    val infiniteTransition = rememberInfiniteTransition(label = "radar_beacon")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianBg)
                    .border(1.dp, ObsidianSurface, RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    if (hasCoords && isSharingActive) {
                        drawCircle(
                            color = CrispMint.copy(alpha = (1f - pulseRadius) * 0.65f),
                            radius = size.minDimension * pulseRadius,
                            center = center,
                            style = Stroke(width = 3f)
                        )
                    }
                    drawCircle(color = Color(0x3310B981), radius = size.minDimension * 0.43f, center = center, style = Stroke(width = 1.8f))
                    drawCircle(color = Color(0x5510B981), radius = size.minDimension * 0.26f, center = center, style = Stroke(width = 1.8f))
                    drawLine(Color(0x28FFFFFF), Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = 1.2f)
                    drawLine(Color(0x28FFFFFF), Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 1.2f)
                    val dotColor = if (hasCoords && isSharingActive) CrispMint else GoldAccent
                    drawCircle(color = dotColor, radius = 7.5f, center = center)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (hasCoords) {
                        String.format(Locale.US, "%.5f° N, %.5f° E", latitude, longitude)
                    } else {
                        "No GPS fix recorded yet"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (accuracyMeters != null) "Accuracy: ±${accuracyMeters.toInt()} m" else "Awaiting customer consent & sync",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Updated: ${formatDateTime(lastUpdatedMs ?: 0L)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AgreementTermsContent(customer: CustomerRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "ELECTRONIC MOBILE FINANCING & DEVICE MANAGEMENT AGREEMENT (${customer.agreementVersion})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        val clauses = listOf(
            "1. Financed Hardware: ${customer.mobileBrand} ${customer.mobileModel} (IMEI: ${customer.imei1}, Condition: ${customer.deviceConditionType}).",
            "2. Financial Terms: Total Price ${InstallmentCalculator.formatPkr(customer.totalPricePkr)}, Down Payment ${InstallmentCalculator.formatPkr(customer.downPaymentPkr)}, Monthly Installment ${InstallmentCalculator.formatPkr(customer.monthlyInstallmentPkr)} for ${customer.totalInstallments} months.",
            "3. Due Dates & Grace Period: Installments are due on day ${customer.dueDayOfMonth} of each month. A grace period of ${customer.gracePeriodDays} day(s) applies after the due date.",
            "4. Late Payment Conditions: Missed installments after the grace period trigger overdue reminders and authorized management enforcement until verified payment is received.",
            "5. Device Management (DCA): During active financing, the device may operate under authorized Android Enterprise / OEM Device Management policies, including supported app uninstall protection.",
            "6. Remote Locking & Unlocking: Upon confirmed overdue default beyond the grace period, the Administrator may remotely lock the device. Upon payment verification, the device is promptly unlocked.",
            "7. GPS Location Conditions: With your explicit consent and Android runtime permission, periodic device location updates are shared with the Administrator for asset security and recovery.",
            "8. Device Release Conditions: Upon full payment of all installments (PKR 0 remaining balance), financing is marked COMPLETED and the Administrator releases all device management & uninstall restrictions.",
            "9. Data Privacy (Pakistan): CNIC scans, photographs, IMEI, payment records, and location telemetry are strictly protected, encrypted in transit, and accessible only to authorized business administrators and yourself."
        )
        clauses.forEach { clause ->
            Text(
                text = clause,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ExitConfirmationDialog(
    onConfirmExit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("exit_confirmation_dialog"),
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = "Exit application",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Exit Smart Mobile Finance?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "Are you sure you want to close the application? You will stay signed in for your next visit.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmExit,
                colors = ButtonDefaults.buttonColors(containerColor = StatusCrimsonAlert),
                modifier = Modifier.testTag("confirm_exit_button")
            ) {
                Text("Exit App")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_exit_button")
            ) {
                Text("Stay")
            }
        }
    )
}
