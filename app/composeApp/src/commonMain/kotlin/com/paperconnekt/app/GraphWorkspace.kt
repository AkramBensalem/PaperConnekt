package com.paperconnekt.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paperconnekt.domain.model.ConnectionType
import com.paperconnekt.domain.model.GraphConnection
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import com.paperconnekt.app.legacygraph.LegacyGraphCanvasPanel
import com.paperconnekt.app.legacygraph.ConnectionType as LegacyConnectionType
import com.paperconnekt.app.legacygraph.GraphNodeSortOrder
import com.paperconnekt.app.legacygraph.PaperNode
import com.paperconnekt.app.legacygraph.GuidedReviewFocus
import com.paperconnekt.app.legacygraph.GuidedReviewState
import com.paperconnekt.app.legacygraph.GuidedRelation
import com.paperconnekt.app.legacygraph.rankGuidedCandidates
import com.paperconnekt.app.legacygraph.GUIDED_REVIEW_AI_SYSTEM_PROMPT
import com.paperconnekt.app.legacygraph.GUIDED_REVIEW_BATCH_SIZE
import com.paperconnekt.app.legacygraph.guidedReviewPrompt
import com.paperconnekt.app.legacygraph.parseGuidedReviewDecisions
import com.paperconnekt.app.legacygraph.pendingDecisions
import com.paperconnekt.app.legacygraph.withReviewDecisions
import com.paperconnekt.app.legacygraph.withoutDisqualifiedPapers
import com.paperconnekt.domain.model.GraphAiDecision
import com.paperconnekt.domain.model.GraphAiReview
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.paperconnekt.app.legacygraph.filterGraph
import com.paperconnekt.app.legacygraph.components.PaperSidebar
import com.paperconnekt.app.legacygraph.components.GraphControls
import com.paperconnekt.app.legacygraph.components.GraphFilterMenu
import com.paperconnekt.app.legacygraph.components.GuidedReviewPanel
import com.paperconnekt.app.legacygraph.components.GraphAssistantDialog
import com.paperconnekt.app.legacygraph.components.GuidedInsightsDialog
import com.paperconnekt.app.legacygraph.toLegacyGraph
import com.paperconnekt.storage.GraphExpansionDirection
import com.paperconnekt.storage.OpenAlexGraphProvider
import com.paperconnekt.storage.OpenAlexPaperSearchProvider
import com.akram.bensalem.paper.connekt.feature.assistant.providerFailureMessage
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRequest
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentCredentials
import com.akram.bensalem.paper.connekt.core.aiassistant.KoogResearchAgent
import com.akram.bensalem.paper.connekt.core.settings.createApiKeysStore
import com.paperconnekt.app.resources.Res
import com.paperconnekt.app.resources.filled_close
import com.paperconnekt.app.resources.filled_stars
import com.paperconnekt.app.resources.arrow_back
import com.paperconnekt.app.resources.research_graph_empty
import io.ktor.client.HttpClient
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.secrets.SecretStore
import com.paperconnekt.app.resources.add_saved_paper
import com.paperconnekt.app.resources.add_saved_papers
import com.paperconnekt.app.resources.add_seed
import com.paperconnekt.app.resources.all_saved_papers_in_graph
import com.paperconnekt.app.resources.back
import com.paperconnekt.app.resources.back_to_graphs
import com.paperconnekt.app.resources.cancel
import com.paperconnekt.app.resources.citation_count
import com.paperconnekt.app.resources.citations
import com.paperconnekt.app.resources.close
import com.paperconnekt.app.resources.close_paper_picker
import com.paperconnekt.app.resources.connections
import com.paperconnekt.app.resources.create
import com.paperconnekt.app.resources.create_connection
import com.paperconnekt.app.resources.done
import com.paperconnekt.app.resources.filter_papers
import com.paperconnekt.app.resources.graph_actions
import com.paperconnekt.app.resources.graph_filters
import com.paperconnekt.app.resources.graph_guide
import com.paperconnekt.app.resources.graph_relationship_summary
import com.paperconnekt.app.resources.insights
import com.paperconnekt.app.resources.interconnections
import com.paperconnekt.app.resources.load_citations
import com.paperconnekt.app.resources.load_references
import com.paperconnekt.app.resources.loading_citation_connections
import com.paperconnekt.app.resources.minimum_citations
import com.paperconnekt.app.resources.next
import com.paperconnekt.app.resources.papers
import com.paperconnekt.app.resources.previous
import com.paperconnekt.app.resources.reference_count
import com.paperconnekt.app.resources.references
import com.paperconnekt.app.resources.remove
import com.paperconnekt.app.resources.remove_relationship_message
import com.paperconnekt.app.resources.remove_seed
import com.paperconnekt.app.resources.rename
import com.paperconnekt.app.resources.search_title_author_doi
import com.paperconnekt.app.resources.saving_graph_changes
import com.paperconnekt.app.resources.connection_path
import com.paperconnekt.app.resources.add_paper_before_loading_connections
import com.paperconnekt.app.resources.add_seed_to_explore
import com.paperconnekt.app.resources.adjust_query_hint
import com.paperconnekt.app.resources.author_details_unavailable
import com.paperconnekt.app.resources.citation
import com.paperconnekt.app.resources.click_to_add_paper
import com.paperconnekt.app.resources.connection_path_hint
import com.paperconnekt.app.resources.connections_map_hint
import com.paperconnekt.app.resources.could_not_add_seed
import com.paperconnekt.app.resources.could_not_discover_graph_connections
import com.paperconnekt.app.resources.could_not_load_citation_graph
import com.paperconnekt.app.resources.could_not_load_graph_connections
import com.paperconnekt.app.resources.find_papers_openalex
import com.paperconnekt.app.resources.finding_citation_connections
import com.paperconnekt.app.resources.graph_empty
import com.paperconnekt.app.resources.inspect
import com.paperconnekt.app.resources.local_metadata_only
import com.paperconnekt.app.resources.no_matching_papers
import com.paperconnekt.app.resources.no_papers_in_graph
import com.paperconnekt.app.resources.no_research_papers_query
import com.paperconnekt.app.resources.openalex_id_missing
import com.paperconnekt.app.resources.paper_search_failed
import com.paperconnekt.app.resources.recent
import com.paperconnekt.app.resources.reference
import com.paperconnekt.app.resources.related_topic
import com.paperconnekt.app.resources.relationship_exists
import com.paperconnekt.app.resources.relationship_insight_empty
import com.paperconnekt.app.resources.results_range
import com.paperconnekt.app.resources.save_locally
import com.paperconnekt.app.resources.saved
import com.paperconnekt.app.resources.saving_paper_locally
import com.paperconnekt.app.resources.search
import com.paperconnekt.app.resources.search_academic_add_seed
import com.paperconnekt.app.resources.search_academic_hint
import com.paperconnekt.app.resources.search_academic_save
import com.paperconnekt.app.resources.search_openalex_hint
import com.paperconnekt.app.resources.search_paper_add_seed
import com.paperconnekt.app.resources.search_paper_to_save
import com.paperconnekt.app.resources.searching
import com.paperconnekt.app.resources.seed_paper
import com.paperconnekt.app.resources.seed_papers_count
import com.paperconnekt.app.resources.select_paper_different_target
import com.paperconnekt.app.resources.select_source_paper
import com.paperconnekt.app.resources.selected
import com.paperconnekt.app.resources.shared_reference
import com.paperconnekt.app.resources.visual_map_empty
import com.paperconnekt.app.resources.guided_ai_failed_unchanged
import com.paperconnekt.app.resources.graph_assistant_title

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphWorkspace(
    graph: ResearchGraph,
    papers: List<Paper>,
    compact: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onSave: (ResearchGraph) -> Unit,
    onSavePaper: (Paper) -> Unit,
    onError: (String) -> Unit,
    openAlexKey: String? = null,
    secretStore: SecretStore? = null,
) {
    val addPaperBeforeLoadingConnections = stringResource(Res.string.add_paper_before_loading_connections)
    val couldNotLoadGraphConnections = stringResource(Res.string.could_not_load_graph_connections)
    val couldNotDiscoverGraphConnections = stringResource(Res.string.could_not_discover_graph_connections)
    val paperSearchFailed = stringResource(Res.string.paper_search_failed)
    val couldNotAddSeed = stringResource(Res.string.could_not_add_seed)
    val couldNotLoadCitationGraph = stringResource(Res.string.could_not_load_citation_graph)
    val openAlexIdMissing = stringResource(Res.string.openalex_id_missing)
    val selectPaperDifferentTarget = stringResource(Res.string.select_paper_different_target)
    val reviewFailureUnchanged = stringResource(Res.string.guided_ai_failed_unchanged)
    val graphPapers = (papers + graph.discoveredPapers).distinctBy(Paper::id)
        .filter { it.id in graph.paperIds }
    val availablePapers = papers.filterNot { it.id in graph.paperIds }
    var selectedPaperId by remember(graph.id) { mutableStateOf<String?>(null) }
    var paperQuery by remember(graph.id) { mutableStateOf("") }
    var sortByTitle by remember(graph.id) { mutableStateOf(false) }
    var showAddPaperDialog by remember(graph.id) { mutableStateOf(false) }
    var showSeedPicker by remember(graph.id) { mutableStateOf(graph.paperIds.isEmpty()) }
    var seedQuery by remember(graph.id) { mutableStateOf("") }
    var seedResults by remember(graph.id) { mutableStateOf<List<Paper>>(emptyList()) }
    var seedSearchPage by remember(graph.id) { mutableStateOf(0) }
    var seedHasNextPage by remember(graph.id) { mutableStateOf(false) }
    var isSearchingSeeds by remember(graph.id) { mutableStateOf(false) }
    var seedPickerError by remember(graph.id) { mutableStateOf<String?>(null) }
    var isAddingSeed by remember(graph.id) { mutableStateOf(false) }
    var showConnectionDialog by remember(graph.id) { mutableStateOf(false) }
    var connectionToRemove by remember { mutableStateOf<GraphConnection?>(null) }
    var isExpanding by remember(graph.id) { mutableStateOf(false) }
    var isDiscoveringConnections by remember(graph.id) { mutableStateOf(false) }
    var connectionDiscoveryProgress by remember(graph.id) { mutableStateOf(0f) }
    var connectionDiscoveryComplete by remember(graph.id) { mutableStateOf(false) }
    var autoExpansionAttempted by remember(graph.id) { mutableStateOf(false) }
    var showReferences by remember(graph.id) { mutableStateOf(graph.filterCited) }
    var showCitations by remember(graph.id) { mutableStateOf(graph.filterCiting) }
    var hiddenReferencePaperIds by remember(graph.id) { mutableStateOf(graph.hiddenReferencePaperIds) }
    var hiddenCitationPaperIds by remember(graph.id) { mutableStateOf(graph.hiddenCitationPaperIds) }
    var showInterconnections by remember(graph.id) { mutableStateOf(graph.showInterconnections) }
    var minimumCitations by remember(graph.id) { mutableStateOf(graph.minimumCitations) }
    var maximumCitations by remember(graph.id) { mutableStateOf(graph.maximumCitations) }
    var minimumSimilarityPercent by remember(graph.id) { mutableStateOf(graph.minimumSimilarityPercent) }
    var showDisqualified by remember(graph.id) { mutableStateOf(graph.showDisqualified) }
    var disqualifiedPaperIds by remember(graph.id) { mutableStateOf(graph.disqualifiedPaperIds) }
    var showFilters by remember(graph.id) { mutableStateOf(false) }
    var guidedKeptIds by remember(graph.id) { mutableStateOf(graph.guidedKeptPaperIds) }
    var aiReviews by remember(graph.id) { mutableStateOf(graph.aiReviews) }
    var reviewFocus by remember(graph.id) {
        mutableStateOf(
            GuidedReviewFocus(
                context = graph.guidedReviewContext,
                language = graph.guidedReviewLanguage,
                applicationDomain = graph.guidedReviewApplicationDomain,
                keywords = graph.guidedReviewKeywords,
                details = graph.guidedReviewDetails,
            )
        )
    }
    var isAiFiltering by remember(graph.id) { mutableStateOf(false) }
    var aiFilterError by remember(graph.id) { mutableStateOf<String?>(null) }
    var aiEvaluatedCount by remember(graph.id) { mutableStateOf(0) }
    var aiReviewSourceId by remember(graph.id) { mutableStateOf<String?>(null) }
    var aiReviewTotalCount by remember(graph.id) { mutableStateOf(0) }
    var showReviewDialog by remember(graph.id) { mutableStateOf(false) }
    var showGraphAssistant by remember(graph.id) { mutableStateOf(false) }
    var showInsightsDialog by remember(graph.id) { mutableStateOf(false) }
    var persistedNodePositions by remember(graph.id) { mutableStateOf(graph.nodePositions) }
    var latestRequestedGraph by remember(graph.id) { mutableStateOf(graph) }
    LaunchedEffect(graph, isSaving, errorMessage) {
        if (!isSaving && errorMessage == null) {
            latestRequestedGraph = graph
            showReferences = graph.filterCited
            showCitations = graph.filterCiting
            minimumCitations = graph.minimumCitations
            maximumCitations = graph.maximumCitations
            minimumSimilarityPercent = graph.minimumSimilarityPercent
            showInterconnections = graph.showInterconnections
            showDisqualified = graph.showDisqualified
            disqualifiedPaperIds = graph.disqualifiedPaperIds
            guidedKeptIds = graph.guidedKeptPaperIds
            aiReviews = graph.aiReviews
            hiddenReferencePaperIds = graph.hiddenReferencePaperIds
            hiddenCitationPaperIds = graph.hiddenCitationPaperIds
            reviewFocus = GuidedReviewFocus(
                context = graph.guidedReviewContext,
                language = graph.guidedReviewLanguage,
                applicationDomain = graph.guidedReviewApplicationDomain,
                keywords = graph.guidedReviewKeywords,
                details = graph.guidedReviewDetails,
            )
        }
    }
    val scope = rememberCoroutineScope()
    val graphProvider = remember(openAlexKey) { OpenAlexGraphProvider(HttpClient(), openAlexKey) }
    val paperSearchProvider = remember(openAlexKey) { OpenAlexPaperSearchProvider(HttpClient(), openAlexKey) }
    val reviewAgent = remember(secretStore) {
        val settings = createApiKeysStore()
        KoogResearchAgent({
            AgentCredentials(
                openAiKey = secretStore?.read(SecretKey.OPENAI).orEmpty(),
                mistralKey = secretStore?.read(SecretKey.MISTRAL).orEmpty(),
                selectedModel = settings.apiKeys.first().researchModel,
            )
        })
    }

    val selectedPaper = graphPapers.firstOrNull { it.id == selectedPaperId }
    val selectedNode = selectedPaper?.let { paper ->
        val seedIds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }
        PaperNode(
            paper = paper,
            citationCount = paper.citationCount ?: 0,
            connectionType = when {
                paper.id in seedIds -> LegacyConnectionType.CENTRAL
                graph.connections.any { it.fromPaperId in seedIds && it.toPaperId == paper.id } -> LegacyConnectionType.CITED_BY_CENTRAL
                else -> LegacyConnectionType.CITES_CENTRAL
            },
            referenceCount = paper.referenceCount ?: graph.connections.count { it.fromPaperId == paper.id },
            citingCount = paper.citingCount ?: graph.connections.count { it.toPaperId == paper.id },
        )
    }
    val legacyReferenceNodes = graphPapers
        .filter { paper ->
            graph.connections.any {
                it.fromPaperId in (graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }) &&
                    it.toPaperId == paper.id
            }
        }
        .map { paper -> PaperNode(paper, paper.citationCount ?: 0, LegacyConnectionType.CITED_BY_CENTRAL) }
    val seedPaperIds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }.toSet()
    val guidedCandidates = selectedPaper?.let { paper ->
        rankGuidedCandidates(paper.id, graph.toLegacyGraph(graphPapers))
            .filter { it.node.paper.id !in seedPaperIds }
            .sortedBy { it.node.paper.title.lowercase() }
    }.orEmpty()
    val selectedAiReview = selectedPaperId?.let { aiReviews[it] }
    val visiblePapers = graphPapers
        .filter {
            val query = paperQuery.trim().lowercase()
            query.isEmpty() ||
                it.title.lowercase().contains(query) ||
                it.authors.any { author -> author.lowercase().contains(query) }
        }
        .let { current -> if (sortByTitle) current.sortedBy { it.title.lowercase() } else current }
    val seedId = graph.seedPaperIds.firstOrNull() ?: graph.paperIds.firstOrNull()
    val legacyFullGraph = graph.toLegacyGraph(graphPapers)
    val graphInsightsReview = remember(legacyFullGraph, guidedKeptIds, disqualifiedPaperIds) {
        val candidates = seedId?.let { rankGuidedCandidates(it, legacyFullGraph) }.orEmpty()
        GuidedReviewState(
            isQueueLoaded = true,
            keptIds = guidedKeptIds,
            skippedIds = disqualifiedPaperIds,
            candidates = candidates,
            referenceCount = candidates.count { it.relation == GuidedRelation.REFERENCE },
            citationCount = candidates.count { it.relation == GuidedRelation.CITATION },
            remainingCount = candidates.count { it.node.paper.id !in guidedKeptIds && it.node.paper.id !in disqualifiedPaperIds },
        )
    }
    val baseFilteredLegacyGraph = filterGraph(
        graph = legacyFullGraph,
        includeCiting = showCitations,
        includeCited = showReferences,
        minCitations = minimumCitations,
        maxCitations = maximumCitations,
        minimumSimilarityPercent = minimumSimilarityPercent,
        showInterconnections = showInterconnections,
        showDisqualified = showDisqualified,
        disqualifiedPaperIds = disqualifiedPaperIds,
    )
    val selectedHiddenIds = buildSet {
        graph.connections
            .filter { it.fromPaperId in hiddenReferencePaperIds }
            .forEach { add(it.toPaperId) }
        graph.connections
            .filter { it.toPaperId in hiddenCitationPaperIds }
            .forEach { add(it.fromPaperId) }
        removeAll(seedPaperIds)
        selectedPaperId?.let(::remove)
    }
    val filteredLegacyGraph = if (selectedHiddenIds.isEmpty()) {
        baseFilteredLegacyGraph
    } else {
        baseFilteredLegacyGraph.copy(
            nodes = baseFilteredLegacyGraph.nodes.filterNot { it.paper.id in selectedHiddenIds },
            edges = baseFilteredLegacyGraph.edges.filter {
                it.fromId !in selectedHiddenIds && it.toId !in selectedHiddenIds
            },
        )
    }
    val filteredGraphPapers = graphPapers.filter { it.id in filteredLegacyGraph.nodes.map { node -> node.paper.id }.toSet() }
    val visibleGraphPapers = visiblePapers.filter { paper -> paper.id in filteredGraphPapers.map { it.id } }

    val saveUpdated: (ResearchGraph) -> Unit = { updated ->
        // State-only saves must include structural changes already queued for persistence.
        val base = if (updated === graph) latestRequestedGraph else updated
        val saved = base.copy(
            nodePositions = base.nodePositions + persistedNodePositions,
            filterCiting = showCitations,
            filterCited = showReferences,
            minimumCitations = minimumCitations,
            maximumCitations = maximumCitations,
            minimumSimilarityPercent = minimumSimilarityPercent,
            showInterconnections = showInterconnections,
            showDisqualified = showDisqualified,
            disqualifiedPaperIds = disqualifiedPaperIds,
            guidedKeptPaperIds = guidedKeptIds,
            aiReviews = aiReviews,
            hiddenReferencePaperIds = hiddenReferencePaperIds,
            hiddenCitationPaperIds = hiddenCitationPaperIds,
            guidedReviewContext = reviewFocus.context,
            guidedReviewLanguage = reviewFocus.language,
            guidedReviewApplicationDomain = reviewFocus.applicationDomain,
            guidedReviewKeywords = reviewFocus.keywords,
            guidedReviewDetails = reviewFocus.details,
            updatedAt = kotlinx.datetime.Clock.System.now(),
        )
        latestRequestedGraph = saved
        onSave(saved)
    }
    fun applyReviewDecisions(decisions: Map<String, GraphReviewVerdict?>) {
        try {
            val updated = latestRequestedGraph.copy(
                guidedKeptPaperIds = guidedKeptIds,
                disqualifiedPaperIds = disqualifiedPaperIds,
                aiReviews = aiReviews,
            ).withReviewDecisions(decisions)
            guidedKeptIds = updated.guidedKeptPaperIds
            disqualifiedPaperIds = updated.disqualifiedPaperIds
            aiReviews = updated.aiReviews
            saveUpdated(updated)
        } catch (error: IllegalArgumentException) {
            onError(error.message ?: "Could not apply the review decisions.")
        }
    }
    val runAiGuidedReview: () -> Unit = {
        val source = selectedPaper
        if (source != null && guidedCandidates.isNotEmpty() && !reviewFocus.isEmpty && !isAiFiltering) {
            val candidates = guidedCandidates
            val focus = reviewFocus
            isAiFiltering = true
            aiFilterError = null
            aiEvaluatedCount = 0
            aiReviewSourceId = source.id
            aiReviewTotalCount = candidates.size
            scope.launch {
                try {
                    val decisions = mutableListOf<GraphAiDecision>()
                    candidates.chunked(GUIDED_REVIEW_BATCH_SIZE).forEach { batch ->
                        val response = reviewAgent.respond(
                            AgentRequest(
                                systemPrompt = GUIDED_REVIEW_AI_SYSTEM_PROMPT,
                                history = emptyList(),
                                message = guidedReviewPrompt(source, focus, batch),
                                tools = emptyList(),
                            )
                        )
                        decisions += parseGuidedReviewDecisions(response, batch.map { it.node.paper.id }.toSet())
                        aiEvaluatedCount = decisions.size
                    }
                    aiReviews = aiReviews + (source.id to GraphAiReview(focus = focus, decisions = decisions.toList()))
                    saveUpdated(graph)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    val detail = providerFailureMessage(exception, "AI provider")
                        ?: exception.message
                        ?: "The AI review could not be completed."
                    aiFilterError = "$reviewFailureUnchanged $detail"
                } finally {
                    isAiFiltering = false
                }
            }
        }
    }
    val keepPaper: (String) -> Unit = { id ->
        graphPapers.firstOrNull { it.id == id }?.let(onSavePaper)
        applyReviewDecisions(mapOf(id to GraphReviewVerdict.KEEP))
    }
    val expandGraph: (GraphExpansionDirection) -> Unit = { direction ->
        val source = selectedPaper ?: graphPapers.firstOrNull()
        if (source == null) {
            onError(addPaperBeforeLoadingConnections)
        } else if (!isExpanding) {
            isExpanding = true
            scope.launch {
                runCatching { graphProvider.expand(source.id, direction) }
                    .onSuccess { expansion ->
                        saveUpdated(
                            latestRequestedGraph.copy(
                                discoveredPapers = (latestRequestedGraph.discoveredPapers + expansion.papers).distinctBy(Paper::id),
                                paperIds = (latestRequestedGraph.paperIds + expansion.papers.map(Paper::id)).distinct(),
                                connections = (latestRequestedGraph.connections + expansion.connections).distinct(),
                            ),
                        )
                        if (expansion.papers.isEmpty()) {
                            onError("No ${direction.name.lowercase()} were found for this paper.")
                        }
                    }
                    .onFailure {
                        onError(providerFailureMessage(it, "OpenAlex") ?: couldNotLoadGraphConnections)
                    }
                isExpanding = false
            }
        }
    }

    val discoverConnections: () -> Unit = {
        val source = selectedPaper ?: graphPapers.firstOrNull()
        if (source == null) {
            onError(addPaperBeforeLoadingConnections)
        } else if (!isDiscoveringConnections && !isExpanding) {
            isDiscoveringConnections = true
            connectionDiscoveryProgress = 0f
            connectionDiscoveryComplete = false
            scope.launch {
                var discoveredGraph = graph
                runCatching {
                    listOf(
                        GraphExpansionDirection.REFERENCES,
                        GraphExpansionDirection.CITATIONS,
                    ).forEachIndexed { index, direction ->
                        val visibleIds = filteredGraphPapers.map(Paper::id).toSet() + source.id
                        val expansion = graphProvider.expand(source.id, direction)
                        val visiblePapers = expansion.papers.filter { it.id in visibleIds }
                        val visibleConnections = expansion.connections.filter {
                            it.fromPaperId in visibleIds && it.toPaperId in visibleIds
                        }
                        discoveredGraph = discoveredGraph.copy(
                            discoveredPapers = (discoveredGraph.discoveredPapers + visiblePapers).distinctBy(Paper::id),
                            paperIds = (discoveredGraph.paperIds + visiblePapers.map(Paper::id)).distinct(),
                            connections = (discoveredGraph.connections + visibleConnections).distinct(),
                        )
                        connectionDiscoveryProgress = (index + 1) / 2f
                        saveUpdated(discoveredGraph)
                    }
                }.onSuccess {
                    connectionDiscoveryComplete = true
                }.onFailure {
                    onError(providerFailureMessage(it, "OpenAlex") ?: couldNotDiscoverGraphConnections)
                }
                isDiscoveringConnections = false
                connectionDiscoveryProgress = 1f
            }
        }
    }

    val searchSeeds: (Int) -> Unit = { requestedPage ->
        val query = seedQuery.trim()
        if (query.isNotEmpty() && !isSearchingSeeds) {
            isSearchingSeeds = true
            seedPickerError = null
            scope.launch {
                runCatching {
                    val normalized = query.lowercase()
                    val local = if (requestedPage == 0) papers.filter {
                        it.title.lowercase().contains(normalized) ||
                            it.authors.any { author -> author.lowercase().contains(normalized) } ||
                            it.doi?.lowercase()?.contains(normalized) == true
                    } else emptyList()
                    val remote = paperSearchProvider.search(query, page = requestedPage, perPage = 10)
                    local + remote.filterNot { remotePaper -> local.any { it.id == remotePaper.id } }
                }.onSuccess {
                    seedResults = it
                    seedSearchPage = requestedPage
                    seedHasNextPage = it.size >= 10
                }
                    .onFailure {
                        seedPickerError = providerFailureMessage(it, "OpenAlex") ?: paperSearchFailed
                    }
                isSearchingSeeds = false
            }
        }
    }

    val addSeed: (Paper) -> Unit = { paper ->
        if (!isAddingSeed && paper.id !in graph.seedPaperIds &&
            !(graph.seedPaperIds.isEmpty() && graph.paperIds.firstOrNull() == paper.id)) {
            isAddingSeed = true
            seedPickerError = null
            scope.launch {
                runCatching {
                    var updated = graph.copy(
                        discoveredPapers = (graph.discoveredPapers + paper).distinctBy(Paper::id),
                        paperIds = (graph.paperIds + paper.id).distinct(),
                        seedPaperIds = ((graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }) + paper.id).distinct(),
                    )
                    if (paper.id.startsWith("W")) {
                        listOf(GraphExpansionDirection.REFERENCES, GraphExpansionDirection.CITATIONS).forEach { direction ->
                            val expansion = graphProvider.expand(paper.id, direction)
                            updated = updated.copy(
                                discoveredPapers = (updated.discoveredPapers + expansion.papers).distinctBy(Paper::id),
                                paperIds = (updated.paperIds + expansion.papers.map(Paper::id)).distinct(),
                                connections = (updated.connections + expansion.connections).distinct(),
                            )
                        }
                    }
                    saveUpdated(updated)
                    selectedPaperId = paper.id
                    showSeedPicker = false
                }.onFailure {
                    seedPickerError = providerFailureMessage(it, "OpenAlex") ?: couldNotAddSeed
                }
                isAddingSeed = false
            }
        }
    }

    val removeSeed: (String) -> Unit = { paperId ->
        val seedIds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }
        if (seedIds.size > 1 && paperId in seedIds) {
            val relatedPaperIds = graph.connections
                .filter { it.fromPaperId == paperId || it.toPaperId == paperId }
                .flatMap { listOf(it.fromPaperId, it.toPaperId) }
                .filterNot { it == paperId }
                .toSet()
            val remainingConnections = graph.connections.filter {
                it.fromPaperId != paperId && it.toPaperId != paperId
            }
            val orphanedRelatedPaperIds = relatedPaperIds.filter { relatedId ->
                remainingConnections.none {
                    it.fromPaperId == relatedId || it.toPaperId == relatedId
                }
            }.toSet()
            val removedPaperIds = orphanedRelatedPaperIds + paperId
            persistedNodePositions = persistedNodePositions.filterKeys { it !in removedPaperIds }
            saveUpdated(
                graph.copy(
                    paperIds = graph.paperIds.filterNot { it in removedPaperIds },
                    seedPaperIds = seedIds - paperId,
                    connections = remainingConnections,
                    nodePositions = graph.nodePositions.filterKeys { it !in removedPaperIds },
                    discoveredPapers = graph.discoveredPapers.filterNot { it.id in removedPaperIds },
                ),
            )
            if (selectedPaperId == paperId) selectedPaperId = null
        }
    }

    LaunchedEffect(graph.id) {
        if (!autoExpansionAttempted && graphPapers.size == 1 && graph.connections.isEmpty()) {
            autoExpansionAttempted = true
            val seed = graphPapers.single()
            if (seed.id.startsWith("W")) {
                isExpanding = true
                scope.launch {
                    var expandedGraph = graph
                    runCatching {
                        listOf(
                            GraphExpansionDirection.REFERENCES,
                            GraphExpansionDirection.CITATIONS,
                        ).forEach { direction ->
                            val expansion = graphProvider.expand(seed.id, direction)
                            expandedGraph = expandedGraph.copy(
                                discoveredPapers = (expandedGraph.discoveredPapers + expansion.papers).distinctBy(Paper::id),
                                paperIds = (expandedGraph.paperIds + expansion.papers.map(Paper::id)).distinct(),
                                connections = (expandedGraph.connections + expansion.connections).distinct(),
                            )
                        }
                    }.onSuccess {
                        saveUpdated(expandedGraph)
                    }.onFailure {
                        onError(
                            providerFailureMessage(it, "OpenAlex")
                                ?: couldNotLoadCitationGraph,
                        )
                    }
                    isExpanding = false
                }
            } else {
                onError(openAlexIdMissing)
            }
        }
    }

    val paperDetails: @Composable (Modifier) -> Unit = { detailsModifier ->
        selectedNode?.let { node ->
            PaperSidebar(
                modifier = detailsModifier,
                node = node,
                isSavedToLibrary = papers.any { it.id == node.paper.id },
                onSaveToLibrary = { onSavePaper(node.paper) },
                onClose = { selectedPaperId = null },
                isDisqualified = node.paper.id in disqualifiedPaperIds,
                onToggleDisqualified = {
                    val id = node.paper.id
                    applyReviewDecisions(mapOf(id to if (id in disqualifiedPaperIds) GraphReviewVerdict.KEEP else GraphReviewVerdict.DISQUALIFY))
                },
                onExpand = expandGraph,
                onRefresh = { expandGraph(com.paperconnekt.storage.GraphExpansionDirection.REFERENCES) },
                isRefreshing = isExpanding,
                onLoadConnections = discoverConnections,
                isLoadingConnections = isDiscoveringConnections,
                connectionProgress = connectionDiscoveryProgress,
                connectionDiscoveryComplete = connectionDiscoveryComplete,
                showReferences = node.paper.id !in hiddenReferencePaperIds,
                showCitations = node.paper.id !in hiddenCitationPaperIds,
                onToggleReferences = {
                    val id = node.paper.id
                    hiddenReferencePaperIds = if (id in hiddenReferencePaperIds) {
                        hiddenReferencePaperIds - id
                    } else {
                        hiddenReferencePaperIds + id
                    }
                    saveUpdated(graph)
                },
                onToggleCitations = {
                    val id = node.paper.id
                    hiddenCitationPaperIds = if (id in hiddenCitationPaperIds) {
                        hiddenCitationPaperIds - id
                    } else {
                        hiddenCitationPaperIds + id
                    }
                    saveUpdated(graph)
                },
                onOpenReview = { showReviewDialog = true },
                onUseAsSeed = { addSeed(node.paper) },
                canUseAsSeed = node.paper.id !in (graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }),
                citedPapers = legacyReferenceNodes,
                nodeSortOrder = GraphNodeSortOrder.DEFAULT,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = org.jetbrains.compose.resources.painterResource(Res.drawable.arrow_back),
                            contentDescription = stringResource(Res.string.back),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = graph.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${filteredGraphPapers.size} papers  •  ${filteredLegacyGraph.edges.size} connections",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showSeedPicker = true }) { Text(stringResource(Res.string.add_seed)) }
                    TextButton(onClick = { showInsightsDialog = true }) { Text(stringResource(Res.string.insights)) }
                    TextButton(onClick = { showGraphAssistant = true }) { Text(stringResource(Res.string.graph_assistant_title)) }
                    GraphFilterMenu(
                        expanded = showFilters,
                        onOpen = { showFilters = true },
                        onDismiss = { showFilters = false },
                    ) {
                        GraphControls(
                            filterCiting = showCitations,
                            onToggleCiting = {
                                val value = !showCitations
                                showCitations = value
                                saveUpdated(graph)
                            },
                            filterCited = showReferences,
                            onToggleCited = {
                                val value = !showReferences
                                showReferences = value
                                saveUpdated(graph)
                            },
                            minCitations = minimumCitations,
                            onMinCitationsChanged = {
                                minimumCitations = it
                                saveUpdated(graph)
                            },
                            maxCitations = maximumCitations,
                            onMaxCitationsChanged = {
                                maximumCitations = it
                                saveUpdated(graph)
                            },
                            minimumSimilarityPercent = minimumSimilarityPercent,
                            onMinimumSimilarityChanged = {
                                minimumSimilarityPercent = it
                                saveUpdated(graph)
                            },
                            showInterconnections = showInterconnections,
                            onToggleInterconnections = {
                                val value = !showInterconnections
                                showInterconnections = value
                                saveUpdated(graph)
                            },
                            showDisqualified = showDisqualified,
                            onToggleShowDisqualified = {
                                val value = !showDisqualified
                                showDisqualified = value
                                saveUpdated(graph)
                            },
                            initiallyExpanded = true,
                            embedded = true,
                        )
                    }
                    OutlinedButton(onClick = onRename) { Text(stringResource(Res.string.rename)) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = org.jetbrains.compose.resources.painterResource(Res.drawable.arrow_back),
                        contentDescription = stringResource(Res.string.back_to_graphs),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = graph.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${filteredGraphPapers.size} papers  •  ${filteredLegacyGraph.edges.size} connections",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showSeedPicker = true }) { Text(stringResource(Res.string.add_seed)) }
                TextButton(onClick = { showInsightsDialog = true }) { Text(stringResource(Res.string.insights)) }
                TextButton(onClick = { showGraphAssistant = true }) { Text(stringResource(Res.string.graph_assistant_title)) }
                GraphFilterMenu(
                    expanded = showFilters,
                    onOpen = { showFilters = true },
                    onDismiss = { showFilters = false },
                ) {
                    GraphControls(
                        filterCiting = showCitations,
                        onToggleCiting = {
                            val value = !showCitations
                            showCitations = value
                            saveUpdated(graph)
                        },
                        filterCited = showReferences,
                        onToggleCited = {
                            val value = !showReferences
                            showReferences = value
                            saveUpdated(graph)
                        },
                        minCitations = minimumCitations,
                        onMinCitationsChanged = {
                            minimumCitations = it
                            saveUpdated(graph)
                        },
                        maxCitations = maximumCitations,
                        onMaxCitationsChanged = {
                            maximumCitations = it
                            saveUpdated(graph)
                        },
                        minimumSimilarityPercent = minimumSimilarityPercent,
                        onMinimumSimilarityChanged = {
                            minimumSimilarityPercent = it
                            saveUpdated(graph)
                        },
                        showInterconnections = showInterconnections,
                        onToggleInterconnections = {
                            val value = !showInterconnections
                            showInterconnections = value
                            saveUpdated(graph)
                        },
                        showDisqualified = showDisqualified,
                        onToggleShowDisqualified = {
                            val value = !showDisqualified
                            showDisqualified = value
                            saveUpdated(graph)
                        },
                        initiallyExpanded = true,
                        embedded = true,
                    )
                }
                }
                OutlinedButton(onClick = onRename) { Text(stringResource(Res.string.rename)) }
            }
        }

        if (isSaving) {
            GraphStatusCard(message = stringResource(Res.string.saving_graph_changes), isError = false)
        }
        errorMessage?.let { message ->
            GraphStatusCard(message = message, isError = true)
        }

        // Details overlay the canvas so opening them does not restart its layout.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LegacyGraphCanvasPanel(
                modifier = Modifier.fillMaxSize(),
                graph = graph,
                papers = filteredGraphPapers,
                selectedPaperId = selectedPaperId,
                onSelectPaper = { selectedPaperId = it },
                disqualifiedPaperIds = disqualifiedPaperIds,
                visibleGraph = filteredLegacyGraph,
                initialNodePositions = persistedNodePositions,
                onPositionsChanged = { positions ->
                    val mergedPositions = persistedNodePositions + positions
                    if (mergedPositions != persistedNodePositions) {
                        persistedNodePositions = mergedPositions
                        saveUpdated(latestRequestedGraph.copy(nodePositions = mergedPositions))
                    }
                },
            )
            if (graphPapers.isEmpty()) {
                EmptyGraphStateCard(
                    modifier = Modifier.align(Alignment.Center),
                    onClick = { showSeedPicker = true },
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !compact && selectedNode != null,
                enter = fadeIn() + slideInHorizontally { it / 3 },
                exit = fadeOut() + slideOutHorizontally { it / 3 },
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                paperDetails(
                    Modifier
                        .width(360.dp)
                        .fillMaxHeight(),
                )
            }
                    /* GraphDetailsPanel(
                        graph = graph,
                        papers = visibleGraphPapers,
                        allPapers = graphPapers,
                        selectedPaper = selectedPaper,
                        paperQuery = paperQuery,
                        sortByTitle = sortByTitle,
                        onPaperQueryChange = { paperQuery = it },
                        onSortChange = { sortByTitle = !sortByTitle },
                        onSelectPaper = { selectedPaperId = it },
                        onAddPaper = { showAddPaperDialog = true },
                        onRemovePaper = { paperId ->
                            selectedPaperId = null
                            saveUpdated(
                                graph.copy(
                                    paperIds = graph.paperIds.filterNot { it == paperId },
                                    connections = graph.connections.filter {
                                        it.fromPaperId != paperId && it.toPaperId != paperId
                                    },
                                ),
                            )
                        },
                        onConnect = { showConnectionDialog = true },
                        onExpand = expandGraph,
                        isExpanding = isExpanding,
                        onRemoveConnection = { connectionToRemove = it },
                        showReferences = showReferences,
                        onToggleReferences = { showReferences = !showReferences },
                        showCitations = showCitations,
                        onToggleCitations = { showCitations = !showCitations },
                        showInterconnections = showInterconnections,
                        onToggleInterconnections = { showInterconnections = !showInterconnections },
                        minimumCitations = minimumCitations,
                        onMinimumCitationsChange = { minimumCitations = it },
                    ) */
        }
    }

    if (compact && selectedNode != null && !showReviewDialog && !showInsightsDialog && !showGraphAssistant) {
        ModalBottomSheet(
            onDismissRequest = { selectedPaperId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            paperDetails(Modifier.fillMaxWidth().fillMaxHeight(0.9f))
        }
    }

    if (showAddPaperDialog) {
        AddGraphPapersDialog(
            papers = availablePapers,
            onDismiss = { showAddPaperDialog = false },
            onAdd = { paper ->
                saveUpdated(graph.copy(paperIds = (graph.paperIds + paper.id).distinct()))
                selectedPaperId = paper.id
                showAddPaperDialog = false
            },
        )
    }

    if (showSeedPicker) {
        PaperSearchPickerDialog(
            seeds = graphPapers.filter { it.id in (graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }) },
            query = seedQuery,
            results = seedResults,
            isSearching = isSearchingSeeds,
            isAdding = isAddingSeed,
            error = seedPickerError,
            onQueryChange = { seedQuery = it },
            onSearch = { searchSeeds(0) },
            page = seedSearchPage,
            hasNextPage = seedHasNextPage,
            onPreviousPage = { searchSeeds(seedSearchPage - 1) },
            onNextPage = { searchSeeds(seedSearchPage + 1) },
            onAdd = addSeed,
            onRemove = removeSeed,
            onDismiss = { showSeedPicker = false },
        )
    }

    if (showReviewDialog && selectedNode != null) {
        Dialog(
            onDismissRequest = { showReviewDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            GuidedReviewPanel(
                modifier = Modifier.safeDrawingPadding().imePadding().padding(12.dp)
                    .widthIn(max = 720.dp).fillMaxWidth().heightIn(max = 820.dp),
                node = selectedNode,
                candidates = guidedCandidates,
                aiReview = selectedAiReview,
                isEvaluating = isAiFiltering,
                evaluatedCount = aiEvaluatedCount,
                evaluationTotalCount = aiReviewTotalCount,
                evaluationSourceTitle = graphPapers.firstOrNull { it.id == aiReviewSourceId }?.title.orEmpty(),
                isSaving = isSaving,
                errorMessage = aiFilterError.takeIf { aiReviewSourceId == selectedPaperId },
                saveError = errorMessage,
                onClose = { showReviewDialog = false },
                onShowDetails = { showReviewDialog = false },
                onShowInsights = { showReviewDialog = false; showInsightsDialog = true },
                reviewFocus = reviewFocus,
                agent = reviewAgent,
                onReviewFocusChanged = {
                    reviewFocus = it
                    saveUpdated(graph)
                    aiFilterError = null
                },
                onRunAiReview = runAiGuidedReview,
                onApplyAll = {
                    selectedAiReview?.let { applyReviewDecisions(it.pendingDecisions()) }
                },
                onResolve = { id, verdict -> applyReviewDecisions(mapOf(id to verdict)) },
                onRetrySave = { saveUpdated(graph) },
            )
        }
    }

    if (showGraphAssistant) {
        GraphAssistantDialog(
            graph = graph,
            papers = graphPapers,
            agent = reviewAgent,
            isSaving = isSaving || isAiFiltering || isExpanding || isDiscoveringConnections,
            saveError = errorMessage,
            onDismiss = { showGraphAssistant = false },
            onRetrySave = { saveUpdated(graph) },
            onApply = { decisions ->
                showDisqualified = false
                applyReviewDecisions(decisions)
            },
            onRemoveDisqualified = {
                val updated = latestRequestedGraph.copy(
                    disqualifiedPaperIds = disqualifiedPaperIds,
                    guidedKeptPaperIds = guidedKeptIds,
                    aiReviews = aiReviews,
                    hiddenReferencePaperIds = hiddenReferencePaperIds,
                    hiddenCitationPaperIds = hiddenCitationPaperIds,
                    nodePositions = latestRequestedGraph.nodePositions + persistedNodePositions,
                ).withoutDisqualifiedPapers()
                persistedNodePositions = updated.nodePositions
                disqualifiedPaperIds = updated.disqualifiedPaperIds
                guidedKeptIds = updated.guidedKeptPaperIds
                aiReviews = updated.aiReviews
                hiddenReferencePaperIds = updated.hiddenReferencePaperIds
                hiddenCitationPaperIds = updated.hiddenCitationPaperIds
                if (selectedPaperId !in updated.paperIds) selectedPaperId = null
                saveUpdated(updated)
            },
        )
    }

    if (showInsightsDialog) {
        GuidedInsightsDialog(
            node = null,
            review = graphInsightsReview,
            keptElsewhere = emptySet(),
            onLoad = {},
            onKeep = keepPaper,
            onSkip = { applyReviewDecisions(mapOf(it to GraphReviewVerdict.DISQUALIFY)) },
            onUndo = { applyReviewDecisions(mapOf(it to null)) },
            onDismiss = { showInsightsDialog = false },
            graphTitle = graph.name,
        )
    }

    if (showConnectionDialog) {
        CreateConnectionDialog(
            papers = graphPapers,
            sourcePaper = selectedPaper,
            existingConnections = graph.connections,
            onDismiss = { showConnectionDialog = false },
            onCreate = { targetId, type ->
                val sourceId = selectedPaperId
                if (sourceId == null || sourceId == targetId) {
                    onError(selectPaperDifferentTarget)
                } else {
                    saveUpdated(
                        graph.copy(
                            connections = (
                                graph.connections + GraphConnection(
                                    fromPaperId = sourceId,
                                    toPaperId = targetId,
                                    type = type,
                                )
                            ).distinct(),
                        ),
                    )
                }
                showConnectionDialog = false
            },
        )
    }

    connectionToRemove?.let { connection ->
        AlertDialog(
            onDismissRequest = { connectionToRemove = null },
            title = { Text(stringResource(Res.string.remove) + "?") },
            text = { Text(stringResource(Res.string.remove_relationship_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        saveUpdated(graph.copy(connections = graph.connections - connection))
                        connectionToRemove = null
                    },
                ) { Text(stringResource(Res.string.remove)) }
            },
            dismissButton = {
                TextButton(onClick = { connectionToRemove = null }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun GraphDetailsPanel(
    modifier: Modifier = Modifier,
    graph: ResearchGraph,
    papers: List<Paper>,
    allPapers: List<Paper>,
    selectedPaper: Paper?,
    paperQuery: String,
    sortByTitle: Boolean,
    onPaperQueryChange: (String) -> Unit,
    onSortChange: () -> Unit,
    onSelectPaper: (String) -> Unit,
    onAddPaper: () -> Unit,
    onRemovePaper: (String) -> Unit,
    onConnect: () -> Unit,
    onExpand: (GraphExpansionDirection) -> Unit,
    isExpanding: Boolean,
    onRemoveConnection: (GraphConnection) -> Unit,
    showReferences: Boolean,
    onToggleReferences: () -> Unit,
    showCitations: Boolean,
    onToggleCitations: () -> Unit,
    showInterconnections: Boolean,
    onToggleInterconnections: () -> Unit,
    minimumCitations: Int,
    onMinimumCitationsChange: (Int) -> Unit,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(stringResource(Res.string.graph_guide), style = MaterialTheme.typography.titleMedium)
                Text(
                    graphGuide(graph, allPapers),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Text(stringResource(Res.string.graph_filters), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = showReferences,
                        onClick = onToggleReferences,
                        label = { Text(stringResource(Res.string.references)) },
                    )
                    FilterChip(
                        selected = showCitations,
                        onClick = onToggleCitations,
                        label = { Text(stringResource(Res.string.citations)) },
                    )
                }
                FilterChip(
                    selected = showInterconnections,
                    onClick = onToggleInterconnections,
                    label = { Text(stringResource(Res.string.interconnections)) },
                )
                OutlinedTextField(
                    value = minimumCitations.toString(),
                    onValueChange = { onMinimumCitationsChange(it.toIntOrNull()?.coerceAtLeast(0) ?: 0) },
                    label = { Text(stringResource(Res.string.minimum_citations)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        modifier = Modifier.weight(1f),
                        value = paperQuery,
                        onValueChange = onPaperQueryChange,
                        label = { Text(stringResource(Res.string.filter_papers)) },
                        singleLine = true,
                    )
                    TextButton(onClick = onSortChange) {
                        Text(if (sortByTitle) "A-Z" else stringResource(Res.string.recent))
                    }
                }
            }
            item {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onAddPaper,
                ) {
                    Text(stringResource(Res.string.add_saved_paper))
                }
            }
            if (papers.isEmpty()) {
                item {
                    Text(
                        if (allPapers.isEmpty()) {
                            stringResource(Res.string.no_papers_in_graph)
                        } else {
                            "No papers match this filter."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    Text(stringResource(Res.string.papers), style = MaterialTheme.typography.titleSmall)
                }
                items(papers, key = Paper::id) { paper ->
                    GraphPaperRow(
                        paper = paper,
                        selected = paper.id == selectedPaper?.id,
                        onSelect = { onSelectPaper(paper.id) },
                        onRemove = { onRemovePaper(paper.id) },
                    )
                }
            }
            if (selectedPaper != null) {
                item {
                    SelectedPaperCard(
                        paper = selectedPaper,
                        graph = graph,
                        onConnect = onConnect,
                        onExpand = onExpand,
                        isExpanding = isExpanding,
                    )
                }
            }
            item {
                Text(stringResource(Res.string.connections), style = MaterialTheme.typography.titleSmall)
            }
            if (graph.connections.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.connections_map_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(graph.connections) { connection ->
                    ConnectionRow(
                        connection = connection,
                        papers = allPapers,
                        onRemove = { onRemoveConnection(connection) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphPaperRow(
    paper: Paper,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(paper.title, style = MaterialTheme.typography.bodyMedium)
                Text(
                    paper.authors.take(2).joinToString().ifEmpty { stringResource(Res.string.author_details_unavailable) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onSelect) {
                Text(if (selected) stringResource(Res.string.selected) else stringResource(Res.string.inspect))
            }
            TextButton(onClick = onRemove) { Text(stringResource(Res.string.remove)) }
        }
    }
}

@Composable
private fun SelectedPaperCard(
    paper: Paper,
    graph: ResearchGraph,
    onConnect: () -> Unit,
    onExpand: (GraphExpansionDirection) -> Unit,
    isExpanding: Boolean,
) {
    val seedIds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }
    val isSeed = paper.id in seedIds
    val isReference = graph.connections.any { it.fromPaperId in seedIds && it.toPaperId == paper.id }
    val role = when {
        isSeed -> stringResource(Res.string.seed_paper)
        isReference -> stringResource(Res.string.reference)
        else -> stringResource(Res.string.citation)
    }
    val roleColor = when {
        isSeed -> MaterialTheme.colorScheme.primaryContainer
        isReference -> Color(0xFFCCFBF1)
        else -> Color(0xFFFEF3C7)
    }
    val roleTextColor = when {
        isSeed -> MaterialTheme.colorScheme.onPrimaryContainer
        isReference -> Color(0xFF0F766E)
        else -> Color(0xFFB45309)
    }
    val references = graph.connections.count { it.fromPaperId == paper.id }
    val citations = graph.connections.count { it.toPaperId == paper.id }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = roleColor,
                ) {
                    Text(
                        role,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = roleTextColor,
                    )
                }
                Text(
                    "${paper.citationCount ?: 0} citations",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                paper.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (paper.authors.isNotEmpty()) {
                Text(
                    paper.authors.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                listOfNotNull(
                    paper.year?.let { "Year $it" },
                    paper.doi?.let { "DOI $it" },
                ).joinToString("  •  ").ifEmpty { stringResource(Res.string.local_metadata_only) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                listOfNotNull(
                    "${paper.referenceCount ?: references} references",
                    "$citations citing papers",
                ).joinToString("  •  "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (!paper.abstractText.isNullOrBlank()) {
                Text(
                    paper.abstractText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.graph_actions), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onExpand(GraphExpansionDirection.CITATIONS) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.citations), style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(onClick = { onExpand(GraphExpansionDirection.REFERENCES) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.references), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.create_connection))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onExpand(GraphExpansionDirection.REFERENCES) },
                    enabled = !isExpanding,
                ) { Text(stringResource(Res.string.load_references)) }
                TextButton(
                    onClick = { onExpand(GraphExpansionDirection.CITATIONS) },
                    enabled = !isExpanding,
                ) { Text(stringResource(Res.string.load_citations)) }
            }
            if (isExpanding) {
                Text(stringResource(Res.string.loading_citation_connections), style = MaterialTheme.typography.bodySmall)
            }
            if (graph.connections.none { it.fromPaperId == paper.id || it.toPaperId == paper.id }) {
                Text(
                    stringResource(Res.string.relationship_insight_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ConnectionRow(
    connection: GraphConnection,
    papers: List<Paper>,
    onRemove: () -> Unit,
) {
    val from = papers.firstOrNull { it.id == connection.fromPaperId }?.title ?: connection.fromPaperId
    val to = papers.firstOrNull { it.id == connection.toPaperId }?.title ?: connection.toPaperId
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(Res.string.connection_path, from.take(26), to.take(26)), style = MaterialTheme.typography.bodySmall)
            Text(
                connection.type.localizedLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        TextButton(onClick = onRemove) { Text(stringResource(Res.string.remove)) }
    }
}

@Composable
private fun AddGraphPapersDialog(
    papers: List<Paper>,
    onDismiss: () -> Unit,
    onAdd: (Paper) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.add_saved_papers)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (papers.isEmpty()) {
                    item { Text(stringResource(Res.string.all_saved_papers_in_graph)) }
                } else {
                    items(papers, key = Paper::id) { paper ->
                        TextButton(onClick = { onAdd(paper) }) {
                            Text(paper.title)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    )
}

@Composable
private fun EmptyGraphStateCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Card(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .widthIn(min = 280.dp, max = 420.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.research_graph_empty),
                contentDescription = null,
                modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth(),
            )
            Text(
                text = stringResource(Res.string.graph_empty),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.add_seed_to_explore),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Text(
                text = stringResource(Res.string.click_to_add_paper),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun PaperSearchPickerDialog(
    seeds: List<Paper>,
    query: String,
    results: List<Paper>,
    isSearching: Boolean,
    isAdding: Boolean,
    error: String?,
    page: Int,
    hasNextPage: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onAdd: (Paper) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
    libraryMode: Boolean = false,
    savedPaperIds: Set<String> = emptySet(),
    hasSearched: Boolean = false,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            val compact = maxWidth < 640.dp
            Surface(
                modifier = Modifier
                    .padding(if (compact) 0.dp else 24.dp)
                    .widthIn(max = 1100.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(if (compact) 1f else 0.94f),
                shape = RoundedCornerShape(if (compact) 0.dp else 24.dp),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 6.dp,
            ) {
                Column(Modifier.padding(if (compact) 12.dp else 24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.filled_stars), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (libraryMode) stringResource(Res.string.find_papers_openalex)
                            else stringResource(Res.string.seed_papers_count, seeds.size),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(Res.drawable.filled_close), contentDescription = stringResource(Res.string.close_paper_picker))
                        }
                    }
                    Text(
                        if (libraryMode) stringResource(Res.string.search_academic_save)
                        else stringResource(Res.string.search_academic_add_seed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(seeds, key = Paper::id) { seed ->
                            InputChip(
                                selected = true,
                                onClick = {},
                                label = {
                                    Text(
                                        seed.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 220.dp),
                                    )
                                },
                                trailingIcon = if (seeds.size > 1) ({
                                    IconButton(onClick = { onRemove(seed.id) }, modifier = Modifier.size(40.dp)) {
                                        Icon(painterResource(Res.drawable.filled_close), contentDescription = stringResource(Res.string.remove_seed, seed.title), modifier = Modifier.size(18.dp))
                                    }
                                }) else null,
                            )
                        }
                    }
                    if (isAdding) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            if (libraryMode) stringResource(Res.string.saving_paper_locally)
                            else stringResource(Res.string.finding_citation_connections),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Box(Modifier.weight(1f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    modifier = Modifier.weight(1f),
                                    value = query,
                                    onValueChange = onQueryChange,
                                    enabled = !isSearching && !isAdding,
                                    label = { Text(stringResource(Res.string.search_title_author_doi)) },
                                    singleLine = true,
                                )
                                Button(
                                    onClick = onSearch,
                                    enabled = query.isNotBlank() && !isSearching && !isAdding,
                                ) { Text(if (isSearching) stringResource(Res.string.searching) else stringResource(Res.string.search)) }
                            }
                            if (results.isNotEmpty() || page > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (results.isEmpty()) stringResource(Res.string.no_matching_papers) else
                                            stringResource(Res.string.results_range, page * 10 + 1, page * 10 + results.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    SeedSearchPager(
                                        page = page,
                                        hasNext = hasNextPage,
                                        enabled = !isSearching && !isAdding,
                                        onPrevious = onPreviousPage,
                                        onNext = onNextPage,
                                    )
                                }
                            }
                            if (!isSearching && results.isEmpty()) {
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(16.dp),
                                    ) {
                                        Image(
                                            painter = painterResource(Res.drawable.research_graph_empty),
                                            contentDescription = stringResource(Res.string.search_title_author_doi),
                                            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            if (libraryMode && !hasSearched) stringResource(Res.string.search_paper_to_save)
                                            else if (query.isBlank()) stringResource(Res.string.search_paper_add_seed)
                                            else stringResource(Res.string.no_research_papers_query, query),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            if (libraryMode && !hasSearched) stringResource(Res.string.search_openalex_hint)
                                            else if (query.isBlank()) stringResource(Res.string.search_academic_hint)
                                            else stringResource(Res.string.adjust_query_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(results, key = Paper::id) { paper ->
                                        Card(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(paper.title, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        listOfNotNull(
                                                            paper.year?.toString(),
                                                            paper.authors.take(3).joinToString(", ").takeIf { it.isNotBlank() },
                                                        ).joinToString(" · "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Row(
                                                        modifier = Modifier.padding(top = 8.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        paper.year?.let {
                                                            Text("$it", style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                        paper.citationCount?.let {
                                                            Text(stringResource(Res.string.citation_count, "⭐ $it"), style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.tertiary)
                                                        }
                                                        paper.referenceCount?.let {
                                                            Text(stringResource(Res.string.reference_count, it), style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary)
                                                        }
                                                    }
                                                }
                                                TextButton(
                                                    onClick = { onAdd(paper) },
                                                    enabled = !isAdding && (!libraryMode || paper.id !in savedPaperIds),
                                                ) {
                                                    Text(if (!libraryMode) stringResource(Res.string.add_seed)
                                                    else if (paper.id in savedPaperIds) stringResource(Res.string.saved)
                                                    else stringResource(Res.string.save_locally))
                                                }
                                            }
                                        }
                                    }
                                }
                                SeedSearchPager(
                                    page = page,
                                    hasNext = hasNextPage,
                                    enabled = !isSearching && !isAdding,
                                    onPrevious = onPreviousPage,
                                    onNext = onNextPage,
                                )
                            }
                        }
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(Res.string.done))
                    }
                }
            }
        }
    }
}

@Composable
private fun SeedSearchPager(
    page: Int,
    hasNext: Boolean,
    enabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = onPrevious,
            enabled = enabled && page > 0,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text(stringResource(Res.string.previous), style = MaterialTheme.typography.labelSmall) }
        Text(
            "Page ${page + 1}",
            modifier = Modifier.padding(horizontal = 10.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        OutlinedButton(
            onClick = onNext,
            enabled = enabled && hasNext,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text(stringResource(Res.string.next), style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun CreateConnectionDialog(
    papers: List<Paper>,
    sourcePaper: Paper?,
    existingConnections: List<GraphConnection>,
    onDismiss: () -> Unit,
    onCreate: (String, ConnectionType) -> Unit,
) {
    var targetId by remember(sourcePaper?.id) { mutableStateOf(papers.firstOrNull { it.id != sourcePaper?.id }?.id) }
    var type by remember { mutableStateOf(ConnectionType.RELATED_TOPIC) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.create) + " connection") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sourcePaper?.title ?: stringResource(Res.string.select_source_paper))
                if (papers.none { it.id != sourcePaper?.id }) {
                    Text(stringResource(Res.string.add_seed))
                } else {
                    papers.filter { it.id != sourcePaper?.id }.forEach { paper ->
                        FilterChip(
                            selected = targetId == paper.id,
                            onClick = { targetId = paper.id },
                            label = { Text(paper.title.take(34)) },
                        )
                    }
                    Box {
                        OutlinedButton(onClick = { typeMenuExpanded = true }) {
                            Text(type.localizedLabel())
                        }
                        DropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false },
                        ) {
                            ConnectionType.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.localizedLabel()) },
                                    onClick = {
                                        type = option
                                        typeMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    if (targetId != null && existingConnections.any {
                            it.fromPaperId == sourcePaper?.id && it.toPaperId == targetId
                        }) {
                        Text(
                            stringResource(Res.string.relationship_exists),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = sourcePaper != null && targetId != null && papers.any { it.id != sourcePaper.id },
                onClick = { targetId?.let { onCreate(it, type) } },
            ) { Text(stringResource(Res.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun ConnectionType.localizedLabel(): String = when (this) {
        ConnectionType.CITATION -> stringResource(Res.string.citation)
        ConnectionType.SHARED_REFERENCE -> stringResource(Res.string.shared_reference)
        ConnectionType.RELATED_TOPIC -> stringResource(Res.string.related_topic)
    }

@Composable
private fun graphGuide(graph: ResearchGraph, papers: List<Paper>): String {
    return when {
        papers.isEmpty() -> stringResource(Res.string.visual_map_empty)
        graph.connections.isEmpty() -> stringResource(Res.string.connection_path_hint)
        else -> {
            val connectionTypes = graph.connections.map { it.type }.distinct().size
            stringResource(Res.string.graph_relationship_summary, graph.connections.size, connectionTypes)
        }
    }
}
