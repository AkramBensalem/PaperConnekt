package com.akram.bensalem.paper.connekt.shared.zotero

import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ZoteroItemUpdateTest {
    @Test
    fun metadataUpdatesKeepStructuredAuthorsAndTagsAsArrays() {
        val creators = buildJsonArray {
            add(buildJsonObject { put("creatorType", "author"); put("name", "Ada Lovelace") })
        }
        val tags = buildJsonArray { add(buildJsonObject { put("tag", "Literature review") }) }
        val payload = ZoteroItemUpdate(
            "ITEM1234", 42, mapOf("title" to "Updated title"),
            mapOf("creators" to creators, "tags" to tags),
        ).toPayload()

        assertEquals("ITEM1234", payload.getValue("key").jsonPrimitive.content)
        assertEquals(42, payload.getValue("version").jsonPrimitive.int)
        assertEquals("Updated title", payload.getValue("title").jsonPrimitive.content)
        assertEquals(creators, payload["creators"])
        assertEquals(tags, payload["tags"])
    }

    @Test
    fun scalarUpdatesKeepTheirExistingPayloadShape() {
        assertEquals(
            Json.parseToJsonElement("""{"key":"ITEM1234","version":2,"title":"Title","abstractNote":""}"""),
            ZoteroItemUpdate("ITEM1234", 2, mapOf("title" to "Title", "abstractNote" to "")).toPayload(),
        )
    }

    @Test
    fun metadataCannotOverwriteOptimisticConcurrencyFields() {
        assertFailsWith<IllegalArgumentException> {
            ZoteroItemUpdate("ITEM1234", 2, mapOf("version" to "3")).toPayload()
        }
        assertFailsWith<IllegalArgumentException> {
            ZoteroItemUpdate("ITEM1234", 2, emptyMap(), mapOf("key" to JsonPrimitive("OTHER"))).toPayload()
        }
    }

    @Test
    fun fieldCannotBePresentInBothScalarAndStructuredChanges() {
        assertFailsWith<IllegalArgumentException> {
            ZoteroItemUpdate("ITEM1234", 2, mapOf("title" to "One"), mapOf("title" to JsonPrimitive("Two"))).toPayload()
        }
    }
}
