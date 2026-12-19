package com.bot.telegram.constructor.ui.studio

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import com.bot.telegram.constructor.model.BotLanguage

internal class CodeColors(language: BotLanguage, val dark: Boolean) : VisualTransformation {
    private val keywords = when (language) {
        BotLanguage.PYTHON -> setOf(
            "import", "from", "as", "def", "async", "await", "return", "if", "else", "elif",
            "try", "except", "class", "True", "False", "None", "raise", "print", "while", "for"
        )
        BotLanguage.CPP -> setOf(
            "int", "char", "bool", "float", "double", "void", "auto", "class", "struct",
            "template", "typename", "public", "private", "protected", "virtual", "const",
            "constexpr", "std", "include", "return", "if", "else", "for", "while", "do",
            "namespace", "using", "new", "delete", "true", "false", "nullptr", "static"
        )
    }

    private val token = Regex("""("[^"\n]*"|'[^'\n]*'|//.*|#.*|/\*.*?\*/|\b[a-zA-Z_][a-zA-Z0-9_]*\b|@[a-zA-Z_][a-zA-Z0-9_.]*|\$[a-zA-Z_][a-zA-Z0-9_]*)""")
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length > 90000) return TransformedText(text, OffsetMapping.Identity)
        val raw = text.text
        val annotated = buildAnnotatedString {
            append(text)
            token.findAll(raw).forEach { match ->
                val v = match.value
                val range = match.range
                when {
                    v.startsWith("#") || v.startsWith("//") || v.startsWith("/*") -> {
                        addStyle(SpanStyle(color = if (dark) Color(0xFF6A9955) else Color(0xFF517340)), range.first, range.last + 1)
                    }
                    v.startsWith("\"") || v.startsWith("'") -> {
                        addStyle(SpanStyle(color = if (dark) Color(0xFFCE9178) else Color(0xFF9D482A)), range.first, range.last + 1)
                    }
                    v.startsWith("@") || v.startsWith("$") -> {
                        addStyle(SpanStyle(color = if (dark) Color(0xFFDCDCAA) else Color(0xFF815F13)), range.first, range.last + 1)
                    }
                    keywords.contains(v) -> {
                        addStyle(SpanStyle(color = if (dark) Color(0xFFC586C0) else Color(0xFF772E91)), range.first, range.last + 1)
                    }
                    v == "types" || v == "message" || v == "call" || v == "router" || v == "dp" || v == "bot" || v == "ctx" || v == "telegram" || v == "botClient" -> {
                        addStyle(SpanStyle(color = if (dark) Color(0xFF4EC9B0) else Color(0xFF00665E)), range.first, range.last + 1)
                    }
                }
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

