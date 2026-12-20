package com.ouac.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * 轻量多语言语法高亮器（内置实现，不依赖第三方库）。
 *
 * 思路：按语言构建一条带命名分组的正则，一次性把源码切成 token，
 * 再按 token 类型套用不同颜色，生成 AnnotatedString。
 * 注释/字符串放在 alternation 最前，避免其内部关键字被误着色。
 */
object CodeHighlighter {

    /** 科技风霓虹色板（深色代码卡背景上使用） */
    object Colors {
        val Keyword = Color(0xFFFF7EB3)   // 品红
        val String = Color(0xFF7EE787)    // 绿
        val Comment = Color(0xFF7D8590)   // 灰
        val Number = Color(0xFFFFB86C)    // 橙
        val Function = Color(0xFF79C0FF)  // 蓝
        val Type = Color(0xFF56D4DD)      // 青
        val Annotation = Color(0xFFF2CC60) // 黄
        val Tag = Color(0xFFFF7B72)       // 红（HTML 标签）
        val Plain = Color(0xFFE6EDF3)     // 默认前景
    }

    private data class LangProfile(
        val keywords: List<String>,
        val lineComment: String? = null,
        val blockComment: Pair<String, String>? = null,
        val quotes: List<Char> = listOf('"', '\''),
        val htmlTags: Boolean = false
    )

    private val commonKw = listOf(
        "if", "else", "for", "while", "do", "break", "continue", "return",
        "true", "false", "null", "None", "True", "False", "and", "or", "not",
        "in", "is", "new", "this", "self", "super", "try", "catch", "except",
        "throw", "finally", "switch", "case", "default", "import", "from",
        "as", "package", "public", "private", "protected", "static", "final",
        "const", "let", "var", "fun", "def", "class", "object", "interface",
        "enum", "struct", "type", "void", "int", "long", "float", "double",
        "bool", "boolean", "string", "str", "char", "byte", "suspend", "override",
        "async", "await", "yield", "lambda", "with", "print", "pass", "raise",
        "elif", "then", "fi", "esac", "function", "export", "local", "echo"
    )

    private fun profile(lang: String): LangProfile = when (lang) {
        "py", "python" -> LangProfile(
            commonKw + listOf("print", "range", "len", "dict", "list", "set", "tuple", "lambda", "yield", "global", "nonlocal", "assert"),
            lineComment = "#", quotes = listOf('"', '\'', '`')
        )
        "js", "javascript", "ts", "typescript", "jsx", "tsx" -> LangProfile(
            commonKw + listOf("function", "arrow", "export", "default", "typeof", "instanceof", "delete", "void", "Promise", "console"),
            lineComment = "//", blockComment = "/*" to "*/", quotes = listOf('"', '\'', '`')
        )
        "java", "kt", "kotlin", "scala" -> LangProfile(
            commonKw + listOf("when", "where", "data", "sealed", "companion", "lateinit", "val", "var", "constructor", "init"),
            lineComment = "//", blockComment = "/*" to "*/"
        )
        "c", "cpp", "c++", "cc", "h", "hpp", "cs", "go", "rs", "rust", "swift", "php" -> LangProfile(
            commonKw + listOf("include", "define", "typedef", "sizeof", "unsigned", "signed", "volatile", "namespace", "template", "typename", "operator", "mutable", "impl", "fn", "pub", "use", "match", "defer", "chan", "select"),
            lineComment = "//", blockComment = "/*" to "*/"
        )
        "sh", "bash", "shell", "zsh" -> LangProfile(
            commonKw + listOf("then", "fi", "elif", "do", "done", "esac", "elif", "printf", "read", "set", "source", "alias"),
            lineComment = "#", quotes = listOf('"', '\'')
        )
        "sql" -> LangProfile(
            listOf("select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table", "drop", "alter", "join", "left", "right", "inner", "outer", "on", "group", "by", "order", "having", "limit", "as", "and", "or", "not", "null", "distinct", "union", "all"),
            lineComment = "--", blockComment = "/*" to "*/"
        )
        "html", "xml", "svg" -> LangProfile(
            emptyList(), blockComment = "<!--" to "-->", quotes = listOf('"', '\''), htmlTags = true
        )
        "css", "scss" -> LangProfile(
            listOf("important", "inherit", "initial", "unset"), blockComment = "/*" to "*/", quotes = listOf('"', '\'')
        )
        "json" -> LangProfile(emptyList(), quotes = listOf('"'))
        "yaml", "yml" -> LangProfile(emptyList(), lineComment = "#", quotes = listOf('"', '\''))
        else -> LangProfile(commonKw, lineComment = "//", blockComment = "/*" to "*/")
    }

    /** 归一化语言别名 */
    fun normalizeLang(raw: String): String = raw.trim().lowercase().let {
        when (it) {
            "py" -> "python"
            "js" -> "javascript"
            "ts" -> "typescript"
            "kt" -> "kotlin"
            "c++" -> "cpp"
            "shell" -> "bash"
            else -> it
        }
    }

    /** 是否为可运行语言 */
    fun isRunnable(lang: String): Boolean = normalizeLang(lang) in setOf(
        "python", "javascript", "bash", "html", "json"
    )

    /** 运行所用的解释器和文件扩展名 */
    fun runnerFor(lang: String): Pair<String, String>? = when (normalizeLang(lang)) {
        "python" -> "python3" to "py"
        "javascript", "typescript" -> "node" to "js"
        "bash" -> "sh" to "sh"
        else -> null
    }

    /** 已编译正则缓存：避免代码块每次重组都重新编译（卡顿主因之一） */
    private val regexCache = mutableMapOf<String, Regex>()

    private fun cachedRegex(lang: String): Regex {
        val key = normalizeLang(lang)
        return regexCache[key] ?: buildRegex(profile(key)).also { regexCache[key] = it }
    }

    /** 高亮结果缓存：相同 code+lang 直接复用 AnnotatedString（滚动重组时热点） */
    private val highlightCache = object : LinkedHashMap<Pair<String, String>, AnnotatedString>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, AnnotatedString>?): Boolean = size > 128
    }

    /** 代码块拆分缓存：相同文本避免重复跑正则 */
    private val parseCache = object : LinkedHashMap<String, List<Block>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Block>>?): Boolean = size > 128
    }

    private fun buildRegex(p: LangProfile): Regex {
        val parts = mutableListOf<String>()
        p.blockComment?.let { (a, b) -> parts.add("(?<comment>${Regex.escape(a)}[\\s\\S]*?${Regex.escape(b)})") }
        p.lineComment?.let { parts.add("(?<comment>${Regex.escape(it)}[^\\n]*)") }
        // HTML 标签：<tag ...> 与 </tag>
        if (p.htmlTags) parts.add("(?<tag></?[A-Za-z][A-Za-z0-9.-]*)")
        // 字符串
        val quoteAlternatives = p.quotes.joinToString("|") { q ->
            "${Regex.escape(q.toString())}(?:\\\\.|[^${Regex.escape(q.toString())}\\\\\\n])*${Regex.escape(q.toString())}"
        }
        parts.add("(?<string>$quoteAlternatives)")
        parts.add("(?<number>\\b\\d[\\d_A-Fa-f.]*\\b)")
        parts.add("(?<annotation>@[A-Za-z_]\\w*)")
        if (p.keywords.isNotEmpty()) {
            parts.add("(?<keyword>\\b(?:${p.keywords.joinToString("|") { Regex.escape(it) }})\\b)")
        }
        parts.add("(?<func>\\b[A-Za-z_]\\w*(?=\\s*\\())")
        parts.add("(?<type>\\b[A-Z][A-Za-z0-9_]*\\b)")
        return Regex(parts.joinToString("|"), RegexOption.MULTILINE)
    }

    /** 对源码做语法高亮（带缓存） */
    fun highlight(code: String, lang: String): AnnotatedString {
        val key = code to normalizeLang(lang)
        highlightCache[key]?.let { return it }
        val regex = cachedRegex(lang)
        val result = buildAnnotatedString {
            var last = 0
            for (m in regex.findAll(code)) {
                val start = m.range.first
                val end = m.range.last + 1
                if (start > last) append(code.substring(last, start))
                val style = when {
                    m.groups["comment"] != null -> SpanStyle(color = Colors.Comment, fontStyle = FontStyle.Italic)
                    m.groups["string"] != null -> SpanStyle(color = Colors.String)
                    m.groups["number"] != null -> SpanStyle(color = Colors.Number)
                    m.groups["annotation"] != null -> SpanStyle(color = Colors.Annotation)
                    m.groups["keyword"] != null -> SpanStyle(color = Colors.Keyword, fontWeight = FontWeight.Bold)
                    m.groups["tag"] != null -> SpanStyle(color = Colors.Tag, fontWeight = FontWeight.Bold)
                    m.groups["func"] != null -> SpanStyle(color = Colors.Function)
                    m.groups["type"] != null -> SpanStyle(color = Colors.Type)
                    else -> SpanStyle(color = Colors.Plain)
                }
                withStyle(style) { append(m.value) }
                last = end
            }
            if (last < code.length) append(code.substring(last))
        }
        highlightCache[key] = result
        return result
    }

    /** 消息内容拆分为：普通文本段与代码块段 */
    sealed class Block {
        data class Text(val content: String) : Block()
        data class Code(val lang: String, val code: String) : Block()
    }

    fun parseMessage(text: String): List<Block> {
        parseCache[text]?.let { return it }
        val result = mutableListOf<Block>()
        val regex = Regex("```([\\w+#.-]*)[ \\t]*\\n?([\\s\\S]*?)```")
        var last = 0
        for (m in regex.findAll(text)) {
            if (m.range.first > last) {
                result.add(Block.Text(text.substring(last, m.range.first)))
            }
            val lang = m.groupValues[1]
            val code = m.groupValues[2].trimEnd('\n')
            result.add(Block.Code(lang, code))
            last = m.range.last + 1
        }
        if (last < text.length) result.add(Block.Text(text.substring(last)))
        if (result.isEmpty()) result.add(Block.Text(text))
        parseCache[text] = result
        return result
    }
}
