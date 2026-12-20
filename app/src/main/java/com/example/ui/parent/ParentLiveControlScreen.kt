package com.example.ui.parent

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.CommandType
import com.example.data.LiveFrame
import com.example.data.ManagedDevice
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenSoft
import kotlinx.coroutines.delay

@Composable
fun ParentLiveControlScreen(
    device: ManagedDevice?,
    liveFrame: LiveFrame?,
    onRequestLive: (ManagedDevice, Boolean) -> Unit,
    onToggleLock: (ManagedDevice, Boolean) -> Unit,
    onRingToggle: (ManagedDevice, Boolean) -> Unit,
    onSendMessage: (ManagedDevice, String) -> Unit,
    onSendTap: (ManagedDevice, Double, Double) -> Unit,
    onSendSwipe: (ManagedDevice, Double, Double, Double, Double) -> Unit,
    onSendNav: (ManagedDevice, CommandType) -> Unit,
) {
    if (device == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "اختر جهازًا مربوطًا من الرئيسية لبدء البث المباشر والتحكم.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    var showMessageDialog by remember { mutableStateOf(false) }
    var lastTapNorm by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(lastTapNorm) {
        if (lastTapNorm != null) {
            delay(650)
            lastTapNorm = null
        }
    }

    val decodedBitmap = remember(liveFrame?.jpegBase64, liveFrame?.seq) {
        val raw = liveFrame?.jpegBase64
        if (raw.isNullOrBlank()) null
        else try {
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Live Status Strip
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "شاشة ${device.childName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                device.liveActive -> "بث مباشر نشط • اضغط أو اسحب على الشاشة للتحكم"
                                device.liveRequested -> "بانتظار موافقة جهاز الابن على المشاركة..."
                                else -> "اضغط (طلب بث مباشر) لبدء المشاهدة الحية"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (device.liveActive) {
                        TelemetryPill(
                            icon = Icons.Rounded.CastConnected,
                            text = "حي #${liveFrame?.seq ?: 0}",
                            containerColor = LiveGreenSoft,
                            contentColor = LiveGreen,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Phone Bezel Viewer
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color(0xFF0E1D1D),
                border = BorderStroke(4.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .aspectRatio(9f / 16f)
                    .testTag("live_screen_viewport"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF152929))
                        .pointerInput(device.id, device.liveActive) {
                            if (device.liveActive) {
                                detectTapGestures { offset ->
                                    val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    lastTapNorm = Offset(nx, ny)
                                    onSendTap(device, nx.toDouble(), ny.toDouble())
                                }
                            }
                        }
                        .pointerInput(device.id, device.liveActive) {
                            if (device.liveActive) {
                                var startPos = Offset.Zero
                                var endPos = Offset.Zero
                                detectDragGestures(
                                    onDragStart = { startPos = it; endPos = it },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        endPos = change.position
                                    },
                                    onDragEnd = {
                                        val sx = (startPos.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val sy = (startPos.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        val ex = (endPos.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val ey = (endPos.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        onSendSwipe(
                                            device,
                                            sx.toDouble(),
                                            sy.toDouble(),
                                            ex.toDouble(),
                                            ey.toDouble(),
                                        )
                                    }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (device.liveActive && decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap,
                            contentDescription = "البث المباشر لشاشة ${device.childName}",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CastConnected,
                                    contentDescription = null,
                                    tint = if (device.liveRequested) Color(0xFF4FD1C5)
                                    else Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = when {
                                    device.liveActive -> "جاري استلام أول إطار..."
                                    device.liveRequested -> "تم إرسال الطلب إلى ${device.childName}"
                                    else -> "البث المباشر متوقف"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (device.liveRequested) {
                                    "سيبدأ العرض الحقيقي فور موافقة جهاز الابن على مشاركة الشاشة."
                                } else {
                                    "يمكنك طلب مشاركة الشاشة لمساعدته أو متابعته بشكل شفاف ومباشر."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // Tap ripple indicator on remote viewport
                    androidx.compose.animation.AnimatedVisibility(
                        visible = lastTapNorm != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val norm = lastTapNorm
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (norm != null) {
                                val center = Offset(norm.x * size.width, norm.y * size.height)
                                drawCircle(
                                    color = Color(0xFF4FD1C5).copy(alpha = 0.45f),
                                    radius = 28.dp.toPx(),
                                    center = center,
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 28.dp.toPx(),
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Accessibility Touch Status Banner
            if (!device.accessibilityEnabled) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "لتفعيل اللمس وأزرار الرجوع والرئيسية عن بُعد، فعّل خدمة «التحكم العائلي» من إعدادات هاتف الابن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Primary Live Stream Request / Stop Button
            Button(
                onClick = { onRequestLive(device, !(device.liveActive || device.liveRequested)) },
                shape = MaterialTheme.shapes.large,
                colors = if (device.liveActive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("toggle_live_request_button"),
            ) {
                Icon(
                    imageVector = if (device.liveActive) Icons.Rounded.StopCircle else Icons.Rounded.CastConnected,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        device.liveActive -> "إيقاف البث المباشر"
                        device.liveRequested -> "إلغاء طلب البث"
                        else -> "طلب مشاهدة الشاشة حي"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Remote Navigation Control Dock
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RemoteNavButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        label = "رجوع",
                        onClick = { onSendNav(device, CommandType.BACK) },
                        testTag = "remote_back_btn",
                    )
                    RemoteNavButton(
                        icon = Icons.Rounded.Home,
                        label = "الرئيسية",
                        onClick = { onSendNav(device, CommandType.HOME) },
                        testTag = "remote_home_btn",
                    )
                    RemoteNavButton(
                        icon = Icons.Rounded.CropSquare,
                        label = "الأخيرة",
                        onClick = { onSendNav(device, CommandType.RECENTS) },
                        testTag = "remote_recents_btn",
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Lock, Ring, Quick Message Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = { onToggleLock(device, !device.locked) },
                    shape = MaterialTheme.shapes.medium,
                    colors = if (device.locked) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else ButtonDefaults.filledTonalButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("live_lock_btn"),
                ) {
                    Icon(
                        imageVector = if (device.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (device.locked) "فتح" else "قفل")
                }

                FilledTonalButton(
                    onClick = { onRingToggle(device, !device.ringing) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("live_ring_btn"),
                ) {
                    Icon(
                        imageVector = if (device.ringing) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (device.ringing) "إيقاف" else "رنّة")
                }

                FilledTonalButton(
                    onClick = { showMessageDialog = true },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("live_message_btn"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("رسالة")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showMessageDialog) {
        var msgText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMessageDialog = false },
            title = { Text("إرسال رسالة فورية") },
            text = {
                OutlinedTextField(
                    value = msgText,
                    onValueChange = { if (it.length <= 200) msgText = it },
                    label = { Text("نص الرسالة") },
                    placeholder = { Text("مثال: حان وقت العشاء يا بطل") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_message_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendMessage(device, msgText)
                        showMessageDialog = false
                    },
                    enabled = msgText.trim().isNotEmpty(),
                    modifier = Modifier.testTag("send_quick_message_confirm"),
                ) {
                    Text("إرسال")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMessageDialog = false }) {
                    Text("إلغاء")
                }
            },
        )
    }
}

@Composable
private fun RemoteNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag),
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
