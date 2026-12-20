package com.example.ui.parent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ManagedDevice
import com.example.data.NetworkType
import com.example.data.PairingCode
import com.example.data.UiState
import com.example.ui.components.ChildAvatar
import com.example.ui.components.TelemetryPill
import com.example.ui.components.formatMinutesArabic
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenSoft

@Composable
fun ParentHomeScreen(
    displayName: String,
    devicesState: UiState<List<ManagedDevice>>,
    selectedDeviceId: String?,
    pairingCodes: List<PairingCode>,
    onSelectDevice: (ManagedDevice) -> Unit,
    onOpenLiveView: (ManagedDevice) -> Unit,
    onOpenRules: (ManagedDevice) -> Unit,
    onToggleLock: (ManagedDevice, Boolean) -> Unit,
    onRingDevice: (ManagedDevice) -> Unit,
    onOpenPairing: () -> Unit,
    onDeleteCode: (String) -> Unit,
) {
    val unusedCodes = pairingCodes.filter { !it.used }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        when (devicesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = devicesState.message,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            is UiState.Success -> {
                val devices = devicesState.data
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header Summary Hero Card
                    item {
                        ParentSummaryHeader(
                            displayName = displayName,
                            deviceCount = devices.size,
                            liveCount = devices.count { it.liveActive },
                            lockedCount = devices.count { it.locked },
                        )
                    }

                    if (devices.isEmpty()) {
                        item {
                            EmptyDevicesCard(onOpenPairing = onOpenPairing)
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "الأجهزة المربوطة",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "${devices.size} جهاز",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        items(devices, key = { it.id }) { device ->
                            ManagedDeviceCard(
                                device = device,
                                isSelected = device.id == selectedDeviceId,
                                onSelect = { onSelectDevice(device) },
                                onLiveClick = { onOpenLiveView(device) },
                                onRulesClick = { onOpenRules(device) },
                                onLockToggle = { onToggleLock(device, !device.locked) },
                                onRingClick = { onRingDevice(device) },
                            )
                        }
                    }

                    if (unusedCodes.isNotEmpty()) {
                        item {
                            Text(
                                text = "رموز ربط بانتظار التفعيل",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        items(unusedCodes, key = { it.code }) { code ->
                            PendingCodeCard(code = code, onDelete = { onDeleteCode(code.code) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentSummaryHeader(
    displayName: String,
    deviceCount: Int,
    liveCount: Int,
    lockedCount: Int,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary,
                        )
                    )
                )
                .padding(20.dp),
        ) {
            Column {
                Text(
                    text = "مرحبًا، ${displayName.ifBlank { "ولي الأمر" }}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (deviceCount == 0) {
                        "ابدأ بربط أول جهاز لعائلتك بضغطة زر"
                    } else {
                        "متابعة فورية لأجهزة الأبناء والتحكم الكامل بها"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HeroStatChip(
                        label = "الأجهزة",
                        value = deviceCount.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    HeroStatChip(
                        label = "بث مباشر",
                        value = liveCount.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    HeroStatChip(
                        label = "مقفولة",
                        value = lockedCount.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun EmptyDevicesCard(onOpenPairing: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_pairing_empty_1797729991678),
                contentDescription = "ربط هاتف الابن بولي الأمر",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(MaterialTheme.shapes.large),
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "لا توجد أجهزة مربوطة بعد",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "أنشئ رمز ربط مكوّنًا من 6 أرقام، ثم افتح نفس التطبيق على هاتف ابنك أو ابنتك واختر (هاتف الابن) لإدخال الرمز.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onOpenPairing,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_add_child_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("إنشاء رمز ربط جهاز جديد", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ManagedDeviceCard(
    device: ManagedDevice,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onLiveClick: () -> Unit,
    onRulesClick: () -> Unit,
    onLockToggle: () -> Unit,
    onRingClick: () -> Unit,
) {
    val border = if (isSelected) {
        BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    val netIcon = when (device.parsedNetworkType) {
        NetworkType.WIFI -> Icons.Rounded.Wifi
        NetworkType.CELLULAR -> Icons.Rounded.SignalCellularAlt
        else -> Icons.Rounded.WifiOff
    }

    Surface(
        onClick = onSelect,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = border,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_${device.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChildAvatar(
                    name = device.childName,
                    color = device.parsedAvatarColor,
                    size = 54.dp,
                    online = device.online,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = device.childName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (device.liveActive) {
                            Spacer(modifier = Modifier.width(8.dp))
                            LivePulsePill()
                        }
                    }
                    Text(
                        text = device.deviceModel.ifBlank { "هاتف Android" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (device.locked) {
                    TelemetryPill(
                        icon = Icons.Rounded.Lock,
                        text = "مقفول",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Real Telemetry Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TelemetryPill(
                    icon = if (device.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    text = "${device.batteryLevel}%",
                )
                TelemetryPill(
                    icon = netIcon,
                    text = device.parsedNetworkType.arabicLabel,
                )
                if (device.lastLocationLabel.isNotBlank()) {
                    TelemetryPill(
                        icon = Icons.Rounded.LocationOn,
                        text = "موقع متاح",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            if (device.lastLocationLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = device.lastLocationLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Daily Usage Meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "استخدام اليوم: ${formatMinutesArabic(device.usedMinutesToday)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "الحد: ${formatMinutesArabic(device.dailyLimitMinutes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { device.usageProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (device.usageProgress >= 0.9f) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onLiveClick,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("live_view_btn_${device.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CastConnected,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("شاهد حي", style = MaterialTheme.typography.labelLarge)
                }

                FilledTonalButton(
                    onClick = onLockToggle,
                    shape = MaterialTheme.shapes.medium,
                    colors = if (device.locked) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("lock_btn_${device.id}"),
                ) {
                    Icon(
                        imageVector = if (device.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (device.locked) "فتح" else "قفل",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                IconButton(
                    onClick = onRingClick,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .testTag("ring_btn_${device.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "تشغيل رنّة تنبيه",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onRulesClick,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("rules_btn_${device.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "القواعد والحدود",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LivePulsePill() {
    Surface(
        shape = RoundedCornerShape(50),
        color = LiveGreenSoft,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(LiveGreen),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "مباشر",
                style = MaterialTheme.typography.labelSmall,
                color = LiveGreen,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PendingCodeCard(
    code: PairingCode,
    onDelete: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = code.childName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "الرمز: ${code.code.chunked(3).joinToString(" ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف رمز الربط",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
