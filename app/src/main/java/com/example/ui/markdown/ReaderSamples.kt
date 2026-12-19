package com.example.ui.markdown

data class ReaderSampleDoc(
    val id: String,
    val title: String,
    val badge: String,
    val content: String
)

data class ReaderQuickSnippet(
    val label: String,
    val snippet: String
)

object ReaderSamples {

    private const val D = "$"
    private const val DD = "$$"

    val QUICK_SNIPPETS = listOf(
        ReaderQuickSnippet("块级公式", "\n$DD\nE = mc^2\n$DD\n"),
        ReaderQuickSnippet("分式", "\\frac{a + b}{c^2 + 1}"),
        ReaderQuickSnippet("根号", "\\sqrt{b^2 - 4ac}"),
        ReaderQuickSnippet("求和", "\\sum_{i=1}^{n} x_i"),
        ReaderQuickSnippet("定积分", "\\int_{a}^{b} f(x)\\,dx"),
        ReaderQuickSnippet(
            "矩阵",
            "\n$DD\nA = \\begin{pmatrix} a_{11} & a_{12} \\\\ a_{21} & a_{22} \\end{pmatrix}\n$DD\n"
        ),
        ReaderQuickSnippet(
            "分段函数",
            "\n$DD\nf(x) = \\begin{cases} x^2, & x \\ge 0 \\\\ -x, & x < 0 \\end{cases}\n$DD\n"
        ),
        ReaderQuickSnippet(
            "表格",
            "\n| 指标 | 数值 | 说明 |\n| :--- | :---: | ---: |\n| 延迟 | 120ms | 首字响应 |\n| 吞吐 | 85/s | 流式输出 |\n"
        ),
        ReaderQuickSnippet("代码块", "\n```kotlin\nfun greet(name: String) = \"Hello, ${D}name\"\n```\n")
    )

    val BUILT_IN_DOCS = listOf(
        ReaderSampleDoc(
            id = "math_handbook",
            title = "数学公式与微积分手册",
            badge = "公式演示",
            content = """
# 数学公式与微积分速查

本阅读器内置 **纯离线 Markdown 与 LaTeX 数学排版引擎**，支持行内公式（如欧拉恒等式 ${D}e^{i\pi} + 1 = 0${D} 与二次方程根公式 ${D}x = \frac{-b \pm \sqrt{b^2-4ac}}{2a}${D}）以及完整块级公式。

## 1. 微积分与级数

高斯积分与正态分布概率密度函数：

$DD
\int_{-\infty}^{+\infty} e^{-x^2}\,dx = \sqrt{\pi}
$DD

$DD
f(x) = \frac{1}{\sigma\sqrt{2\pi}} e^{-\frac{(x - \mu)^2}{2\sigma^2}}
$DD

泰勒级数展开与巴塞尔问题：

$DD
\sum_{n=1}^{\infty} \frac{1}{n^2} = \frac{\pi^2}{6}, \qquad \lim_{n \to \infty} \left(1 + \frac{1}{n}\right)^n = e
$DD

## 2. 线性代数与分段函数

二维旋转矩阵 ${D}R(\theta) \in \mathbb{R}^{2 \times 2}${D}：

$DD
R(\theta) = \begin{bmatrix} \cos\theta & -\sin\theta \\ \sin\theta & \cos\theta \end{bmatrix}
$DD

激活函数 **ReLU** 与 **Leaky ReLU** 的分段定义：

$DD
\text{LeakyReLU}(x) = \begin{cases} x, & x \ge 0 \\ \alpha x, & x < 0 \end{cases}
$DD

## 3. 常用符号对照表

| 类别 | LaTeX 语法 | 渲染效果 |
| :--- | :---: | :---: |
| 希腊字母 | `\alpha, \beta, \lambda, \Omega` | ${D}\alpha, \beta, \lambda, \Omega${D} |
| 偏导与梯度 | `\partial f / \partial x, \nabla L` | ${D}\partial f / \partial x, \nabla L${D} |
| 集合与逻辑 | `\forall x \in \mathbb{R}, A \subseteq B` | ${D}\forall x \in \mathbb{R}, A \subseteq B${D} |
| 关系运算 | `a \leq b \approx c \neq d` | ${D}a \leq b \approx c \neq d${D} |

> 提示：点击每个公式卡片右上角的复制按钮，可一键复制原始 LaTeX 代码；开启顶部 **公式源码** 可对照学习公式写法。
            """.trimIndent()
        ),
        ReaderSampleDoc(
            id = "transformer_notes",
            title = "Transformer 注意力机制推导",
            badge = "AI 论文",
            content = """
# Scaled Dot-Product Attention 推导笔记

在 Transformer 架构中，给定查询矩阵 ${D}Q${D}、键矩阵 ${D}K${D} 和值矩阵 ${D}V${D}，缩放点积注意力定义为：

$DD
\text{Attention}(Q, K, V) = \text{softmax}\left(\frac{QK^T}{\sqrt{d_k}}\right)V
$DD

## 为什么需要除以 ${D}\sqrt{d_k}${D}？

假设 ${D}q_i, k_i${D} 相互独立，均值 ${D}\mathbb{E}[q_i] = 0${D} 且方差 ${D}\text{Var}(q_i) = 1${D}，则点积 ${D}q \cdot k = \sum_{i=1}^{d_k} q_i k_i${D} 的方差为：

$DD
\text{Var}(q \cdot k) = \sum_{i=1}^{d_k} \text{Var}(q_i k_i) = d_k
$DD

当维度 ${D}d_k${D} 较大时，点积绝对值会显著膨胀，导致 ${D}\text{softmax}${D} 进入梯度极小的饱和区。除以 ${D}\sqrt{d_k}${D} 可将方差重新归一化回 ${D}1${D}。

## Multi-Head Attention 结构

$DD
\text{MultiHead}(Q, K, V) = \text{Concat}(\text{head}_1, \ldots, \text{head}_h) W^O
$DD

其中每个注意力头满足：

$DD
\text{head}_i = \text{Attention}(QW_i^Q, KW_i^K, VW_i^V)
$DD

## 复杂度对比

| 层类型 | 每层计算复杂度 | 顺序操作数 | 最长路径长度 |
| :--- | :---: | :---: | :---: |
| Self-Attention | ${D}O(n^2 \cdot d)${D} | ${D}O(1)${D} | ${D}O(1)${D} |
| Recurrent (RNN) | ${D}O(n \cdot d^2)${D} | ${D}O(n)${D} | ${D}O(n)${D} |
| Convolutional | ${D}O(k \cdot n \cdot d^2)${D} | ${D}O(1)${D} | ${D}O(\log_k n)${D} |

### 核心实现要点

- [x] 使用因果掩码（Causal Mask）屏蔽未来 Token
- [x] 在缩放点积后应用 Dropout 正则化
- [ ] 结合 RoPE 旋转位置编码提升长上下文外推能力
            """.trimIndent()
        ),
        ReaderSampleDoc(
            id = "markdown_guide",
            title = "Markdown 全语法排版示例",
            badge = "排版语法",
            content = """
# Markdown 排版全功能展示

欢迎使用 **灵枢内置阅读器**。你可以打开本地 `.md` / `.txt` / `.tex` 文件、直接粘贴剪贴板内容，或在 **调用台** 中点击任意模型回复下方的书本图标一键进入沉浸阅读模式。

## 文本与行内样式

支持 **粗体强调**、*斜体排版*、***粗斜体组合***、~~删除线标记~~、行内代码 `suspend fun stream()`，以及参考链接样式 [Markdown 规范](https://commonmark.org)。

---

## 引用与清单

> 优秀的技术文档应当兼具清晰的层次结构、可读的代码块与精准的数学表达。

1. **大纲导航**：点击顶部目录图标，自动提取所有标题并快速跳转。
2. **字号调节**：支持 `85%` 至 `145%` 精细缩放，适配手机与平板阅读。
3. **分屏写作**：宽屏平板自动解锁 **分屏实时预览**，边写公式边看效果。

## 代码高亮容器

```kotlin
data class AttentionConfig(
    val numHeads: Int = 8,
    val headDim: Int = 64,
    val dropoutRate: Float = 0.1f
) {
    val scaleFactor: Double = 1.0 / kotlin.math.sqrt(headDim.toDouble())
}
```
            """.trimIndent()
        )
    )
}
