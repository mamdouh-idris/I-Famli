package com.example.ui.child

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.DeviceTelemetryHelper
import com.example.data.FamilyRepository
import com.example.data.ManagedDevice
import com.example.data.UiState
import com.example.services.GuardianAccessibilityService
import com.example.services.LiveScreenService
import com.example.ui.components.TelemetryPill
import com.example.ui.components.formatMinutesArabic
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenSoft
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildModeHost(
    currentUserId: String,
    repository: FamilyRepository,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: ChildViewModel = viewModel(
        key = "child_$currentUserId",
        factory = viewModelFactory {
            initializer { ChildViewModel(repository, currentUserId) }
        }
    )

    val linkedState by viewModel.linkedDeviceState.collectAsStateWithLifecycle()
    val pendingCommands by viewModel.pendingCommands.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val incomingMessage by viewModel.incomingMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isStreaming by LiveScreenService.isStreaming.collectAsStateWithLifecycle()
    val frameCount by LiveScreenService.frameCount.collectAsStateWithLifecycle()
    val isRinging by viewModel.isRingingLocally.collectAsStateWithLifecycle()
    val accessibilityConnected by GuardianAccessibilityService.connectedFlow.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }

    val linkedDevice = (linkedState as? UiState.Success)?.data

    // MediaProjection launcher (requires explicit Android system consent dialog)
    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val device = linkedDevice
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null && device != null) {
            LiveScreenService.start(
                context = context,
                resultCode = result.resultCode,
                data = data,
                deviceId = device.id,
                parentUid = device.parentUid,
            )
        } else if (device != null) {
            viewModel.declineLiveRequest(context, device.id)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val device = linkedDevice
        if (granted && device != null) {
            viewModel.shareCoarseLocation(context, device.id)
        }
    }

    fun launchScreenShareConsent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projectionLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    // Periodic real hardware telemetry heartbeat while paired
    LaunchedEffect(linkedDevice?.id, isStreaming, accessibilityConnected) {
        val deviceId = linkedDevice?.id ?: return@LaunchedEffect
        while (true) {
            viewModel.syncTelemetry(context, deviceId, liveActive = isStreaming)
            delay(15_000L)
        }
    }

    // Process incoming remote commands in real time
    LaunchedEffect(linkedDevice?.id, pendingCommands) {
        val device = linkedDevice ?: return@LaunchedEffect
        pendingCommands.forEach { cmd ->
            viewModel.processCommand(context, device, cmd)
        }
    }

    // Full-screen Family Link Lock Overlay when parent locks this device
    if (linkedDevice != null && linkedDevice.locked) {
        ChildLockOverlay(
            device = linkedDevice,
            isRinging = isRinging || linkedDevice.ringing,
            onStopRing = { viewModel.stopRinging(context, linkedDevice.id) },
            onEmergencyCall = {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))
                context.startActivity(dialIntent)
            },
            onSwitchToParent = viewModel::switchToParentRole,
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (linkedDevice != null) "وضع الابن • ${linkedDevice.childName}"
                        else "ربط جهاز الابن",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                actions = {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("child_more_menu_button"),
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات الحساب")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("التبديل إلى وضع ولي الأمر") },
                                leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.switchToParentRole()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("تسجيل الخروج") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    LiveScreenService.stop(context)
                                    onSignOut()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (val state = linkedState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is UiState.Success -> {
                    val device = state.data
                    if (device == null) {
                        ChildPairingEntryContent(
                            isBusy = isBusy,
                            onPair = { code -> viewModel.pairWithCode(context, code) },
                        )
                    } else {
                        val a11yEnabled = accessibilityConnected ||
                            DeviceTelemetryHelper.isAccessibilityServiceEnabled(context)

                        ChildConnectedDashboard(
                            device = device,
                            isStreaming = isStreaming,
                            frameCount = frameCount,
                            isRinging = isRinging || device.ringing,
                            accessibilityEnabled = a11yEnabled,
                            onStartLive = { launchScreenShareConsent() },
                            onStopLive = { LiveScreenService.stop(context) },
                            onDeclineLive = { viewModel.declineLiveRequest(context, device.id) },
                            onOpenAccessibilitySettings = {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            onShareLocation = {
                                if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    viewModel.shareCoarseLocation(context, device.id)
                                } else {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            onStopRing = { viewModel.stopRinging(context, device.id) },
                        )
                    }
                }
            }
        }
    }

    if (incomingMessage != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissIncomingMessage,
            title = { Text("رسالة من ولي الأمر") },
            text = {
                Text(
                    text = incomingMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(onClick = viewModel::dismissIncomingMessage) {
                    Text("حسنًا")
                }
            },
        )
    }
}

@Composable
private fun ChildPairingEntryContent(
    isBusy: Boolean,
    onPair: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_pairing_empty_1797729991678),
            contentDescription = "إدخال رمز الربط",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(MaterialTheme.shapes.extraLarge),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "أدخل رمز الربط المكوّن من 6 أرقام",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "ستجد الرمز على هاتف ولي الأمر عند الضغط على «ربط جهاز». يتم الربط بشفافية كاملة ويمكنك رؤية حالة المشاركة في أي لحظة.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { input ->
                code = input.filter { it.isDigit() }.take(6)
            },
            label = { Text("رمز الربط (6 أرقام)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.headlineMedium.copy(
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center,
            ),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("child_pairing_code_input"),
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = { onPair(code) },
            enabled = !isBusy && code.length == 6,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("child_pair_submit_button"),
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Text("ربط الجهاز الآن", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ChildConnectedDashboard(
    device: ManagedDevice,
    isStreaming: Boolean,
    frameCount: Long,
    isRinging: Boolean,
    accessibilityEnabled: Boolean,
    onStartLive: () -> Unit,
    onStopLive: () -> Unit,
    onDeclineLive: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onShareLocation: () -> Unit,
    onStopRing: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Active Ring Alert Banner
        AnimatedVisibility(visible = isRinging) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ولي الأمر يشغّل رنّة تنبيه للعثور عليك",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onStopRing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إيقاف")
                    }
                }
            }
        }

        // Urgent Parent Live View Consent Prompt
        AnimatedVisibility(visible = device.liveRequested && !isStreaming) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CastConnected,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "طلب بث مباشر من ولي الأمر",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "هل توافق على مشاركة شاشة هاتفك الآن مع ولي الأمر؟ سيظهر إشعار دائم ويمكنك إيقاف البث في أي لحظة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStartLive,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("child_approve_live_button"),
                        ) {
                            Text("موافقة وبدء البث")
                        }
                        OutlinedButton(
                            onClick = onDeclineLive,
                            modifier = Modifier
                                .weight(0.7f)
                                .height(48.dp)
                                .testTag("child_decline_live_button"),
                        ) {
                            Text("رفض")
                        }
                    }
                }
            }
        }

        // Connected Status Card
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(LiveGreenSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الهاتف مربوط بحماية العائلة",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "الحد اليومي: ${formatMinutesArabic(device.dailyLimitMinutes)} • النوم: ${device.bedtimeStart} - ${device.bedtimeEnd}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryPill(
                        icon = Icons.Rounded.BatteryStd,
                        text = "${device.batteryLevel}%",
                    )
                    TelemetryPill(
                        icon = Icons.Rounded.CheckCircle,
                        text = if (isStreaming) "يبث الآن (#$frameCount)" else "المشاركة متوقفة",
                        containerColor = if (isStreaming) LiveGreenSoft else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isStreaming) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Live Screen Sharing Control Card
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = if (isStreaming) LiveGreenSoft.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isStreaming) 2.dp else 1.dp,
                if (isStreaming) LiveGreen else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Rounded.CastConnected else Icons.Rounded.ScreenShare,
                        contentDescription = null,
                        tint = if (isStreaming) LiveGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isStreaming) "مشاركة الشاشة المباشرة نشطة الآن" else "مشاركة الشاشة المباشرة",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "تستخدم الخدمة إذن Android الرسمي لالتقاط الشاشة (MediaProjection) وتُظهر إشعارًا دائمًا أثناء البث.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = if (isStreaming) onStopLive else onStartLive,
                    shape = MaterialTheme.shapes.large,
                    colors = if (isStreaming) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else ButtonDefaults.buttonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("child_live_share_button"),
                ) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Rounded.StopCircle else Icons.Rounded.ScreenShare,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isStreaming) "إيقاف البث فورًا" else "بدء مشاركة الشاشة مع ولي الأمر")
                }
            }
        }

        // Accessibility Remote Control Setup Card
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = null,
                        tint = if (accessibilityEnabled) LiveGreen else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "التحكم عن بُعد (إمكانية الوصول)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryPill(
                        icon = Icons.Rounded.CheckCircle,
                        text = if (accessibilityEnabled) "مفعّلة" else "غير مفعّلة",
                        containerColor = if (accessibilityEnabled) LiveGreenSoft else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (accessibilityEnabled) LiveGreen else MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "تمكّن هذه الخدمة الاختيارية ولي الأمر من تنفيذ النقرات وأزرار الرجوع والرئيسية لمساعدتك أثناء البث المباشر. لا تقرأ الخدمة كلمات المرور أو الرسائل.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onOpenAccessibilitySettings,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_accessibility_settings_button"),
                ) {
                    Text(if (accessibilityEnabled) "إدارة الخدمة في الإعدادات" else "تفعيل التحكم عن بُعد في الإعدادات")
                }
            }
        }

        // Location Sharing Card
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مشاركة الموقع التقريبي",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = device.lastLocationLabel.ifBlank { "اضغط لإرسال موقعك التقريبي الحالي لولي الأمر." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onShareLocation,
                    modifier = Modifier.testTag("share_location_button"),
                ) {
                    Text("تحديث")
                }
            }
        }
    }
}

@Composable
private fun ChildLockOverlay(
    device: ManagedDevice,
    isRinging: Boolean,
    onStopRing: () -> Unit,
    onEmergencyCall: () -> Unit,
    onSwitchToParent: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                )
            )
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "الجهاز مقفول",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp),
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "حان وقت الاستراحة",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = device.lockMessage.ifBlank { "قام ولي الأمر بقفل هذا الهاتف مؤقتًا. يمكنك الاتصال للطوارئ في أي وقت." },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(30.dp))

            if (isRinging) {
                Button(
                    onClick = onStopRing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(Icons.Rounded.NotificationsOff, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("إيقاف رنّة التنبيه")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = onEmergencyCall,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("emergency_call_button"),
            ) {
                Icon(Icons.Rounded.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("اتصال طوارئ")
            }
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedButton(
                onClick = onSwitchToParent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text("العودة لوضع ولي الأمر")
            }
        }
    }
}
