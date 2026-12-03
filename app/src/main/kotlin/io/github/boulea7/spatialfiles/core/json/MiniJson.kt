package io.github.boulea7.spatialfiles.core.json

/** JSON 解析失败（含位置）；持久化层据此走 .bak / 隔离恢复。 */
class JsonParseException(message: String, val position: Int) :
    RuntimeException("JSON parse error at $position: $message")

/**
 * 最小 JSON 编解码器（纯 Kotlin/JVM，无第三方依赖、无编译器插件）。
 *
 * 支持对象（`LinkedHashMap<String, Any?>`，保序）、数组（`List<Any?>`）、
 * 字符串（完整转义与 `\uXXXX`）、整数（Long）、浮点（Double）、布尔、null。
 * 持久化模型全部由 [io.github.boulea7.spatialfiles.core.persistence] 的
 * Codec 显式映射，不依赖反射或序列化插件；损坏输入抛 [JsonParseException]，
 * 由原子存储的主文件 → `.bak` → 隔离恢复链处理。
 */
object MiniJson {

    fun parse(text: String): Any? = Parser(text).parseValue()

    fun parseObject(text: String): Map<String, Any?> {
        val value = parse(text)
        @Suppress("UNCHECKED_CAST")
        return (value as? Map<String, Any?>)
            ?: throw JsonParseException("root value is not a JSON object", 0)
    }

    fun stringify(value: Any?, pretty: Boolean = false): String =
        Writer(pretty).write(value)

    // ---- 类型化访问器（Codec 用） ----

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.obj(key: String): Map<String, Any?>? =
        this[key] as? Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    fun Map<String, Any?>.arr(key: String): List<Any?>? =
        this[key] as? List<Any?>

    fun Map<String, Any?>.str(key: String, default: String = ""): String =
        (this[key] as? String) ?: default

    fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
        (this[key] as? Number)?.toInt() ?: default

    fun Map<String, Any?>.long(key: String, default: Long = 0L): Long =
        (this[key] as? Number)?.toLong() ?: default

    fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
        (this[key] as? Boolean) ?: default

    fun Map<String, Any?>.nullableLong(key: String): Long? =
        (this[key] as? Number)?.toLong()
}

private class Parser(private val text: String) {
    private var index: Int = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (index >= text.length) throw error("unexpected end of input")
        return when (text[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            '-', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> parseNumber()
            else -> throw error("unexpected character '${text[index]}'")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        expect('{')
        val result = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return result
        }
        while (true) {
            skipWhitespace()
            if (peek() != '"') throw error("expected string key")
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseValue()
            result[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> {
                    index++
                    continue
                }
                '}' -> {
                    index++
                    return result
                }
                else -> throw error("expected ',' or '}'")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val result = ArrayList<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return result
        }
        while (true) {
            result += parseValue()
            skipWhitespace()
            when (peek()) {
                ',' -> {
                    index++
                    continue
                }
                ']' -> {
                    index++
                    return result
                }
                else -> throw error("expected ',' or ']'")
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < text.length) {
            val c = text[index++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= text.length) throw error("unterminated escape")
                    when (val escaped = text[index++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (index + 4 > text.length) throw error("bad unicode escape")
                            val hex = text.substring(index, index + 4)
                            val code = hex.toIntOrNull(16)
                                ?: throw error("bad unicode escape '\\u$hex'")
                            sb.append(code.toChar())
                            index += 4
                        }
                        else -> throw error("bad escape '\\$escaped'")
                    }
                }
                else -> sb.append(c)
            }
        }
        throw error("unterminated string")
    }

    private fun parseLiteral(literal: String, value: Any?): Any? {
        if (!text.startsWith(literal, index)) throw error("expected '$literal'")
        index += literal.length
        return value
    }

    private fun parseNumber(): Any {
        val start = index
        if (peek() == '-') index++
        while (index < text.length && text[index] in "0123456789") index++
        var isFloating = false
        if (index < text.length && text[index] == '.') {
            isFloating = true
            index++
            if (index >= text.length || text[index] !in "0123456789") throw error("bad number fraction")
            while (index < text.length && text[index] in "0123456789") index++
        }
        if (index < text.length && (text[index] == 'e' || text[index] == 'E')) {
            isFloating = true
            index++
            if (index < text.length && (text[index] == '+' || text[index] == '-')) index++
            if (index >= text.length || text[index] !in "0123456789") throw error("bad number exponent")
            while (index < text.length && text[index] in "0123456789") index++
        }
        val raw = text.substring(start, index)
        return if (isFloating) raw.toDouble() else raw.toLong()
    }

    private fun skipWhitespace() {
        while (index < text.length && text[index].isWhitespace()) index++
    }

    private fun peek(): Char = if (index < text.length) text[index] else throw error("unexpected end")

    private fun expect(expected: Char) {
        if (index >= text.length || text[index] != expected) {
            throw error("expected '$expected' but got '${if (index < text.length) text[index] else "end"}'")
        }
        index++
    }

    private fun error(message: String): JsonParseException = JsonParseException(message, index)
}

private class Writer(private val pretty: Boolean) {
    private val sb = StringBuilder()
    private var indentLevel = 0

    fun write(value: Any?): String {
        writeValue(value)
        return sb.toString()
    }

    private fun writeValue(value: Any?) {
        when (value) {
            null -> sb.append("null")
            is String -> writeString(value)
            is Boolean -> sb.append(value.toString())
            is Long -> sb.append(value.toString())
            is Int -> sb.append(value.toString())
            is Short -> sb.append(value.toString())
            is Byte -> sb.append(value.toString())
            is Double -> writeDouble(value)
            is Float -> writeDouble(value.toDouble())
            is Map<*, *> -> writeObject(value)
            is Iterable<*> -> writeArray(value)
            is Array<*> -> writeArray(value.toList())
            else -> writeString(value.toString())
        }
    }

    private fun writeObject(map: Map<*, *>) {
        if (map.isEmpty()) {
            sb.append("{}")
            return
        }
        sb.append('{')
        indentLevel++
        var first = true
        for ((key, value) in map) {
            if (!first) sb.append(',')
            first = false
            newline()
            writeString(key.toString())
            sb.append(':')
            if (pretty) sb.append(' ')
            writeValue(value)
        }
        indentLevel--
        newline()
        sb.append('}')
    }

    private fun writeArray(items: Iterable<*>) {
        val list = items.toList()
        if (list.isEmpty()) {
            sb.append("[]")
            return
        }
        sb.append('[')
        indentLevel++
        var first = true
        for (item in list) {
            if (!first) sb.append(',')
            first = false
            newline()
            writeValue(item)
        }
        indentLevel--
        newline()
        sb.append(']')
    }

    private fun newline() {
        if (pretty) {
            sb.append('\n')
            sb.append("  ".repeat(indentLevel))
        }
    }

    private fun writeDouble(value: Double) {
        if (value.isNaN() || value.isInfinite()) {
            sb.append("null")
            return
        }
        sb.append(value.toString())
    }

    private fun writeString(value: String) {
        sb.append('"')
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (c.code < 0x20) {
                        sb.append("\\u%04x".format(c.code))
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        sb.append('"')
    }
}
