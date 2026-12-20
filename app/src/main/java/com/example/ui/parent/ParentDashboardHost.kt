package com.example.ui.parent

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FamilyRepository
import com.example.data.UiState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.MoreVert

private enum class ParentTab(val label: String) {
    HOME("الأجهزة"),
    LIVE("البث الحي"),
    RULES("الحدود"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentDashboardHost(
    currentUserId: String,
    displayName: String,
    repository: FamilyRepository,
    onSignOut: () -> Unit,
) {
    val viewModel: ParentViewModel = viewModel(
        key = "parent_$currentUserId",
        factory = viewModelFactory {
            initializer { ParentViewModel(repository, currentUserId) }
        }
    )

    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.selectedDeviceId.collectAsStateWithLifecycle()
    val pairingCodes by viewModel.pairingCodes.collectAsStateWithLifecycle()
    val activePairingCode by viewModel.activePairingCode.collectAsStateWithLifecycle()
    val liveFrame by viewModel.liveFrameState.collectAsStateWithLifecycle()
    val selectedApps by viewModel.selectedApps.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ParentTab.HOME) }
    var showPairingDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedDevice = (devicesState as? UiState.Success)?.data
        ?.firstOrNull { it.id == selectedDeviceId }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentTab) {
                                ParentTab.HOME -> "I-FAMILY • الإدريسي"
                                ParentTab.LIVE -> "البث المباشر والتحكم"
                                ParentTab.RULES -> "الحدود والتطبيقات"
                            },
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
                                modifier = Modifier.testTag("parent_more_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "خيارات الحساب",
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("حول التطبيق والتحديثات") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Info, contentDescription = null)
                                    },
                                    onClick = {
                                        showMenu = false
                                        showAboutDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("التبديل إلى وضع جهاز الابن") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                                    },
                                    onClick = {
                                        showMenu = false
                                        viewModel.switchToChildRole()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("تسجيل الخروج") },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                                    },
                                    onClick = {
                                        showMenu = false
                                        onSignOut()
                                    },
                                )
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (currentTab == ParentTab.HOME) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            viewModel.clearActivePairingCode()
                            showPairingDialog = true
                        },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("ربط جهاز") },
                        modifier = Modifier.testTag("fab_add_child"),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        ParentTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            ParentTab.HOME -> Icons.Rounded.Home
                                            ParentTab.LIVE -> Icons.Rounded.CastConnected
                                            ParentTab.RULES -> Icons.Rounded.Tune
                                        },
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("parent_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        ParentTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            ParentTab.HOME -> Icons.Rounded.Home
                                            ParentTab.LIVE -> Icons.Rounded.CastConnected
                                            ParentTab.RULES -> Icons.Rounded.Tune
                                        },
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        ParentTab.HOME -> ParentHomeScreen(
                            displayName = displayName,
                            devicesState = devicesState,
                            selectedDeviceId = selectedDeviceId,
                            pairingCodes = pairingCodes,
                            onSelectDevice = { viewModel.selectDevice(it.id) },
                            onOpenLiveView = {
                                viewModel.selectDevice(it.id)
                                currentTab = ParentTab.LIVE
                            },
                            onOpenRules = {
                                viewModel.selectDevice(it.id)
                                currentTab = ParentTab.RULES
                            },
                            onToggleLock = viewModel::toggleLock,
                            onRingDevice = { viewModel.sendRing(it, true) },
                            onOpenPairing = {
                                viewModel.clearActivePairingCode()
                                showPairingDialog = true
                            },
                            onDeleteCode = viewModel::deletePairingCode,
                        )

                        ParentTab.LIVE -> ParentLiveControlScreen(
                            device = selectedDevice,
                            liveFrame = liveFrame,
                            onRequestLive = viewModel::requestLiveStream,
                            onToggleLock = viewModel::toggleLock,
                            onRingToggle = viewModel::sendRing,
                            onSendMessage = viewModel::sendQuickMessage,
                            onSendTap = viewModel::sendRemoteTap,
                            onSendSwipe = viewModel::sendRemoteSwipe,
                            onSendNav = viewModel::sendNavCommand,
                        )

                        ParentTab.RULES -> ParentRulesScreen(
                            device = selectedDevice,
                            apps = selectedApps,
                            onSaveLimits = viewModel::updateLimitsAndBedtime,
                            onToggleAppBlocked = viewModel::toggleAppBlocked,
                            onRemoveDevice = viewModel::removeDevice,
                        )
                    }
                }
            }
        }
    }

    val scope = rememberCoroutineScope()

    if (showPairingDialog) {
        PairingCodeDialog(
            activeCode = activePairingCode,
            allCodes = pairingCodes,
            isBusy = isBusy,
            onGenerate = viewModel::generatePairingCode,
            onDismiss = {
                showPairingDialog = false
                viewModel.clearActivePairingCode()
            },
        )
    }

    if (showAboutDialog) {
        AboutDialog(
            onDismiss = { showAboutDialog = false },
            onCheckUpdate = {
                showAboutDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar("أنت تستخدم أحدث إصدار v1.1.0 - التطبيق محدث بالكامل (تطوير م/ ممدوح ادريس)")
                }
            }
        )
    }
}
