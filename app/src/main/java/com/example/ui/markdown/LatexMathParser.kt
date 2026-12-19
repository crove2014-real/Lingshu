package com.example.ui.markdown

sealed interface MathNode {
    data class Row(val children: List<MathNode>) : MathNode
    data class Symbol(val text: String, val italic: Boolean = false, val bold: Boolean = false) : MathNode
    data class Text(val text: String) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class Script(
        val base: MathNode,
        val sub: MathNode? = null,
        val sup: MathNode? = null
    ) : MathNode
    data class BigOp(
        val operator: String,
        val lower: MathNode? = null,
        val upper: MathNode? = null
    ) : MathNode
    data class Accent(val accent: String, val base: MathNode) : MathNode
    data class Delimited(val left: String, val right: String, val body: MathNode) : MathNode
    data class Matrix(
        val leftDelim: String,
        val rightDelim: String,
        val rows: List<List<MathNode>>,
        val alignLeft: Boolean = false
    ) : MathNode
    data class Space(val widthEm: Float) : MathNode
}

object LatexMathParser {

    private val BIG_OPERATORS = mapOf(
        "sum" to "∑",
        "prod" to "∏",
        "coprod" to "∐",
        "int" to "∫",
        "iint" to "∬",
        "iiint" to "∭",
        "oint" to "∮",
        "bigcup" to "⋃",
        "bigcap" to "⋂",
        "bigvee" to "⋁",
        "bigwedge" to "⋀",
        "bigoplus" to "⨁",
        "bigotimes" to "⨂",
        "lim" to "lim",
        "limsup" to "lim sup",
        "liminf" to "lim inf",
        "sup" to "sup",
        "inf" to "inf",
        "max" to "max",
        "min" to "min",
        "argmax" to "arg max",
        "argmin" to "arg min"
    )

    private val FUNCTION_NAMES = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc",
        "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
        "log", "ln", "lg", "exp", "det", "dim", "ker", "deg",
        "gcd", "lcm", "mod", "Pr", "hom", "rank", "tr", "diag",
        "Re", "Im", "softmax", "sigmoid", "Var", "Cov", "Bias"
    )

    private val SYMBOLS = mapOf(
        // Greek lowercase
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
        "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
        "phi" to "ϕ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        // Greek uppercase
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        // Binary operators & relations
        "pm" to "±", "mp" to "∓", "times" to "×", "div" to "÷",
        "cdot" to "·", "cdots" to "⋯", "ldots" to "…", "dots" to "…",
        "vdots" to "⋮", "ddots" to "⋱", "circ" to "∘", "bullet" to "•",
        "star" to "⋆", "ast" to "∗", "oplus" to "⊕", "ominus" to "⊖",
        "otimes" to "⊗", "oslash" to "⊘", "odot" to "⊙",
        "le" to "≤", "leq" to "≤", "leqslant" to "≤",
        "ge" to "≥", "geq" to "≥", "geqslant" to "≥",
        "ne" to "≠", "neq" to "≠", "approx" to "≈", "simeq" to "≃",
        "sim" to "∼", "cong" to "≅", "equiv" to "≡", "propto" to "∝",
        "ll" to "≪", "gg" to "≫", "doteq" to "≐", "triangleq" to "≜",
        "mid" to "∣", "parallel" to "∥", "perp" to "⊥",
        // Set theory & logic
        "in" to "∈", "notin" to "∉", "ni" to "∋",
        "subset" to "⊂", "supset" to "⊃", "subseteq" to "⊆", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "setminus" to "∖", "emptyset" to "∅", "varnothing" to "∅",
        "forall" to "∀", "exists" to "∃", "nexists" to "∄",
        "neg" to "¬", "lnot" to "¬", "land" to "∧", "wedge" to "∧",
        "lor" to "∨", "vee" to "∨", "top" to "⊤", "bot" to "⊥",
        "vdash" to "⊢", "models" to "⊨", "therefore" to "∴", "because" to "∵",
        // Arrows
        "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "gets" to "←",
        "leftrightarrow" to "↔", "longrightarrow" to "⟶", "longleftarrow" to "⟵",
        "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔",
        "implies" to "⟹", "iff" to "⟺", "mapsto" to "↦",
        "uparrow" to "↑", "downarrow" to "↓", "nearrow" to "↗", "searrow" to "↘",
        // Calculus, constants, geometry
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "hbar" to "ℏ",
        "ell" to "ℓ", "aleph" to "ℵ", "wp" to "℘",
        "angle" to "∠", "triangle" to "△", "square" to "□", "diamond" to "◇",
        "degree" to "°", "prime" to "′", "dagger" to "†", "ddagger" to "‡",
        "lfloor" to "⌊", "rfloor" to "⌋", "lceil" to "⌈", "rceil" to "⌉",
        "langle" to "⟨", "rangle" to "⟩", "vert" to "|", "Vert" to "‖",
        "{" to "{", "}" to "}", "%" to "%", "&" to "&", "#" to "#", "_" to "_", "$" to "$"
    )

    private val BLACKBOARD_BOLD = mapOf(
        'A' to "𝔸", 'B' to "𝔹", 'C' to "ℂ", 'D' to "𝔻", 'E' to "𝔼", 'F' to "𝔽",
        'G' to "𝔾", 'H' to "ℍ", 'I' to "𝕀", 'J' to "𝕁", 'K' to "𝕂", 'L' to "𝕃",
        'M' to "𝕄", 'N' to "ℕ", 'O' to "𝕆", 'P' to "ℙ", 'Q' to "ℚ", 'R' to "ℝ",
        'S' to "𝕊", 'T' to "𝕋", 'U' to "𝕌", 'V' to "𝕍", 'W' to "𝕎", 'X' to "𝕏",
        'Y' to "𝕐", 'Z' to "ℤ"
    )

    private val CALLIGRAPHIC = mapOf(
        'A' to "𝒜", 'B' to "ℬ", 'C' to "𝒞", 'D' to "𝒟", 'E' to "ℰ", 'F' to "ℱ",
        'G' to "𝒢", 'H' to "ℋ", 'I' to "ℐ", 'J' to "𝒥", 'K' to "𝒦", 'L' to "ℒ",
        'M' to "ℳ", 'N' to "𝒩", 'O' to "𝒪", 'P' to "𝒫", 'Q' to "𝒬", 'R' to "ℛ",
        'S' to "𝒮", 'T' to "𝒯", 'U' to "𝒰", 'V' to "𝒱", 'W' to "𝒲", 'X' to "𝒳",
        'Y' to "𝒴", 'Z' to "𝒵"
    )

    private val SUPERSCRIPT_MAP = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ', 'T' to 'ᵀ', 'k' to 'ᵏ', 'x' to 'ˣ',
        'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ',
        'm' to 'ᵐ', 't' to 'ᵗ', 'y' to 'ʸ'
    )

    private val SUBSCRIPT_MAP = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )

    fun parse(latex: String): MathNode {
        val cleaned = latex.trim()
            .removePrefix("$$").removeSuffix("$$")
            .removePrefix("\\[").removeSuffix("\\]")
            .trim()
        val parser = Parser(cleaned)
        return parser.parseExpression()
    }

    /**
     * Converts inline LaTeX (e.g. `E = mc^2`, `\alpha_i + \frac{1}{2}`) into clean Unicode math
     * text for smooth inline rendering inside paragraphs, lists, and tables.
     */
    fun formatInlineMath(latex: String): String {
        val node = parse(latex)
        return nodeToInlineString(node).trim()
    }

    private fun nodeToInlineString(node: MathNode): String = when (node) {
        is MathNode.Row -> node.children.joinToString("") { nodeToInlineString(it) }
        is MathNode.Symbol -> node.text
        is MathNode.Text -> node.text
        is MathNode.Space -> " "
        is MathNode.Fraction -> {
            val num = nodeToInlineString(node.numerator).trim()
            val den = nodeToInlineString(node.denominator).trim()
            val numWrapped = if (num.length > 2 && num.any { it in "+- " }) "($num)" else num
            val denWrapped = if (den.length > 2 && den.any { it in "+- " }) "($den)" else den
            "$numWrapped/$denWrapped"
        }
        is MathNode.Sqrt -> {
            val body = nodeToInlineString(node.radicand).trim()
            val idx = node.index?.let { toSuperscript(nodeToInlineString(it).trim()) }.orEmpty()
            val wrapped = if (body.length > 1) "($body)" else body
            "${idx}√$wrapped"
        }
        is MathNode.Script -> {
            val baseStr = nodeToInlineString(node.base)
            val subStr = node.sub?.let { toSubscript(nodeToInlineString(it).trim()) }.orEmpty()
            val supStr = node.sup?.let { toSuperscript(nodeToInlineString(it).trim()) }.orEmpty()
            "$baseStr$subStr$supStr"
        }
        is MathNode.BigOp -> {
            val lo = node.lower?.let { toSubscript(nodeToInlineString(it).trim()) }.orEmpty()
            val hi = node.upper?.let { toSuperscript(nodeToInlineString(it).trim()) }.orEmpty()
            "${node.operator}$lo$hi"
        }
        is MathNode.Accent -> {
            val base = nodeToInlineString(node.base).trim()
            when (node.accent) {
                "hat" -> "$base\u0302"
                "bar", "overline" -> "$base\u0304"
                "vec" -> "$base\u20D7"
                "tilde" -> "$base\u0303"
                "dot" -> "$base\u0307"
                "ddot" -> "$base\u0308"
                else -> base
            }
        }
        is MathNode.Delimited -> "${node.left}${nodeToInlineString(node.body)}${node.right}"
        is MathNode.Matrix -> {
            val body = node.rows.joinToString("; ") { row ->
                row.joinToString(", ") { nodeToInlineString(it).trim() }
            }
            "${node.leftDelim}$body${node.rightDelim}"
        }
    }

    private fun toSuperscript(text: String): String {
        if (text.isEmpty()) return ""
        val mapped = text.map { SUPERSCRIPT_MAP[it] }
        return if (mapped.all { it != null }) mapped.joinToString("") else "^($text)"
    }

    private fun toSubscript(text: String): String {
        if (text.isEmpty()) return ""
        val mapped = text.map { SUBSCRIPT_MAP[it] }
        return if (mapped.all { it != null }) mapped.joinToString("") else "_($text)"
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseExpression(stopTokens: Set<String> = emptySet()): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length) break
                if (src[pos] == '}') break
                if (stopTokens.any { src.startsWith(it, pos) }) break

                val atom = parseAtom() ?: break
                val withScripts = parseTrailingScripts(atom)
                items.add(withScripts)
            }
            return when (items.size) {
                0 -> MathNode.Symbol("")
                1 -> items[0]
                else -> MathNode.Row(items)
            }
        }

        private fun parseTrailingScripts(base: MathNode): MathNode {
            var sub: MathNode? = null
            var sup: MathNode? = null
            var consumedAny = false

            while (pos < src.length) {
                skipWhitespace()
                if (pos >= src.length) break
                when (src[pos]) {
                    '_' -> {
                        pos++
                        sub = parseRequiredArg()
                        consumedAny = true
                    }
                    '^' -> {
                        pos++
                        sup = parseRequiredArg()
                        consumedAny = true
                    }
                    '\'' -> {
                        pos++
                        var primes = 1
                        while (pos < src.length && src[pos] == '\'') {
                            primes++
                            pos++
                        }
                        val primeSymbol = when (primes) {
                            1 -> "′"
                            2 -> "″"
                            else -> "‴"
                        }
                        sup = if (sup == null) {
                            MathNode.Symbol(primeSymbol)
                        } else {
                            MathNode.Row(listOf(sup, MathNode.Symbol(primeSymbol)))
                        }
                        consumedAny = true
                    }
                    else -> break
                }
            }

            if (!consumedAny) return base
            return if (base is MathNode.BigOp) {
                base.copy(lower = sub ?: base.lower, upper = sup ?: base.upper)
            } else {
                MathNode.Script(base = base, sub = sub, sup = sup)
            }
        }

        private fun parseAtom(): MathNode? {
            skipWhitespace()
            if (pos >= src.length) return null

            return when (val ch = src[pos]) {
                '{' -> {
                    pos++
                    val inner = parseExpression()
                    if (pos < src.length && src[pos] == '}') pos++
                    inner
                }
                '\\' -> parseCommand()
                '+', '-', '=', '<', '>', ',', ';', ':' -> {
                    pos++
                    val display = when (ch) {
                        '-' -> " − "
                        '+' -> " + "
                        '=' -> " = "
                        '<' -> " < "
                        '>' -> " > "
                        ',' -> ", "
                        ';' -> "; "
                        ':' -> " : "
                        else -> ch.toString()
                    }
                    MathNode.Symbol(display)
                }
                in '0'..'9' -> {
                    val start = pos
                    while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                    MathNode.Symbol(src.substring(start, pos), italic = false)
                }
                in 'a'..'z', in 'A'..'Z' -> {
                    pos++
                    MathNode.Symbol(ch.toString(), italic = true)
                }
                else -> {
                    pos++
                    MathNode.Symbol(ch.toString(), italic = false)
                }
            }
        }

        private fun parseRequiredArg(): MathNode {
            skipWhitespace()
            if (pos >= src.length) return MathNode.Symbol("")
            return if (src[pos] == '{') {
                pos++
                val node = parseExpression()
                if (pos < src.length && src[pos] == '}') pos++
                node
            } else {
                parseAtom() ?: MathNode.Symbol("")
            }
        }

        private fun parseOptionalBracketArg(): MathNode? {
            skipWhitespace()
            if (pos >= src.length || src[pos] != '[') return null
            pos++
            val inner = parseExpression(stopTokens = setOf("]"))
            if (pos < src.length && src[pos] == ']') pos++
            return inner
        }

        private fun parseRawBracedText(): String {
            skipWhitespace()
            if (pos >= src.length || src[pos] != '{') return ""
            pos++
            var depth = 1
            val start = pos
            while (pos < src.length && depth > 0) {
                when (src[pos]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                if (depth > 0) pos++
            }
            val result = src.substring(start, pos)
            if (pos < src.length && src[pos] == '}') pos++
            return result
        }

        private fun parseCommand(): MathNode {
            pos++ // skip '\'
            if (pos >= src.length) return MathNode.Symbol("\\")

            val first = src[pos]
            if (!first.isLetter()) {
                pos++
                return when (first) {
                    ',' -> MathNode.Space(0.2f)
                    ';', ':' -> MathNode.Space(0.35f)
                    ' ' -> MathNode.Space(0.35f)
                    '!' -> MathNode.Space(0f)
                    '\\' -> MathNode.Symbol("\n")
                    else -> MathNode.Symbol(SYMBOLS[first.toString()] ?: first.toString())
                }
            }

            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac", "cfrac" -> {
                    val num = parseRequiredArg()
                    val den = parseRequiredArg()
                    MathNode.Fraction(num, den)
                }

                "binom", "dbinom", "tbinom" -> {
                    val top = parseRequiredArg()
                    val bottom = parseRequiredArg()
                    MathNode.Matrix(
                        leftDelim = "(",
                        rightDelim = ")",
                        rows = listOf(listOf(top), listOf(bottom))
                    )
                }

                "sqrt" -> {
                    val index = parseOptionalBracketArg()
                    val radicand = parseRequiredArg()
                    MathNode.Sqrt(radicand = radicand, index = index)
                }

                "text", "textrm", "mathrm", "operatorname", "mbox" -> {
                    val raw = parseRawBracedText()
                    MathNode.Text(raw)
                }

                "mathbf", "boldsymbol", "bm" -> {
                    val inner = parseRequiredArg()
                    applyBold(inner)
                }

                "mathbb" -> {
                    val raw = parseRawBracedText()
                    val mapped = raw.map { BLACKBOARD_BOLD[it] ?: it.toString() }.joinToString("")
                    MathNode.Symbol(mapped, italic = false)
                }

                "mathcal" -> {
                    val raw = parseRawBracedText()
                    val mapped = raw.map { CALLIGRAPHIC[it] ?: it.toString() }.joinToString("")
                    MathNode.Symbol(mapped, italic = false)
                }

                "hat", "widehat", "bar", "overline", "vec", "tilde", "widetilde", "dot", "ddot", "underline" -> {
                    val normalizedAccent = when (cmd) {
                        "widehat" -> "hat"
                        "widetilde" -> "tilde"
                        else -> cmd
                    }
                    MathNode.Accent(normalizedAccent, parseRequiredArg())
                }

                "left" -> {
                    val leftDelim = parseDelimiterToken()
                    val body = parseExpression(stopTokens = setOf("\\right"))
                    val rightDelim = if (src.startsWith("\\right", pos)) {
                        pos += "\\right".length
                        parseDelimiterToken()
                    } else ""
                    MathNode.Delimited(leftDelim, rightDelim, body)
                }

                "right" -> MathNode.Symbol(parseDelimiterToken())

                "big", "Big", "bigg", "Bigg", "bigl", "bigr", "Bigl", "Bigr" -> {
                    MathNode.Symbol(parseDelimiterToken())
                }

                "begin" -> parseEnvironment()

                "quad" -> MathNode.Space(0.9f)
                "qquad" -> MathNode.Space(1.6f)
                "limits", "nolimits", "displaystyle", "textstyle", "scriptstyle" -> MathNode.Space(0f)

                else -> {
                    val bigOp = BIG_OPERATORS[cmd]
                    if (bigOp != null) {
                        MathNode.BigOp(bigOp)
                    } else if (cmd in FUNCTION_NAMES) {
                        MathNode.Text(cmd)
                    } else {
                        val sym = SYMBOLS[cmd]
                        if (sym != null) {
                            val padded = if (cmd in PADDED_RELATION_COMMANDS) " $sym " else sym
                            MathNode.Symbol(padded, italic = false)
                        } else {
                            MathNode.Text(cmd)
                        }
                    }
                }
            }
        }

        private fun parseDelimiterToken(): String {
            skipWhitespace()
            if (pos >= src.length) return ""
            if (src[pos] == '.') {
                pos++
                return ""
            }
            if (src[pos] == '\\') {
                pos++
                if (pos >= src.length) return ""
                if (!src[pos].isLetter()) {
                    val c = src[pos++]
                    return c.toString()
                }
                val start = pos
                while (pos < src.length && src[pos].isLetter()) pos++
                val name = src.substring(start, pos)
                return SYMBOLS[name] ?: name
            }
            return src[pos++].toString()
        }

        private fun parseEnvironment(): MathNode {
            val envName = parseRawBracedText().trim()
            val endTag = "\\end{$envName}"
            val endIdx = src.indexOf(endTag, pos)
            val bodyRaw = if (endIdx != -1) {
                val content = src.substring(pos, endIdx)
                pos = endIdx + endTag.length
                content
            } else {
                val content = src.substring(pos)
                pos = src.length
                content
            }

            val rowStrings = bodyRaw.split("\\\\")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val parsedRows = rowStrings.map { rowStr ->
                rowStr.split("&").map { cell ->
                    Parser(cell.trim()).parseExpression()
                }
            }

            val (leftDelim, rightDelim, alignLeft) = when (envName) {
                "pmatrix" -> Triple("(", ")", false)
                "bmatrix" -> Triple("[", "]", false)
                "Bmatrix" -> Triple("{", "}", false)
                "vmatrix" -> Triple("|", "|", false)
                "Vmatrix" -> Triple("‖", "‖", false)
                "cases", "dcases" -> Triple("{", "", true)
                "aligned", "align", "align*", "gathered", "gather", "split" -> Triple("", "", true)
                else -> Triple("", "", false)
            }

            return MathNode.Matrix(
                leftDelim = leftDelim,
                rightDelim = rightDelim,
                rows = parsedRows,
                alignLeft = alignLeft
            )
        }

        private fun applyBold(node: MathNode): MathNode = when (node) {
            is MathNode.Symbol -> node.copy(bold = true, italic = false)
            is MathNode.Row -> MathNode.Row(node.children.map(::applyBold))
            else -> node
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }

    private val PADDED_RELATION_COMMANDS = setOf(
        "le", "leq", "leqslant", "ge", "geq", "geqslant", "ne", "neq",
        "approx", "simeq", "sim", "cong", "equiv", "propto", "ll", "gg",
        "in", "notin", "subset", "supset", "subseteq", "supseteq",
        "to", "rightarrow", "leftarrow", "leftrightarrow", "Rightarrow",
        "Leftarrow", "Leftrightarrow", "implies", "iff", "mapsto",
        "pm", "mp", "times", "div", "cup", "cap", "oplus", "otimes"
    )
}
