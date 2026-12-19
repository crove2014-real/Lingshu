package com.example.data

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import com.example.model.ApiEndpointConfig
import com.example.model.ApiProviderType
import com.example.model.ChatMessage
import com.example.model.ModelConfig
import com.example.model.OutputMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private const val STRUCTURED_JSON_INSTRUCTION =
    "你必须严格输出一个合法的 JSON 对象（不要使用 Markdown 代码块包裹，不要输出额外解释），字段必须包含：" +
        "{\"title\": \"简短中文标题\", \"summary\": \"核心摘要\", \"keyPoints\": [\"要点1\", \"要点2\", \"要点3\"], " +
        "\"actionItems\": [\"行动建议1\"], \"confidence\": \"高|中|低\", \"tags\": [\"标签1\", \"标签2\"]}"

class CustomApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun invokeOpenAiCompatible(
        endpoint: ApiEndpointConfig,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        config: ModelConfig,
        onStreamStart: (modelId: String, isFallback: Boolean) -> Unit,
        onChunk: (accumulatedText: String, ttftMs: Long, elapsedMs: Long) -> Unit
    ): StreamMetrics = withContext(Dispatchers.IO) {
        val baseUrl = endpoint.openAiBaseUrl.trim()
        val apiKey = endpoint.openAiApiKey.trim()
        val modelId = endpoint.openAiModelId.trim()

        validateHttpUrl(baseUrl)
        require(modelId.isNotEmpty()) { "请在「接口配置」中填写模型 ID（例如 deepseek-chat 或 gpt-4o-mini）。" }
        if (apiKey.isEmpty() && !isLocalhostUrl(baseUrl)) {
            throw IllegalStateException("请在「接口配置」中填写 API Key 后再发起调用。")
        }

        val targetUrl = buildOpenAiCompletionsUrl(baseUrl)
        val messagesArray = JSONArray()

        val combinedSystemPrompt = buildString {
            val userSys = config.systemPrompt.trim()
            if (userSys.isNotEmpty()) append(userSys)
            if (config.outputMode == OutputMode.STRUCTURED_JSON) {
                if (isNotEmpty()) append("\n\n")
                append(STRUCTURED_JSON_INSTRUCTION)
            }
        }
        if (combinedSystemPrompt.isNotBlank()) {
            messagesArray.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", combinedSystemPrompt)
            )
        }

        historyMessages
            .takeLast(20)
            .filter { it.text.isNotBlank() }
            .forEach { msg ->
                messagesArray.put(
                    JSONObject()
                        .put("role", if (msg.isFromUser) "user" else "assistant")
                        .put("content", msg.text)
                )
            }

        if (attachedImage != null) {
            val base64Jpeg = encodeBitmapToBase64Jpeg(attachedImage)
            val contentParts = JSONArray()
                .put(JSONObject().put("type", "text").put("text", userPrompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$base64Jpeg")
                        )
                )
            messagesArray.put(
                JSONObject()
                    .put("role", "user")
                    .put("content", contentParts)
            )
        } else {
            messagesArray.put(
                JSONObject()
                    .put("role", "user")
                    .put("content", userPrompt)
            )
        }

        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", messagesArray)
            .put("temperature", config.temperature.coerceIn(0f, 2f).toDouble())
            .put("top_p", config.topP.coerceIn(0.05f, 1f).toDouble())
            .put("max_tokens", config.maxOutputTokens.coerceIn(256, 8192))
            .put("stream", config.streamingEnabled)

        if (config.outputMode == OutputMode.STRUCTURED_JSON) {
            payload.put("response_format", JSONObject().put("type", "json_object"))
        }

        val requestBuilder = Request.Builder()
            .url(targetUrl)
            .header("Content-Type", "application/json")
            .header("Accept", if (config.streamingEnabled) "text/event-stream" else "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))

        if (apiKey.isNotEmpty()) {
            requestBuilder.header("Authorization", "Bearer $apiKey")
        }

        executeCallCancellable(requestBuilder.build()) { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IOException(formatHttpError(response.code, errBody))
            }

            onStreamStart(modelId, false)
            val startTime = SystemClock.elapsedRealtime()
            var ttftMs = 0L
            val accumulated = StringBuilder()

            if (config.streamingEnabled) {
                val source = response.body?.source()
                    ?: throw IOException("接口返回空响应流")
                var openedReasoning = false

                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val rawLine = source.readUtf8Line() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty() || !line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break

                    val chunkJson = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    val choices = chunkJson.optJSONArray("choices") ?: continue
                    if (choices.length() == 0) continue
                    val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue

                    val reasoningDelta = delta.optString("reasoning_content", "")
                    val contentDelta = delta.optString("content", "")

                    val piece = buildString {
                        if (reasoningDelta.isNotEmpty()) {
                            if (!openedReasoning && accumulated.isEmpty()) {
                                append("> **思考过程**\n> ")
                                openedReasoning = true
                            }
                            append(reasoningDelta.replace("\n", "\n> "))
                        }
                        if (contentDelta.isNotEmpty()) {
                            if (openedReasoning) {
                                append("\n\n")
                                openedReasoning = false
                            }
                            append(contentDelta)
                        }
                    }

                    if (piece.isNotEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (ttftMs == 0L) {
                            ttftMs = (now - startTime).coerceAtLeast(1L)
                        }
                        accumulated.append(piece)
                        onChunk(accumulated.toString(), ttftMs, (now - startTime).coerceAtLeast(1L))
                    }
                }
            } else {
                val bodyText = response.body?.string().orEmpty()
                val json = JSONObject(bodyText)
                val choices = json.optJSONArray("choices")
                val messageObj = choices?.optJSONObject(0)?.optJSONObject("message")
                val text = messageObj?.optString("content", "").orEmpty()
                val now = SystemClock.elapsedRealtime()
                if (text.isNotEmpty()) {
                    ttftMs = (now - startTime).coerceAtLeast(1L)
                    accumulated.append(text)
                    onChunk(text, ttftMs, ttftMs)
                }
            }

            val totalMs = (SystemClock.elapsedRealtime() - startTime).coerceAtLeast(1L)
            StreamMetrics(
                text = accumulated.toString(),
                modelId = modelId,
                thinkingLevel = config.thinkingLevel.wireName,
                ttftMs = if (ttftMs > 0L) ttftMs else totalMs,
                totalMs = totalMs,
                usedFallback = false
            )
        }
    }

    suspend fun invokeGeminiDirect(
        endpoint: ApiEndpointConfig,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        config: ModelConfig,
        onStreamStart: (modelId: String, isFallback: Boolean) -> Unit,
        onChunk: (accumulatedText: String, ttftMs: Long, elapsedMs: Long) -> Unit
    ): StreamMetrics = withContext(Dispatchers.IO) {
        val baseUrl = endpoint.geminiBaseUrl.trim().ifBlank { "https://generativelanguage.googleapis.com" }
        val apiKey = endpoint.geminiApiKey.trim()
        val modelId = endpoint.geminiModelId.trim().ifBlank { "gemini-2.5-flash" }

        validateHttpUrl(baseUrl)
        require(apiKey.isNotEmpty()) { "请在「接口配置」中填写 Gemini API Key 后再发起调用。" }

        val cleanBase = baseUrl.trimEnd('/')
        val action = if (config.streamingEnabled) {
            "streamGenerateContent?alt=sse"
        } else {
            "generateContent"
        }
        val targetUrl = "$cleanBase/v1beta/models/$modelId:$action"

        val contentsArray = JSONArray()
        historyMessages
            .takeLast(20)
            .filter { it.text.isNotBlank() }
            .forEach { msg ->
                contentsArray.put(
                    JSONObject()
                        .put("role", if (msg.isFromUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }

        val currentParts = JSONArray()
        if (attachedImage != null) {
            val base64Jpeg = encodeBitmapToBase64Jpeg(attachedImage)
            currentParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64Jpeg)
                )
            )
        }
        currentParts.put(JSONObject().put("text", userPrompt))
        contentsArray.put(
            JSONObject()
                .put("role", "user")
                .put("parts", currentParts)
        )

        val generationConfig = JSONObject()
            .put("temperature", config.temperature.coerceIn(0f, 2f).toDouble())
            .put("topP", config.topP.coerceIn(0.05f, 1f).toDouble())
            .put("maxOutputTokens", config.maxOutputTokens.coerceIn(256, 8192))

        if (config.outputMode == OutputMode.STRUCTURED_JSON) {
            generationConfig.put("responseMimeType", "application/json")
        }

        val payload = JSONObject()
            .put("contents", contentsArray)
            .put("generationConfig", generationConfig)

        val combinedSystem = buildString {
            val sys = config.systemPrompt.trim()
            if (sys.isNotEmpty()) append(sys)
            if (config.outputMode == OutputMode.STRUCTURED_JSON) {
                if (isNotEmpty()) append("\n\n")
                append(STRUCTURED_JSON_INSTRUCTION)
            }
        }
        if (combinedSystem.isNotBlank()) {
            payload.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", combinedSystem)))
            )
        }

        val request = Request.Builder()
            .url(targetUrl)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeCallCancellable(request) { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IOException(formatHttpError(response.code, errBody))
            }

            onStreamStart(modelId, false)
            val startTime = SystemClock.elapsedRealtime()
            var ttftMs = 0L
            val accumulated = StringBuilder()

            if (config.streamingEnabled) {
                val source = response.body?.source()
                    ?: throw IOException("Gemini 接口返回空响应流")
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val rawLine = source.readUtf8Line() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty() || !line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") continue

                    val textDelta = extractGeminiResponseText(data)
                    if (textDelta.isNotEmpty()) {
                        val now = SystemClock.elapsedRealtime()
                        if (ttftMs == 0L) {
                            ttftMs = (now - startTime).coerceAtLeast(1L)
                        }
                        accumulated.append(textDelta)
                        onChunk(accumulated.toString(), ttftMs, (now - startTime).coerceAtLeast(1L))
                    }
                }
            } else {
                val bodyText = response.body?.string().orEmpty()
                val text = extractGeminiResponseText(bodyText)
                val now = SystemClock.elapsedRealtime()
                if (text.isNotEmpty()) {
                    ttftMs = (now - startTime).coerceAtLeast(1L)
                    accumulated.append(text)
                    onChunk(text, ttftMs, ttftMs)
                }
            }

            val totalMs = (SystemClock.elapsedRealtime() - startTime).coerceAtLeast(1L)
            StreamMetrics(
                text = accumulated.toString(),
                modelId = modelId,
                thinkingLevel = config.thinkingLevel.wireName,
                ttftMs = if (ttftMs > 0L) ttftMs else totalMs,
                totalMs = totalMs,
                usedFallback = false
            )
        }
    }

    suspend fun testConnection(endpoint: ApiEndpointConfig): Result<String> {
        return try {
            val testConfig = ModelConfig(
                temperature = 0.2f,
                maxOutputTokens = 256,
                streamingEnabled = false
            )
            val metrics = when (endpoint.provider) {
                ApiProviderType.OPENAI_COMPATIBLE -> invokeOpenAiCompatible(
                    endpoint = endpoint,
                    historyMessages = emptyList(),
                    userPrompt = "请仅回复：OK",
                    attachedImage = null,
                    config = testConfig,
                    onStreamStart = { _, _ -> },
                    onChunk = { _, _, _ -> }
                )

                ApiProviderType.GEMINI_API_KEY -> invokeGeminiDirect(
                    endpoint = endpoint,
                    historyMessages = emptyList(),
                    userPrompt = "请仅回复：OK",
                    attachedImage = null,
                    config = testConfig,
                    onStreamStart = { _, _ -> },
                    onChunk = { _, _, _ -> }
                )

                ApiProviderType.FIREBASE_AI -> {
                    return Result.failure(IllegalStateException("内置 Firebase 通道无需手动测试 Key"))
                }
            }
            Result.success("连接成功 · ${metrics.modelId} · 耗时 ${metrics.totalMs}ms")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun <T> executeCallCancellable(
        request: Request,
        block: suspend (okhttp3.Response) -> T
    ): T {
        val call: Call = client.newCall(request)
        val job = currentCoroutineContext()[kotlinx.coroutines.Job]
        val cancelHandle = job?.invokeOnCompletion { cause ->
            if (cause != null) {
                call.cancel()
            }
        }
        return try {
            call.execute().use { response ->
                block(response)
            }
        } catch (e: IOException) {
            if (call.isCanceled()) {
                throw CancellationException("请求已取消", e)
            }
            throw e
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun validateHttpUrl(url: String) {
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "接口地址格式无效，请以 https://（或本地调试 http://）开头。"
        }
    }

    private fun isLocalhostUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("http://127.0.0.1") ||
            lower.startsWith("http://localhost") ||
            lower.startsWith("http://10.0.2.2") ||
            lower.startsWith("http://192.168.")
    }

    private fun buildOpenAiCompletionsUrl(baseUrl: String): String {
        val trimmed = baseUrl.trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    private fun extractGeminiResponseText(rawJson: String): String {
        val json = runCatching { JSONObject(rawJson) }.getOrNull() ?: return ""
        val candidates = json.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun formatHttpError(code: Int, rawBody: String): String {
        val detail = runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()

        val hint = when (code) {
            401 -> "API Key 无效或已过期 (HTTP 401)"
            403 -> "无权访问该模型或接口受限 (HTTP 403)"
            404 -> "接口地址或模型 ID 不存在 (HTTP 404)"
            429 -> "请求过于频繁或账户额度不足 (HTTP 429)"
            in 500..599 -> "模型服务端暂时异常 (HTTP $code)"
            else -> "接口请求失败 (HTTP $code)"
        }
        return if (!detail.isNullOrBlank()) "$hint：${detail.take(220)}" else hint
    }
}
