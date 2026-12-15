package code

// kotlin source cut in coloured bits. the slides show code and so do the reels

enum class TokenType {
    KEYWORD, STRING, NUMBER, COMMENT, ANNOTATION, FUNCTION_CALL, PUNCTUATION, PLAIN
}

data class Token(val text: String, val type: TokenType)

private val kotlinKeywords = setOf(
    "fun", "val", "var", "if", "else", "when", "for", "while", "do",
    "return", "class", "object", "interface", "package", "import",
    "is", "as", "in", "null", "true", "false", "this", "super",
    "override", "open", "abstract", "sealed", "data", "enum",
    "companion", "private", "protected", "internal", "public",
    "inline", "suspend", "lateinit", "by", "get", "set",
    "try", "catch", "finally", "throw", "break", "continue",
    "typealias", "typeof", "const", "it", "apply", "also", "let", "run", "with",
)

private val punctuation = setOf(
    '(', ')', '{', '}', '[', ']', '.', ',', ';', ':', '=', '+', '-', '*', '/', '<', '>', '!', '&', '|', '?',
)

fun tokenizeKotlin(line: String): List<Token> {
    val tokens = mutableListOf<Token>()
    var i = 0

    while (i < line.length) {
        // line comment
        if (i + 1 < line.length && line[i] == '/' && line[i + 1] == '/') {
            tokens.add(Token(line.substring(i), TokenType.COMMENT))
            break
        }
        // string literal
        if (line[i] == '"') {
            val sb = StringBuilder("\"")
            i++
            while (i < line.length && line[i] != '"') {
                if (line[i] == '\\' && i + 1 < line.length) {
                    sb.append(line[i])
                    i++
                }
                sb.append(line[i])
                i++
            }
            if (i < line.length) {
                sb.append('"')
                i++
            }
            tokens.add(Token(sb.toString(), TokenType.STRING))
            continue
        }
        // annotation
        if (line[i] == '@') {
            val sb = StringBuilder("@")
            i++
            while (i < line.length && (line[i].isLetterOrDigit() || line[i] == '_')) {
                sb.append(line[i])
                i++
            }
            tokens.add(Token(sb.toString(), TokenType.ANNOTATION))
            continue
        }
        // number
        if (line[i].isDigit() || (line[i] == '.' && i + 1 < line.length && line[i + 1].isDigit())) {
            val sb = StringBuilder()
            while (i < line.length && (line[i].isLetterOrDigit() || line[i] == '.' || line[i] == '_')) {
                sb.append(line[i])
                i++
            }
            // trailing f/L/etc already captured by isLetterOrDigit
            tokens.add(Token(sb.toString(), TokenType.NUMBER))
            continue
        }
        // word (identifier or keyword)
        if (line[i].isLetter() || line[i] == '_') {
            val sb = StringBuilder()
            while (i < line.length && (line[i].isLetterOrDigit() || line[i] == '_')) {
                sb.append(line[i])
                i++
            }
            val word = sb.toString()
            val type = when {
                word in kotlinKeywords -> TokenType.KEYWORD
                i < line.length && line[i] == '(' -> TokenType.FUNCTION_CALL
                else -> TokenType.PLAIN
            }
            tokens.add(Token(word, type))
            continue
        }
        // punctuation
        if (line[i] in punctuation) {
            tokens.add(Token(line[i].toString(), TokenType.PUNCTUATION))
            i++
            continue
        }
        // whitespace and anything else
        val sb = StringBuilder()
        while (i < line.length && !line[i].isLetterOrDigit() && line[i] != '_' && line[i] != '"' && line[i] != '@' && line[i] != '/' && line[i] !in punctuation) {
            sb.append(line[i])
            i++
        }
        if (sb.isNotEmpty()) {
            tokens.add(Token(sb.toString(), TokenType.PLAIN))
        }
    }
    return tokens
}

/** Many lines at once. A block comment can run over a few of them, one line alone cant know that. */
fun tokenizeKotlin(lines: List<String>): List<List<Token>> {
    var inComment = false
    return lines.map { line ->
        val opens = !inComment && line.trimStart().startsWith("/*")
        if (!inComment && !opens) return@map tokenizeKotlin(line)
        inComment = !line.contains("*/")
        listOf(Token(line, TokenType.COMMENT))
    }
}
