package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.NoteType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** A note's `data` as pallino-cloud's DATA.md has it. */
class NoteDataCodecTest {
    @Test fun whatAnotherAppWroteGoesBackAsItCame() {
        val raw = Json.parseToJsonElement("""{"schema":1,"type":"note","pinned":false,"colour":"teal","archived":false}""") as JsonObject
        val written = NoteDataCodec.write(NoteHeaderData(NoteType.List, pinned = true, tags = listOf("idee")), raw)
        assertEquals(JsonPrimitive("teal"), written["colour"])
        assertEquals(NoteHeaderData(NoteType.List, pinned = true, tags = listOf("idee")), NoteDataCodec.read(written))
    }

    @Test fun whatIsMissingOrUnknownIsItsDefault() {
        assertEquals(NoteHeaderData(), NoteDataCodec.read(Json.parseToJsonElement("""{"type":"poem","pinned":"yes"}""") as JsonObject))
        val at = Instant.parse("2026-10-01T08:00:00Z")
        assertEquals(at, NoteDataCodec.read(NoteDataCodec.write(NoteHeaderData(createdAt = at), null)).createdAt)
        // at most three tags, as the app keeps them
        assertEquals(3, NoteDataCodec.read(Json.parseToJsonElement("""{"tags":["a","b","c","d"]}""") as JsonObject).tags.size)
    }
}
