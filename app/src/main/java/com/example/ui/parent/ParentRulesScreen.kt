package com.example.ui.parent

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ManagedAppRule
import com.example.data.ManagedDevice
import com.example.ui.components.formatMinutesArabic

@Composable
fun ParentRulesScreen(
    device: ManagedDevice?,
    apps: List<ManagedAppRule>,
    onSaveLimits: (ManagedDevice, Long, Boolean, String, String) -> Unit,
    onToggleAppBlocked: (String, ManagedAppRule, Boolean) -> Unit,
    onRemoveDevice: (String) -> Unit,
) {
    if (device == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "اختر جهازًا مربوطًا لتعديل الحدود اليومية وقواعد التطبيقات.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    var dailyMinutes by remember(device.id, device.dailyLimitMinutes) {
        mutableFloatStateOf(device.dailyLimitMinutes.toFloat().coerceIn(15f, 720f))
    }
    var bedtimeEnabled by remember(device.id, device.bedtimeEnabled) {
        mutableStateOf(device.bedtimeEnabled)
    }
    var bedtimeStart by remember(device.id, device.bedtimeStart) {
        mutableStateOf(device.bedtimeStart)
    }
    var bedtimeEnd by remember(device.id, device.bedtimeEnd) {
        mutableStateOf(device.bedtimeEnd)
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val startPresets = listOf("20:30", "21:30", "22:30")
    val endPresets = listOf("06:30", "07:00", "08:00")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "قواعد وحدود ${device.childName}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Daily Limit Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "الحد اليومي للاستخدام",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = formatMinutesArabic(dailyMinutes.toLong()),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = dailyMinutes,
                            onValueChange = { dailyMinutes = it },
                            valueRange = 15f..480f,
                            steps = 30,
                            modifier = Modifier.testTag("daily_limit_slider"),
                        )
                        Text(
                            text = "عند تجاوز الحد يتم إرسال تنبيه لولي الأمر مع إمكانية القفل الفوري.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Bedtime Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "جدول وقت النوم",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = bedtimeEnabled,
                                onCheckedChange = { bedtimeEnabled = it },
                                modifier = Modifier.testTag("bedtime_switch"),
                            )
                        }
                        if (bedtimeEnabled) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "بداية النوم",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                startPresets.forEach { time ->
                                    FilterChip(
                                        selected = bedtimeStart == time,
                                        onClick = { bedtimeStart = time },
                                        label = { Text(time) },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "وقت الاستيقاظ",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                endPresets.forEach { time ->
                                    FilterChip(
                                        selected = bedtimeEnd == time,
                                        onClick = { bedtimeEnd = time },
                                        label = { Text(time) },
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                onSaveLimits(
                                    device,
                                    dailyMinutes.toLong(),
                                    bedtimeEnabled,
                                    bedtimeStart,
                                    bedtimeEnd,
                                )
                            },
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_rules_button"),
                        ) {
                            Text("حفظ الإعدادات", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Apps Rules Section
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "التطبيقات والقيود",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            if (apps.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "ستظهر التطبيقات هنا تلقائيًا بمجرد مشاركتها من جهاز ${device.childName}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(apps, key = { it.id }) { app ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${app.parsedCategory.arabicLabel} • ${formatMinutesArabic(app.minutesToday)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (app.blocked) "محظور" else "مسموح",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (app.blocked) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = !app.blocked,
                                onCheckedChange = { allowed ->
                                    onToggleAppBlocked(device.id, app, !allowed)
                                },
                                modifier = Modifier.testTag("app_switch_${app.id}"),
                            )
                        }
                    }
                }
            }

            // Unlink Device Action
            item {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("unlink_device_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("فك ارتباط هذا الجهاز")
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("فك ارتباط الجهاز؟") },
            text = { Text("سيتم إزالة جهاز «${device.childName}» من حساب ولي الأمر ولن يتمكن من مشاركة الشاشة حتى تتم إعادة الربط.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onRemoveDevice(device.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("نعم، فك الارتباط")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء")
                }
            },
        )
    }
}
