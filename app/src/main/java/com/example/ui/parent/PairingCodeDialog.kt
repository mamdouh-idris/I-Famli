package com.example.ui.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PairingCode
import com.example.ui.theme.LiveGreen

@Composable
fun PairingCodeDialog(
    activeCode: PairingCode?,
    allCodes: List<PairingCode>,
    isBusy: Boolean,
    onGenerate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var childName by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    val liveCodeStatus = activeCode?.let { generated ->
        allCodes.firstOrNull { it.code == generated.code } ?: generated
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.QrCode2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = if (liveCodeStatus == null) "ربط هاتف ابن أو ابنة" else "رمز الربط السري",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            if (liveCodeStatus == null) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "أدخل اسم الطفل أو وصف الجهاز، ثم أنشئ رمز ربط من 6 أرقام لتدخله على هاتفه.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = childName,
                        onValueChange = { if (it.length <= 40) childName = it },
                        label = { Text("اسم الابن أو الابنة") },
                        placeholder = { Text("مثال: يوسف أو مريم") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pairing_child_name_input"),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "افتح التطبيق على هاتف «${liveCodeStatus.childName}» واختر (هاتف الابن) ثم أدخل الرمز:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = liveCodeStatus.code.chunked(3).joinToString("  "),
                            style = MaterialTheme.typography.displayLarge.copy(
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (liveCodeStatus.used) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .background(LiveGreen.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = LiveGreen,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تم ربط الجهاز بنجاح!",
                                style = MaterialTheme.typography.labelMedium,
                                color = LiveGreen,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(liveCodeStatus.code))
                                copied = true
                            },
                            modifier = Modifier.testTag("copy_pairing_code_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (copied) "تم نسخ الرمز" else "نسخ الرمز")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (liveCodeStatus == null) {
                Button(
                    onClick = { onGenerate(childName) },
                    enabled = !isBusy && childName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("generate_pairing_code_button"),
                ) {
                    if (isBusy) {
                        Box(modifier = Modifier.size(18.dp)) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    } else {
                        Text("إنشاء الرمز")
                    }
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("pairing_done_button"),
                ) {
                    Text("تم")
                }
            }
        },
        dismissButton = {
            if (liveCodeStatus == null) {
                TextButton(onClick = onDismiss) {
                    Text("إلغاء")
                }
            }
        },
    )
}
