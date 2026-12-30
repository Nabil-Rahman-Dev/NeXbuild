package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.SyntaxAnnotation
import com.example.ui.theme.SyntaxComment
import com.example.ui.theme.SyntaxKeyword
import com.example.ui.theme.SyntaxNumber
import com.example.ui.theme.SyntaxString
import com.example.ui.theme.SyntaxType
import com.example.ui.theme.SyntaxXmlAttr
import com.example.ui.theme.SyntaxXmlTag

object SyntaxHighlighter {

    private val kotlinKeywords = Regex(
        """\b(package|import|class|interface|object|fun|val|var|return|if|else|when|for|while|do|try|catch|finally|throw|override|private|public|protected|internal|sealed|data|enum|suspend|inline|lateinit|companion|by|lazy|true|false|null|this|super|is|as|in|out|typeof)\b"""
    )
    private val javaKeywords = Regex(
        """\b(package|import|public|private|protected|class|interface|extends|implements|static|final|void|return|if|else|switch|case|for|while|try|catch|finally|throw|new|true|false|null|this|super|boolean|int|long|double|float)\b"""
    )
    private val typePattern = Regex("""\b[A-Z][A-Za-z0-9_]*\b""")
    private val annotationPattern = Regex("""@[A-Za-z][A-Za-z0-9_]*""")
    private val stringPattern = Regex(""""(?:\\.|[^"\\])*"""")
    private val numberPattern = Regex("""\b\d+(?:\.\d+)?[fFLl]?\b""")
    private val lineCommentPattern = Regex("""//.*$""", RegexOption.MULTILINE)
    private val blockCommentPattern = Regex("""/\*[\s\S]*?\*/""")
    private val xmlTagPattern = Regex("""</?[A-Za-z][A-Za-z0-9_:\-\.]*|\s*/?>""")
    private val xmlAttrPattern = Regex("""\b[A-Za-z_][A-Za-z0-9_:\-]*=""")
    private val xmlCommentPattern = Regex("""<!--[\s\S]*?-->""")
    private val jsonKeyPattern = Regex(""""[^"]+"\s*:""")

    fun highlight(code: String, extension: String): AnnotatedString {
        return buildAnnotatedString {
            append(code)
            addStyle(SpanStyle(color = NexTextPrimary), 0, code.length)

            when (extension.lowercase()) {
                "xml" -> {
                    xmlTagPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxXmlTag, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                    }
                    xmlAttrPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxXmlAttr), it.range.first, it.range.last)
                    }
                    stringPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxString), it.range.first, it.range.last + 1)
                    }
                    xmlCommentPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                    }
                }
                "json" -> {
                    stringPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxString), it.range.first, it.range.last + 1)
                    }
                    jsonKeyPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxXmlAttr), it.range.first, it.range.last)
                    }
                    numberPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxNumber), it.range.first, it.range.last + 1)
                    }
                    Regex("""\b(true|false|null)\b""").findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxKeyword, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                    }
                }
                else -> {
                    val kw = if (extension.equals("java", true)) javaKeywords else kotlinKeywords
                    typePattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxType), it.range.first, it.range.last + 1)
                    }
                    kw.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxKeyword, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
                    }
                    annotationPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxAnnotation), it.range.first, it.range.last + 1)
                    }
                    numberPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxNumber), it.range.first, it.range.last + 1)
                    }
                    stringPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxString), it.range.first, it.range.last + 1)
                    }
                    blockCommentPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                    }
                    lineCommentPattern.findAll(code).forEach {
                        addStyle(SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
                    }
                }
            }
        }
    }
}
