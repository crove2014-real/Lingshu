package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.ModelConfig
import com.example.model.OutputMode
import com.example.model.PromptCategory
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import com.example.model.StarterPromptCatalog
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : StudioDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("请先使用 Google 账号登录")
        check(uid == expectedUserId) { "登录账号已变更，拒绝跨账号数据访问" }
        return uid
    }

    private fun promptsCollection(uid: String) =
        db.collection("users").document(uid).collection("prompts")

    private fun sessionsCollection(uid: String) =
        db.collection("users").document(uid).collection("sessions")

    private fun messagesCollection(uid: String, sessionId: String) =
        sessionsCollection(uid).document(sessionId).collection("messages")

    // --- PROMPTS ---

    override fun observePrompts(userId: String): Flow<List<PromptTemplate>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/prompts"
        emitAll(
            promptsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PromptTemplate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<PromptTemplate> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    override suspend fun createPrompt(
        userId: String,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean
    ): Result<String> {
        var docPath = "users/$userId/prompts"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(16000)
            val cleanDesc = description.trim().take(300)
            require(cleanTitle.isNotEmpty()) { "提示词标题不能为空" }
            require(cleanContent.isNotEmpty()) { "提示词内容不能为空" }
            val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(8)

            val docRef = promptsCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to cleanContent,
                "description" to cleanDesc,
                "category" to category.wireName,
                "roleType" to roleType.wireName,
                "tags" to cleanTags,
                "pinned" to pinned,
                "usageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updatePrompt(
        userId: String,
        promptId: String,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId(userId)
            require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(16000)
            val cleanDesc = description.trim().take(300)
            require(cleanTitle.isNotEmpty()) { "提示词标题不能为空" }
            require(cleanContent.isNotEmpty()) { "提示词内容不能为空" }
            val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(8)

            promptsCollection(uid).document(promptId).update(
                mapOf(
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "description" to cleanDesc,
                    "category" to category.wireName,
                    "roleType" to roleType.wireName,
                    "tags" to cleanTags,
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

    override suspend fun togglePromptPin(userId: String, promptId: String, pinned: Boolean): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId(userId)
            require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
            promptsCollection(uid).document(promptId).update(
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

    override suspend fun incrementPromptUsage(userId: String, promptId: String): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId(userId)
            require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
            promptsCollection(uid).document(promptId).update(
                mapOf(
                    "usageCount" to FieldValue.increment(1L),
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

    override suspend fun deletePrompt(userId: String, promptId: String): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId(userId)
            require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
            promptsCollection(uid).document(promptId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun importStarterPrompts(userId: String, existingTitles: Set<String>): Result<Int> {
        return try {
            val uid = requireUserId(userId)
            val toInsert = StarterPromptCatalog.templates.filter { it.title !in existingTitles }
            if (toInsert.isEmpty()) return Result.success(0)

            val batch = db.batch()
            toInsert.forEach { seed ->
                val docRef = promptsCollection(uid).document()
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "title" to seed.title,
                        "content" to seed.content,
                        "description" to seed.description,
                        "category" to seed.category.wireName,
                        "roleType" to seed.roleType.wireName,
                        "tags" to seed.tags,
                        "pinned" to seed.pinned,
                        "usageCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(toInsert.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/prompts")
            Result.failure(e)
        }
    }

    // --- SESSIONS ---

    override fun observeSessions(userId: String): Flow<List<ChatSession>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/sessions"
        emitAll(
            sessionsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ChatSession> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    override suspend fun createSession(
        userId: String,
        title: String,
        config: ModelConfig
    ): Result<String> {
        var docPath = "users/$userId/sessions"
        return try {
            val uid = requireUserId(userId)
            val safeThinking = if (config.thinkingLevel in config.model.supportedThinkingLevels) {
                config.thinkingLevel
            } else {
                config.model.defaultThinkingLevel
            }
            val cleanTitle = title.trim().ifEmpty { "新模型会话" }.take(120)
            val docRef = sessionsCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "modelId" to config.model.modelId,
                "thinkingLevel" to safeThinking.wireName,
                "systemPrompt" to config.systemPrompt.trim().take(16000),
                "systemPromptTitle" to config.systemPromptTitle.trim().take(120),
                "temperature" to config.temperature.toDouble().coerceIn(0.0, 2.0),
                "topP" to config.topP.toDouble().coerceIn(0.05, 1.0),
                "maxOutputTokens" to config.maxOutputTokens.toLong().coerceIn(256L, 8192L),
                "outputMode" to config.outputMode.wireName,
                "messageCount" to 0L,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateSessionConfig(
        userId: String,
        sessionId: String,
        config: ModelConfig
    ): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
            val safeThinking = if (config.thinkingLevel in config.model.supportedThinkingLevels) {
                config.thinkingLevel
            } else {
                config.model.defaultThinkingLevel
            }
            sessionsCollection(uid).document(sessionId).update(
                mapOf(
                    "modelId" to config.model.modelId,
                    "thinkingLevel" to safeThinking.wireName,
                    "systemPrompt" to config.systemPrompt.trim().take(16000),
                    "systemPromptTitle" to config.systemPromptTitle.trim().take(120),
                    "temperature" to config.temperature.toDouble().coerceIn(0.0, 2.0),
                    "topP" to config.topP.toDouble().coerceIn(0.05, 1.0),
                    "maxOutputTokens" to config.maxOutputTokens.toLong().coerceIn(256L, 8192L),
                    "outputMode" to config.outputMode.wireName,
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

    override suspend fun updateSessionTitleAndPin(
        userId: String,
        sessionId: String,
        title: String,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "会话标题不能为空" }
            sessionsCollection(uid).document(sessionId).update(
                mapOf(
                    "title" to cleanTitle,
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

    override suspend fun bumpSessionAfterMessage(
        userId: String,
        sessionId: String,
        incrementBy: Long,
        newTitle: String?
    ): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
            val payload = mutableMapOf<String, Any>(
                "messageCount" to FieldValue.increment(incrementBy),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!newTitle.isNullOrBlank()) {
                payload["title"] = newTitle.trim().take(120)
            }
            sessionsCollection(uid).document(sessionId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
            val msgSnapshots = messagesCollection(uid, sessionId).get().await()
            msgSnapshots.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            sessionsCollection(uid).document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- MESSAGES ---

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        if (sessionId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/sessions/$sessionId/messages"
        emitAll(
            messagesCollection(uid, sessionId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    override suspend fun addMessage(
        userId: String,
        sessionId: String,
        role: String,
        text: String,
        modelId: String,
        thinkingLevel: String,
        hasAttachment: Boolean,
        ttftMs: Long,
        totalMs: Long,
        outputMode: OutputMode
    ): Result<String> {
        var docPath = "users/$userId/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
            val cleanText = text.trim().take(40000)
            require(cleanText.isNotEmpty()) { "消息内容不能为空" }
            val docRef = messagesCollection(uid, sessionId).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to role,
                "text" to cleanText,
                "modelId" to modelId.take(64),
                "thinkingLevel" to thinkingLevel.take(32),
                "hasAttachment" to hasAttachment,
                "ttftMs" to ttftMs.coerceIn(0L, 600_000L),
                "totalMs" to totalMs.coerceIn(0L, 600_000L),
                "outputMode" to outputMode.wireName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteMessage(userId: String, sessionId: String, messageId: String): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId/messages/$messageId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank() && messageId.isNotBlank()) { "消息 ID 不能为空" }
            messagesCollection(uid, sessionId).document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }
}
