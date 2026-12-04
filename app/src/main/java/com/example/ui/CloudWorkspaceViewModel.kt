package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudRepository
import com.example.data.DeviceTelemetrySnapshot
import com.example.data.model.CloudNote
import com.example.data.model.CloudTask
import com.example.data.model.NoteCategory
import com.example.data.model.SyncedDevice
import com.example.data.model.TaskPriority
import com.example.data.model.VaultItem
import com.example.data.model.VaultKind
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CloudWorkspaceViewModel(
    private val repository: CloudRepository,
    val currentUserId: String
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _isSyncingDevice = MutableStateFlow(false)
    val isSyncingDevice = _isSyncingDevice.asStateFlow()

    private fun <T> Flow<List<T>>.toUiStateFlow(label: String): StateFlow<UiState<List<T>>> =
        this.map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر الاتصال بالسحابة."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val notesState: StateFlow<UiState<List<CloudNote>>> =
        repository.observeNotes(currentUserId).toUiStateFlow("notes")

    val tasksState: StateFlow<UiState<List<CloudTask>>> =
        repository.observeTasks(currentUserId).toUiStateFlow("tasks")

    val vaultState: StateFlow<UiState<List<VaultItem>>> =
        repository.observeVaultItems(currentUserId).toUiStateFlow("vault")

    val devicesState: StateFlow<UiState<List<SyncedDevice>>> =
        repository.observeDevices(currentUserId).toUiStateFlow("devices")

    fun saveNote(
        existing: CloudNote?,
        title: String,
        content: String,
        category: NoteCategory,
        pinned: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveNote(currentUserId, existing, title, content, category, pinned)
            if (result.isSuccess) {
                _events.tryEmit(if (existing == null) "تم حفظ الملاحظة في السحابة" else "تم تحديث الملاحظة")
                onDone()
            } else {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "فشل حفظ الملاحظة")
            }
        }
    }

    fun toggleNotePinned(note: CloudNote) {
        viewModelScope.launch {
            val result = repository.toggleNotePinned(currentUserId, note.id, !note.pinned)
            if (result.isFailure) {
                _events.tryEmit("تعذر تحديث حالة التثبيت")
            }
        }
    }

    fun deleteNote(note: CloudNote) {
        viewModelScope.launch {
            val result = repository.deleteNote(currentUserId, note.id)
            _events.tryEmit(if (result.isSuccess) "تم حذف الملاحظة" else "تعذر حذف الملاحظة")
        }
    }

    fun saveTask(
        existing: CloudTask?,
        title: String,
        notes: String?,
        priority: TaskPriority,
        completed: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveTask(currentUserId, existing, title, notes, priority, completed)
            if (result.isSuccess) {
                _events.tryEmit(if (existing == null) "تمت إضافة المهمة للسحابة" else "تم تحديث المهمة")
                onDone()
            } else {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "فشل حفظ المهمة")
            }
        }
    }

    fun toggleTaskCompleted(task: CloudTask) {
        viewModelScope.launch {
            val result = repository.toggleTaskCompleted(currentUserId, task.id, !task.completed)
            if (result.isFailure) {
                _events.tryEmit("تعذر تحديث حالة المهمة")
            }
        }
    }

    fun deleteTask(task: CloudTask) {
        viewModelScope.launch {
            val result = repository.deleteTask(currentUserId, task.id)
            _events.tryEmit(if (result.isSuccess) "تم حذف المهمة" else "تعذر حذف المهمة")
        }
    }

    fun saveVaultItem(
        existing: VaultItem?,
        label: String,
        value: String,
        kind: VaultKind,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.saveVaultItem(currentUserId, existing, label, value, kind)
            if (result.isSuccess) {
                _events.tryEmit(if (existing == null) "تم حفظ العنصر في الخزنة" else "تم تحديث العنصر")
                onDone()
            } else {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "فشل حفظ العنصر")
            }
        }
    }

    fun deleteVaultItem(item: VaultItem) {
        viewModelScope.launch {
            val result = repository.deleteVaultItem(currentUserId, item.id)
            _events.tryEmit(if (result.isSuccess) "تم حذف العنصر من الخزنة" else "تعذر حذف العنصر")
        }
    }

    fun syncDeviceSnapshot(snapshot: DeviceTelemetrySnapshot) {
        if (_isSyncingDevice.value) return
        viewModelScope.launch {
            _isSyncingDevice.value = true
            val result = repository.syncCurrentDevice(currentUserId, snapshot)
            _isSyncingDevice.value = false
            _events.tryEmit(
                if (result.isSuccess) {
                    "تمت مزامنة حالة الجهاز مع السحابة"
                } else {
                    result.exceptionOrNull()?.localizedMessage ?: "تعذرت مزامنة الجهاز"
                }
            )
        }
    }

    fun removeDevice(device: SyncedDevice) {
        viewModelScope.launch {
            val result = repository.removeDevice(currentUserId, device.id)
            _events.tryEmit(if (result.isSuccess) "تمت إزالة الجهاز من السحابة" else "تعذرت إزالة الجهاز")
        }
    }

    private companion object {
        const val TAG = "CloudWorkspaceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
