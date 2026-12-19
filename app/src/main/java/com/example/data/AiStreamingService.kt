package com.example.data

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.model.ApiEndpointConfig
import com.example.model.ApiProviderType
import com.example.model.ChatMessage
import com.example.model.ModelConfig
import com.example.model.ModelOption
import com.example.model.OutputMode
import com.example.model.StructuredAnalysisResult
import com.example.model.ThinkingLevelOption
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStreamingService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val CUSTOM_TIMEOUT_MS = 90_000L

private const val PROMPT_OPTIMIZER_SYSTEM =
    "你是世界顶级的 Prompt 提示词工程师。请把用户提供的原始提示词优化为结构更清晰、约束更明确、激发模型潜能更强的高质量提示词。" +
        "如果原文包含 {{变量名}} 占位符，请完整保留它们，也可在合适位置补充有意义的 {{变量名}}。" +
        "直接输出优化后的提示词正文，不要添加开场白或多余解释。"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class StreamMetrics(
    val text: String,
    val modelId: String,
    val thinkingLevel: String,
    val ttftMs: Long,
    val totalMs: Long,
    val usedFallback: Boolean
)

class AiStreamingService(
    private val customApiClient: CustomApiClient = CustomApiClient()
) {

    private val structuredAnalysisSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Concise Chinese title summarizing the response"),
                "summary" to Schema.string(description = "Clear executive summary paragraph in Chinese"),
                "keyPoints" to Schema.array(
                    items = Schema.string(),
                    description = "3 to 6 structured key insights"
                ),
                "actionItems" to Schema.array(
                    items = Schema.string(),
                    description = "Concrete next steps or recommendations"
                ),
                "confidence" to Schema.enumeration(
                    values = listOf("高", "中", "低"),
                    description = "Confidence level"
                ),
                "tags" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 5 concise topic tags"
                )
            ),
            optionalProperties = listOf("actionItems", "tags")
        )
    }

    private fun ensureFirebaseReady() {
        val ready = runCatching { FirebaseApp.getInstance() }.isSuccess
        if (!ready) {
            throw IllegalStateException(
                "当前安装包未包含 Firebase 配置。请点击右上角「接口配置」切换为 OpenAI 兼容接口或填写自己的 Gemini API Key。"
            )
        }
    }

    private fun buildOptimizerModel(): GenerativeModel {
        ensureFirebaseReady()
        return Firebase.ai.generativeModel(
            modelName = ModelOption.GEMINI_3_5_FLASH_LITE.modelId,
            generationConfig = generationConfig {
                temperature = 0.6f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(PROMPT_OPTIMIZER_SYSTEM)
            }
        )
    }

    private fun buildModel(
        modelOption: ModelOption,
        thinkingOption: ThinkingLevelOption,
        config: ModelConfig
    ): GenerativeModel {
        ensureFirebaseReady()
        val safeThinking = if (thinkingOption in modelOption.supportedThinkingLevels) {
            thinkingOption
        } else {
            modelOption.defaultThinkingLevel
        }

        val isStructured = config.outputMode == OutputMode.STRUCTURED_JSON
        val tokenBudget = if (isStructured) {
            maxOf(config.maxOutputTokens, 4096).coerceAtMost(8192)
        } else {
            config.maxOutputTokens.coerceIn(256, 8192)
        }

        val genConfig = generationConfig {
            temperature = config.temperature.coerceIn(0.0f, 2.0f)
            topP = config.topP.coerceIn(0.05f, 1.0f)
            maxOutputTokens = tokenBudget
            thinkingConfig = thinkingConfig {
                thinkingLevel = safeThinking.sdkLevel
            }
            if (isStructured) {
                responseMimeType = "application/json"
                responseSchema = structuredAnalysisSchema
            }
        }

        val sysPrompt = config.systemPrompt.trim()
        return if (sysPrompt.isNotEmpty()) {
            Firebase.ai.generativeModel(
                modelName = modelOption.modelId,
                generationConfig = genConfig,
                systemInstruction = content { text(sysPrompt) }
            )
        } else {
            Firebase.ai.generativeModel(
                modelName = modelOption.modelId,
                generationConfig = genConfig
            )
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun testEndpointConnection(endpoint: ApiEndpointConfig): Result<String> {
        return customApiClient.testConnection(endpoint)
    }

    suspend fun invokeChatTurn(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        config: ModelConfig,
        endpoint: ApiEndpointConfig,
        onStreamStart: (modelId: String, isFallback: Boolean) -> Unit,
        onChunk: (accumulatedText: String, ttftMs: Long, elapsedMs: Long) -> Unit
    ): StreamMetrics {
        when (endpoint.provider) {
            ApiProviderType.OPENAI_COMPATIBLE -> {
                return withTimeout(CUSTOM_TIMEOUT_MS) {
                    customApiClient.invokeOpenAiCompatible(
                        endpoint = endpoint,
                        historyMessages = historyMessages,
                        userPrompt = userPrompt,
                        attachedImage = attachedImage,
                        config = config,
                        onStreamStart = onStreamStart,
                        onChunk = onChunk
                    )
                }
            }

            ApiProviderType.GEMINI_API_KEY -> {
                return withTimeout(CUSTOM_TIMEOUT_MS) {
                    customApiClient.invokeGeminiDirect(
                        endpoint = endpoint,
                        historyMessages = historyMessages,
                        userPrompt = userPrompt,
                        attachedImage = attachedImage,
                        config = config,
                        onStreamStart = onStreamStart,
                        onChunk = onChunk
                    )
                }
            }

            ApiProviderType.FIREBASE_AI -> {
                ensureFirebaseReady()
            }
        }

        val primaryOption = config.model
        val primaryThinking = if (config.thinkingLevel in primaryOption.supportedThinkingLevels) {
            config.thinkingLevel
        } else {
            primaryOption.defaultThinkingLevel
        }
        val primaryModel = buildModel(primaryOption, primaryThinking, config)

        val fallbackOption = ModelOption.GEMINI_3_5_FLASH_LITE
        val fallbackThinking = ThinkingLevelOption.MINIMAL
        val shouldUseFallbackOnTransient = primaryOption != fallbackOption

        val historyContent: List<Content> = historyMessages
            .takeLast(20)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val roleName = if (msg.isFromUser) "user" else "model"
                content(roleName) { text(msg.text) }
            }

        val outgoingContent: Content = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt)
        }

        suspend fun runAttempt(
            model: GenerativeModel,
            modelOption: ModelOption,
            thinking: ThinkingLevelOption,
            isFallback: Boolean
        ): StreamMetrics {
            onStreamStart(modelOption.modelId, isFallback)
            val startTime = SystemClock.elapsedRealtime()
            var ttftMs = 0L
            val accumulated = StringBuilder()

            if (config.streamingEnabled) {
                val flow = if (historyContent.isEmpty()) {
                    model.generateContentStream(outgoingContent)
                } else {
                    val chat = model.startChat(history = historyContent)
                    chat.sendMessageStream(outgoingContent)
                }

                flow.collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (ttftMs == 0L) {
                            ttftMs = (now - startTime).coerceAtLeast(1L)
                        }
                        accumulated.append(delta)
                        onChunk(accumulated.toString(), ttftMs, (now - startTime).coerceAtLeast(1L))
                    }
                }
            } else {
                val response = if (historyContent.isEmpty()) {
                    model.generateContent(outgoingContent)
                } else {
                    val chat = model.startChat(history = historyContent)
                    chat.sendMessage(outgoingContent)
                }
                val text = response.text.orEmpty()
                val now = SystemClock.elapsedRealtime()
                if (text.isNotEmpty()) {
                    ttftMs = (now - startTime).coerceAtLeast(1L)
                    accumulated.append(text)
                    onChunk(text, ttftMs, ttftMs)
                }
            }

            val totalMs = (SystemClock.elapsedRealtime() - startTime).coerceAtLeast(1L)
            return StreamMetrics(
                text = accumulated.toString(),
                modelId = modelOption.modelId,
                thinkingLevel = thinking.wireName,
                ttftMs = if (ttftMs > 0L) ttftMs else totalMs,
                totalMs = totalMs,
                usedFallback = isFallback
            )
        }

        if (!shouldUseFallbackOnTransient) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                runAttempt(primaryModel, primaryOption, primaryThinking, isFallback = false)
            }
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                runAttempt(primaryModel, primaryOption, primaryThinking, isFallback = false)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model (${primaryOption.modelId}) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model (${primaryOption.modelId}) hit transient error; falling back", e)
        }

        val fallbackModel = buildModel(fallbackOption, fallbackThinking, config)
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            runAttempt(fallbackModel, fallbackOption, fallbackThinking, isFallback = true)
        }
    }

    suspend fun optimizePromptStream(
        rawPrompt: String,
        roleLabel: String,
        endpoint: ApiEndpointConfig,
        onChunk: (String) -> Unit
    ): String {
        val requestText = "提示词类型：$roleLabel\n原始提示词：\n$rawPrompt"
        val optConfig = ModelConfig(
            temperature = 0.6f,
            maxOutputTokens = 2048,
            systemPrompt = PROMPT_OPTIMIZER_SYSTEM,
            streamingEnabled = true
        )
        return when (endpoint.provider) {
            ApiProviderType.OPENAI_COMPATIBLE -> withTimeout(CUSTOM_TIMEOUT_MS) {
                customApiClient.invokeOpenAiCompatible(
                    endpoint = endpoint,
                    historyMessages = emptyList(),
                    userPrompt = requestText,
                    attachedImage = null,
                    config = optConfig,
                    onStreamStart = { _, _ -> },
                    onChunk = { accumulated, _, _ -> onChunk(accumulated) }
                ).text.trim()
            }

            ApiProviderType.GEMINI_API_KEY -> withTimeout(CUSTOM_TIMEOUT_MS) {
                customApiClient.invokeGeminiDirect(
                    endpoint = endpoint,
                    historyMessages = emptyList(),
                    userPrompt = requestText,
                    attachedImage = null,
                    config = optConfig,
                    onStreamStart = { _, _ -> },
                    onChunk = { accumulated, _, _ -> onChunk(accumulated) }
                ).text.trim()
            }

            ApiProviderType.FIREBASE_AI -> withTimeout(FALLBACK_TIMEOUT_MS) {
                val model = buildOptimizerModel()
                val buffer = StringBuilder()
                model.generateContentStream(requestText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onChunk(buffer.toString())
                    }
                }
                buffer.toString().trim()
            }
        }
    }

    companion object {
        fun parseStructuredResult(rawJson: String): StructuredAnalysisResult? {
            return try {
                val json = JSONObject(rawJson)
                val title = json.optString("title", "").ifBlank { "结构化解析结果" }
                val summary = json.optString("summary", "")
                val keyPointsArr = json.optJSONArray("keyPoints")
                val keyPoints = buildList {
                    if (keyPointsArr != null) {
                        for (i in 0 until keyPointsArr.length()) {
                            keyPointsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val actionArr = json.optJSONArray("actionItems")
                val actionItems = buildList {
                    if (actionArr != null) {
                        for (i in 0 until actionArr.length()) {
                            actionArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val tagsArr = json.optJSONArray("tags")
                val tags = buildList {
                    if (tagsArr != null) {
                        for (i in 0 until tagsArr.length()) {
                            tagsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                val confidence = json.optString("confidence", "高")
                if (summary.isBlank() && keyPoints.isEmpty()) return null
                StructuredAnalysisResult(
                    title = title,
                    summary = summary,
                    keyPoints = keyPoints,
                    actionItems = actionItems,
                    confidence = confidence,
                    tags = tags
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
