package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AgeStatus
import com.example.model.FlowNotification
import com.example.model.FlowPhoto
import com.example.model.FlowProject
import com.example.model.FlowScene
import com.example.model.PhotoStatus
import com.example.model.QueueStatus
import com.example.model.SceneStatus
import com.example.model.UserProfile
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Authenticated user changed; refusing cross-user operation." }
        }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String): Result<UserProfile> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val docRef = db.collection("users").document(userId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = userId, displayName = displayName)
                Result.success(existing)
            } else {
                val initial = UserProfile(
                    userId = userId,
                    displayName = displayName.ifBlank { "Creator" }.take(80),
                    ageStatus = AgeStatus.UNVERIFIED.name,
                    credits = 50L
                )
                docRef.set(initial.toCreateMap()).await()
                Result.success(initial)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyBirthDate(
        userId: String,
        birthYear: Int,
        birthMonth: Int,
        birthDay: Int
    ): Result<AgeStatus> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val age = computeAgeYears(birthYear, birthMonth, birthDay)
            val status = if (age >= 18) AgeStatus.VERIFIED_18_PLUS else AgeStatus.UNDER_18_BLOCKED
            db.collection("users").document(userId).update(
                mapOf(
                    "birthYear" to birthYear.toLong(),
                    "birthMonth" to birthMonth.toLong(),
                    "birthDay" to birthDay.toLong(),
                    "ageStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCredits(userId: String, newCredits: Long): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            val safeCredits = newCredits.coerceIn(0L, 10_000L)
            db.collection("users").document(userId).update(
                mapOf(
                    "credits" to safeCredits,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(userId: String, languageCode: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId).update(
                mapOf(
                    "preferredLanguage" to languageCode.take(20),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        userId: String,
        visibleWatermark: Boolean? = null,
        autoSubtitles: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId"
        val updates = buildMap<String, Any> {
            visibleWatermark?.let { put("visibleWatermark", it) }
            autoSubtitles?.let { put("autoSubtitles", it) }
            if (isNotEmpty()) put("updatedAt", FieldValue.serverTimestamp())
        }
        if (updates.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId(userId)
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<FlowProject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FlowProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeScenes(userId: String, projectId: String): Flow<List<FlowScene>> = flow {
        require(userId.isNotBlank() && projectId.isNotBlank())
        val path = "users/$userId/projects/$projectId/scenes"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("scenes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FlowScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProjectWithScenes(
        userId: String,
        project: FlowProject,
        scenes: List<FlowScene>
    ): Result<Pair<String, List<String>>> {
        var path = "users/$userId/projects"
        return try {
            requireUserId(userId)
            val projectRef = db.collection("users").document(userId).collection("projects").document()
            val projectId = projectRef.id
            path = projectRef.path

            val totalDuration = scenes.sumOf { it.durationSec }.coerceIn(0L, 600L)
            val projectToSave = project.copy(
                userId = userId,
                sceneCount = scenes.size.toLong().coerceIn(0L, 20L),
                totalDurationSec = totalDuration
            )
            projectRef.set(projectToSave.toCreateMap()).await()

            val sceneIds = mutableListOf<String>()
            val batch = db.batch()
            scenes.forEachIndexed { idx, scene ->
                val sceneRef = projectRef.collection("scenes").document()
                sceneIds.add(sceneRef.id)
                val sceneToSave = scene.copy(
                    userId = userId,
                    projectId = projectId,
                    orderIndex = idx.toLong()
                )
                batch.set(sceneRef, sceneToSave.toCreateMap())
            }
            batch.commit().await()
            Result.success(projectId to sceneIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectProperties(
        userId: String,
        projectId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId/projects/$projectId"
        return try {
            requireUserId(userId)
            require(projectId.isNotBlank())
            val payload = updates.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectQueueStatus(
        userId: String,
        projectId: String,
        status: QueueStatus
    ): Result<Unit> = updateProjectProperties(
        userId = userId,
        projectId = projectId,
        updates = mapOf("queueStatus" to status.name)
    )

    suspend fun updateScene(
        userId: String,
        projectId: String,
        sceneId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId/projects/$projectId/scenes/$sceneId"
        return try {
            requireUserId(userId)
            require(projectId.isNotBlank() && sceneId.isNotBlank())
            val payload = updates.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("scenes").document(sceneId)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSceneVisualResult(
        userId: String,
        projectId: String,
        sceneId: String,
        localImagePath: String?,
        status: SceneStatus
    ): Result<Unit> {
        val updates = buildMap<String, Any> {
            put("sceneStatus", status.name)
            if (!localImagePath.isNullOrBlank()) {
                put("localImagePath", localImagePath.take(500))
            }
        }
        return updateScene(userId, projectId, sceneId, updates)
    }

    suspend fun addSceneToProject(
        userId: String,
        projectId: String,
        scene: FlowScene,
        newSceneCount: Long,
        newTotalDuration: Long
    ): Result<String> {
        val path = "users/$userId/projects/$projectId/scenes"
        return try {
            requireUserId(userId)
            val projRef = db.collection("users").document(userId)
                .collection("projects").document(projectId)
            val sceneRef = projRef.collection("scenes").document()
            val payload = scene.copy(userId = userId, projectId = projectId).toCreateMap()
            sceneRef.set(payload).await()
            projRef.update(
                mapOf(
                    "sceneCount" to newSceneCount.coerceIn(0L, 20L),
                    "totalDurationSec" to newTotalDuration.coerceIn(0L, 600L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(sceneRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(
        userId: String,
        projectId: String,
        sceneId: String,
        newSceneCount: Long,
        newTotalDuration: Long
    ): Result<Unit> {
        val path = "users/$userId/projects/$projectId/scenes/$sceneId"
        return try {
            requireUserId(userId)
            val projRef = db.collection("users").document(userId)
                .collection("projects").document(projectId)
            projRef.collection("scenes").document(sceneId).delete().await()
            projRef.update(
                mapOf(
                    "sceneCount" to newSceneCount.coerceIn(0L, 20L),
                    "totalDurationSec" to newTotalDuration.coerceIn(0L, 600L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> {
        val path = "users/$userId/projects/$projectId"
        return try {
            requireUserId(userId)
            val projRef = db.collection("users").document(userId)
                .collection("projects").document(projectId)
            val scenesSnap = projRef.collection("scenes").get().await()
            val batch = db.batch()
            scenesSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(projRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllProjects(userId: String): Result<Unit> {
        val path = "users/$userId/projects"
        return try {
            requireUserId(userId)
            val projectsSnap = db.collection("users").document(userId).collection("projects").get().await()
            for (projDoc in projectsSnap.documents) {
                val scenesSnap = projDoc.reference.collection("scenes").get().await()
                val refs = scenesSnap.documents.map { it.reference } + projDoc.reference
                refs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeNotifications(userId: String): Flow<List<FlowNotification>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId).collection("notifications")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FlowNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addNotification(userId: String, notification: FlowNotification): Result<String> {
        var path = "users/$userId/notifications"
        return try {
            requireUserId(userId)
            val docRef = db.collection("users").document(userId).collection("notifications").document()
            path = docRef.path
            docRef.set(notification.copy(userId = userId).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePhotos(userId: String): Flow<List<FlowPhoto>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/photos"
        emitAll(
            db.collection("users").document(userId).collection("photos")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FlowPhoto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPhoto(userId: String, photo: FlowPhoto): Result<String> {
        var path = "users/$userId/photos"
        return try {
            requireUserId(userId)
            val docRef = db.collection("users").document(userId).collection("photos").document()
            path = docRef.path
            docRef.set(photo.copy(userId = userId).toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePhotoResult(
        userId: String,
        photoId: String,
        localImagePath: String?,
        status: PhotoStatus
    ): Result<Unit> {
        val path = "users/$userId/photos/$photoId"
        return try {
            requireUserId(userId)
            val updates = buildMap<String, Any> {
                put("photoStatus", status.name)
                if (!localImagePath.isNullOrBlank()) {
                    put("localImagePath", localImagePath.take(500))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("users").document(userId)
                .collection("photos").document(photoId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePhoto(userId: String, photoId: String): Result<Unit> {
        val path = "users/$userId/photos/$photoId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("photos").document(photoId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun computeAgeYears(birthYear: Int, birthMonth: Int, birthDay: Int): Int {
        val today = Calendar.getInstance()
        val currentYear = today.get(Calendar.YEAR)
        val currentMonth = today.get(Calendar.MONTH) + 1
        val currentDay = today.get(Calendar.DAY_OF_MONTH)
        var age = currentYear - birthYear
        if (currentMonth < birthMonth || (currentMonth == birthMonth && currentDay < birthDay)) {
            age -= 1
        }
        return age
    }
}
