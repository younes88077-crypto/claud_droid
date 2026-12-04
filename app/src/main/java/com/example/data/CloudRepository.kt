package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.CloudNote
import com.example.data.model.CloudTask
import com.example.data.model.NoteCategory
import com.example.data.model.SyncedDevice
import com.example.data.model.TaskPriority
import com.example.data.model.VaultItem
import com.example.data.model.VaultKind
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google قبل الوصول إلى السحابة.")
    }

    private fun <T> observeUserCollection(
        userId: String,
        collectionName: String,
        clazz: Class<T>,
        sorter: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "تبدّل المستخدم النشط، تم إيقاف المزامنة السابقة." }
        val path = "users/$uid/$collectionName"
        emitAll(
            db.collection("users").document(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    sorter(items)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotes(userId: String): Flow<List<CloudNote>> =
        observeUserCollection(userId, "notes", CloudNote::class.java) { notes ->
            notes.sortedWith(
                compareByDescending<CloudNote> { it.pinned }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            )
        }

    fun observeTasks(userId: String): Flow<List<CloudTask>> =
        observeUserCollection(userId, "tasks", CloudTask::class.java) { tasks ->
            tasks.sortedWith(
                compareBy<CloudTask> { it.completed }
                    .thenByDescending { priorityRank(it.priorityEnum) }
                    .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            )
        }

    fun observeVaultItems(userId: String): Flow<List<VaultItem>> =
        observeUserCollection(userId, "vault", VaultItem::class.java) { items ->
            items.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeDevices(userId: String): Flow<List<SyncedDevice>> =
        observeUserCollection(userId, "devices", SyncedDevice::class.java) { devices ->
            devices.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

    private fun priorityRank(priority: TaskPriority): Int = when (priority) {
        TaskPriority.HIGH -> 3
        TaskPriority.MEDIUM -> 2
        TaskPriority.LOW -> 1
    }

    // --- Notes CRUD ---
    suspend fun saveNote(
        userId: String,
        existingNote: CloudNote?,
        title: String,
        content: String,
        category: NoteCategory,
        pinned: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/notes"
        val isCreate = existingNote == null
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تم تغيير المستخدم النشط." }
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) {
                "عنوان الملاحظة يجب أن يكون بين 1 و 120 حرفاً."
            }
            require(cleanContent.length <= 4000) {
                "محتوى الملاحظة يتجاوز الحد المسموح (4000 حرف)."
            }

            val collectionRef = db.collection("users").document(uid).collection("notes")
            if (existingNote == null) {
                val docRef = collectionRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "category" to category.name,
                    "pinned" to pinned,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                require(existingNote.id.isNotBlank()) { "معرف الملاحظة غير صالح." }
                val docRef = collectionRef.document(existingNote.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "category" to category.name,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleNotePinned(userId: String, noteId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(noteId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        var docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(noteId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Tasks CRUD ---
    suspend fun saveTask(
        userId: String,
        existingTask: CloudTask?,
        title: String,
        notes: String?,
        priority: TaskPriority,
        completed: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/tasks"
        val isCreate = existingTask == null
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = title.trim()
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 140) {
                "عنوان المهمة يجب أن يكون بين 1 و 140 حرفاً."
            }
            require((cleanNotes?.length ?: 0) <= 1000) {
                "تفاصيل المهمة تتجاوز الحد المسموح (1000 حرف)."
            }

            val collectionRef = db.collection("users").document(uid).collection("tasks")
            if (existingTask == null) {
                val docRef = collectionRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "notes" to cleanNotes,
                    "priority" to priority.name,
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                require(existingTask.id.isNotBlank())
                val docRef = collectionRef.document(existingTask.id)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "priority" to priority.name,
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNotes != null) {
                    updates["notes"] = cleanNotes
                } else if (existingTask.notes != null) {
                    updates["notes"] = ""
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(taskId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        var docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(taskId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Vault CRUD ---
    suspend fun saveVaultItem(
        userId: String,
        existingItem: VaultItem?,
        label: String,
        value: String,
        kind: VaultKind
    ): Result<Unit> {
        var docPath = "users/$userId/vault"
        val isCreate = existingItem == null
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanLabel = label.trim()
            val cleanValue = value.trim()
            require(cleanLabel.isNotEmpty() && cleanLabel.length <= 100) {
                "اسم العنصر يجب أن يكون بين 1 و 100 حرف."
            }
            require(cleanValue.isNotEmpty() && cleanValue.length <= 2000) {
                "محتوى العنصر يجب أن يكون بين 1 و 2000 حرف."
            }

            val collectionRef = db.collection("users").document(uid).collection("vault")
            if (existingItem == null) {
                val docRef = collectionRef.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to cleanLabel,
                        "value" to cleanValue,
                        "kind" to kind.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(existingItem.id.isNotBlank())
                val docRef = collectionRef.document(existingItem.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "label" to cleanLabel,
                        "value" to cleanValue,
                        "kind" to kind.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultItem(userId: String, itemId: String): Result<Unit> {
        var docPath = "users/$userId/vault/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(itemId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("vault").document(itemId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Device Sync ---
    suspend fun syncCurrentDevice(userId: String, snapshot: DeviceTelemetrySnapshot): Result<Unit> {
        var docPath = "users/$userId/devices/${snapshot.deviceId}"
        var isCreate = true
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(snapshot.deviceId.matches(Regex("^[a-zA-Z0-9_\\-]+$")))

            val docRef = db.collection("users").document(uid)
                .collection("devices").document(snapshot.deviceId)
            docPath = docRef.path
            val existingDoc = docRef.get().await()
            isCreate = !existingDoc.exists()

            val deviceName = snapshot.deviceName.take(100).ifBlank { "Android Device" }
            val androidVersion = snapshot.androidVersion.take(40).ifBlank { "Android" }
            val batteryPercent = snapshot.batteryPercent.coerceIn(0, 100)
            val freeStorageMb = snapshot.freeStorageMb.coerceAtLeast(0L)
            val freeRamMb = snapshot.freeRamMb.coerceAtLeast(0L)
            val networkType = snapshot.networkType.take(30).ifBlank { "متصل" }

            if (isCreate) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to deviceName,
                        "androidVersion" to androidVersion,
                        "batteryPercent" to batteryPercent,
                        "freeStorageMb" to freeStorageMb,
                        "freeRamMb" to freeRamMb,
                        "networkType" to networkType,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceName,
                        "androidVersion" to androidVersion,
                        "batteryPercent" to batteryPercent,
                        "freeStorageMb" to freeStorageMb,
                        "freeRamMb" to freeRamMb,
                        "networkType" to networkType,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(userId: String, deviceId: String): Result<Unit> {
        var docPath = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(deviceId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
