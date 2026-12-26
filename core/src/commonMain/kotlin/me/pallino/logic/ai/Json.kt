package me.pallino.logic.ai

/**
 * The little JSON that talking to an AI service takes, on every platform: org.json is only Android's, and a library would
 * weigh on the browser more than the rest of this module. Objects are maps, arrays lists, numbers doubles once read.
 */
internal object Json {
    fun write(value: Any?): String = buildString { write(value) }

    /** The value [text] is; throws [IllegalArgumentException] when it isn't one JSON value and nothing else. */
    fun read(text: String): Any? = Reader(text).whole()

    private fun StringBuilder.write(value: Any?) {
        when (value) {
            null -> append("null")
            is Boolean, is Int -> append(value.toString())
            is String -> quote(value)
            is List<*> -> {
                append('[')
                value.forEachIndexed { i, item -> if (i > 0) append(','); write(item) }
                append(']')
            }
            is Map<*, *> -> {
                append('{')
                value.entries.forEachIndexed { i, (key, item) -> if (i > 0) append(','); quote(key as String); append(':'); write(item) }
                append('}')
            }
            else -> throw IllegalArgumentException("Not JSON")
        }
    }

    private fun StringBuilder.quote(text: String) {
        append('"')
        for (c in text) when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c == '\n' -> append("\\n")
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
        append('"')
    }

    private class Reader(private val text: String) {
        private var at = 0

        fun whole(): Any? = value(0).also {
            peek()
            if (at < text.length) fail()
        }

        private fun fail(): Nothing = throw IllegalArgumentException("Not JSON at $at")

        /** The next character that isn't a space, still to take. */
        private fun peek(): Char {
            while (at < text.length && text[at] in " \t\r\n") at++
            return if (at < text.length) text[at] else END
        }

        private fun take(c: Char) = if (peek() == c) at++ else fail()

        private fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail()
            return when (peek()) {
                '{' -> buildMap { items('}') { val key = string(); take(':'); put(key, value(depth + 1)) } }
                '[' -> buildList { items(']') { add(value(depth + 1)) } }
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> number()
            }
        }

        /** What is between a bracket and [close], with a comma between one [item] and the next. */
        private fun items(close: Char, item: () -> Unit) {
            at++
            if (peek() == close) { at++; return }
            while (true) {
                item()
                if (peek() == close) { at++; return }
                take(',')
            }
        }

        private fun <T> word(word: String, value: T): T {
            if (!text.startsWith(word, at)) fail()
            at += word.length
            return value
        }

        private fun number(): Double {
            val found = NUMBER.matchAt(text, at) ?: fail()
            at += found.value.length
            return found.value.toDouble()
        }

        private fun string(): String {
            take('"')
            return buildString {
                while (true) {
                    val c = if (at < text.length) text[at++] else fail()
                    when {
                        c == '"' -> return@buildString
                        c == '\\' -> append(escaped())
                        c < ' ' -> fail()
                        else -> append(c)
                    }
                }
            }
        }

        private fun escaped(): Char = when (val c = if (at < text.length) text[at++] else fail()) {
            '"', '\\', '/' -> c
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> {
                val hex = text.substring(at, minOf(at + 4, text.length))
                if (hex.length < 4 || hex.any { it !in "0123456789abcdefABCDEF" }) fail()
                at += 4
                hex.toInt(16).toChar()
            }
            else -> fail()
        }
    }

    private const val END = '\u0000'

    /** Far more than any answer has: past this it isn't one. */
    private const val MAX_DEPTH = 64
    private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
}
