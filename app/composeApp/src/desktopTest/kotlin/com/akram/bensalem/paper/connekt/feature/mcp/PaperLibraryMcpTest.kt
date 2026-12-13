package com.akram.bensalem.paper.connekt.feature.mcp

import com.akram.bensalem.paper.connekt.feature.assistant.InMemoryIdeaNoteStore
import com.akram.bensalem.paper.connekt.feature.assistant.OcrDocument
import com.akram.bensalem.paper.connekt.feature.assistant.PaperKnowledgeCache
import com.akram.bensalem.paper.connekt.feature.assistant.PdfMarkdownStore
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ConnectionType
import com.paperconnekt.domain.model.GraphConnection
import com.paperconnekt.domain.model.ResearchGraph
import com.paperconnekt.knowledge.MemoryVectorStore
import com.paperconnekt.mcp.McpServer
import com.paperconnekt.storage.PersistentResearchStore
import com.paperconnekt.storage.WorkspaceStorage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaperLibraryMcpTest {
    private val markdown = """
        <!-- paperconnekt:ocr-page 0 -->

        # Attention Is All You Need

        ## Abstract

        The Transformer relies entirely on self-attention and dispenses with recurrence.

        <!-- paperconnekt:ocr-page 1 -->

        ## Results

        Our model reaches 28.4 BLEU on the WMT 2014 English-to-German translation task.
    """.trimIndent()

    private val knowledge = PaperKnowledgeCache(vectorStore = MemoryVectorStore())
    private val ideas = InMemoryIdeaNoteStore()

    @AfterTest
    fun close() = knowledge.close()

    private suspend fun library(): PaperLibrary {
        val store = PersistentResearchStore(MemoryWorkspace())
        store.initialize()
        store.savePaper(Paper(id = "p1", title = "Attention Is All You Need", authors = listOf("Ashish Vaswani"), year = 2017, pdfPath = "attention.pdf"))
        store.savePaper(Paper(id = "p2", title = "Unconverted paper", pdfPath = "other.pdf"))
        store.savePaper(Paper(id = "p3", title = "Metadata only"))
        return PaperLibrary(store, FakeMarkdown(mapOf("local/p1/attention.pdf" to markdown)), knowledge)
    }

    private suspend fun McpServer.call(name: String, arguments: String): JsonObject {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$name","arguments":$arguments}}"""
        return Json.parseToJsonElement(handle(request)!!).jsonObject["result"]!!.jsonObject
    }

    private fun JsonObject.text() = this["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
    private fun JsonObject.isError() = this["isError"]?.jsonPrimitive?.content == "true"

    @Test
    fun listsPapersWithTheirTextStatus() = runTest {
        val server = paperConnektMcpServer(library(), ideas, allowIdeaWrites = { false })
        val text = server.call("list_papers", "{}").text()
        assertTrue("[p1] Attention Is All You Need" in text && "text ready" in text, text)
        assertTrue("[p2] Unconverted paper" in text && "not converted" in text, text)
        assertTrue("[p3] Metadata only" in text && "no PDF" in text, text)
        assertFalse("[p3]" in server.call("list_papers", """{"query":"attention"}""").text())
    }

    @Test
    fun searchesOnePaperAndTheWholeLibrary() = runTest {
        val server = paperConnektMcpServer(library(), ideas, allowIdeaWrites = { false })
        val paper = server.call("search_paper", """{"paper_id":"p1","query":"BLEU translation"}""")
        assertFalse(paper.isError(), paper.text())
        assertTrue("28.4 BLEU" in paper.text(), paper.text())
        val library = server.call("search_library", """{"query":"self-attention recurrence"}""").text()
        assertTrue("[p1]" in library && "Transformer" in library, library)
    }

    @Test
    fun reportsMissingTextAndUnknownPapersAsToolErrors() = runTest {
        val server = paperConnektMcpServer(library(), ideas, allowIdeaWrites = { false })
        val unconverted = server.call("get_outline", """{"paper_id":"p2"}""")
        assertTrue(unconverted.isError() && "not been converted" in unconverted.text(), unconverted.text())
        val unknown = server.call("get_paper", """{"paper_id":"nope"}""")
        assertTrue(unknown.isError() && "list_papers" in unknown.text(), unknown.text())
    }

    @Test
    fun ideaNotesAreOnlyServedWhenAllowedAndNotifyTheBoard() = runTest {
        var allowed = false
        val server = paperConnektMcpServer(library(), ideas, allowIdeaWrites = { allowed })
        val list = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        assertFalse("add_idea_note" in server.handle(list)!!)
        allowed = true
        val tools = Json.parseToJsonElement(server.handle(list)!!).jsonObject["result"]!!.jsonObject["tools"]!!.jsonArray
        val add = tools.first { it.jsonObject["name"]!!.jsonPrimitive.content == "add_idea_note" }.jsonObject
        assertEquals("false", add["annotations"]!!.jsonObject["readOnlyHint"]!!.jsonPrimitive.content)

        val notified = backgroundScope.launch { assertEquals("p1", IdeaNoteChanges.changes.first()) }
        testScheduler.runCurrent()
        val result = server.call("add_idea_note", """{"paper_id":"p1","title":"Ablate heads","content":"Try 4 heads."}""")
        assertFalse(result.isError(), result.text())
        assertEquals(listOf("Ablate heads"), ideas.load("p1").map { it.title })
        notified.join()
    }

    @Test
    fun schemaListsTypesEnumsAndRequiredParameters() = runTest {
        val search = paperLibraryTools(library()).first { it.name == "search_paper" }.inputSchema()
        val properties = search["properties"]!!.jsonObject
        assertEquals("integer", properties["max_results"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(listOf("relevant", "exact"), properties["mode"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("paper_id", "query"), search["required"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun exposesSavedGraphNodesAndConnectionsAcrossPages() = runTest {
        val store = PersistentResearchStore(MemoryWorkspace())
        store.initialize()
        store.savePaper(Paper(id = "p0", title = "Library seed"))
        val ids = (0 until 383).map { "p$it" }
        val edges = (0 until 420).map { GraphConnection(ids[it % ids.size], ids[(it + 1) % ids.size], ConnectionType.CITATION) }
        store.saveGraph(ResearchGraph(
            id = "g1",
            name = "Digital Game-Based Vocabulary Learning",
            paperIds = ids,
            connections = edges,
            discoveredPapers = listOf(Paper(id = "p0", title = "Older seed metadata")) +
                (1 until 382).map { Paper(id = "p$it", title = "Discovered $it", abstractText = "Abstract $it") },
            disqualifiedPaperIds = setOf("p1"),
        ))
        val server = paperConnektMcpServer(PaperLibrary(store, FakeMarkdown(emptyMap()), knowledge), ideas, { false })
        val toolsRequest = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        val tools = Json.parseToJsonElement(server.handle(toolsRequest)!!).jsonObject["result"]!!.jsonObject["tools"]!!.jsonArray
        val graphTools = tools.map { it.jsonObject }.filter { it["name"]!!.jsonPrimitive.content in
            setOf("list_graphs", "get_graph", "list_graph_papers", "list_graph_connections") }
        assertEquals(4, graphTools.size)
        assertTrue(graphTools.all { it["annotations"]!!.jsonObject["readOnlyHint"]!!.jsonPrimitive.content == "true" })

        fun JsonObject.data() = Json.parseToJsonElement(text()).jsonObject
        val graphs = server.call("list_graphs", """{"query":"vocabulary"}""").data()
        assertEquals("g1", graphs["graphs"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        val summary = server.call("get_graph", """{"graph_id":"g1"}""").data()["graph"]!!.jsonObject
        assertEquals("383", summary["node_count"]!!.jsonPrimitive.content)
        assertEquals("420", summary["connection_count"]!!.jsonPrimitive.content)
        val first = server.call("list_graph_papers", """{"graph_id":"g1"}""").data()
        assertEquals("20", first["total_pages"]!!.jsonPrimitive.content)
        val firstPapers = first["papers"]!!.jsonArray.map { it.jsonObject }
        assertEquals("Library seed", firstPapers[0]["title"]!!.jsonPrimitive.content)
        assertEquals("true", firstPapers[0]["seed"]!!.jsonPrimitive.content)
        assertEquals("Discovered 1", firstPapers[1]["title"]!!.jsonPrimitive.content)
        assertEquals("true", firstPapers[1]["disqualified"]!!.jsonPrimitive.content)
        val last = server.call("list_graph_papers", """{"graph_id":"g1","page":20}""").data()
        assertEquals(3, last["papers"]!!.jsonArray.size)
        assertEquals("false", last["papers"]!!.jsonArray.last().jsonObject["metadata_available"]!!.jsonPrimitive.content)
        val allIds = (1..20).flatMap { page ->
            server.call("list_graph_papers", """{"graph_id":"g1","page":$page}""").data()["papers"]!!.jsonArray
                .map { it.jsonObject["id"]!!.jsonPrimitive.content }
        }
        assertEquals(ids, allIds)
        val connections = server.call("list_graph_connections", """{"graph_id":"g1","page":9}""").data()
        assertEquals("9", connections["total_pages"]!!.jsonPrimitive.content)
        assertEquals(20, connections["connections"]!!.jsonArray.size)
        assertEquals("CITATION", connections["connections"]!!.jsonArray[0].jsonObject["type"]!!.jsonPrimitive.content)
        val allEdges = (1..9).flatMap { page ->
            server.call("list_graph_connections", """{"graph_id":"g1","page":$page}""").data()["connections"]!!.jsonArray
                .map {
                    val edge = it.jsonObject
                    GraphConnection(
                        edge["from_paper_id"]!!.jsonPrimitive.content,
                        edge["to_paper_id"]!!.jsonPrimitive.content,
                        ConnectionType.valueOf(edge["type"]!!.jsonPrimitive.content),
                    )
                }
        }
        assertEquals(edges, allEdges)
        assertTrue(server.call("list_graph_papers", """{"graph_id":"g1","page":21}""").isError())
        assertTrue(server.call("list_graph_connections", """{"graph_id":"g1","page":0}""").isError())
        assertTrue(server.call("get_graph", """{"graph_id":"missing"}""").isError())

        store.saveGraph(ResearchGraph(id = "empty", name = "Empty"))
        val empty = server.call("list_graph_connections", """{"graph_id":"empty"}""").data()
        assertEquals("1", empty["total_pages"]!!.jsonPrimitive.content)
        assertTrue(empty["connections"]!!.jsonArray.isEmpty())
    }

    @Test
    fun inventoriesLargeGraphsWithCompactPagesAndDisqualificationFilter() = runTest {
        val store = PersistentResearchStore(MemoryWorkspace())
        store.initialize()
        val ids = (0 until 777).map { "p$it" }
        val excluded = ids.filterIndexed { index, _ -> index % 3 == 0 }.toSet()
        val edges = (0 until 831).map {
            GraphConnection(ids[it % ids.size], ids[(it + 1) % ids.size], ConnectionType.CITATION)
        }
        store.saveGraph(ResearchGraph(
            id = "large",
            name = "Large graph",
            paperIds = ids,
            connections = edges,
            discoveredPapers = ids.dropLast(1).map { Paper(id = it, title = "Title $it", abstractText = "Long abstract") },
            disqualifiedPaperIds = excluded,
        ))
        val server = paperConnektMcpServer(PaperLibrary(store, FakeMarkdown(emptyMap()), knowledge), ideas, { false })
        fun JsonObject.data() = Json.parseToJsonElement(text()).jsonObject

        val all = (1..4).flatMap { page ->
            val result = server.call("list_graph_papers",
                """{"graph_id":"large","page":$page,"page_size":200,"detail":"compact"}""").data()
            assertEquals("777", result["total"]!!.jsonPrimitive.content)
            assertEquals("4", result["total_pages"]!!.jsonPrimitive.content)
            result["papers"]!!.jsonArray.map { it.jsonObject }
        }
        assertEquals(ids, all.map { it["id"]!!.jsonPrimitive.content })
        assertTrue(all.none { "abstract" in it })
        assertEquals("false", all.last()["metadata_available"]!!.jsonPrimitive.content)
        assertEquals(excluded, all.filter { it["disqualified"]!!.jsonPrimitive.content == "true" }
            .map { it["id"]!!.jsonPrimitive.content }.toSet())

        val eligible = (1..3).flatMap { page ->
            val result = server.call("list_graph_papers",
                """{"graph_id":"large","page":$page,"page_size":200,"detail":"compact","status":"not_disqualified"}""").data()
            assertEquals("518", result["total"]!!.jsonPrimitive.content)
            assertEquals("777", result["saved_node_count"]!!.jsonPrimitive.content)
            result["papers"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        }
        assertEquals(ids.filterNot { it in excluded }, eligible)
        val disqualified = server.call("list_graph_papers",
            """{"graph_id":"large","page_size":200,"status":"disqualified"}""").data()
        assertEquals("259", disqualified["total"]!!.jsonPrimitive.content)
        val allConnections = (1..5).flatMap { page ->
            val result = server.call("list_graph_connections",
                """{"graph_id":"large","page":$page,"page_size":200}""").data()
            assertEquals("831", result["total"]!!.jsonPrimitive.content)
            assertEquals("5", result["total_pages"]!!.jsonPrimitive.content)
            result["connections"]!!.jsonArray.map {
                val edge = it.jsonObject
                GraphConnection(edge["from_paper_id"]!!.jsonPrimitive.content, edge["to_paper_id"]!!.jsonPrimitive.content,
                    ConnectionType.valueOf(edge["type"]!!.jsonPrimitive.content))
            }
        }
        assertEquals(edges, allConnections)
        assertTrue(server.call("list_graph_papers", """{"graph_id":"large","page_size":201}""").isError())
        assertTrue(server.call("list_graph_papers", """{"graph_id":"large","status":"approved"}""").isError())
        assertTrue(server.call("list_graph_papers", """{"graph_id":"large","detail":"unknown"}""").isError())
        assertTrue(server.call("list_graph_connections", """{"graph_id":"large","page_size":0}""").isError())
    }
}

private class MemoryWorkspace : WorkspaceStorage {
    private var content: String? = null
    override suspend fun read() = content
    override suspend fun write(content: String) {
        this.content = content
    }
    override suspend fun quarantineCorruptData() = Unit
}

private class FakeMarkdown(private val documents: Map<String, String>) : PdfMarkdownStore {
    override suspend fun load(key: String) = documents[key]
    override suspend fun save(key: String, document: OcrDocument): String = error("read-only")
}
