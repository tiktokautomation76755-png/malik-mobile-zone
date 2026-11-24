package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerRecord
import com.example.data.model.InstallmentCalculator
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusSlateReleased
import com.example.ui.theme.StatusVerifiedGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val shortDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)
private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

fun formatDateShort(epochMs: Long): String =
    if (epochMs <= 0L) "N/A" else shortDateFormat.format(Date(epochMs))

fun formatDateTime(epochMs: Long): String =
    if (epochMs <= 0L) "Never" else dateTimeFormat.format(Date(epochMs))

fun launchActivitySafely(
    context: Context,
    intent: Intent,
    onUnavailable: ((String) -> Unit)? = null
): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        onUnavailable?.invoke("No compatible app is installed on this device to open this action.")
        false
    } catch (_: SecurityException) {
        onUnavailable?.invoke("Permission denied launching external application.")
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
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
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
                        .background(accentColor.copy(alpha = 0.12f)),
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
                style = MaterialTheme.typography.titleLarge,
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
    modifier: Modifier = Modifier
) {
    val bitmap: ImageBitmap? = remember(base64Data) {
        try {
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Invalid Image",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    val primary = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.tertiary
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
                    .background(Color(0xFF0B3B2E))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(color = Color(0x335CE0B3), radius = size.minDimension * 0.44f, center = center, style = Stroke(width = 2f))
                    drawCircle(color = Color(0x555CE0B3), radius = size.minDimension * 0.27f, center = center, style = Stroke(width = 2f))
                    drawLine(Color(0x33FFFFFF), Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = 1.5f)
                    drawLine(Color(0x33FFFFFF), Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 1.5f)
                    val dotColor = if (latitude != null && longitude != null && isSharingActive) Color(0xFF5CE0B3) else accent
                    drawCircle(color = dotColor, radius = 8f, center = center)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (latitude != null && longitude != null) {
                        String.format(Locale.US, "%.5f° N, %.5f° E", latitude, longitude)
                    } else {
                        "No GPS fix recorded yet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = primary
                )
                Text(
                    text = if (accuracyMeters != null) "Accuracy: ±${accuracyMeters.toInt()} m" else "Awaiting customer consent & sync",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Updated: ${formatDateTime(lastUpdatedMs ?: 0L)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

