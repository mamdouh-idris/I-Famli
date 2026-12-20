package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- User Profile ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    suspend fun saveProfile(displayName: String, role: UserRole): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val trimmed = displayName.trim().ifBlank { "مستخدم" }.take(60)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to trimmed,
                        "role" to role.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to trimmed,
                        "role" to role.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun switchRole(role: UserRole): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "role" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Pairing Codes ---

    fun observeMyPairingCodes(parentUid: String): Flow<List<PairingCode>> = flow {
        require(parentUid.isNotBlank()) { "Parent UID must not be blank" }
        emitAll(
            db.collection("pairing_codes")
                .whereEqualTo("parentUid", parentUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PairingCode::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(parentUid, OperationType.LIST, "pairing_codes")
        )
    }

    suspend fun createPairingCode(childName: String): Result<PairingCode> {
        var docPath = "pairing_codes"
        return try {
            val uid = requireUserId()
            val cleanName = childName.trim().ifBlank { "جهاز الابن" }.take(40)
            val code = (100000 + random.nextInt(900000)).toString()
            val docRef = db.collection("pairing_codes").document(code)
            docPath = docRef.path
            val payload = mapOf(
                "code" to code,
                "parentUid" to uid,
                "childName" to cleanName,
                "used" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                PairingCode(
                    id = code,
                    code = code,
                    parentUid = uid,
                    childName = cleanName,
                    used = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePairingCode(code: String): Result<Unit> {
        var docPath = "pairing_codes/$code"
        return try {
            requireUserId()
            db.collection("pairing_codes").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // Atomic Pairing: claims unused pairing code + creates linked device in a single WriteBatch
    suspend fun claimPairingCodeAndCreateDevice(
        rawCode: String,
        telemetry: DeviceTelemetry,
        avatarColor: AvatarColor = AvatarColor.TEAL,
    ): Result<String> {
        val code = rawCode.filter { it.isDigit() }
        if (code.length != 6) {
            return Result.failure(IllegalArgumentException("أدخل رمز الربط المكوّن من 6 أرقام."))
        }
        var docPath = "pairing_codes/$code"
        return try {
            val childUid = requireUserId()
            val codeRef = db.collection("pairing_codes").document(code)
            val codeSnap = codeRef.get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalStateException("رمز الربط غير موجود. تأكد من الرقم لدى ولي الأمر."))
            }
            val parentUid = codeSnap.getString("parentUid").orEmpty()
            val childName = codeSnap.getString("childName").orEmpty().ifBlank { "جهاز الابن" }.take(40)
            val alreadyUsed = codeSnap.getBoolean("used") ?: true
            if (alreadyUsed || parentUid.isBlank()) {
                return Result.failure(IllegalStateException("تم استخدام هذا الرمز بالفعل. اطلب رمزًا جديدًا."))
            }

            val deviceRef = db.collection("devices").document()
            val deviceId = deviceRef.id
            docPath = deviceRef.path
            val modelName = telemetry.deviceModel.ifBlank {
                "${Build.MANUFACTURER} ${Build.MODEL}"
            }.take(60)

            val devicePayload = mapOf(
                "parentUid" to parentUid,
                "childUid" to childUid,
                "memberUids" to listOf(parentUid, childUid),
                "pairingCode" to code,
                "childName" to childName,
                "deviceModel" to modelName,
                "avatarColor" to avatarColor.name,
                "online" to true,
                "locked" to false,
                "lockMessage" to "",
                "ringing" to false,
                "batteryLevel" to telemetry.batteryLevel.coerceIn(0L, 100L),
                "charging" to telemetry.charging,
                "networkType" to telemetry.networkType.name,
                "activeAppName" to "حارس العائلة",
                "liveRequested" to false,
                "liveActive" to false,
                "accessibilityEnabled" to telemetry.accessibilityEnabled,
                "dailyLimitMinutes" to 120L,
                "usedMinutesToday" to 0L,
                "bedtimeEnabled" to true,
                "bedtimeStart" to "21:30",
                "bedtimeEnd" to "07:00",
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            batch.update(
                codeRef,
                mapOf(
                    "used" to true,
                    "childUid" to childUid,
                    "deviceId" to deviceId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(deviceRef, devicePayload)
            batch.commit().await()

            Result.success(deviceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Devices ---

    fun observeMyDevices(userId: String): Flow<List<ManagedDevice>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        emitAll(
            db.collection("devices")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ManagedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(userId, OperationType.LIST, "devices")
        )
    }

    fun observeDevice(userId: String, deviceId: String): Flow<ManagedDevice?> = flow {
        require(userId.isNotBlank() && deviceId.isNotBlank())
        val path = "devices/$deviceId"
        emitAll(
            db.collection("devices").document(deviceId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ManagedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    suspend fun updateDeviceParentFields(
        deviceId: String,
        updates: Map<String, Any>,
    ): Result<Unit> {
        val docPath = "devices/$deviceId"
        return try {
            requireUserId()
            require(deviceId.isNotBlank()) { "Device ID must not be blank" }
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("devices").document(deviceId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceChildTelemetry(
        deviceId: String,
        telemetry: DeviceTelemetry,
        liveActive: Boolean? = null,
        liveRequested: Boolean? = null,
        ringing: Boolean? = null,
        activeAppName: String? = null,
        usedMinutesToday: Long? = null,
        locationLabel: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ): Result<Unit> {
        val docPath = "devices/$deviceId"
        return try {
            requireUserId()
            require(deviceId.isNotBlank())
            val raw = mutableMapOf<String, Any?>(
                "deviceModel" to telemetry.deviceModel.take(60).ifBlank { "Android" },
                "online" to true,
                "batteryLevel" to telemetry.batteryLevel.coerceIn(0L, 100L),
                "charging" to telemetry.charging,
                "networkType" to telemetry.networkType.name,
                "accessibilityEnabled" to telemetry.accessibilityEnabled,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (liveActive != null) raw["liveActive"] = liveActive
            if (liveRequested != null) raw["liveRequested"] = liveRequested
            if (ringing != null) raw["ringing"] = ringing
            if (activeAppName != null) raw["activeAppName"] = activeAppName.take(60)
            if (usedMinutesToday != null) raw["usedMinutesToday"] = usedMinutesToday.coerceIn(0L, 1440L)
            if (locationLabel != null) raw["lastLocationLabel"] = locationLabel.take(80)
            if (latitude != null && latitude in -90.0..90.0) raw["lastLatitude"] = latitude
            if (longitude != null && longitude in -180.0..180.0) raw["lastLongitude"] = longitude

            @Suppress("UNCHECKED_CAST")
            val filtered = raw.filterValues { it != null } as Map<String, Any>
            db.collection("devices").document(deviceId).update(filtered).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        val docPath = "devices/$deviceId"
        return try {
            requireUserId()
            db.collection("devices").document(deviceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Live Frames ---

    fun observeLatestFrame(userId: String, deviceId: String): Flow<LiveFrame?> = flow {
        require(userId.isNotBlank() && deviceId.isNotBlank())
        val path = "devices/$deviceId/live_frames/latest"
        emitAll(
            db.collection("devices").document(deviceId)
                .collection("live_frames").document("latest")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        LiveFrame::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    suspend fun uploadLiveFrame(
        deviceId: String,
        parentUid: String,
        jpegBase64: String,
        width: Int,
        height: Int,
        seq: Long,
    ): Result<Unit> {
        val docPath = "devices/$deviceId/live_frames/latest"
        return try {
            val childUid = requireUserId()
            if (jpegBase64.length !in 16..350000) {
                return Result.failure(IllegalArgumentException("حجم الإطار خارج الحد المسموح."))
            }
            val payload = mapOf(
                "parentUid" to parentUid,
                "childUid" to childUid,
                "jpegBase64" to jpegBase64,
                "width" to width.coerceIn(1, 1080).toLong(),
                "height" to height.coerceIn(1, 2400).toLong(),
                "seq" to seq.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("devices").document(deviceId)
                .collection("live_frames").document("latest")
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Remote Commands ---

    fun observeCommands(userId: String, deviceId: String): Flow<List<RemoteCommand>> = flow {
        require(userId.isNotBlank() && deviceId.isNotBlank())
        val path = "devices/$deviceId/commands"
        emitAll(
            db.collection("devices").document(deviceId)
                .collection("commands")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RemoteCommand::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun sendCommand(
        device: ManagedDevice,
        type: CommandType,
        payloadText: String = "",
        normX: Double? = null,
        normY: Double? = null,
        endNormX: Double? = null,
        endNormY: Double? = null,
    ): Result<Unit> {
        val docPath = "devices/${device.id}/commands"
        return try {
            val parentUid = requireUserId()
            val ref = db.collection("devices").document(device.id)
                .collection("commands").document()
            val raw = mutableMapOf<String, Any?>(
                "parentUid" to parentUid,
                "childUid" to device.childUid,
                "memberUids" to listOf(parentUid, device.childUid),
                "type" to type.name,
                "status" to CommandStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (payloadText.isNotBlank()) raw["payload"] = payloadText.take(200)
            if (normX != null) raw["normX"] = normX.coerceIn(0.0, 1.0)
            if (normY != null) raw["normY"] = normY.coerceIn(0.0, 1.0)
            if (endNormX != null) raw["endNormX"] = endNormX.coerceIn(0.0, 1.0)
            if (endNormY != null) raw["endNormY"] = endNormY.coerceIn(0.0, 1.0)

            @Suppress("UNCHECKED_CAST")
            ref.set(raw.filterValues { it != null } as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeCommand(
        deviceId: String,
        commandId: String,
        status: CommandStatus,
    ): Result<Unit> {
        val docPath = "devices/$deviceId/commands/$commandId"
        return try {
            requireUserId()
            val targetStatus = if (status == CommandStatus.REJECTED) CommandStatus.REJECTED else CommandStatus.EXECUTED
            db.collection("devices").document(deviceId)
                .collection("commands").document(commandId)
                .update(
                    mapOf(
                        "status" to targetStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- App Rules ---

    fun observeAppRules(userId: String, deviceId: String): Flow<List<ManagedAppRule>> = flow {
        require(userId.isNotBlank() && deviceId.isNotBlank())
        val path = "devices/$deviceId/apps"
        emitAll(
            db.collection("devices").document(deviceId)
                .collection("apps")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ManagedAppRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.minutesToday }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun toggleAppBlocked(
        deviceId: String,
        appDocId: String,
        blocked: Boolean,
    ): Result<Unit> {
        val docPath = "devices/$deviceId/apps/$appDocId"
        return try {
            requireUserId()
            db.collection("devices").document(deviceId)
                .collection("apps").document(appDocId)
                .update(
                    mapOf(
                        "blocked" to blocked,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertChildAppRule(
        device: ManagedDevice,
        appDocId: String,
        packageName: String,
        appName: String,
        category: AppCategory,
        minutesToday: Long,
    ): Result<Unit> {
        val docPath = "devices/${device.id}/apps/$appDocId"
        return try {
            val childUid = requireUserId()
            val docRef = db.collection("devices").document(device.id)
                .collection("apps").document(appDocId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "appName" to appName.take(60),
                        "category" to category.name,
                        "minutesToday" to minutesToday.coerceIn(0L, 1440L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "parentUid" to device.parentUid,
                        "childUid" to childUid,
                        "memberUids" to listOf(device.parentUid, childUid),
                        "packageName" to packageName.take(120),
                        "appName" to appName.take(60),
                        "category" to category.name,
                        "minutesToday" to minutesToday.coerceIn(0L, 1440L),
                        "blocked" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
