package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CobaltBrightBlue
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.RoyalCobaltBlue
import com.example.ui.theme.neoBankBorderColor

private data class SignatureStroke(
    val points: List<Offset>
)

@Composable
fun SignaturePadCard(
    title: String = "Digital Customer Signature",
    subtitle: String = "Draw your signature clearly inside the white pad below.",
    confirmLabel: String = "Confirm & Save Signature",
    isBusy: Boolean = false,
    onClearExternal: () -> Unit = {},
    onConfirmSignature: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val completedStrokes = remember { mutableStateListOf<SignatureStroke>() }
    val activeStroke = remember { mutableStateListOf<Offset>() }
    var canvasSize by rememberStateSizeInitial()
    var pointCountTick by remember { mutableIntStateOf(0) }

    val hasInk = completedStrokes.isNotEmpty() || activeStroke.size >= 2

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
                Icon(Icons.Default.Draw, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
                    },
                    enabled = !isBusy && hasInk,
                    modifier = Modifier
                        .weight(1.6f)
                        .height(48.dp)
                        .testTag("save_signature_btn")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(confirmLabel)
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
