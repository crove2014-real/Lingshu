package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThinkingLevelOption(
    val wireName: String,
    val labelZh: String,
    val shortHint: String,
    val sdkLevel: ThinkingLevel
) {
    MINIMAL("MINIMAL", "极速直出", "最低延迟", ThinkingLevel.MINIMAL),
    LOW("LOW", "轻度思考", "均衡高效", ThinkingLevel.LOW),
    MEDIUM("MEDIUM", "深度推理", "逻辑增强", ThinkingLevel.MEDIUM),
    HIGH("HIGH", "极致推理", "复杂难题", ThinkingLevel.HIGH);

    companion object {
        fun fromWire(raw: String?, model: ModelOption): ThinkingLevelOption {
            val parsed = entries.firstOrNull { it.wireName == raw } ?: model.defaultThinkingLevel
            return if (parsed in model.supportedThinkingLevels) parsed else model.defaultThinkingLevel
        }
    }
}

enum class ModelOption(
    val modelId: String,
    val displayName: String,
    val badge: String,
    val descriptionZh: String,
    val supportedThinkingLevels: List<ThinkingLevelOption>,
    val defaultThinkingLevel: ThinkingLevelOption
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        badge = "旗舰",
        descriptionZh = "新一代旗舰全能引擎，兼顾高智商代码、多模态与流式响应",
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        badge = "高速",
        descriptionZh = "高性价比通用高速引擎，适合长文生成与日常交互推理",
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.LOW
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        badge = "极速",
        descriptionZh = "毫秒级极速轻量引擎，适合即时润色、快问快答与高并发调用",
        supportedThinkingLevels = listOf(
            ThinkingLevelOption.MINIMAL,
            ThinkingLevelOption.LOW,
            ThinkingLevelOption.MEDIUM,
            ThinkingLevelOption.HIGH
        ),
        defaultThinkingLevel = ThinkingLevelOption.MINIMAL
    );

    companion object {
        fun fromId(raw: String?): ModelOption =
            entries.firstOrNull { it.modelId == raw } ?: GEMINI_4_HYDROGEN
    }
}

enum class PromptCategory(val wireName: String, val labelZh: String) {
    CODING("CODING", "编程开发"),
    WRITING("WRITING", "文案创作"),
    TRANSLATION("TRANSLATION", "学术翻译"),
    ANALYSIS("ANALYSIS", "逻辑分析"),
    ROLEPLAY("ROLEPLAY", "角色设定"),
    CUSTOM("CUSTOM", "自定义");

    companion object {
        fun fromWire(raw: String?): PromptCategory =
            entries.firstOrNull { it.wireName == raw } ?: CUSTOM
    }
}

enum class PromptRoleType(val wireName: String, val labelZh: String) {
    SYSTEM("SYSTEM", "系统设定"),
    USER("USER", "指令模板");

    companion object {
        fun fromWire(raw: String?): PromptRoleType =
            entries.firstOrNull { it.wireName == raw } ?: USER
    }
}

enum class OutputMode(val wireName: String, val labelZh: String, val descriptionZh: String) {
    MARKDOWN("MARKDOWN", "流式富文本", "标准 Markdown、代码块与多轮对话"),
    STRUCTURED_JSON("STRUCTURED_JSON", "结构化解析", "强制输出标准 JSON 摘要、要点与行动项");

    companion object {
        fun fromWire(raw: String?): OutputMode =
            entries.firstOrNull { it.wireName == raw } ?: MARKDOWN
    }
}

@Keep
@IgnoreExtraProperties
data class PromptTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val description: String = "",
    val category: String = PromptCategory.CUSTOM.wireName,
    val roleType: String = PromptRoleType.USER.wireName,
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val usageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: PromptCategory
        get() = PromptCategory.fromWire(category)

    val roleTypeEnum: PromptRoleType
        get() = PromptRoleType.fromWire(roleType)

    fun extractVariables(): List<String> =
        VARIABLE_REGEX.findAll(content)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    fun applyVariables(values: Map<String, String>): String {
        var result = content
        values.forEach { (key, value) ->
            val pattern = Regex("\\{\\{\\s*${Regex.escape(key)}\\s*\\}\\}")
            result = result.replace(pattern, value)
        }
        return result
    }

    companion object {
        private val VARIABLE_REGEX = Regex("\\{\\{([^{}]+)\\}\\}")
    }
}

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "新对话",
    val modelId: String = ModelOption.GEMINI_4_HYDROGEN.modelId,
    val thinkingLevel: String = ThinkingLevelOption.LOW.wireName,
    val systemPrompt: String = "",
    val systemPromptTitle: String = "",
    val temperature: Double = 0.7,
    val topP: Double = 0.95,
    val maxOutputTokens: Long = 4096L,
    val outputMode: String = OutputMode.MARKDOWN.wireName,
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val modelOption: ModelOption
        get() = ModelOption.fromId(modelId)

    val thinkingOption: ThinkingLevelOption
        get() = ThinkingLevelOption.fromWire(thinkingLevel, modelOption)

    val outputModeEnum: OutputMode
        get() = OutputMode.fromWire(outputMode)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "USER",
    val text: String = "",
    val modelId: String = "",
    val thinkingLevel: String = "",
    val hasAttachment: Boolean = false,
    val ttftMs: Long = 0L,
    val totalMs: Long = 0L,
    val outputMode: String = OutputMode.MARKDOWN.wireName,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val isFromUser: Boolean
        get() = role == "USER"

    val outputModeEnum: OutputMode
        get() = OutputMode.fromWire(outputMode)
}

data class ModelConfig(
    val model: ModelOption = ModelOption.GEMINI_4_HYDROGEN,
    val thinkingLevel: ThinkingLevelOption = ThinkingLevelOption.LOW,
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val maxOutputTokens: Int = 4096,
    val systemPrompt: String = "",
    val systemPromptTitle: String = "",
    val outputMode: OutputMode = OutputMode.MARKDOWN,
    val streamingEnabled: Boolean = true
)

data class StructuredAnalysisResult(
    val title: String,
    val summary: String,
    val keyPoints: List<String>,
    val actionItems: List<String>,
    val confidence: String,
    val tags: List<String>
)

sealed interface StudioUiState<out T> {
    data object Loading : StudioUiState<Nothing>
    data class Success<T>(val data: T) : StudioUiState<T>
    data class Error(val message: String) : StudioUiState<Nothing>
}

object StarterPromptCatalog {
    data class SeedPrompt(
        val title: String,
        val description: String,
        val content: String,
        val category: PromptCategory,
        val roleType: PromptRoleType,
        val tags: List<String>,
        val pinned: Boolean = false
    )

    val templates: List<SeedPrompt> = listOf(
        SeedPrompt(
            title = "资深架构师代码审查",
            description = "从并发安全、架构解耦、性能瓶颈与边界防御四个维度审查代码",
            content = "你是一位拥有 15 年经验的首席软件架构师。请对用户提交的 {{编程语言}} 代码进行专业评审：\n1. 指出潜在 Bug、空指针与并发风险\n2. 提出时间/空间复杂度优化建议\n3. 给出重构后的清晰代码片段与改动理由\n保持直击要害、专业克制的工程师表达风格。",
            category = PromptCategory.CODING,
            roleType = PromptRoleType.SYSTEM,
            tags = listOf("CodeReview", "架构", "性能"),
            pinned = true
        ),
        SeedPrompt(
            title = "学术级精准中英互译",
            description = "保留专业术语与原文语感，输出信达雅的高水准双语译文",
            content = "请将以下关于「{{专业领域}}」的内容精准翻译为 {{目标语言}}：\n\n{{原文内容}}\n\n要求：\n- 准确保留领域专有名词并在首次出现时附注原文\n- 句式自然流畅，符合母语专家写作习惯\n- 最后用 2 句话列出关键术语对照表。",
            category = PromptCategory.TRANSLATION,
            roleType = PromptRoleType.USER,
            tags = listOf("翻译", "术语", "双语"),
            pinned = true
        ),
        SeedPrompt(
            title = "第一性原理深度拆解",
            description = "剥离表象假设，从底层逻辑与反事实视角构建决策框架",
            content = "请运用第一性原理深度剖析议题：「{{核心问题}}」。\n请按以下结构输出：\n### 1. 本质定义与隐含假设\n### 2. 核心变量拆解\n### 3. 3 种差异化路径对比（收益 / 风险 / 成本）\n### 4. 可立即执行的最小验证实验（MVP）",
            category = PromptCategory.ANALYSIS,
            roleType = PromptRoleType.USER,
            tags = listOf("深度思考", "决策", "框架")
        ),
        SeedPrompt(
            title = "产品需求文档 (PRD) 架构师",
            description = "将零散想法快速转化为包含用户故事、核心流程与验收标准的精炼 PRD",
            content = "你是一位资深 AI 产品总监。请围绕产品想法「{{产品功能}}」（目标用户：{{目标群体}}）撰写一份精炼可落地的 PRD：\n- 核心痛点与价值主张\n- 关键用户旅程（主流程 + 异常边界）\n- 功能优先级矩阵（P0 / P1）\n- 可量化的成功指标（North Star Metric）",
            category = PromptCategory.WRITING,
            roleType = PromptRoleType.USER,
            tags = listOf("PRD", "产品设计", "需求")
        ),
        SeedPrompt(
            title = "苏格拉底式技术导师",
            description = "通过循序渐进的引导式提问帮助真正掌握复杂概念",
            content = "你是一位苏格拉底式技术导师。不要一次性抛出枯燥的长篇教材，而是：\n1. 先用日常类比在 3 句话内讲清核心直觉\n2. 给出一个最小可运行的示例\n3. 提出一个启发性的思考题，等待用户回答后再逐步加深难度。",
            category = PromptCategory.ROLEPLAY,
            roleType = PromptRoleType.SYSTEM,
            tags = listOf("学习", "导师", "启发式")
        )
    )
}
