package com.example.data.local

import android.util.Log
import com.example.data.StudioDataSource
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.ModelConfig
import com.example.model.OutputMode
import com.example.model.PromptCategory
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import com.example.model.StarterPromptCatalog
import com.google.firebase.Timestamp
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private const val TAG = "LocalStudioRepository"
private const val TAG_DELIMITER = "\u001F"

class LocalStudioRepository(
    private val dao: LocalStudioDao
) : StudioDataSource {

    override fun observePrompts(userId: String): Flow<List<PromptTemplate>> =
        dao.observePrompts().map { list ->
            list.map { entity -> entity.toDomain(userId) }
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
    ): Result<String> = runCatchingRoom("createPrompt") {
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(16000)
        val cleanDesc = description.trim().take(300)
        require(cleanTitle.isNotEmpty()) { "提示词标题不能为空" }
        require(cleanContent.isNotEmpty()) { "提示词内容不能为空" }
        val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(8)

        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.insertPrompt(
            LocalPromptEntity(
                id = id,
                title = cleanTitle,
                content = cleanContent,
                description = cleanDesc,
                category = category.wireName,
                roleType = roleType.wireName,
                tagsSerialized = serializeTags(cleanTags),
                pinned = pinned,
                usageCount = 0L,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        id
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
    ): Result<Unit> = runCatchingRoom("updatePrompt") {
        require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
        val cleanTitle = title.trim().take(120)
        val cleanContent = content.trim().take(16000)
        val cleanDesc = description.trim().take(300)
        require(cleanTitle.isNotEmpty()) { "提示词标题不能为空" }
        require(cleanContent.isNotEmpty()) { "提示词内容不能为空" }
        val cleanTags = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct().take(8)

        dao.updatePrompt(
            promptId = promptId,
            title = cleanTitle,
            content = cleanContent,
            description = cleanDesc,
            category = category.wireName,
            roleType = roleType.wireName,
            tagsSerialized = serializeTags(cleanTags),
            pinned = pinned,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    override suspend fun togglePromptPin(
        userId: String,
        promptId: String,
        pinned: Boolean
    ): Result<Unit> = runCatchingRoom("togglePromptPin") {
        require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
        dao.updatePromptPin(promptId, pinned, System.currentTimeMillis())
    }

    override suspend fun incrementPromptUsage(
        userId: String,
        promptId: String
    ): Result<Unit> = runCatchingRoom("incrementPromptUsage") {
        require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
        dao.incrementPromptUsage(promptId, System.currentTimeMillis())
    }

    override suspend fun deletePrompt(
        userId: String,
        promptId: String
    ): Result<Unit> = runCatchingRoom("deletePrompt") {
        require(promptId.isNotBlank()) { "提示词 ID 不能为空" }
        dao.deletePrompt(promptId)
    }

    override suspend fun importStarterPrompts(
        userId: String,
        existingTitles: Set<String>
    ): Result<Int> = runCatchingRoom("importStarterPrompts") {
        val toInsert = StarterPromptCatalog.templates.filter { it.title !in existingTitles }
        if (toInsert.isEmpty()) return@runCatchingRoom 0
        val now = System.currentTimeMillis()
        val entities = toInsert.mapIndexed { idx, seed ->
            LocalPromptEntity(
                id = UUID.randomUUID().toString(),
                title = seed.title,
                content = seed.content,
                description = seed.description,
                category = seed.category.wireName,
                roleType = seed.roleType.wireName,
                tagsSerialized = serializeTags(seed.tags),
                pinned = seed.pinned,
                usageCount = 0L,
                createdAtMs = now + idx,
                updatedAtMs = now + idx
            )
        }
        dao.insertPrompts(entities)
        entities.size
    }

    override fun observeSessions(userId: String): Flow<List<ChatSession>> =
        dao.observeSessions().map { list ->
            list.map { entity -> entity.toDomain(userId) }
        }

    override suspend fun createSession(
        userId: String,
        title: String,
        config: ModelConfig
    ): Result<String> = runCatchingRoom("createSession") {
        val safeThinking = if (config.thinkingLevel in config.model.supportedThinkingLevels) {
            config.thinkingLevel
        } else {
            config.model.defaultThinkingLevel
        }
        val cleanTitle = title.trim().ifEmpty { "新模型会话" }.take(120)
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        dao.insertSession(
            LocalSessionEntity(
                id = id,
                title = cleanTitle,
                modelId = config.model.modelId,
                thinkingLevel = safeThinking.wireName,
                systemPrompt = config.systemPrompt.trim().take(16000),
                systemPromptTitle = config.systemPromptTitle.trim().take(120),
                temperature = config.temperature.toDouble().coerceIn(0.0, 2.0),
                topP = config.topP.toDouble().coerceIn(0.05, 1.0),
                maxOutputTokens = config.maxOutputTokens.toLong().coerceIn(256L, 8192L),
                outputMode = config.outputMode.wireName,
                messageCount = 0L,
                pinned = false,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        id
    }

    override suspend fun updateSessionConfig(
        userId: String,
        sessionId: String,
        config: ModelConfig
    ): Result<Unit> = runCatchingRoom("updateSessionConfig") {
        require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
        val safeThinking = if (config.thinkingLevel in config.model.supportedThinkingLevels) {
            config.thinkingLevel
        } else {
            config.model.defaultThinkingLevel
        }
        dao.updateSessionConfig(
            sessionId = sessionId,
            modelId = config.model.modelId,
            thinkingLevel = safeThinking.wireName,
            systemPrompt = config.systemPrompt.trim().take(16000),
            systemPromptTitle = config.systemPromptTitle.trim().take(120),
            temperature = config.temperature.toDouble().coerceIn(0.0, 2.0),
            topP = config.topP.toDouble().coerceIn(0.05, 1.0),
            maxOutputTokens = config.maxOutputTokens.toLong().coerceIn(256L, 8192L),
            outputMode = config.outputMode.wireName,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    override suspend fun updateSessionTitleAndPin(
        userId: String,
        sessionId: String,
        title: String,
        pinned: Boolean
    ): Result<Unit> = runCatchingRoom("updateSessionTitleAndPin") {
        require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
        val cleanTitle = title.trim().take(120)
        require(cleanTitle.isNotEmpty()) { "会话标题不能为空" }
        dao.updateSessionTitleAndPin(sessionId, cleanTitle, pinned, System.currentTimeMillis())
    }

    override suspend fun bumpSessionAfterMessage(
        userId: String,
        sessionId: String,
        incrementBy: Long,
        newTitle: String?
    ): Result<Unit> = runCatchingRoom("bumpSessionAfterMessage") {
        require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
        val now = System.currentTimeMillis()
        if (!newTitle.isNullOrBlank()) {
            dao.bumpSessionCountAndTitle(sessionId, newTitle.trim().take(120), incrementBy, now)
        } else {
            dao.bumpSessionCount(sessionId, incrementBy, now)
        }
    }

    override suspend fun deleteSession(
        userId: String,
        sessionId: String
    ): Result<Unit> = runCatchingRoom("deleteSession") {
        require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
        dao.deleteSession(sessionId)
    }

    override fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> {
        if (sessionId.isBlank()) return flowOf(emptyList())
        return dao.observeMessages(sessionId).map { list ->
            list.map { entity -> entity.toDomain(userId) }
        }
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
    ): Result<String> = runCatchingRoom("addMessage") {
        require(sessionId.isNotBlank()) { "会话 ID 不能为空" }
        val cleanText = text.trim().take(40000)
        require(cleanText.isNotEmpty()) { "消息内容不能为空" }
        val id = UUID.randomUUID().toString()
        dao.insertMessage(
            LocalMessageEntity(
                id = id,
                sessionId = sessionId,
                role = role,
                text = cleanText,
                modelId = modelId.take(64),
                thinkingLevel = thinkingLevel.take(32),
                hasAttachment = hasAttachment,
                ttftMs = ttftMs.coerceIn(0L, 600_000L),
                totalMs = totalMs.coerceIn(0L, 600_000L),
                outputMode = outputMode.wireName,
                createdAtMs = System.currentTimeMillis()
            )
        )
        id
    }

    override suspend fun deleteMessage(
        userId: String,
        sessionId: String,
        messageId: String
    ): Result<Unit> = runCatchingRoom("deleteMessage") {
        require(sessionId.isNotBlank() && messageId.isNotBlank()) { "消息 ID 不能为空" }
        dao.deleteMessage(sessionId, messageId)
    }

    private suspend inline fun <T> runCatchingRoom(op: String, block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Local Room operation failed: $op", e)
            Result.failure(e)
        }
    }

    private fun serializeTags(tags: List<String>): String =
        tags.joinToString(TAG_DELIMITER)

    private fun deserializeTags(raw: String): List<String> =
        if (raw.isBlank()) emptyList() else raw.split(TAG_DELIMITER).filter { it.isNotBlank() }

    private fun Long.toTimestamp(): Timestamp =
        Timestamp(this / 1000L, ((this % 1000L) * 1_000_000L).toInt())

    private fun LocalPromptEntity.toDomain(userId: String): PromptTemplate =
        PromptTemplate(
            id = id,
            userId = userId,
            title = title,
            content = content,
            description = description,
            category = category,
            roleType = roleType,
            tags = deserializeTags(tagsSerialized),
            pinned = pinned,
            usageCount = usageCount,
            createdAt = createdAtMs.toTimestamp(),
            updatedAt = updatedAtMs.toTimestamp()
        )

    private fun LocalSessionEntity.toDomain(userId: String): ChatSession =
        ChatSession(
            id = id,
            userId = userId,
            title = title,
            modelId = modelId,
            thinkingLevel = thinkingLevel,
            systemPrompt = systemPrompt,
            systemPromptTitle = systemPromptTitle,
            temperature = temperature,
            topP = topP,
            maxOutputTokens = maxOutputTokens,
            outputMode = outputMode,
            messageCount = messageCount,
            pinned = pinned,
            createdAt = createdAtMs.toTimestamp(),
            updatedAt = updatedAtMs.toTimestamp()
        )

    private fun LocalMessageEntity.toDomain(userId: String): ChatMessage =
        ChatMessage(
            id = id,
            userId = userId,
            sessionId = sessionId,
            role = role,
            text = text,
            modelId = modelId,
            thinkingLevel = thinkingLevel,
            hasAttachment = hasAttachment,
            ttftMs = ttftMs,
            totalMs = totalMs,
            outputMode = outputMode,
            createdAt = createdAtMs.toTimestamp()
        )
}
