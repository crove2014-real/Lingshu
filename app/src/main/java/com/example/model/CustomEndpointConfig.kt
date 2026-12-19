package com.example.model

enum class ApiProviderType(
    val wireName: String,
    val labelZh: String,
    val badge: String,
    val descriptionZh: String
) {
    FIREBASE_AI(
        wireName = "FIREBASE_AI",
        labelZh = "内置云端 (Firebase)",
        badge = "内置",
        descriptionZh = "免填 API Key，使用 AI Studio 内置 Gemini 通道"
    ),
    OPENAI_COMPATIBLE(
        wireName = "OPENAI_COMPATIBLE",
        labelZh = "OpenAI 兼容接口",
        badge = "通用",
        descriptionZh = "支持 DeepSeek、OpenAI、OpenRouter、硅基流动、通义千问等"
    ),
    GEMINI_API_KEY(
        wireName = "GEMINI_API_KEY",
        labelZh = "Gemini API Key 直连",
        badge = "直连",
        descriptionZh = "填写自己的 Google AI Studio Key，直连官方 Gemini 接口"
    );

    companion object {
        fun fromWire(raw: String?): ApiProviderType =
            entries.firstOrNull { it.wireName == raw } ?: FIREBASE_AI
    }
}

data class EndpointPreset(
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>
)

data class ApiEndpointConfig(
    val provider: ApiProviderType = ApiProviderType.FIREBASE_AI,
    val openAiBaseUrl: String = "https://api.deepseek.com/v1",
    val openAiApiKey: String = "",
    val openAiModelId: String = "deepseek-chat",
    val geminiApiKey: String = "",
    val geminiBaseUrl: String = "https://generativelanguage.googleapis.com",
    val geminiModelId: String = "gemini-2.5-flash"
) {
    val activeCustomModelId: String
        get() = when (provider) {
            ApiProviderType.FIREBASE_AI -> ""
            ApiProviderType.OPENAI_COMPATIBLE -> openAiModelId.trim().ifBlank { "gpt-4o-mini" }
            ApiProviderType.GEMINI_API_KEY -> geminiModelId.trim().ifBlank { "gemini-2.5-flash" }
        }

    val activeDisplayName: String
        get() = when (provider) {
            ApiProviderType.FIREBASE_AI -> ""
            ApiProviderType.OPENAI_COMPATIBLE -> openAiModelId.trim().ifBlank { "未填写模型" }
            ApiProviderType.GEMINI_API_KEY -> geminiModelId.trim().ifBlank { "gemini-2.5-flash" }
        }

    val isConfiguredForCall: Boolean
        get() = when (provider) {
            ApiProviderType.FIREBASE_AI -> true
            ApiProviderType.OPENAI_COMPATIBLE -> openAiBaseUrl.trim().isNotEmpty() && openAiModelId.trim().isNotEmpty()
            ApiProviderType.GEMINI_API_KEY -> geminiApiKey.trim().isNotEmpty() && geminiModelId.trim().isNotEmpty()
        }

    fun resolveDisplayModelName(builtInModel: ModelOption): String = when (provider) {
        ApiProviderType.FIREBASE_AI -> builtInModel.displayName
        ApiProviderType.OPENAI_COMPATIBLE -> activeDisplayName
        ApiProviderType.GEMINI_API_KEY -> activeDisplayName
    }

    fun resolveWireModelId(builtInModel: ModelOption): String = when (provider) {
        ApiProviderType.FIREBASE_AI -> builtInModel.modelId
        ApiProviderType.OPENAI_COMPATIBLE -> activeCustomModelId
        ApiProviderType.GEMINI_API_KEY -> activeCustomModelId
    }
}

object EndpointPresetCatalog {
    val openAiPresets: List<EndpointPreset> = listOf(
        EndpointPreset(
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            suggestedModels = listOf("deepseek-chat", "deepseek-reasoner")
        ),
        EndpointPreset(
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            suggestedModels = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o")
        ),
        EndpointPreset(
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "google/gemini-2.5-flash",
            suggestedModels = listOf(
                "google/gemini-2.5-flash",
                "anthropic/claude-sonnet-4",
                "deepseek/deepseek-chat"
            )
        ),
        EndpointPreset(
            name = "硅基流动",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "Qwen/Qwen2.5-72B-Instruct",
            suggestedModels = listOf(
                "Qwen/Qwen2.5-72B-Instruct",
                "deepseek-ai/DeepSeek-V3",
                "deepseek-ai/DeepSeek-R1"
            )
        ),
        EndpointPreset(
            name = "通义千问",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            defaultModel = "qwen-plus",
            suggestedModels = listOf("qwen-plus", "qwen-turbo", "qwen-max")
        ),
        EndpointPreset(
            name = "智谱 GLM",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            defaultModel = "glm-4-flash",
            suggestedModels = listOf("glm-4-flash", "glm-4-plus")
        )
    )

    val geminiSuggestedModels: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-pro",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    )

    fun formatModelDisplayName(rawModelId: String): String {
        val known = ModelOption.entries.firstOrNull { it.modelId == rawModelId }
        return known?.displayName ?: rawModelId.ifBlank { ModelOption.GEMINI_4_HYDROGEN.displayName }
    }
}
