package com.paperconnekt.app.legacygraph.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRequest
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRole
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentTurn
import com.akram.bensalem.paper.connekt.core.aiassistant.ResearchAgent
import com.akram.bensalem.paper.connekt.feature.assistant.providerFailureMessage
import com.paperconnekt.app.legacygraph.GRAPH_ASSISTANT_PROMPT
import com.paperconnekt.app.legacygraph.GRAPH_FILTER_PROMPT
import com.paperconnekt.app.legacygraph.GUIDED_REVIEW_BATCH_SIZE
import com.paperconnekt.app.legacygraph.graphAssistantTools
import com.paperconnekt.app.legacygraph.graphFilterPrompt
import com.paperconnekt.app.legacygraph.parseGuidedReviewDecisions
import com.paperconnekt.app.resources.*
import com.paperconnekt.domain.model.GraphAiDecision
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GraphAssistantDialog(
    graph: ResearchGraph,
    papers: List<Paper>,
    agent: ResearchAgent,
    isSaving: Boolean,
    saveError: String?,
    onApply: (Map<String, GraphReviewVerdict?>) -> Unit,
    onRemoveDisqualified: () -> Unit,
    onRetrySave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var history by remember { mutableStateOf<List<AgentTurn>>(emptyList()) }
    var proposals by remember { mutableStateOf<List<GraphAiDecision>>(emptyList()) }
    var choices by remember { mutableStateOf<Map<String, GraphReviewVerdict>>(emptyMap()) }
    var proposalPapers by remember { mutableStateOf<List<Paper>>(emptyList()) }
    var proposalSeeds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var proposalPaperIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var proposalCriteria by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemoval by remember { mutableStateOf(false) }
    var removalSnapshot by remember { mutableStateOf<Set<String>>(emptySet()) }
    val seeds = graph.seedPaperIds.ifEmpty { graph.paperIds.firstOrNull()?.let(::listOf).orEmpty() }.toSet()
    val candidates = papers.filterNot { it.id in seeds }
    val missingCount = (graph.paperIds.toSet() - papers.map { it.id }.toSet()).size
    val proposalsCurrent = proposalPapers == candidates && proposalSeeds == seeds &&
        proposalPaperIds == graph.paperIds.toSet() && proposalCriteria == input.trim() && missingCount == 0
    val removableIds = (graph.disqualifiedPaperIds intersect graph.paperIds.toSet()) - seeds
    val removableCount = removableIds.size

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.safeDrawingPadding().imePadding().padding(12.dp)
                .widthIn(max = 720.dp).fillMaxWidth().heightIn(max = 820.dp),
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(stringResource(Res.string.graph_assistant_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(Res.string.graph_assistant_description), style = MaterialTheme.typography.bodySmall)
                    if (missingCount > 0) {
                        Text(stringResource(Res.string.graph_assistant_missing, missingCount), color = MaterialTheme.colorScheme.error)
                    }
                }
                items(history) { turn ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                stringResource(if (turn.role == AgentRole.USER) Res.string.graph_assistant_you else Res.string.graph_assistant_title),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(turn.text)
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(Res.string.graph_assistant_input)) },
                        enabled = !busy,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = input.isNotBlank() && !busy,
                            onClick = {
                                val message = input.trim()
                                val previous = history
                                input = ""
                                history = previous + AgentTurn(AgentRole.USER, message)
                                busy = true
                                error = null
                                scope.launch {
                                    try {
                                        val answer = agent.respond(
                                            AgentRequest(
                                                systemPrompt = GRAPH_ASSISTANT_PROMPT,
                                                history = previous,
                                                message = "Graph: ${graph.name}; ${papers.size} available papers, " +
                                                    "${graph.connections.size} connections; $missingCount papers have no metadata.\nQuestion: $message",
                                                tools = graphAssistantTools(graph, papers),
                                            )
                                        )
                                        require(answer.isNotBlank()) { "The AI returned an empty answer." }
                                        history = history + AgentTurn(AgentRole.ASSISTANT, answer)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (exception: Exception) {
                                        input = message
                                        history = previous
                                        error = providerFailureMessage(exception, "AI provider") ?: exception.message ?: "The request failed."
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        ) { Text(stringResource(Res.string.graph_assistant_ask)) }
                        OutlinedButton(
                            enabled = input.isNotBlank() && !busy && candidates.isNotEmpty() && missingCount == 0,
                            onClick = {
                                val criteria = input.trim()
                                val snapshot = candidates
                                val seedSnapshot = seeds
                                val idsSnapshot = graph.paperIds.toSet()
                                busy = true
                                progress = 0
                                error = null
                                proposals = emptyList()
                                scope.launch {
                                    try {
                                        val decisions = mutableListOf<GraphAiDecision>()
                                        snapshot.chunked(GUIDED_REVIEW_BATCH_SIZE).forEach { batch ->
                                            val response = agent.respond(
                                                AgentRequest(GRAPH_FILTER_PROMPT, emptyList(), graphFilterPrompt(criteria, batch), emptyList())
                                            )
                                            decisions += parseGuidedReviewDecisions(response, batch.map { it.id }.toSet())
                                            progress = decisions.size
                                        }
                                        proposals = decisions
                                        choices = decisions.associate { it.paperId to it.verdict }
                                        proposalPapers = snapshot
                                        proposalSeeds = seedSnapshot
                                        proposalPaperIds = idsSnapshot
                                        proposalCriteria = criteria
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (exception: Exception) {
                                        error = providerFailureMessage(exception, "AI provider") ?: exception.message ?: "The filter request failed."
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                        ) { Text(stringResource(Res.string.graph_assistant_propose)) }
                    }
                    if (busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (progress > 0) Text(stringResource(Res.string.graph_assistant_progress, progress, candidates.size))
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    saveError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = onRetrySave, enabled = !isSaving) {
                            Text(stringResource(Res.string.guided_ai_retry_save))
                        }
                    }
                }
                if (proposals.isNotEmpty()) {
                    item {
                        Text(stringResource(Res.string.graph_assistant_proposals), style = MaterialTheme.typography.titleMedium)
                        if (!proposalsCurrent) {
                            Text(stringResource(Res.string.graph_assistant_stale), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    items(proposals, key = { it.paperId }) { decision ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(proposalPapers.firstOrNull { it.id == decision.paperId }?.title ?: decision.paperId)
                                Text(decision.reason, style = MaterialTheme.typography.bodySmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = choices[decision.paperId] == GraphReviewVerdict.KEEP,
                                        onClick = { choices = choices + (decision.paperId to GraphReviewVerdict.KEEP) },
                                        label = { Text(stringResource(Res.string.guided_ai_keep)) },
                                    )
                                    FilterChip(
                                        selected = choices[decision.paperId] == GraphReviewVerdict.DISQUALIFY,
                                        onClick = { choices = choices + (decision.paperId to GraphReviewVerdict.DISQUALIFY) },
                                        label = { Text(stringResource(Res.string.guided_ai_disqualify)) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Button(
                            enabled = proposalsCurrent && !busy && !isSaving && saveError == null,
                            onClick = {
                                onApply(choices.mapValues { it.value })
                                proposals = emptyList()
                            },
                        ) { Text(stringResource(Res.string.graph_assistant_apply)) }
                    }
                }
                item {
                    if (removableCount > 0) {
                        OutlinedButton(
                            onClick = { removalSnapshot = removableIds; confirmRemoval = true },
                            enabled = !busy && !isSaving && saveError == null,
                        ) { Text(stringResource(Res.string.graph_assistant_remove, removableCount)) }
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) }
                }
            }
        }
    }
    if (confirmRemoval) {
        AlertDialog(
            onDismissRequest = { confirmRemoval = false },
            title = { Text(stringResource(Res.string.graph_assistant_remove_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.graph_assistant_remove_confirm, removalSnapshot.size))
                    if (removalSnapshot != removableIds) {
                        Text(stringResource(Res.string.graph_assistant_remove_changed), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onRemoveDisqualified(); confirmRemoval = false },
                    enabled = !isSaving && saveError == null && removalSnapshot.isNotEmpty() && removalSnapshot == removableIds,
                ) {
                    Text(stringResource(Res.string.remove))
                }
            },
            dismissButton = { TextButton(onClick = { confirmRemoval = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}
