package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val arabicLabel: String) {
    PARENT("ولي الأمر"),
    CHILD("جهاز الابن / الابنة");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: PARENT
    }
}

enum class AvatarColor(val arabicLabel: String) {
    TEAL("أخضر زمردي"),
    AMBER("عنبري دافئ"),
    CORAL("مرجاني"),
    INDIGO("نيلي هادئ");

    companion object {
        fun fromRaw(raw: String?): AvatarColor =
            entries.firstOrNull { it.name == raw } ?: TEAL
    }
}

enum class NetworkType(val arabicLabel: String) {
    WIFI("واي فاي"),
    CELLULAR("بيانات الهاتف"),
    OFFLINE("غير متصل"),
    UNKNOWN("غير معروف");

    companion object {
        fun fromRaw(raw: String?): NetworkType =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class CommandType(val arabicLabel: String) {
    LOCK("قفل الجهاز"),
    UNLOCK("إلغاء القفل"),
    RING("رنّة تنبيه"),
    STOP_RING("إيقاف الرنّة"),
    MESSAGE("رسالة فورية"),
    REQUEST_LIVE("طلب بث مباشر"),
    STOP_LIVE("إيقاف البث"),
    TAP("نقرة عن بُعد"),
    SWIPE("سحب عن بُعد"),
    BACK("زر الرجوع"),
    HOME("زر الرئيسية"),
    RECENTS("التطبيقات الأخيرة");

    companion object {
        fun fromRaw(raw: String?): CommandType =
            entries.firstOrNull { it.name == raw } ?: MESSAGE
    }
}

enum class CommandStatus {
    PENDING,
    EXECUTED,
    REJECTED;

    companion object {
        fun fromRaw(raw: String?): CommandStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AppCategory(val arabicLabel: String) {
    VIDEO("فيديو"),
    GAME("ألعاب"),
    SOCIAL("تواصل"),
    EDU("تعليم"),
    OTHER("أخرى");

    companion object {
        fun fromRaw(raw: String?): AppCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val role: String = UserRole.PARENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class PairingCode(
    @DocumentId val id: String = "",
    val code: String = "",
    val parentUid: String = "",
    val childName: String = "",
    val used: Boolean = false,
    val childUid: String = "",
    val deviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ManagedDevice(
    @DocumentId val id: String = "",
    val parentUid: String = "",
    val childUid: String = "",
    val memberUids: List<String> = emptyList(),
    val pairingCode: String = "",
    val childName: String = "",
    val deviceModel: String = "",
    val avatarColor: String = AvatarColor.TEAL.name,
    val online: Boolean = false,
    val locked: Boolean = false,
    val lockMessage: String = "",
    val ringing: Boolean = false,
    val batteryLevel: Long = 100L,
    val charging: Boolean = false,
    val networkType: String = NetworkType.UNKNOWN.name,
    val activeAppName: String = "حارس العائلة",
    val liveRequested: Boolean = false,
    val liveActive: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val dailyLimitMinutes: Long = 120L,
    val usedMinutesToday: Long = 0L,
    val bedtimeEnabled: Boolean = true,
    val bedtimeStart: String = "21:30",
    val bedtimeEnd: String = "07:00",
    val lastLocationLabel: String = "",
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedAvatarColor: AvatarColor get() = AvatarColor.fromRaw(avatarColor)
    val parsedNetworkType: NetworkType get() = NetworkType.fromRaw(networkType)
    val usageProgress: Float
        get() = if (dailyLimitMinutes <= 0L) 0f
        else (usedMinutesToday.toFloat() / dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
}

@Keep
@IgnoreExtraProperties
data class LiveFrame(
    @DocumentId val id: String = "",
    val parentUid: String = "",
    val childUid: String = "",
    val jpegBase64: String = "",
    val width: Long = 0L,
    val height: Long = 0L,
    val seq: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RemoteCommand(
    @DocumentId val id: String = "",
    val parentUid: String = "",
    val childUid: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = CommandType.MESSAGE.name,
    val payload: String = "",
    val normX: Double? = null,
    val normY: Double? = null,
    val endNormX: Double? = null,
    val endNormY: Double? = null,
    val status: String = CommandStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedType: CommandType get() = CommandType.fromRaw(type)
    val parsedStatus: CommandStatus get() = CommandStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ManagedAppRule(
    @DocumentId val id: String = "",
    val parentUid: String = "",
    val childUid: String = "",
    val memberUids: List<String> = emptyList(),
    val packageName: String = "",
    val appName: String = "",
    val category: String = AppCategory.OTHER.name,
    val minutesToday: Long = 0L,
    val blocked: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: AppCategory get() = AppCategory.fromRaw(category)
}
