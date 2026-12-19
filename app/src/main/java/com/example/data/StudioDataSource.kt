package com.example.data

import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.ModelConfig
import com.example.model.OutputMode
import com.example.model.PromptCategory
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import kotlinx.coroutines.flow.Flow

interface StudioDataSource {
    fun observePrompts(userId: String): Flow<List<PromptTemplate>>

    suspend fun createPrompt(
        userId: String,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean = false
    ): Result<String>

    suspend fun updatePrompt(
        userId: String,
        promptId: String,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean
    ): Result<Unit>

    suspend fun togglePromptPin(userId: String, promptId: String, pinned: Boolean): Result<Unit>

    suspend fun incrementPromptUsage(userId: String, promptId: String): Result<Unit>

    suspend fun deletePrompt(userId: String, promptId: String): Result<Unit>

    suspend fun importStarterPrompts(userId: String, existingTitles: Set<String>): Result<Int>

    fun observeSessions(userId: String): Flow<List<ChatSession>>

    suspend fun createSession(
        userId: String,
        title: String,
        config: ModelConfig
    ): Result<String>

    suspend fun updateSessionConfig(
        userId: String,
        sessionId: String,
        config: ModelConfig
    ): Result<Unit>

    suspend fun updateSessionTitleAndPin(
        userId: String,
        sessionId: String,
        title: String,
        pinned: Boolean
    ): Result<Unit>

    suspend fun bumpSessionAfterMessage(
        userId: String,
        sessionId: String,
        incrementBy: Long,
        newTitle: String? = null
    ): Result<Unit>

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit>

    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>>

    suspend fun addMessage(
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
    ): Result<String>

    suspend fun deleteMessage(userId: String, sessionId: String, messageId: String): Result<Unit>
}
