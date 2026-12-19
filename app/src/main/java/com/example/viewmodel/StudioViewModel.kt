package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiStreamingService
import com.example.data.EndpointSettingsStore
import com.example.data.StudioDataSource
import com.example.model.ApiEndpointConfig
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.ModelConfig
import com.example.model.ModelOption
import com.example.model.OutputMode
import com.example.model.PromptCategory
import com.example.model.PromptRoleType
import com.example.model.PromptTemplate
import com.example.model.StudioUiState
import com.example.model.ThinkingLevelOption
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"
private const val STOP_TIMEOUT_MS = 5000L

data class StreamingProgress(
    val active: Boolean = false,
    val waitingForFirstToken: Boolean = false,
    val text: String = "",
    val activeModelId: String = "",
    val usedFallback: Boolean = false,
    val ttftMs: Long = 0L,
    val elapsedMs: Long = 0L
)

data class PlaygroundState(
    val activeSessionId: String? = null,
    val config: ModelConfig = ModelConfig(),
    val endpoint: ApiEndpointConfig = ApiEndpointConfig(),
    val firebaseAvailable: Boolean = true,
    val inputText: String = "",
    val attachedBitmap: Bitmap? = null,
    val streaming: StreamingProgress = StreamingProgress(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

data class EndpointTestState(
    val testing: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class OptimizerState(
    val running: Boolean = false,
    val previewText: String = "",
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: StudioDataSource,
    private val aiService: AiStreamingService,
    private val endpointStore: EndpointSettingsStore,
    val currentUserId: String,
    val isLocalMode: Boolean = false
) : ViewModel() {

    private val _playgroundState = MutableStateFlow(
        PlaygroundState(
            endpoint = endpointStore.load(),
            firebaseAvailable = endpointStore.isFirebaseAvailable()
        )
    )
    val playgroundState: StateFlow<PlaygroundState> = _playgroundState.asStateFlow()

    private val _endpointTestState = MutableStateFlow(EndpointTestState())
    val endpointTestState: StateFlow<EndpointTestState> = _endpointTestState.asStateFlow()

    private val _optimizerState = MutableStateFlow(OptimizerState())
    val optimizerState: StateFlow<OptimizerState> = _optimizerState.asStateFlow()

    private val _activeSessionIdFlow = MutableStateFlow<String?>(null)

    private var activeStreamJob: Job? = null
    private var activeOptimizerJob: Job? = null
    private var activeEndpointTestJob: Job? = null

    val promptsState: StateFlow<StudioUiState<List<PromptTemplate>>> =
        repository.observePrompts(currentUserId)
            .map<List<PromptTemplate>, StudioUiState<List<PromptTemplate>>> {
                StudioUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing prompts", rootError)
                emit(StudioUiState.Error(rootError.message ?: "无法同步提示词库"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StudioUiState.Loading
            )

    val sessionsState: StateFlow<StudioUiState<List<ChatSession>>> =
        repository.observeSessions(currentUserId)
            .map<List<ChatSession>, StudioUiState<List<ChatSession>>> {
                StudioUiState.Success(it)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing sessions", rootError)
                emit(StudioUiState.Error(rootError.message ?: "无法同步会话列表"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StudioUiState.Loading
            )

    val messagesState: StateFlow<StudioUiState<List<ChatMessage>>> =
        _activeSessionIdFlow.flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(StudioUiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, StudioUiState<List<ChatMessage>>> {
                        StudioUiState.Success(it)
                    }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", rootError)
                        emit(StudioUiState.Error(rootError.message ?: "无法加载对话消息"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = StudioUiState.Success(emptyList())
        )

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    // --- PLAYGROUND INPUT & CONFIG ACTIONS ---

    fun updateInputText(text: String) {
        _playgroundState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun attachImage(bitmap: Bitmap?) {
        _playgroundState.update { it.copy(attachedBitmap = bitmap) }
    }

    fun clearError() {
        _playgroundState.update { it.copy(errorMessage = null) }
    }

    fun clearSnackbar() {
        _playgroundState.update { it.copy(snackbarMessage = null) }
    }

    fun postSnackbar(message: String) {
        _playgroundState.update { it.copy(snackbarMessage = message) }
    }

    fun saveEndpointConfig(config: ApiEndpointConfig) {
        endpointStore.save(config)
        _playgroundState.update {
            it.copy(
                endpoint = config,
                errorMessage = null,
                snackbarMessage = "已切换至「${config.provider.labelZh}」"
            )
        }
    }

    fun testEndpointConnection(draft: ApiEndpointConfig) {
        activeEndpointTestJob?.cancel()
        _endpointTestState.value = EndpointTestState(testing = true)
        activeEndpointTestJob = viewModelScope.launch {
            val result = aiService.testEndpointConnection(draft)
            result.onSuccess { msg ->
                _endpointTestState.value = EndpointTestState(testing = false, successMessage = msg)
            }.onFailure { err ->
                _endpointTestState.value = EndpointTestState(
                    testing = false,
                    errorMessage = err.localizedMessage ?: "连接测试失败，请检查地址和密钥"
                )
            }
        }
    }

    fun clearEndpointTestState() {
        activeEndpointTestJob?.cancel()
        _endpointTestState.value = EndpointTestState()
    }

    fun updateModelConfig(transform: (ModelConfig) -> ModelConfig) {
        val current = _playgroundState.value
        val updated = transform(current.config).let { cfg ->
            val safeThinking = if (cfg.thinkingLevel in cfg.model.supportedThinkingLevels) {
                cfg.thinkingLevel
            } else {
                cfg.model.defaultThinkingLevel
            }
            cfg.copy(thinkingLevel = safeThinking)
        }
        _playgroundState.update { it.copy(config = updated) }

        val sessionId = current.activeSessionId
        if (!sessionId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateSessionConfig(currentUserId, sessionId, updated)
            }
        }
    }

    fun selectModel(model: ModelOption) {
        updateModelConfig { cfg ->
            val nextLevel = if (cfg.thinkingLevel in model.supportedThinkingLevels) {
                cfg.thinkingLevel
            } else {
                model.defaultThinkingLevel
            }
            cfg.copy(model = model, thinkingLevel = nextLevel)
        }
    }

    fun selectThinkingLevel(level: ThinkingLevelOption) {
        updateModelConfig { cfg -> cfg.copy(thinkingLevel = level) }
    }

    fun applyPromptToPlayground(
        prompt: PromptTemplate,
        resolvedContent: String
    ) {
        if (prompt.roleTypeEnum == PromptRoleType.SYSTEM) {
            updateModelConfig { cfg ->
                cfg.copy(
                    systemPrompt = resolvedContent,
                    systemPromptTitle = prompt.title
                )
            }
            postSnackbar("已载入系统提示词「${prompt.title}」")
        } else {
            _playgroundState.update {
                it.copy(
                    inputText = resolvedContent,
                    snackbarMessage = "已填充指令模板「${prompt.title}」"
                )
            }
        }
        if (prompt.id.isNotBlank()) {
            viewModelScope.launch {
                repository.incrementPromptUsage(currentUserId, prompt.id)
            }
        }
    }

    fun clearSystemPrompt() {
        updateModelConfig { cfg ->
            cfg.copy(systemPrompt = "", systemPromptTitle = "")
        }
        postSnackbar("已清除系统提示词")
    }

    fun startNewSession() {
        stopStreaming()
        _activeSessionIdFlow.value = null
        _playgroundState.update {
            it.copy(
                activeSessionId = null,
                inputText = "",
                attachedBitmap = null,
                errorMessage = null,
                streaming = StreamingProgress()
            )
        }
    }

    fun openSession(session: ChatSession) {
        stopStreaming()
        _activeSessionIdFlow.value = session.id
        _playgroundState.update { state ->
            state.copy(
                activeSessionId = session.id,
                config = ModelConfig(
                    model = session.modelOption,
                    thinkingLevel = session.thinkingOption,
                    temperature = session.temperature.toFloat().coerceIn(0f, 2f),
                    topP = session.topP.toFloat().coerceIn(0.05f, 1f),
                    maxOutputTokens = session.maxOutputTokens.toInt().coerceIn(256, 8192),
                    systemPrompt = session.systemPrompt,
                    systemPromptTitle = session.systemPromptTitle,
                    outputMode = session.outputModeEnum,
                    streamingEnabled = state.config.streamingEnabled
                ),
                errorMessage = null,
                streaming = StreamingProgress()
            )
        }
    }

    // --- STREAMING MODEL INVOCATION ---

    fun sendCurrentMessage() {
        val state = _playgroundState.value
        val promptText = state.inputText.trim()
        val bitmap = state.attachedBitmap
        if ((promptText.isEmpty() && bitmap == null) || state.streaming.active) return

        val finalPrompt = promptText.ifEmpty { "请详细解析这张图片的内容与关键信息。" }
        val existingMessages = (messagesState.value as? StudioUiState.Success)?.data.orEmpty()

        val activeWireModelId = state.endpoint.resolveWireModelId(state.config.model)

        _playgroundState.update {
            it.copy(
                inputText = "",
                attachedBitmap = null,
                errorMessage = null,
                streaming = StreamingProgress(
                    active = true,
                    waitingForFirstToken = true,
                    activeModelId = activeWireModelId
                )
            )
        }

        launchGeneration(
            promptText = finalPrompt,
            attachedImage = bitmap,
            historySnapshot = existingMessages,
            config = state.config,
            endpoint = state.endpoint,
            persistUserMessage = true
        )
    }

    fun regenerateLastResponse() {
        val state = _playgroundState.value
        val sessionId = state.activeSessionId ?: return
        if (state.streaming.active) return

        val messages = (messagesState.value as? StudioUiState.Success)?.data.orEmpty()
        val lastUserIndex = messages.indexOfLast { it.isFromUser }
        if (lastUserIndex < 0) return

        val lastUserMessage = messages[lastUserIndex]
        val trailingModelMessages = messages.drop(lastUserIndex + 1).filter { !it.isFromUser }
        val priorHistory = messages.take(lastUserIndex)

        viewModelScope.launch {
            trailingModelMessages.forEach { msg ->
                if (msg.id.isNotBlank()) {
                    repository.deleteMessage(currentUserId, sessionId, msg.id)
                }
            }
            val activeWireModelId = state.endpoint.resolveWireModelId(state.config.model)
            _playgroundState.update {
                it.copy(
                    errorMessage = null,
                    streaming = StreamingProgress(
                        active = true,
                        waitingForFirstToken = true,
                        activeModelId = activeWireModelId
                    )
                )
            }
            launchGeneration(
                promptText = lastUserMessage.text,
                attachedImage = null,
                historySnapshot = priorHistory,
                config = state.config,
                endpoint = state.endpoint,
                persistUserMessage = false
            )
        }
    }

    private fun launchGeneration(
        promptText: String,
        attachedImage: Bitmap?,
        historySnapshot: List<ChatMessage>,
        config: ModelConfig,
        endpoint: ApiEndpointConfig,
        persistUserMessage: Boolean
    ) {
        val activeWireModelId = endpoint.resolveWireModelId(config.model)
        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            var sessionId = _playgroundState.value.activeSessionId
            try {
                if (sessionId.isNullOrBlank()) {
                    val autoTitle = promptText.replace("\n", " ").take(28).ifBlank { "新模型会话" }
                    val createdResult = repository.createSession(currentUserId, autoTitle, config)
                    sessionId = createdResult.getOrElse { err ->
                        _playgroundState.update {
                            it.copy(
                                streaming = StreamingProgress(),
                                errorMessage = "创建会话失败：${err.localizedMessage ?: "请检查网络"}"
                            )
                        }
                        return@launch
                    }
                    _activeSessionIdFlow.value = sessionId
                    _playgroundState.update { it.copy(activeSessionId = sessionId) }
                }

                if (persistUserMessage) {
                    repository.addMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = "USER",
                        text = promptText,
                        modelId = activeWireModelId,
                        thinkingLevel = config.thinkingLevel.wireName,
                        hasAttachment = attachedImage != null,
                        ttftMs = 0L,
                        totalMs = 0L,
                        outputMode = config.outputMode
                    )
                    val titleUpdate = if (historySnapshot.isEmpty()) {
                        promptText.replace("\n", " ").take(28)
                    } else null
                    repository.bumpSessionAfterMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        incrementBy = 1L,
                        newTitle = titleUpdate
                    )
                }

                val metrics = aiService.invokeChatTurn(
                    historyMessages = historySnapshot,
                    userPrompt = promptText,
                    attachedImage = attachedImage,
                    config = config,
                    endpoint = endpoint,
                    onStreamStart = { modelId, isFallback ->
                        _playgroundState.update {
                            it.copy(
                                streaming = StreamingProgress(
                                    active = true,
                                    waitingForFirstToken = true,
                                    text = "",
                                    activeModelId = modelId,
                                    usedFallback = isFallback
                                )
                            )
                        }
                    },
                    onChunk = { accumulated, ttftMs, elapsedMs ->
                        _playgroundState.update {
                            it.copy(
                                streaming = it.streaming.copy(
                                    active = true,
                                    waitingForFirstToken = false,
                                    text = accumulated,
                                    ttftMs = ttftMs,
                                    elapsedMs = elapsedMs
                                )
                            )
                        }
                    }
                )

                if (metrics.text.isNotBlank()) {
                    repository.addMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = "MODEL",
                        text = metrics.text,
                        modelId = metrics.modelId,
                        thinkingLevel = metrics.thinkingLevel,
                        hasAttachment = false,
                        ttftMs = metrics.ttftMs,
                        totalMs = metrics.totalMs,
                        outputMode = config.outputMode
                    )
                    repository.bumpSessionAfterMessage(
                        userId = currentUserId,
                        sessionId = sessionId,
                        incrementBy = 1L
                    )
                    _playgroundState.update {
                        it.copy(
                            streaming = StreamingProgress(),
                            snackbarMessage = if (metrics.usedFallback) {
                                "主模型繁忙，已自动容灾切换至 Gemini 3.5 Flash-Lite"
                            } else {
                                it.snackbarMessage
                            }
                        )
                    }
                } else {
                    _playgroundState.update {
                        it.copy(
                            streaming = StreamingProgress(),
                            errorMessage = "模型返回内容为空，请调整提示词或重试。"
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Model invocation timed out", e)
                _playgroundState.update {
                    it.copy(
                        streaming = StreamingProgress(),
                        errorMessage = "模型响应超时（已尝试自动容灾切换），请检查网络或降低思考深度后重试。"
                    )
                }
            } catch (e: CancellationException) {
                val partialText = _playgroundState.value.streaming.text
                val currentSession = sessionId
                if (partialText.isNotBlank() && !currentSession.isNullOrBlank()) {
                    // User manually stopped generation: keep partial output safely via non-cancelled launch
                    viewModelScope.launch {
                        val s = _playgroundState.value.streaming
                        repository.addMessage(
                            userId = currentUserId,
                            sessionId = currentSession,
                            role = "MODEL",
                            text = "$partialText\n\n*(已手动中止生成)*",
                            modelId = s.activeModelId.ifBlank { config.model.modelId },
                            thinkingLevel = config.thinkingLevel.wireName,
                            hasAttachment = false,
                            ttftMs = s.ttftMs,
                            totalMs = s.elapsedMs,
                            outputMode = config.outputMode
                        )
                        repository.bumpSessionAfterMessage(currentUserId, currentSession, 1L)
                    }
                }
                _playgroundState.update { it.copy(streaming = StreamingProgress()) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Model invocation failed", e)
                val rawMessage = e.localizedMessage ?: "模型调用失败，请稍后重试。"
                val displayMessage = if (
                    rawMessage.contains("app check", ignoreCase = true) ||
                    rawMessage.contains("recaptcha", ignoreCase = true)
                ) {
                    "$rawMessage（内置云端安全校验未通过，可点击右侧「配接口」切换为自己的 Gemini API Key 或 OpenAI 兼容接口）"
                } else {
                    rawMessage
                }
                _playgroundState.update {
                    it.copy(
                        streaming = StreamingProgress(),
                        errorMessage = displayMessage
                    )
                }
            }
        }
    }

    fun stopStreaming() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        _playgroundState.update { it.copy(streaming = StreamingProgress()) }
    }

    // --- PROMPT CRUD & AI OPTIMIZER ---

    fun savePrompt(
        promptId: String?,
        title: String,
        content: String,
        description: String,
        category: PromptCategory,
        roleType: PromptRoleType,
        tags: List<String>,
        pinned: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = if (promptId.isNullOrBlank()) {
                repository.createPrompt(
                    userId = currentUserId,
                    title = title,
                    content = content,
                    description = description,
                    category = category,
                    roleType = roleType,
                    tags = tags,
                    pinned = pinned
                ).map { Unit }
            } else {
                repository.updatePrompt(
                    userId = currentUserId,
                    promptId = promptId,
                    title = title,
                    content = content,
                    description = description,
                    category = category,
                    roleType = roleType,
                    tags = tags,
                    pinned = pinned
                )
            }
            result.onSuccess {
                val targetLabel = if (isLocalMode) "本地" else "云端"
                postSnackbar(if (promptId.isNullOrBlank()) "提示词已保存到$targetLabel" else "提示词已更新")
                onComplete(true)
            }.onFailure { err ->
                postSnackbar("保存失败：${err.localizedMessage ?: "请检查输入"}")
                onComplete(false)
            }
        }
    }

    fun duplicatePrompt(prompt: PromptTemplate) {
        savePrompt(
            promptId = null,
            title = "${prompt.title} (副本)".take(120),
            content = prompt.content,
            description = prompt.description,
            category = prompt.categoryEnum,
            roleType = prompt.roleTypeEnum,
            tags = prompt.tags,
            pinned = false
        )
    }

    fun togglePromptPin(prompt: PromptTemplate) {
        if (prompt.id.isBlank()) return
        viewModelScope.launch {
            repository.togglePromptPin(currentUserId, prompt.id, !prompt.pinned)
                .onFailure { postSnackbar("更新置顶状态失败") }
        }
    }

    fun deletePrompt(prompt: PromptTemplate) {
        if (prompt.id.isBlank()) return
        viewModelScope.launch {
            repository.deletePrompt(currentUserId, prompt.id)
                .onSuccess { postSnackbar("已删除提示词「${prompt.title}」") }
                .onFailure { postSnackbar("删除失败：${it.localizedMessage ?: "请重试"}") }
        }
    }

    fun importStarterPrompts() {
        val currentList = (promptsState.value as? StudioUiState.Success)?.data.orEmpty()
        val existingTitles = currentList.map { it.title }.toSet()
        viewModelScope.launch {
            repository.importStarterPrompts(currentUserId, existingTitles)
                .onSuccess { count ->
                    if (count > 0) {
                        postSnackbar("已导入 $count 个精选专业提示词模板")
                    } else {
                        postSnackbar("精选模板已全部在您的提示词库中")
                    }
                }
                .onFailure { err ->
                    postSnackbar("导入失败：${err.localizedMessage ?: "请稍后重试"}")
                }
        }
    }

    fun optimizePrompt(rawPrompt: String, roleType: PromptRoleType) {
        if (rawPrompt.isBlank()) return
        activeOptimizerJob?.cancel()
        _optimizerState.value = OptimizerState(running = true, previewText = "")
        activeOptimizerJob = viewModelScope.launch {
            try {
                val result = aiService.optimizePromptStream(
                    rawPrompt = rawPrompt,
                    roleLabel = roleType.labelZh,
                    endpoint = _playgroundState.value.endpoint,
                    onChunk = { accumulated ->
                        _optimizerState.update { it.copy(running = true, previewText = accumulated) }
                    }
                )
                _optimizerState.value = OptimizerState(running = false, previewText = result)
            } catch (e: TimeoutCancellationException) {
                _optimizerState.value = OptimizerState(
                    running = false,
                    errorMessage = "润色超时，请稍后重试"
                )
            } catch (e: CancellationException) {
                _optimizerState.value = OptimizerState()
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Prompt optimization failed", e)
                _optimizerState.value = OptimizerState(
                    running = false,
                    errorMessage = e.localizedMessage ?: "AI 润色失败"
                )
            }
        }
    }

    fun clearOptimizerState() {
        activeOptimizerJob?.cancel()
        _optimizerState.value = OptimizerState()
    }

    // --- SESSION MANAGEMENT ---

    fun renameOrPinSession(session: ChatSession, newTitle: String, pinned: Boolean) {
        if (session.id.isBlank()) return
        viewModelScope.launch {
            repository.updateSessionTitleAndPin(currentUserId, session.id, newTitle, pinned)
                .onSuccess { postSnackbar("会话信息已更新") }
                .onFailure { postSnackbar("更新会话失败") }
        }
    }

    fun deleteSession(session: ChatSession) {
        if (session.id.isBlank()) return
        viewModelScope.launch {
            val wasActive = _playgroundState.value.activeSessionId == session.id
            repository.deleteSession(currentUserId, session.id)
                .onSuccess {
                    if (wasActive) startNewSession()
                    postSnackbar("已删除会话「${session.title}」")
                }
                .onFailure { postSnackbar("删除会话失败") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeStreamJob?.cancel()
        activeOptimizerJob?.cancel()
        activeEndpointTestJob?.cancel()
    }
}
