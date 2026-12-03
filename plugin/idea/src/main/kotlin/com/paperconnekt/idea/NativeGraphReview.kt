package com.paperconnekt.idea

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.akram.bensalem.paper.connekt.core.aiassistant.*
import com.akram.bensalem.paper.connekt.core.settings.createApiKeysStore
import com.akram.bensalem.paper.connekt.feature.assistant.component.ChatMarkdown
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.paperconnekt.app.legacygraph.*
import com.paperconnekt.domain.model.*
import com.paperconnekt.secrets.SecretStore
import com.paperconnekt.secrets.SecretKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextArea
import org.jetbrains.jewel.ui.component.TextField

@Composable
internal fun NativeGraphReview(
    graph: ResearchGraph,
    library: List<Paper>,
    sourcePaperId: String?,
    store: NativeContestStore,
    secrets: SecretStore,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val apiKeys = remember { createApiKeysStore() }
    val modelSettings by apiKeys.apiKeys.collectAsState()
    val agent = remember(secrets, apiKeys) {
        KoogResearchAgent({
            AgentCredentials(
                openAiKey = secrets.read(SecretKey.OPENAI).orEmpty(),
                mistralKey = secrets.read(SecretKey.MISTRAL).orEmpty(),
                selectedModel = apiKeys.apiKeys.value.researchModel,
            )
        })
    }
    val papers = (library + graph.discoveredPapers).distinctBy(Paper::id).filter { it.id in graph.paperIds }
    val source = papers.firstOrNull { it.id == sourcePaperId }
    val reviewKey = source?.id ?: "__graph__"
    val review = graph.aiReviews[reviewKey]
    val context = rememberTextFieldState(graph.guidedReviewContext)
    val language = rememberTextFieldState(graph.guidedReviewLanguage)
    val domain = rememberTextFieldState(graph.guidedReviewApplicationDomain)
    val keywords = rememberTextFieldState(graph.guidedReviewKeywords)
    val details = rememberTextFieldState(graph.guidedReviewDetails)
    val question = rememberTextFieldState()
    val focusRequest = rememberTextFieldState()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showFocus by remember { mutableStateOf(review == null) }
    var history by remember { mutableStateOf(emptyList<AgentTurn>()) }
    val seeds = graph.seedPaperIds.ifEmpty { graph.paperIds.take(1) }.toSet()
    val candidates = source?.let { rankGuidedCandidates(it.id, graph.toLegacyGraph(papers)).filter { it.node.paper.id !in seeds } }
    val targets = candidates?.map { it.node.paper } ?: papers.filter { it.id !in seeds }
    val focus = GraphReviewFocus(context.text.toString(), language.text.toString(), domain.text.toString(),
        keywords.text.toString(), details.text.toString())

    fun act(operation: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                reportNativeLibraryError("Graph review failed", exception)
                error = exception.message ?: "Could not complete the review. No automatic decisions were applied."
            } finally {
                busy = false
                progress = ""
            }
        }
    }

    suspend fun apply(choices: Map<String, GraphReviewVerdict?>) {
        store.editGraph(graph.id) { it.withReviewDecisions(choices).copy(showDisqualified = false) }
    }

    NativeDialog(if (source == null) "Graph assistant and filtering" else "Guided review: ${source.title}",
        onClose = { if (!busy) onClose() }, maxDialogWidth = 760.dp, maxDialogHeight = 760.dp) {
        NativeActions {
            NativeToolButton("Research focus", NativeIcon.Edit, selected = showFocus, showLabel = true) { showFocus = !showFocus }
            NativeMenu(ResearchAgentModels.fromId(modelSettings.researchModel).label, ResearchAgentModels.all.map { model ->
                NativeMenuAction(model.label, NativeIcon.Assistant, enabled = !busy, selected = model.id == modelSettings.researchModel) {
                    act { apiKeys.save(apiKeys.apiKeys.value.copy(researchModel = model.id)) }
                }
            }, icon = NativeIcon.Assistant, showLabel = true)
            NativeMeta("${targets.size} non-seed papers")
            if (review != null) NativeMeta("${review.keepCount} AI keep | ${review.disqualifyCount} AI disqualify | ${review.pendingCount} pending")
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showFocus) item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NativeMeta("Research context")
                    TextField(context, Modifier.fillMaxWidth(), enabled = !busy)
                    NativeMeta("Language")
                    TextField(language, Modifier.fillMaxWidth(), enabled = !busy)
                    NativeMeta("Application domain")
                    TextField(domain, Modifier.fillMaxWidth(), enabled = !busy)
                    NativeMeta("Keywords")
                    TextField(keywords, Modifier.fillMaxWidth(), enabled = !busy)
                    NativeMeta("Additional criteria")
                    TextArea(details, Modifier.fillMaxWidth().height(80.dp), enabled = !busy)
                    NativeMeta("Ask AI to refine the focus (review and save the proposed fields yourself)")
                    TextField(focusRequest, Modifier.fillMaxWidth(), enabled = !busy,
                        placeholder = { Text("Describe how to revise your criteria...") })
                    OutlinedButton(enabled = !busy && focusRequest.text.isNotBlank(), onClick = {
                        act {
                            val response = withContext(Dispatchers.Default) {
                                agent.respond(AgentRequest(FOCUS_ASSISTANT_PROMPT, emptyList(),
                                    "Current focus:\n${focus.toPrompt()}\nSelected paper: ${source?.title.orEmpty()}\n" +
                                        "Researcher's request: ${focusRequest.text}", emptyList()))
                            }
                            val proposal = parseFocusProposal(response)
                            context.setTextAndPlaceCursorAtEnd(proposal.context)
                            language.setTextAndPlaceCursorAtEnd(proposal.language)
                            domain.setTextAndPlaceCursorAtEnd(proposal.applicationDomain)
                            keywords.setTextAndPlaceCursorAtEnd(proposal.keywords)
                            details.setTextAndPlaceCursorAtEnd(proposal.details)
                        }
                    }) { Text("Propose revised focus") }
                    OutlinedButton(enabled = !busy, onClick = {
                        act {
                            store.editGraph(graph.id) { it.withNativeReviewFocus(focus) }
                            showFocus = false
                        }
                    }) { Text("Save focus") }
                }
            }
            item {
                NativeActions {
                    DefaultButton(enabled = !busy && !focus.isEmpty && targets.isNotEmpty(), onClick = {
                        val requestedIds = graph.paperIds.toSet()
                        val requestedSeeds = seeds
                        act {
                            val decisions = mutableListOf<GraphAiDecision>()
                            if (source != null && candidates != null) {
                                candidates.chunked(GUIDED_REVIEW_BATCH_SIZE).forEach { batch ->
                                    progress = "Classifying ${decisions.size} / ${targets.size}..."
                                    val response = withContext(Dispatchers.Default) {
                                        agent.respond(AgentRequest(GUIDED_REVIEW_AI_SYSTEM_PROMPT, emptyList(),
                                            guidedReviewPrompt(source, focus, batch), emptyList()))
                                    }
                                    decisions += parseGuidedReviewDecisions(response, batch.map { it.node.paper.id }.toSet())
                                }
                            } else targets.chunked(GUIDED_REVIEW_BATCH_SIZE).forEach { batch ->
                                progress = "Classifying ${decisions.size} / ${targets.size}..."
                                val response = withContext(Dispatchers.Default) {
                                    agent.respond(AgentRequest(GRAPH_FILTER_PROMPT, emptyList(),
                                        graphFilterPrompt(focus.toPrompt(), batch), emptyList()))
                                }
                                decisions += parseGuidedReviewDecisions(response, batch.map(Paper::id).toSet())
                            }
                            store.editGraph(graph.id) { current ->
                                check(current.paperIds.toSet() == requestedIds &&
                                    current.seedPaperIds.ifEmpty { current.paperIds.take(1) }.toSet() == requestedSeeds) {
                                    "The graph changed while reviewing. Retry against the latest graph."
                                }
                                current.withNativeReviewFocus(focus).copy(
                                    aiReviews = current.aiReviews + (reviewKey to GraphAiReview(focus, decisions)),
                                )
                            }
                            showFocus = false
                        }
                    }) { Text(if (busy) "Working..." else "Ask AI to propose keep / disqualify") }
                    if (review != null) OutlinedButton(enabled = !busy && review.pendingCount > 0, onClick = {
                        act { apply(review.pendingDecisions()) }
                    }) { Text("Accept all pending proposals") }
                }
                NativeMeta("Proposals never change the graph until you accept or override them. Seeds are protected.", maxLines = 2)
            }
            if (review != null) items(review.decisions, key = { it.paperId }) { decision ->
                val resolved = review.userDecisions[decision.paperId]
                NativeCard {
                    NativeCardTitle(papers.firstOrNull { it.id == decision.paperId }?.title ?: decision.paperId)
                    NativeMeta("AI: ${decision.verdict.name} | ${resolved?.let { "Applied: ${it.name}" } ?: "Pending"}")
                    Text(decision.reason)
                    NativeActions {
                        NativeToolButton("Keep", NativeIcon.Check, enabled = !busy, showLabel = true) {
                            act { apply(mapOf(decision.paperId to GraphReviewVerdict.KEEP)) }
                        }
                        NativeToolButton("Disqualify", NativeIcon.Close, enabled = !busy, showLabel = true) {
                            act { apply(mapOf(decision.paperId to GraphReviewVerdict.DISQUALIFY)) }
                        }
                        NativeToolButton("Undo decision", NativeIcon.Refresh, enabled = !busy && resolved != null, showLabel = true) {
                            act { apply(mapOf(decision.paperId to null)) }
                        }
                    }
                }
            }
            item { NativeSectionLabel("Ask about this graph") }
            items(history) { turn ->
                NativeCard {
                    NativeMeta(if (turn.role == AgentRole.USER) "You" else "Assistant")
                    ChatMarkdown(turn.text, imageTransformer = Coil3ImageTransformerImpl)
                }
            }
            item {
                TextArea(question, Modifier.fillMaxWidth().height(80.dp), enabled = !busy,
                    placeholder = { Text("Ask about methods, connections or research directions...") })
                OutlinedButton(enabled = !busy && question.text.isNotBlank(), onClick = {
                    val text = question.text.toString().trim()
                    act {
                        val answer = withContext(Dispatchers.Default) {
                            agent.respond(AgentRequest(GRAPH_ASSISTANT_PROMPT, history,
                                "Graph: ${graph.name}. Question: $text", graphAssistantTools(graph, papers)))
                        }
                        require(answer.isNotBlank()) { "The provider returned an empty answer." }
                        history = history + AgentTurn(AgentRole.USER, text) + AgentTurn(AgentRole.ASSISTANT, answer)
                        question.edit { replace(0, length, "") }
                    }
                }) { Text("Ask graph assistant") }
            }
            if (graph.disqualifiedPaperIds.isNotEmpty()) item {
                OutlinedButton(enabled = !busy, onClick = {
                    if (confirmNative("Remove disqualified papers from this graph? Saved Library papers are kept.")) {
                        act { store.editGraph(graph.id) { it.withoutDisqualifiedPapers() } }
                    }
                }) { Text("Remove disqualified papers from graph") }
            }
        }
        if (progress.isNotBlank()) NativeMeta(progress)
        error?.let { Text(it, color = Color(0xFFE5534B)) }
    }
}

private fun ResearchGraph.withNativeReviewFocus(focus: GraphReviewFocus): ResearchGraph = copy(
    guidedReviewContext = focus.context,
    guidedReviewLanguage = focus.language,
    guidedReviewApplicationDomain = focus.applicationDomain,
    guidedReviewKeywords = focus.keywords,
    guidedReviewDetails = focus.details,
)
