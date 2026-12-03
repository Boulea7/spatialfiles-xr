package io.github.boulea7.spatialfiles.core.json

import io.github.boulea7.spatialfiles.core.json.MiniJson.arr
import io.github.boulea7.spatialfiles.core.json.MiniJson.bool
import io.github.boulea7.spatialfiles.core.json.MiniJson.int
import io.github.boulea7.spatialfiles.core.json.MiniJson.long
import io.github.boulea7.spatialfiles.core.json.MiniJson.obj
import io.github.boulea7.spatialfiles.core.json.MiniJson.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniJsonTest {

    @Test
    fun parsesAllScalarTypes() {
        val root = MiniJson.parseObject(
            """{"s":"中文 a\"b\\c\n\t","i":42,"l":9000000000,"d":1.5,"t":true,"f":false,"n":null}""",
        )
        assertEquals("中文 a\"b\\c\n\t", root["s"])
        assertEquals(42L, root["i"])
        assertEquals(9_000_000_000L, root["l"])
        assertEquals(1.5, root["d"])
        assertEquals(true, root["t"])
        assertEquals(false, root["f"])
        assertNull(root["n"])
    }

    @Test
    fun parsesNestedObjectsAndArraysPreservingOrder() {
        val json = """{"b":[1,{"x":"y"},"z"],"a":{"k":[{"v":1}]}}"""
        val root = MiniJson.parseObject(json)
        val b = root.arr("b")!!
        assertEquals(3, b.size)
        assertEquals(1L, b[0])
        assertEquals("y", (b[1] as Map<*, *>)["x"])
        assertEquals("z", b[2])
        val nested = root.obj("a")!!.arr("k")!!
        assertEquals(1L, (nested[0] as Map<*, *>)["v"])
        // 保序。
        assertEquals(listOf("b", "a"), root.keys.toList())
    }

    @Test
    fun unicodeEscapeAndSurrogateFreeChineseRoundTrip() {
        val original = "空间文件柜\u0041"
        val json = MiniJson.stringify(mapOf("name" to original))
        val parsed = MiniJson.parseObject(json)
        assertEquals(original, parsed["name"])
    }

    @Test
    fun stringifyEscapesSpecialCharacters() {
        val json = MiniJson.stringify(mapOf("q" to "a\"b\\c\nd\te"))
        assertTrue(json.contains("""a\"b\\c\nd\te"""))
        val parsed = MiniJson.parseObject(json)
        assertEquals("a\"b\\c\nd\te", parsed["q"])
    }

    @Test
    fun prettyPrintIsIndentedAndStillParses() {
        val json = MiniJson.stringify(
            mapOf("schemaVersion" to 1, "servers" to listOf(mapOf("id" to "s1"))),
            pretty = true,
        )
        assertTrue(json.contains("\n  \"schemaVersion\": 1"))
        // 数组元素对象的键比数组元素再深一级（标准 2 空格缩进）。
        assertTrue(json.contains("\n      \"id\": \"s1\""))
        val parsed = MiniJson.parseObject(json)
        assertEquals(1, parsed.int("schemaVersion"))
        val firstServer = parsed.arr("servers")!![0] as Map<*, *>
        assertEquals("s1", firstServer["id"])
    }

    @Test
    fun malformedJsonThrowsParseException() {
        for (bad in listOf("", "{", "}", "{\"a\":}", "[1,]", "{\"a\" 1}", "not json", "{\"a\":\"\\x\"}")) {
            try {
                MiniJson.parse(bad)
                throw AssertionError("expected JsonParseException for: $bad")
            } catch (e: JsonParseException) {
                // expected
            }
        }
    }

    @Test
    fun accessorsHaveDefaultsAndTypeCoercion() {
        val root = MiniJson.parseObject("""{"i":"not-number","flag":"yes","missing":null,"n":7}""")
        assertEquals(0, root.int("i", 0))
        assertEquals(false, root.bool("flag", false))
        assertEquals("def", root.str("missing", "def"))
        assertEquals(7L, root.long("n", 0L))
        assertNull(root.obj("missing"))
        assertNull(root.arr("missing"))
    }
}
