package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class NoteCategory(val labelAr: String) {
    GENERAL("عام"),
    SYSTEM("النظام"),
    WORK("العمل"),
    IDEA("أفكار");

    companion object {
        fun fromRaw(raw: String): NoteCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class TaskPriority(val labelAr: String) {
    LOW("عادي"),
    MEDIUM("متوسط"),
    HIGH("عاجل");

    companion object {
        fun fromRaw(raw: String): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class VaultKind(val labelAr: String) {
    LINK("رابط"),
    SNIPPET("مقتطف"),
    NOTE("ملف نصي");

    companion object {
        fun fromRaw(raw: String): VaultKind =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

@Keep
@IgnoreExtraProperties
data class CloudNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = NoteCategory.GENERAL.name,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: NoteCategory
        get() = NoteCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class CloudTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String? = null,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: TaskPriority
        get() = TaskPriority.fromRaw(priority)
}

@Keep
@IgnoreExtraProperties
data class VaultItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val value: String = "",
    val kind: String = VaultKind.NOTE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val kindEnum: VaultKind
        get() = VaultKind.fromRaw(kind)
}

@Keep
@IgnoreExtraProperties
data class SyncedDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val androidVersion: String = "",
    val batteryPercent: Long = 0L,
    val freeStorageMb: Long = 0L,
    val freeRamMb: Long = 0L,
    val networkType: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
