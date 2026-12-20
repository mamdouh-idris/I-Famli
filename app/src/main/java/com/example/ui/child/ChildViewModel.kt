package com.example.ui.child

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandStatus
import com.example.data.CommandType
import com.example.data.DeviceTelemetry
import com.example.data.DeviceTelemetryHelper
import com.example.data.FamilyRepository
import com.example.data.ManagedDevice
import com.example.data.RemoteCommand
import com.example.data.UiState
import com.example.data.UserRole
import com.example.data.userFacingFirestoreError
import com.example.services.GuardianAccessibilityService
import com.example.services.LiveScreenService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChildViewModel(
    private val repository: FamilyRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _incomingMessage = MutableStateFlow<String?>(null)
    val incomingMessage: StateFlow<String?> = _incomingMessage.asStateFlow()

    private val _isRingingLocally = MutableStateFlow(false)
    val isRingingLocally: StateFlow<Boolean> = _isRingingLocally.asStateFlow()

    private val handledCommandIds = mutableSetOf<String>()
    private var activeRingtone: Ringtone? = null

    val linkedDeviceState: StateFlow<UiState<ManagedDevice?>> = repository
        .observeMyDevices(currentUserId)
        .map<List<ManagedDevice>, UiState<ManagedDevice?>> { list ->
            val asChild = list.firstOrNull { it.childUid == currentUserId }
            UiState.Success(asChild)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(userFacingFirestoreError(firestoreError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val pendingCommands: StateFlow<List<RemoteCommand>> = linkedDeviceState
        .flatMapLatest { state ->
            val device = (state as? UiState.Success)?.data
            if (device == null) flowOf(emptyList())
            else repository.observeCommands(currentUserId, device.id)
                .map { cmds -> cmds.filter { it.parsedStatus == CommandStatus.PENDING } }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun dismissIncomingMessage() {
        _incomingMessage.value = null
    }

    fun pairWithCode(context: Context, code: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val telemetry = DeviceTelemetryHelper.collect(context)
            repository.claimPairingCodeAndCreateDevice(code, telemetry)
                .onSuccess {
                    _feedbackMessage.value = "تم ربط هذا الهاتف بحساب ولي الأمر بنجاح!"
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: userFacingFirestoreError(it)
                }
            _isBusy.value = false
        }
    }

    fun syncTelemetry(context: Context, deviceId: String, liveActive: Boolean? = null) {
        viewModelScope.launch {
            val telemetry = DeviceTelemetryHelper.collect(context)
            repository.updateDeviceChildTelemetry(
                deviceId = deviceId,
                telemetry = telemetry,
                liveActive = liveActive,
            )
        }
    }

    fun shareCoarseLocation(context: Context, deviceId: String) {
        viewModelScope.launch {
            val loc = DeviceTelemetryHelper.readLastKnownCoarseLocation(context)
            if (loc == null) {
                _feedbackMessage.value = "تعذر تحديد موقع تقريبي حالي. تأكد من تفعيل خدمة الموقع."
                return@launch
            }
            val telemetry = DeviceTelemetryHelper.collect(context)
            repository.updateDeviceChildTelemetry(
                deviceId = deviceId,
                telemetry = telemetry,
                locationLabel = loc.label,
                latitude = loc.latitude,
                longitude = loc.longitude,
            ).onSuccess {
                _feedbackMessage.value = "تم تحديث الموقع التقريبي بنجاح"
            }.onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun declineLiveRequest(context: Context, deviceId: String) {
        viewModelScope.launch {
            val telemetry = DeviceTelemetryHelper.collect(context)
            repository.updateDeviceChildTelemetry(
                deviceId = deviceId,
                telemetry = telemetry,
                liveRequested = false,
                liveActive = false,
            ).onSuccess {
                _feedbackMessage.value = "تم رفض طلب مشاركة الشاشة"
            }
        }
    }

    fun stopRinging(context: Context, deviceId: String?) {
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        } finally {
            activeRingtone = null
            _isRingingLocally.value = false
        }
        if (!deviceId.isNullOrBlank()) {
            viewModelScope.launch {
                val telemetry = DeviceTelemetryHelper.collect(context)
                repository.updateDeviceChildTelemetry(
                    deviceId = deviceId,
                    telemetry = telemetry,
                    ringing = false,
                )
            }
        }
    }

    fun processCommand(context: Context, device: ManagedDevice, command: RemoteCommand) {
        if (!handledCommandIds.add(command.id)) return
        viewModelScope.launch {
            val resultStatus = when (command.parsedType) {
                CommandType.RING -> {
                    startAlertChime(context)
                    CommandStatus.EXECUTED
                }
                CommandType.STOP_RING -> {
                    stopRinging(context, device.id)
                    CommandStatus.EXECUTED
                }
                CommandType.MESSAGE -> {
                    if (command.payload.isNotBlank()) {
                        _incomingMessage.value = command.payload
                    }
                    CommandStatus.EXECUTED
                }
                CommandType.STOP_LIVE -> {
                    LiveScreenService.stop(context)
                    CommandStatus.EXECUTED
                }
                CommandType.REQUEST_LIVE -> {
                    // Surface explicit consent banner in ChildModeScreen — never start silently
                    CommandStatus.EXECUTED
                }
                CommandType.LOCK, CommandType.UNLOCK -> {
                    if (command.parsedType == CommandType.LOCK && command.payload.isNotBlank()) {
                        _incomingMessage.value = command.payload
                    }
                    CommandStatus.EXECUTED
                }
                CommandType.TAP -> {
                    val x = command.normX
                    val y = command.normY
                    if (x != null && y != null && GuardianAccessibilityService.tap(x, y)) {
                        CommandStatus.EXECUTED
                    } else {
                        CommandStatus.REJECTED
                    }
                }
                CommandType.SWIPE -> {
                    val sx = command.normX
                    val sy = command.normY
                    val ex = command.endNormX
                    val ey = command.endNormY
                    if (sx != null && sy != null && ex != null && ey != null &&
                        GuardianAccessibilityService.swipe(sx, sy, ex, ey)
                    ) {
                        CommandStatus.EXECUTED
                    } else {
                        CommandStatus.REJECTED
                    }
                }
                CommandType.BACK -> {
                    if (GuardianAccessibilityService.back()) CommandStatus.EXECUTED
                    else CommandStatus.REJECTED
                }
                CommandType.HOME -> {
                    if (GuardianAccessibilityService.home()) CommandStatus.EXECUTED
                    else CommandStatus.REJECTED
                }
                CommandType.RECENTS -> {
                    if (GuardianAccessibilityService.recents()) CommandStatus.EXECUTED
                    else CommandStatus.REJECTED
                }
            }
            repository.acknowledgeCommand(device.id, command.id, resultStatus)
        }
    }

    private fun startAlertChime(context: Context) {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            activeRingtone?.stop()
            activeRingtone = RingtoneManager.getRingtone(context.applicationContext, uri)?.apply {
                play()
            }
            _isRingingLocally.value = true

            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(900L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(900L)
            }
        } catch (_: Exception) {
            _isRingingLocally.value = false
        }
    }

    fun switchToParentRole() {
        viewModelScope.launch {
            repository.switchRole(UserRole.PARENT)
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    override fun onCleared() {
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null
        super.onCleared()
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
