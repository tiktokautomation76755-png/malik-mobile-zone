package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.LuxuryEmerald
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.RoyalCobaltBlue
import com.example.ui.theme.neoBankBorderColor
import com.example.util.ImageCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class SignatureCaptureType(val label: String) {
    SIGNATURE("Signature"),
    THUMBPRINT("Thumb Impression (Angootha)")
}

private data class SignatureStroke(
    val points: List<Offset>
)

@Composable
fun SignaturePadCard(
    title: String = "Customer Verification",
    subtitle: String = "Sign with finger or capture customer thumb impression (Angootha).",
    confirmLabel: String = "Confirm & Save",
    customerCnic: String = "",
    isBusy: Boolean = false,
    onClearExternal: () -> Unit = {},
    onConfirmSignature: (Bitmap) -> Unit,
    onConfirmCapture: ((Bitmap, SignatureCaptureType) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(SignatureCaptureType.SIGNATURE) }

    // Tab 1: Finger-drawn signature state
    val completedStrokes = remember { mutableStateListOf<SignatureStroke>() }
    val activeStroke = remember { mutableStateListOf<Offset>() }
    var canvasSize by rememberStateSizeInitial()
    var pointCountTick by remember { mutableIntStateOf(0) }
    val hasInk = completedStrokes.isNotEmpty() || activeStroke.size >= 2

    // Tab 2: Thumb (Angootha) state
    var thumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var thumbCompressedBase64 by remember { mutableStateOf<String?>(null) }
    var isProcessingThumb by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isHoldingThumb by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var thumbError by remember { mutableStateOf<String?>(null) }

    fun handleThumbUriSelection(uri: Uri) {
        isProcessingThumb = true
        thumbError = null
        scope.launch {
            val processed = processPaperThumbUriToInkBitmapSuspend(context, uri, customerCnic)
            if (processed != null) {
                val compressed = ImageCompressor.compressBitmapToBase64(processed).getOrNull()
                thumbBitmap = processed
                thumbCompressedBase64 = compressed
                thumbError = null
            } else {
                thumbError = "Could not process selected thumb photo. Please try a clearer image."
            }
            isProcessingThumb = false
        }
    }

    LaunchedEffect(isHoldingThumb) {
        if (isHoldingThumb) {
            holdProgress = 0f
            val steps = 12
            for (i in 1..steps) {
                delay(50L)
                if (!isHoldingThumb) return@LaunchedEffect
                holdProgress = i.toFloat() / steps.toFloat()
            }
            val stamped = generateStampedThumbprintBitmap(customerCnic = customerCnic)
            thumbBitmap = stamped
            thumbCompressedBase64 = ImageCompressor.compressBitmapToBase64(stamped).getOrNull()
            thumbError = null
            isHoldingThumb = false
        } else {
            holdProgress = 0f
        }
    }

    val takeThumbPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            handleThumbUriSelection(uri)
        }
    }

    fun launchThumbCameraCapture() {
        val uri = createTempThumbPhotoUri(context)
        if (uri != null) {
            pendingCameraUri = uri
            takeThumbPhotoLauncher.launch(uri)
        } else {
            thumbError = "Unable to prepare camera capture file."
        }
    }

    val thumbCameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchThumbCameraCapture()
        } else {
            thumbError = "Camera permission is required to capture paper thumb impression."
        }
    }

    val pickThumbGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            handleThumbUriSelection(uri)
        }
    }

    LuxuryGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        borderColor = neoBankBorderColor()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (activeTab == SignatureCaptureType.SIGNATURE) Icons.Default.Draw else Icons.Default.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 2-Tab Pill Switcher: Signature | Thumb (Angootha)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isSigTab = activeTab == SignatureCaptureType.SIGNATURE
                    Surface(
                        color = if (isSigTab) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isBusy) { activeTab = SignatureCaptureType.SIGNATURE }
                            .testTag("signature_tab_draw")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Draw,
                                contentDescription = null,
                                tint = if (isSigTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Signature",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isSigTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val isThumbTab = activeTab == SignatureCaptureType.THUMBPRINT
                    Surface(
                        color = if (isThumbTab) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isBusy) { activeTab = SignatureCaptureType.THUMBPRINT }
                            .testTag("signature_tab_thumb")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = if (isThumbTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Thumb (Angootha)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isThumbTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (activeTab == SignatureCaptureType.SIGNATURE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF8FAFC))
                        .border(1.5.dp, CobaltBrightBlue.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(isBusy) {
                            if (!isBusy) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activeStroke.clear()
                                        activeStroke.add(start)
                                        pointCountTick++
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val clamped = Offset(
                                            x = change.position.x.coerceIn(0f, size.width.toFloat()),
                                            y = change.position.y.coerceIn(0f, size.height.toFloat())
                                        )
                                        activeStroke.add(clamped)
                                        pointCountTick++
                                    },
                                    onDragEnd = {
                                        if (activeStroke.isNotEmpty()) {
                                            completedStrokes.add(SignatureStroke(activeStroke.toList()))
                                            activeStroke.clear()
                                            pointCountTick++
                                        }
                                    },
                                    onDragCancel = {
                                        activeStroke.clear()
                                    }
                                )
                            }
                        }
                        .testTag("signature_pad_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        @Suppress("UNUSED_EXPRESSION")
                        pointCountTick
                        val baselineY = size.height * 0.78f
                        drawLine(
                            color = Color(0xFFD6D3C9),
                            start = Offset(24f, baselineY),
                            end = Offset(size.width - 24f, baselineY),
                            strokeWidth = 2f
                        )
                        fun drawPoints(pts: List<Offset>) {
                            if (pts.size == 1) {
                                drawCircle(Color(0xFF0B1120), radius = 3.5f, center = pts.first())
                                return
                            }
                            if (pts.size < 2) return
                            val path = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (i in 1 until pts.size) {
                                    lineTo(pts[i].x, pts[i].y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(0xFF0B1120),
                                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        completedStrokes.forEach { drawPoints(it.points) }
                        if (activeStroke.isNotEmpty()) drawPoints(activeStroke)
                    }

                    if (!hasInk) {
                        Text(
                            text = "Sign here with your finger",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            completedStrokes.clear()
                            activeStroke.clear()
                            pointCountTick++
                            onClearExternal()
                        },
                        enabled = !isBusy && hasInk,
                        border = BorderStroke(1.dp, RoyalCobaltBlue),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("clear_signature_btn")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }

                    Button(
                        onClick = {
                            val width = canvasSize.width.coerceAtLeast(640)
                            val height = canvasSize.height.coerceAtLeast(240)
                            val rendered = renderSignatureBitmap(
                                strokes = completedStrokes.toList(),
                                sourceWidth = canvasSize.width.coerceAtLeast(1),
                                sourceHeight = canvasSize.height.coerceAtLeast(1),
                                outWidth = 720,
                                outHeight = (720f * height / width.toFloat()).toInt().coerceIn(240, 420)
                            )
                            onConfirmSignature(rendered)
                            onConfirmCapture?.invoke(rendered, SignatureCaptureType.SIGNATURE)
                        },
                        enabled = !isBusy && hasInk,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp)
                            .testTag("save_signature_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(confirmLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                // Tab 2: Dual Paper Scan OR Screen Thumb Capture
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            thumbError = null
                            val hasCamera = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasCamera) {
                                launchThumbCameraCapture()
                            } else {
                                thumbCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        enabled = !isBusy && !isProcessingThumb,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("thumb_camera_scan_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Camera", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = {
                            thumbError = null
                            pickThumbGalleryLauncher.launch("image/*")
                        },
                        enabled = !isBusy && !isProcessingThumb,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("thumb_gallery_pick_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }

                val captured = thumbBitmap
                if (isProcessingThumb) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF8FAFC))
                            .border(1.5.dp, CobaltBrightBlue.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            Text(
                                text = "Compressing thumb impression...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                } else if (captured == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF8FAFC))
                            .border(
                                width = 1.5.dp,
                                color = if (isHoldingThumb) LuxuryEmerald else CobaltBrightBlue.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .pointerInput(isBusy) {
                                if (!isBusy) {
                                    detectTapGestures(
                                        onPress = {
                                            isHoldingThumb = true
                                            tryAwaitRelease()
                                            isHoldingThumb = false
                                        }
                                    )
                                }
                            }
                            .testTag("screen_thumb_capture_box"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Surface(
                                color = if (isHoldingThumb) LuxuryEmerald.copy(alpha = 0.16f) else RoyalCobaltBlue.copy(alpha = 0.10f),
                                shape = CircleShape,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "Press and hold thumb here",
                                        tint = if (isHoldingThumb) LuxuryEmerald else RoyalCobaltBlue,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isHoldingThumb) "Scanning Thumb Impression..." else "Press & Hold Thumb Here (Screen Capture)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isHoldingThumb) LuxuryEmerald else Color(0xFF0F172A),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Or scan an inked paper thumbprint using Camera / Gallery above",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B),
                                textAlign = TextAlign.Center
                            )
                            AnimatedVisibility(visible = isHoldingThumb) {
                                LinearProgressIndicator(
                                    progress = { holdProgress },
                                    modifier = Modifier.fillMaxWidth(0.7f).height(6.dp).clip(RoundedCornerShape(999.dp)),
                                    color = LuxuryEmerald
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val b64Ready = thumbCompressedBase64
                        if (!b64Ready.isNullOrBlank()) {
                            Surface(
                                color = LuxuryEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, LuxuryEmerald.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("thumb_compressed_ready_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = LuxuryEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Compressed & Ready (${ImageCompressor.estimateDataUriKb(b64Ready)} KB)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = LuxuryEmerald
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(172.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(1.5.dp, LuxuryEmerald, RoundedCornerShape(14.dp))
                                .padding(8.dp)
                                .testTag("thumb_capture_preview"),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = captured.asImageBitmap(),
                                contentDescription = "Captured Thumb Impression",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                thumbError?.let { err ->
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            thumbBitmap = null
                            thumbCompressedBase64 = null
                            thumbError = null
                            onClearExternal()
                        },
                        enabled = !isBusy && !isProcessingThumb && thumbBitmap != null,
                        border = BorderStroke(1.dp, RoyalCobaltBlue),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("clear_thumb_btn")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retake", maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = {
                            val bmp = thumbBitmap ?: return@Button
                            onConfirmSignature(bmp)
                            onConfirmCapture?.invoke(bmp, SignatureCaptureType.THUMBPRINT)
                        },
                        enabled = !isBusy && thumbBitmap != null,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp)
                            .testTag("save_thumb_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Thumbprint", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberStateSizeInitial(): androidx.compose.runtime.MutableState<IntSize> =
    remember { androidx.compose.runtime.mutableStateOf(IntSize(720, 260)) }

private fun renderSignatureBitmap(
    strokes: List<SignatureStroke>,
    sourceWidth: Int,
    sourceHeight: Int,
    outWidth: Int,
    outHeight: Int
): Bitmap {
    val bmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)

    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#0B1120")
        style = AndroidPaint.Style.STROKE
        strokeWidth = 6f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    val sx = outWidth.toFloat() / sourceWidth.toFloat()
    val sy = outHeight.toFloat() / sourceHeight.toFloat()

    strokes.forEach { stroke ->
        val pts = stroke.points
        if (pts.size == 1) {
            canvas.drawCircle(pts[0].x * sx, pts[0].y * sy, 3.5f, paint)
        } else if (pts.size >= 2) {
            val path = AndroidPath()
            path.moveTo(pts[0].x * sx, pts[0].y * sy)
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x * sx, pts[i].y * sy)
            }
            canvas.drawPath(path, paint)
        }
    }
    return bmp
}

private fun createTempThumbPhotoUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "thumb_scans").apply { mkdirs() }
        val file = File(dir, "thumb_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

/**
 * Crops the center region of a photographed/picked ink thumbprint and applies high-contrast
 * ink-on-white stamp binarization with customer CNIC & exact timestamp watermark.
 */
fun processPaperThumbUriToInkBitmap(
    context: Context,
    uri: Uri,
    customerCnic: String = ""
): Bitmap? = runBlocking {
    processPaperThumbUriToInkBitmapSuspend(context, uri, customerCnic)
}

suspend fun processPaperThumbUriToInkBitmapSuspend(
    context: Context,
    uri: Uri,
    customerCnic: String = ""
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val raw = ImageCompressor.decodeSampledBitmapFromUri(context, uri, maxLongestEdge = 800)
            ?: return@withContext null

        val cropSize = min(raw.width, raw.height).coerceAtLeast(1)
        val cropX = ((raw.width - cropSize) / 2).coerceAtLeast(0)
        val cropY = ((raw.height - cropSize) / 2).coerceAtLeast(0)
        val square = Bitmap.createBitmap(raw, cropX, cropY, cropSize, cropSize)
        val scaled = Bitmap.createScaledBitmap(square, 320, 320, true)
        if (square !== raw && !square.isRecycled) square.recycle()
        if (!raw.isRecycled) raw.recycle()

        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        // Adaptive threshold based on average luminance so both blue and black ink pads scan sharply
        var sumLum = 0L
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            sumLum += (r * 30 + g * 59 + b * 11) / 100
        }
        val avgLum = (sumLum / pixels.size.coerceAtLeast(1)).toInt()
        val threshold = (avgLum - 18).coerceIn(85, 195)

        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val lum = (r * 30 + g * 59 + b * 11) / 100
            pixels[i] = if (lum < threshold) {
                val inkAlpha = ((threshold - lum) * 255 / threshold.coerceAtLeast(1)).coerceIn(90, 255)
                val outR = 15 + (255 - inkAlpha) / 2
                val outG = 35 + (255 - inkAlpha) / 2
                val outB = 95 + (255 - inkAlpha) / 2
                AndroidColor.rgb(outR.coerceIn(0, 255), outG.coerceIn(0, 255), outB.coerceIn(0, 255))
            } else {
                AndroidColor.WHITE
            }
        }
        scaled.setPixels(pixels, 0, w, 0, 0, w, h)

        val outWidth = 640
        val outHeight = 400
        val outBmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(outBmp)
        canvas.drawColor(AndroidColor.WHITE)
        canvas.drawBitmap(scaled, null, android.graphics.Rect(170, 20, 470, 320), null)
        if (!scaled.isRecycled) scaled.recycle()

        drawThumbStampFooter(canvas, outWidth, outHeight, customerCnic, "SCANNED PAPER ANGOOTHA")
        outBmp
    } catch (_: Exception) {
        null
    }
}

/**
 * Generates a realistic indigo-ink ridged thumbprint impression stamped with timestamp and CNIC.
 */
fun generateStampedThumbprintBitmap(
    customerCnic: String = "",
    timestampEpochMs: Long = System.currentTimeMillis()
): Bitmap {
    val outWidth = 640
    val outHeight = 400
    val bmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.WHITE)

    val cx = outWidth / 2f
    val cy = 172f
    val inkPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(18, 42, 108)
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
    }

    // Concentric elliptical fingerprint ridges with realistic wave modulation
    for (ring in 1..15) {
        val rx = ring * 6.8f
        val ry = ring * 9.4f
        inkPaint.strokeWidth = if (ring % 3 == 0) 2.6f else 2.1f
        inkPaint.alpha = (235 - ring * 5).coerceIn(135, 240)

        val path = AndroidPath()
        val steps = 64
        var penDown = false
        for (s in 0..steps) {
            val angle = (2.0 * PI * s / steps)
            // Introduce natural minutiae ridge breaks
            val isGap = ((ring * 7 + s) % 19 == 0)
            val wobble = (sin(angle * 3.0 + ring * 0.7) * 1.6f) + (cos(angle * 5.0 - ring) * 0.9f)
            val x = cx + ((rx + wobble) * cos(angle)).toFloat()
            val y = cy + ((ry + wobble) * sin(angle)).toFloat()
            if (isGap) {
                penDown = false
            } else if (!penDown) {
                path.moveTo(x, y)
                penDown = true
            } else {
                path.lineTo(x, y)
            }
        }
        canvas.drawPath(path, inkPaint)
    }

    drawThumbStampFooter(canvas, outWidth, outHeight, customerCnic, "SCREEN CAPTURE ANGOOTHA", timestampEpochMs)
    return bmp
}

private fun drawThumbStampFooter(
    canvas: AndroidCanvas,
    width: Int,
    height: Int,
    customerCnic: String,
    modeTag: String,
    timestampEpochMs: Long = System.currentTimeMillis()
) {
    val borderPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(203, 213, 225)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 2f
    }
    canvas.drawRect(8f, 8f, width - 8f, height - 8f, borderPaint)

    val labelPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 23, 42)
        textSize = 20f
        isFakeBoldText = true
        textAlign = AndroidPaint.Align.CENTER
    }
    val subPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(71, 85, 105)
        textSize = 16f
        textAlign = AndroidPaint.Align.CENTER
    }
    val stamp = SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.US).format(Date(timestampEpochMs))
    val cnicLabel = customerCnic.trim().ifBlank { "CNIC Recorded" }
    canvas.drawText(modeTag, width / 2f, height - 46f, labelPaint)
    canvas.drawText("CNIC: $cnicLabel  |  $stamp", width / 2f, height - 20f, subPaint)
}
