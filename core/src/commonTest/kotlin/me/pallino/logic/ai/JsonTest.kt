package me.pallino.logic.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JsonTest {
    @Test fun whatIsWrittenIsReadBack() {
        val text = "\"Riga\"\n\tC:\\dir\u0001 à 🙂 </script> \u2028"
        val value = mapOf("a" to listOf("x", null, true, false, emptyList<Any>(), emptyMap<String, Any>()), text to text)
        assertEquals(value, Json.read(Json.write(value)))
        assertEquals("""{"a":[1,"\"\\\n\u0001"]}""", Json.write(mapOf("a" to listOf(1, "\"\\\n\u0001"))))
    }

    @Test fun everyKindOfValueIsRead() {
        assertEquals(
            mapOf("n" to listOf(0.0, -1.5, 1200.0), "s" to "é🙂/\b\u000C\r\n\t\"\\", "o" to mapOf("x" to null)),
            Json.read(" { \"n\" : [0, -1.5 ,12e2],\r\n\t\"s\":\"\\u00e9\\uD83D\\uDE42\\/\\b\\f\\r\\n\\t\\\"\\\\\",\"o\":{\"x\":null} } "),
        )
        assertEquals("", Json.read("\"\""))
    }

    @Test fun whatIsNotJsonIsRefused() {
        val not = listOf(
            "", " ", "<html>captive portal</html>", "{", "[1,]", "[1 2]", "{\"a\":1,}", "{\"a\" 1}", "{a:1}", "{\"a\":1} x", "[] []", "\"open",
            "\"a\nb\"", "\"\\x\"", "\"\\u12", "\"\\u+123\"", "01", "1.", "+1", "NaN", "tru", "nul", "'a'", "\"\\", "[".repeat(100) + "]".repeat(100),
            "\u0000", "{}\u0000",
        )
        not.forEach { text -> assertFailsWith<IllegalArgumentException>(text) { Json.read(text) } }
    }
}
