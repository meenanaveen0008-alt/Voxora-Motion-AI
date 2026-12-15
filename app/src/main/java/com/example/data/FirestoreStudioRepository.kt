package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.CaptionSegment
import com.example.model.ExportRecord
import com.example.model.VideoProject
import com.example.model.VoiceCommandLog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreStudioRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Backup.")
    }

    fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeVoiceLogs(userId: String): Flow<List<VoiceCommandLog>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/voiceCommands"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("voiceCommands")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VoiceCommandLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeExports(userId: String): Flow<List<ExportRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/exports"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("exports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExportRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeCaptions(userId: String, projectId: String): Flow<List<CaptionSegment>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        require(projectId.isNotBlank()) { "Project ID must not be blank" }
        val path = "users/$uid/projects/$projectId/captions"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("projects")
                .document(projectId)
                .collection("captions")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CaptionSegment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun ensureCreatorProfile(displayName: String): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val cleanName = displayName.trim().ifBlank { "NVN Creator" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "preferredLanguage" to "HINGLISH",
                    "defaultVoice" to "NVN Hindi Male",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveNewProject(project: VideoProject): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path

            val safeAspect = if (project.aspectRatio in listOf("9:16", "16:9", "1:1")) project.aspectRatio else "9:16"
            val safeStatus = if (project.status in listOf("DRAFT", "READY", "EXPORTED")) project.status else "DRAFT"
            val safeRes = if (project.resolution in listOf("720p", "1080p", "4K")) project.resolution else "1080p"
            val safeFps = if (project.fps in listOf(24L, 30L, 60L)) project.fps else 30L
            val safeBitrate = if (project.audioBitrateKbps in listOf(128L, 192L, 320L)) project.audioBitrateKbps else 192L
            val safeScenes = project.sceneLines.take(12).map { it.take(600) }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to project.title.trim().ifBlank { "Untitled Project" }.take(120),
                "toolType" to project.toolType.trim().ifBlank { "TEXT_TO_VIDEO" }.take(40),
                "prompt" to project.prompt.take(2000),
                "script" to project.script.take(8000),
                "aspectRatio" to safeAspect,
                "durationSeconds" to project.durationSeconds.coerceIn(1L, 3600L),
                "visualStyle" to project.visualStyle.ifBlank { "Cinematic Neon" }.take(60),
                "voiceProfile" to project.voiceProfile.ifBlank { "NVN Hindi Male" }.take(60),
                "subtitleLanguage" to project.subtitleLanguage.ifBlank { "Hindi" }.take(30),
                "musicMood" to project.musicMood.ifBlank { "Epic Ambient" }.take(60),
                "colorGrade" to project.colorGrade.ifBlank { "Purple Noir" }.take(40),
                "playbackSpeed" to project.playbackSpeed.coerceIn(0.25, 4.0),
                "resolution" to safeRes,
                "fps" to safeFps,
                "audioBitrateKbps" to safeBitrate,
                "status" to safeStatus,
                "providerMode" to project.providerMode.ifBlank { "ON_DEVICE_MEDIACODEC" }.take(60),
                "sceneLines" to safeScenes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (project.localOutputPath.isNotBlank()) {
                payload["localOutputPath"] = project.localOutputPath.take(500)
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectEdits(projectId: String, project: VideoProject): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            val safeAspect = if (project.aspectRatio in listOf("9:16", "16:9", "1:1")) project.aspectRatio else "9:16"
            val safeRes = if (project.resolution in listOf("720p", "1080p", "4K")) project.resolution else "1080p"
            val safeFps = if (project.fps in listOf(24L, 30L, 60L)) project.fps else 30L
            val safeBitrate = if (project.audioBitrateKbps in listOf(128L, 192L, 320L)) project.audioBitrateKbps else 192L
            val payload = mapOf(
                "title" to project.title.trim().ifBlank { "Untitled Project" }.take(120),
                "prompt" to project.prompt.take(2000),
                "script" to project.script.take(8000),
                "aspectRatio" to safeAspect,
                "durationSeconds" to project.durationSeconds.coerceIn(1L, 3600L),
                "visualStyle" to project.visualStyle.ifBlank { "Cinematic Neon" }.take(60),
                "voiceProfile" to project.voiceProfile.ifBlank { "NVN Hindi Male" }.take(60),
                "subtitleLanguage" to project.subtitleLanguage.ifBlank { "Hindi" }.take(30),
                "musicMood" to project.musicMood.ifBlank { "Epic Ambient" }.take(60),
                "colorGrade" to project.colorGrade.ifBlank { "Purple Noir" }.take(40),
                "playbackSpeed" to project.playbackSpeed.coerceIn(0.25, 4.0),
                "resolution" to safeRes,
                "fps" to safeFps,
                "audioBitrateKbps" to safeBitrate,
                "sceneLines" to project.sceneLines.take(12).map { it.take(600) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameProject(projectId: String, newTitle: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val clean = newTitle.trim().ifBlank { "Untitled Project" }.take(120)
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to clean,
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

    suspend fun duplicateProject(source: VideoProject): Result<String> {
        val copy = source.copy(
            id = "",
            title = "${source.title.take(110)} (Copy)",
            status = "DRAFT"
        )
        return saveNewProject(copy)
    }

    suspend fun markProjectRendered(
        projectId: String,
        status: String,
        providerMode: String,
        localOutputPath: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            val safeStatus = if (status in listOf("DRAFT", "READY", "EXPORTED")) status else "READY"
            docRef.update(
                mapOf(
                    "status" to safeStatus,
                    "providerMode" to providerMode.ifBlank { "ON_DEVICE_MEDIACODEC" }.take(60),
                    "localOutputPath" to localOutputPath.take(500),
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

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val projRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = projRef.path
            val existingCaptions = projRef.collection("captions").get().await()
            if (!existingCaptions.isEmpty) {
                val batch = db.batch()
                existingCaptions.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            projRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCaptionsBatch(projectId: String, captions: List<CaptionSegment>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/captions"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val colRef = db.collection("users").document(uid).collection("projects").document(projectId).collection("captions")
            docPath = colRef.path
            val existing = colRef.get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            captions.take(250).forEachIndexed { idx, seg ->
                val docId = "cap_${idx.toString().padStart(4, '0')}"
                val start = seg.startMs.coerceAtLeast(0L)
                val end = seg.endMs.coerceAtLeast(start)
                batch.set(
                    colRef.document(docId),
                    mapOf(
                        "userId" to uid,
                        "orderIndex" to idx.toLong(),
                        "startMs" to start,
                        "endMs" to end,
                        "sourceLanguage" to seg.sourceLanguage.ifBlank { "Chinese" }.take(30),
                        "targetLanguage" to seg.targetLanguage.ifBlank { "Hindi" }.take(30),
                        "originalText" to seg.originalText.take(1000),
                        "translatedText" to seg.translatedText.take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logExportRecord(record: ExportRecord): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/exports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("exports").document()
            docPath = docRef.path
            val safeRes = if (record.resolution in listOf("720p", "1080p", "4K")) record.resolution else "1080p"
            val safeFps = if (record.fps in listOf(24L, 30L, 60L)) record.fps else 30L
            val safeBitrate = if (record.audioBitrateKbps in listOf(128L, 192L, 320L)) record.audioBitrateKbps else 192L
            val safeAspect = if (record.aspectRatio in listOf("9:16", "16:9", "1:1")) record.aspectRatio else "9:16"
            val safeStatus = if (record.status in listOf("EXPORTED", "SHARED")) record.status else "EXPORTED"
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to record.projectId.take(128),
                    "projectTitle" to record.projectTitle.ifBlank { "NVN Motion Export" }.take(120),
                    "resolution" to safeRes,
                    "fps" to safeFps,
                    "audioBitrateKbps" to safeBitrate,
                    "aspectRatio" to safeAspect,
                    "fileName" to record.fileName.ifBlank { "voxora_export.mp4" }.take(200),
                    "localPath" to record.localPath.take(500),
                    "status" to safeStatus,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logVoiceCommand(
        transcript: String,
        language: String,
        intentAction: String,
        assistantReply: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceCommands"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("voiceCommands").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "transcript" to transcript.trim().ifBlank { "(voice)" }.take(1000),
                    "language" to language.ifBlank { "HINGLISH" }.take(20),
                    "intentAction" to intentAction.ifBlank { "GENERAL_REPLY" }.take(60),
                    "assistantReply" to assistantReply.trim().ifBlank { "Done" }.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllVoiceLogs(): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voiceCommands"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("voiceCommands")
            docPath = colRef.path
            val snapshot = colRef.get().await()
            if (snapshot.isEmpty) return Result.success(0)
            val batch = db.batch()
            snapshot.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(snapshot.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
