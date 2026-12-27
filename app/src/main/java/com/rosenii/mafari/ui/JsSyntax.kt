/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.ui

/** 脚本编辑器用的轻量 JavaScript 词法扫描（只为上色，不做语法校验）。纯 Kotlin。 */
internal object JsSyntax {

    enum class Kind { Comment, Str, Number, Keyword, Literal, Function, Regex }

    class Token(val start: Int, val end: Int, val kind: Kind)

    private val keywords = setOf(
        "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default",
        "delete", "do", "else", "export", "extends", "finally", "for", "from", "function", "if", "import",
        "in", "instanceof", "let", "new", "of", "return", "static", "super", "switch", "this", "throw",
        "try", "typeof", "var", "void", "while", "with", "yield",
    )
    private val literals = setOf("true", "false", "null", "undefined", "NaN", "Infinity")

    private fun isIdStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isIdPart(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    fun tokenize(src: CharSequence): List<Token> {
        val out = ArrayList<Token>()
        val n = src.length
        var i = 0
        // 「/」在值之后是除号，否则是正则开头
        var afterValue = false
        fun at(k: Int) = if (k < n) src[k] else '\u0000'
        while (i < n) {
            val c = src[i]
            val start = i
            when {
                c.isWhitespace() -> i++
                c == '/' && at(i + 1) == '/' -> {
                    while (i < n && src[i] != '\n') i++
                    out += Token(start, i, Kind.Comment)
                }
                c == '/' && at(i + 1) == '*' -> {
                    i += 2
                    while (i < n && !(src[i] == '*' && at(i + 1) == '/')) i++
                    i = minOf(n, i + 2)
                    out += Token(start, i, Kind.Comment)
                }
                c == '"' || c == '\'' || c == '`' -> {
                    i++
                    // 普通字符串到行尾为止（没写完时不把后面整篇染色），模板字符串可跨行
                    while (i < n && src[i] != c && (c == '`' || src[i] != '\n')) i += if (src[i] == '\\') 2 else 1
                    if (i < n && src[i] == c) i++
                    i = minOf(i, n)
                    out += Token(start, i, Kind.Str)
                    afterValue = true
                }
                c == '/' && !afterValue -> {
                    var k = i + 1
                    var inClass = false
                    while (k < n && src[k] != '\n' && (inClass || src[k] != '/')) {
                        when (src[k]) {
                            '\\' -> k++
                            '[' -> inClass = true
                            ']' -> inClass = false
                        }
                        k++
                    }
                    if (k < n && src[k] == '/') {
                        k++
                        while (k < n && src[k].isLetter()) k++
                        out += Token(start, k, Kind.Regex)
                        i = k
                        afterValue = true
                    } else {
                        i++
                    }
                }
                c.isDigit() -> {
                    while (i < n && (src[i].isLetterOrDigit() || src[i] == '.' || src[i] == '_')) i++
                    out += Token(start, i, Kind.Number)
                    afterValue = true
                }
                isIdStart(c) -> {
                    while (i < n && isIdPart(src[i])) i++
                    val word = src.substring(start, i)
                    // obj.default / obj.delete 这类属性名不算关键字
                    val property = start > 0 && src[start - 1] == '.'
                    var k = i
                    while (k < n && (src[k] == ' ' || src[k] == '\t')) k++
                    val kind = when {
                        !property && word in keywords -> Kind.Keyword
                        !property && word in literals -> Kind.Literal
                        at(k) == '(' -> Kind.Function
                        else -> null
                    }
                    if (kind != null) out += Token(start, i, kind)
                    afterValue = kind != Kind.Keyword || word == "this" || word == "super"
                }
                else -> {
                    afterValue = c == ')' || c == ']' || c == '}'
                    i++
                }
            }
        }
        return out
    }

    /** 回车后的自动缩进：沿用上一行缩进，上一行以 { ( [ 结尾时再缩两格 */
    fun indentFor(previousLine: CharSequence): String {
        val base = previousLine.takeWhile { it == ' ' || it == '\t' }.toString()
        val last = previousLine.trimEnd().lastOrNull()
        return if (last == '{' || last == '(' || last == '[') "$base  " else base
    }
}
