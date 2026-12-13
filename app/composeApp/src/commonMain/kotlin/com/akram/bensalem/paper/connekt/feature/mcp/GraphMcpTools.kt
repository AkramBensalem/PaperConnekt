package com.akram.bensalem.paper.connekt.feature.mcp

import com.akram.bensalem.paper.connekt.core.aiassistant.AgentParameterType.INTEGER
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentParameterType.STRING
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentTool
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentToolArguments
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentToolParameter
import com.paperconnekt.domain.model.ResearchGraph
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val GRAPH_PAGE_SIZE = 20
private const val CONNECTION_PAGE_SIZE = 50
private const val MAX_INVENTORY_PAGE_SIZE = 200

private val graphIdParameter = AgentToolParameter("graph_id", "Graph ID from list_graphs.", STRING)
private val pageParameter = AgentToolParameter("page", "Page number, starting at 1. Defaults to 1.", INTEGER, false)

internal fun graphMcpTools(library: PaperLibrary): List<AgentTool> = listOf(
    AgentTool(
        "list_graphs",
        "Find saved research graphs by name and return their IDs and saved node and connection counts. " +
            "Results are paginated; graphs with the same name have different IDs.",
        listOf(
            AgentToolParameter("query", "Optional case-insensitive substring of the graph name.", STRING, false),
            pageParameter,
        ),
    ) { args ->
        val query = args.string("query")
        val graphs = library.graphs().filter { query == null || it.name.contains(query, ignoreCase = true) }
        val page = graphPage(args, graphs.size, GRAPH_PAGE_SIZE)
        buildJsonObject {
            putPage(page, graphs.size, GRAPH_PAGE_SIZE)
            putJsonArray("graphs") {
                graphs.drop((page - 1) * GRAPH_PAGE_SIZE).take(GRAPH_PAGE_SIZE).forEach { graph ->
                    add(graphSummary(graph))
                }
            }
        }.toString()
    },
    AgentTool(
        "get_graph",
        "Get a saved graph's summary, counts and display filters by ID. Counts describe the saved graph, " +
            "not necessarily the nodes and connections currently visible after filtering.",
        listOf(graphIdParameter),
    ) { args ->
        val graph = library.requireGraph(args)
        buildJsonObject {
            put("graph", graphSummary(graph))
            putJsonObject("display_filters") {
                put("filter_citing", graph.filterCiting)
                put("filter_cited", graph.filterCited)
                put("minimum_citations", graph.minimumCitations)
                put("maximum_citations", graph.maximumCitations)
                put("minimum_similarity_percent", graph.minimumSimilarityPercent)
                put("show_interconnections", graph.showInterconnections)
                put("show_disqualified", graph.showDisqualified)
            }
            put("note", "Counts and pages cover saved graph data, including nodes hidden by display filters.")
        }.toString()
    },
    AgentTool(
        "list_graph_papers",
        "List saved graph nodes with paper metadata, including graph-discovered papers not in the library. " +
            "For a complete inventory use detail=compact and page_size=200, then fetch every page and check total. " +
            "Filter with status=not_disqualified when excluding disqualified papers; this does not mean they were approved. " +
            "Defaults to all nodes, including hidden or disqualified nodes, with full metadata in pages of 20.",
        listOf(
            graphIdParameter,
            pageParameter,
            AgentToolParameter("page_size", "Papers per page, 1-200. Defaults to 20. Use 200 with compact detail for an inventory.", INTEGER, false),
            AgentToolParameter("status", "all, not_disqualified, or disqualified. Defaults to all.", STRING, false,
                listOf("all", "not_disqualified", "disqualified")),
            AgentToolParameter("detail", "full includes abstracts and other metadata; compact omits abstracts and extra fields. Defaults to full.",
                STRING, false, listOf("full", "compact")),
        ),
    ) { args ->
        val graph = library.requireGraph(args)
        val pageSize = inventoryPageSize(args, GRAPH_PAGE_SIZE)
        val status = args.string("status") ?: "all"
        require(status in setOf("all", "not_disqualified", "disqualified")) { "status must be all, not_disqualified, or disqualified." }
        val detail = args.string("detail") ?: "full"
        require(detail in setOf("full", "compact")) { "detail must be full or compact." }
        val ids = graph.paperIds.filter { id ->
            when (status) {
                "not_disqualified" -> id !in graph.disqualifiedPaperIds
                "disqualified" -> id in graph.disqualifiedPaperIds
                else -> true
            }
        }
        val page = graphPage(args, ids.size, pageSize)
        val papersById = (library.localPapers() + graph.discoveredPapers).distinctBy { it.id }.associateBy { it.id }
        val seeds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }.toSet()
        buildJsonObject {
            put("graph_id", graph.id)
            graph.updatedAt?.let { put("graph_updated_at", it.toString()) }
            put("status", status)
            put("detail", detail)
            put("page_size", pageSize)
            put("saved_node_count", graph.paperIds.size)
            putPage(page, ids.size, pageSize)
            putJsonArray("papers") {
                ids.drop((page - 1) * pageSize).take(pageSize).forEach { id ->
                    val paper = papersById[id]
                    add(buildJsonObject {
                        put("id", id)
                        put("metadata_available", paper != null)
                        put("seed", id in seeds)
                        put("disqualified", id in graph.disqualifiedPaperIds)
                        if (detail == "full") {
                            put("hidden_reference", id in graph.hiddenReferencePaperIds)
                            put("hidden_citation", id in graph.hiddenCitationPaperIds)
                        }
                        if (paper != null) {
                            put("title", paper.title)
                            putJsonArray("authors") { paper.authors.forEach { add(JsonPrimitive(it)) } }
                            paper.year?.let { put("year", it) }
                            paper.doi?.let { put("doi", it) }
                            if (detail == "full") {
                                paper.abstractText?.let { put("abstract", it) }
                                paper.sourceUrl?.let { put("source_url", it) }
                                put("source", paper.source)
                                paper.citationCount?.let { put("citation_count", it) }
                                paper.referenceCount?.let { put("reference_count", it) }
                            }
                        }
                    })
                }
            }
        }.toString()
    },
    AgentTool(
        "list_graph_connections",
        "List saved graph connections by graph ID, including those hidden by display filters. " +
            "For an inventory use page_size=200 and fetch every page. " +
            "For CITATION edges, from_paper_id cites to_paper_id.",
        listOf(
            graphIdParameter,
            pageParameter,
            AgentToolParameter("page_size", "Connections per page, 1-200. Defaults to 50.", INTEGER, false),
        ),
    ) { args ->
        val graph = library.requireGraph(args)
        val pageSize = inventoryPageSize(args, CONNECTION_PAGE_SIZE)
        val page = graphPage(args, graph.connections.size, pageSize)
        buildJsonObject {
            put("graph_id", graph.id)
            graph.updatedAt?.let { put("graph_updated_at", it.toString()) }
            put("page_size", pageSize)
            putPage(page, graph.connections.size, pageSize)
            putJsonArray("connections") {
                graph.connections.drop((page - 1) * pageSize).take(pageSize).forEach { edge ->
                    add(buildJsonObject {
                        put("from_paper_id", edge.fromPaperId)
                        put("to_paper_id", edge.toPaperId)
                        put("type", edge.type.name)
                    })
                }
            }
        }.toString()
    },
)

private fun PaperLibrary.requireGraph(args: AgentToolArguments): ResearchGraph {
    val id = args.requireString("graph_id")
    return graphs().firstOrNull { it.id == id }
        ?: throw IllegalArgumentException("No graph with ID '$id'. Call list_graphs to find graph IDs.")
}

private fun inventoryPageSize(args: AgentToolArguments, default: Int): Int {
    val size = if ("page_size" in args.values) args.requireInt("page_size") else default
    require(size in 1..MAX_INVENTORY_PAGE_SIZE) { "page_size must be between 1 and $MAX_INVENTORY_PAGE_SIZE." }
    return size
}

private fun graphPage(args: AgentToolArguments, total: Int, pageSize: Int): Int {
    val page = if ("page" in args.values) args.requireInt("page") else 1
    val totalPages = maxOf(1, (total.toLong() + pageSize - 1) / pageSize)
    require(page > 0 && page.toLong() <= totalPages) { "Page must be between 1 and $totalPages." }
    return page
}

private fun kotlinx.serialization.json.JsonObjectBuilder.putPage(page: Int, total: Int, pageSize: Int) {
    put("page", page)
    put("total_pages", maxOf(1, (total.toLong() + pageSize - 1) / pageSize))
    put("total", total)
}

private fun graphSummary(graph: ResearchGraph) = buildJsonObject {
    put("id", graph.id)
    put("name", graph.name)
    put("node_count", graph.paperIds.size)
    put("connection_count", graph.connections.size)
    graph.updatedAt?.let { put("updated_at", it.toString()) }
}
