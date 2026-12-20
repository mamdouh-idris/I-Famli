package com.example.ui.parent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CommandType
import com.example.data.FamilyRepository
import com.example.data.LiveFrame
import com.example.data.ManagedAppRule
import com.example.data.ManagedDevice
import com.example.data.PairingCode
import com.example.data.UiState
import com.example.data.UserRole
import com.example.data.userFacingFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ParentViewModel(
    private val repository: FamilyRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedDeviceId = MutableStateFlow<String?>(null)
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId.asStateFlow()

    private val _activePairingCode = MutableStateFlow<PairingCode?>(null)
    val activePairingCode: StateFlow<PairingCode?> = _activePairingCode.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val devicesState: StateFlow<UiState<List<ManagedDevice>>> = repository
        .observeMyDevices(currentUserId)
        .map<List<ManagedDevice>, UiState<List<ManagedDevice>>> { list ->
            val parentOwned = list.filter { it.parentUid == currentUserId }
            if (_selectedDeviceId.value == null && parentOwned.isNotEmpty()) {
                _selectedDeviceId.value = parentOwned.first().id
            } else if (_selectedDeviceId.value != null && parentOwned.none { it.id == _selectedDeviceId.value }) {
                _selectedDeviceId.value = parentOwned.firstOrNull()?.id
            }
            UiState.Success(parentOwned)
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

    val pairingCodes: StateFlow<List<PairingCode>> = repository
        .observeMyPairingCodes(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val liveFrameState: StateFlow<LiveFrame?> = _selectedDeviceId
        .flatMapLatest { deviceId ->
            if (deviceId.isNullOrBlank()) flowOf(null)
            else repository.observeLatestFrame(currentUserId, deviceId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    val selectedApps: StateFlow<List<ManagedAppRule>> = _selectedDeviceId
        .flatMapLatest { deviceId ->
            if (deviceId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeAppRules(currentUserId, deviceId)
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

    fun selectDevice(deviceId: String) {
        _selectedDeviceId.value = deviceId
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearActivePairingCode() {
        _activePairingCode.value = null
    }

    fun generatePairingCode(childName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createPairingCode(childName)
                .onSuccess { code ->
                    _activePairingCode.value = code
                    _feedbackMessage.value = "تم إنشاء رمز الربط بنجاح"
                }
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
            _isBusy.value = false
        }
    }

    fun deletePairingCode(code: String) {
        viewModelScope.launch {
            repository.deletePairingCode(code)
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    fun toggleLock(device: ManagedDevice, locked: Boolean, message: String = device.lockMessage) {
        viewModelScope.launch {
            val cleanMsg = message.trim().take(200)
            repository.updateDeviceParentFields(
                device.id,
                mapOf(
                    "locked" to locked,
                    "lockMessage" to cleanMsg,
                )
            ).onSuccess {
                repository.sendCommand(
                    device = device,
                    type = if (locked) CommandType.LOCK else CommandType.UNLOCK,
                    payloadText = cleanMsg,
                )
                _feedbackMessage.value = if (locked) "تم إرسال أمر قفل الجهاز" else "تم فتح الجهاز"
            }.onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun sendRing(device: ManagedDevice, start: Boolean) {
        viewModelScope.launch {
            repository.updateDeviceParentFields(
                device.id,
                mapOf("ringing" to start)
            ).onSuccess {
                repository.sendCommand(
                    device = device,
                    type = if (start) CommandType.RING else CommandType.STOP_RING,
                )
                _feedbackMessage.value = if (start) "جاري تشغيل رنّة التنبيه على الهاتف" else "تم إيقاف الرنّة"
            }.onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun requestLiveStream(device: ManagedDevice, request: Boolean) {
        viewModelScope.launch {
            repository.updateDeviceParentFields(
                device.id,
                mapOf("liveRequested" to request)
            ).onSuccess {
                repository.sendCommand(
                    device = device,
                    type = if (request) CommandType.REQUEST_LIVE else CommandType.STOP_LIVE,
                )
                _feedbackMessage.value = if (request) {
                    "تم إرسال طلب البث المباشر — بانتظار موافقة الجهاز"
                } else {
                    "تم إرسال أمر إيقاف البث"
                }
            }.onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun sendQuickMessage(device: ManagedDevice, text: String) {
        val clean = text.trim().take(200)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateDeviceParentFields(
                device.id,
                mapOf("lockMessage" to clean)
            )
            repository.sendCommand(device, CommandType.MESSAGE, payloadText = clean)
                .onSuccess { _feedbackMessage.value = "وصلت الرسالة إلى هاتف ${device.childName}" }
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    fun sendRemoteTap(device: ManagedDevice, normX: Double, normY: Double) {
        viewModelScope.launch {
            repository.sendCommand(
                device = device,
                type = CommandType.TAP,
                normX = normX,
                normY = normY,
            ).onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun sendRemoteSwipe(
        device: ManagedDevice,
        startX: Double,
        startY: Double,
        endX: Double,
        endY: Double,
    ) {
        viewModelScope.launch {
            repository.sendCommand(
                device = device,
                type = CommandType.SWIPE,
                normX = startX,
                normY = startY,
                endNormX = endX,
                endNormY = endY,
            ).onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun sendNavCommand(device: ManagedDevice, type: CommandType) {
        viewModelScope.launch {
            repository.sendCommand(device, type)
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    fun updateLimitsAndBedtime(
        device: ManagedDevice,
        dailyLimitMinutes: Long,
        bedtimeEnabled: Boolean,
        bedtimeStart: String,
        bedtimeEnd: String,
    ) {
        viewModelScope.launch {
            repository.updateDeviceParentFields(
                device.id,
                mapOf(
                    "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(15L, 720L),
                    "bedtimeEnabled" to bedtimeEnabled,
                    "bedtimeStart" to bedtimeStart.take(10),
                    "bedtimeEnd" to bedtimeEnd.take(10),
                )
            ).onSuccess {
                _feedbackMessage.value = "تم حفظ الحدود والجدول الزمني"
            }.onFailure {
                _feedbackMessage.value = userFacingFirestoreError(it)
            }
        }
    }

    fun toggleAppBlocked(deviceId: String, app: ManagedAppRule, blocked: Boolean) {
        viewModelScope.launch {
            repository.toggleAppBlocked(deviceId, app.id, blocked)
                .onSuccess {
                    _feedbackMessage.value = if (blocked) "تم حظر ${app.appName}" else "تم السماح بـ ${app.appName}"
                }
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    fun removeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.removeDevice(deviceId)
                .onSuccess { _feedbackMessage.value = "تم فك ارتباط الجهاز" }
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    fun switchToChildRole() {
        viewModelScope.launch {
            repository.switchRole(UserRole.CHILD)
                .onFailure { _feedbackMessage.value = userFacingFirestoreError(it) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
