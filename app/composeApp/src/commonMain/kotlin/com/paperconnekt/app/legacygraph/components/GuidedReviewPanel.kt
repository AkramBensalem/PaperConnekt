package com.paperconnekt.app.legacygraph.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paperconnekt.app.legacygraph.GuidedCandidate
import com.paperconnekt.app.legacygraph.GuidedRelation
import com.paperconnekt.app.legacygraph.GuidedReviewFocus
import com.paperconnekt.app.legacygraph.PaperNode
import com.paperconnekt.app.resources.*
import com.paperconnekt.domain.model.GraphAiDecision
import com.paperconnekt.domain.model.GraphAiReview
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRequest
import com.akram.bensalem.paper.connekt.core.aiassistant.ResearchAgent
import com.akram.bensalem.paper.connekt.feature.assistant.providerFailureMessage
import com.paperconnekt.app.legacygraph.FOCUS_ASSISTANT_PROMPT
import com.paperconnekt.app.legacygraph.parseFocusProposal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class ProposalFilter { ALL, KEEP, DISQUALIFY, PENDING }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuidedReviewPanel(
    node: PaperNode,
    candidates: List<GuidedCandidate>,
    aiReview: GraphAiReview?,
    isEvaluating: Boolean,
    evaluatedCount: Int,
    evaluationTotalCount: Int,
    evaluationSourceTitle: String,
    isSaving: Boolean,
    errorMessage: String?,
    saveError: String?,
    onClose: () -> Unit,
    onShowDetails: () -> Unit,
    onShowInsights: () -> Unit,
    reviewFocus: GuidedReviewFocus,
    agent: ResearchAgent,
    onReviewFocusChanged: (GuidedReviewFocus) -> Unit,
    onRunAiReview: () -> Unit,
    onApplyAll: () -> Unit,
    onResolve: (String, GraphReviewVerdict?) -> Unit,
    onRetrySave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showForm by remember(node.paper.id) { mutableStateOf(aiReview == null) }
    var showRevision by remember(node.paper.id, aiReview?.decisions) { mutableStateOf(false) }
    var filter by remember(node.paper.id, aiReview?.decisions) { mutableStateOf(ProposalFilter.ALL) }
    var query by remember(node.paper.id, aiReview?.decisions) { mutableStateOf("") }
    LaunchedEffect(node.paper.id, aiReview?.decisions, aiReview?.focus) {
        if (aiReview != null) showForm = false
    }
    val candidatesById = candidates.associateBy { it.node.paper.id }
    val visibleDecisions = aiReview?.decisions.orEmpty()
        .filter { decision ->
            when (filter) {
                ProposalFilter.ALL -> true
                ProposalFilter.KEEP -> decision.verdict == GraphReviewVerdict.KEEP
                ProposalFilter.DISQUALIFY -> decision.verdict == GraphReviewVerdict.DISQUALIFY
                ProposalFilter.PENDING -> decision.paperId !in aiReview?.userDecisions.orEmpty()
            }
        }
        .filter { decision ->
            val paper = candidatesById[decision.paperId]?.node?.paper
            query.isBlank() || paper?.title?.contains(query, ignoreCase = true) == true ||
                paper?.authors?.any { it.contains(query, ignoreCase = true) } == true ||
                decision.reason.contains(query, ignoreCase = true)
        }
        .sortedBy { candidatesById[it.paperId]?.node?.paper?.title?.lowercase() ?: it.paperId }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(Res.string.guided_ai_review_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        GraphAction(painterResource(Res.drawable.filled_insights), stringResource(Res.string.insights), onShowInsights)
                        GraphAction(painterResource(Res.drawable.filled_info), stringResource(Res.string.inspect), onShowDetails)
                        GraphAction(painterResource(Res.drawable.filled_close), stringResource(Res.string.close), onClose)
                    }
                    Text(node.paper.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(Res.string.guided_ai_candidate_count, candidates.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            saveError?.let { error ->
                item(key = "save-error") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onRetrySave, enabled = !isSaving) {
                            Text(stringResource(Res.string.guided_ai_retry_save))
                        }
                    }
                }
            }
            if (showForm) {
                item(key = "form") {
                    GuidedFocusForm(
                        focus = reviewFocus,
                        paper = node.paper,
                        agent = agent,
                        onFocusChanged = onReviewFocusChanged,
                        onRun = onRunAiReview,
                        isBusy = isEvaluating,
                        canRun = candidates.isNotEmpty() && !isSaving && saveError == null,
                    )
                }
            }
            errorMessage?.let { error ->
                item(key = "ai-error") {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (isEvaluating) {
                item(key = "progress") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(
                            stringResource(Res.string.guided_ai_running_for, evaluationSourceTitle),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            stringResource(Res.string.guided_ai_progress, evaluatedCount, evaluationTotalCount),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (aiReview != null) {
                item(key = "summary") {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(Res.string.guided_ai_summary), style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SuggestionLabel(stringResource(Res.string.guided_ai_keep_count, aiReview.keepCount), false)
                                SuggestionLabel(stringResource(Res.string.guided_ai_disqualify_count, aiReview.disqualifyCount), true)
                            }
                            Text(
                                stringResource(
                                    if (aiReview.pendingCount > 0) Res.string.guided_ai_proposals_only else Res.string.guided_ai_all_resolved,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val appliedKeepCount = aiReview.userDecisions.values.count { it == GraphReviewVerdict.KEEP }
                            val appliedDisqualifyCount = aiReview.userDecisions.values.count { it == GraphReviewVerdict.DISQUALIFY }
                            Text(
                                stringResource(Res.string.guided_ai_applied_counts, appliedKeepCount, appliedDisqualifyCount, aiReview.pendingCount),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            if (aiReview.focus != reviewFocus) {
                                Text(
                                    stringResource(Res.string.guided_ai_focus_changed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                            var showUsedFocus by remember(aiReview.focus) { mutableStateOf(false) }
                            TextButton(onClick = { showUsedFocus = !showUsedFocus }) {
                                Text(stringResource(Res.string.guided_ai_focus_used))
                            }
                            AnimatedVisibility(showUsedFocus) {
                                Text(aiReview.focus.toPrompt(), style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                stringResource(when {
                                    saveError != null -> Res.string.guided_ai_unsaved
                                    isSaving -> Res.string.saving_graph_changes
                                    else -> Res.string.guided_ai_saved_locally
                                }),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (saveError == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                            )
                            Button(
                                onClick = onApplyAll,
                                enabled = aiReview.pendingCount > 0 && !isEvaluating && !isSaving && saveError == null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(Res.string.guided_ai_accept_all, aiReview.pendingCount))
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showRevision = !showRevision }, enabled = !isEvaluating) {
                                    Text(stringResource(if (showRevision) Res.string.guided_ai_hide_revision else Res.string.guided_ai_revise))
                                }
                                TextButton(onClick = { showForm = !showForm }, enabled = !isEvaluating) {
                                    Text(stringResource(if (showForm) Res.string.guided_ai_hide_form else Res.string.guided_ai_edit_focus))
                                }
                            }
                        }
                    }
                }
                if (showRevision) {
                    item(key = "revision-controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.guided_ai_revision_hint), style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProposalFilter.entries.forEach { option ->
                                    FilterChip(
                                        selected = filter == option,
                                        onClick = { filter = option },
                                        label = {
                                            Text(stringResource(when (option) {
                                                ProposalFilter.ALL -> Res.string.guided_ai_all
                                                ProposalFilter.KEEP -> Res.string.guided_ai_keep
                                                ProposalFilter.DISQUALIFY -> Res.string.guided_ai_disqualify
                                                ProposalFilter.PENDING -> Res.string.guided_ai_pending
                                            }))
                                        },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                label = { Text(stringResource(Res.string.guided_ai_search)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (visibleDecisions.isEmpty()) {
                        item(key = "no-matches") { Text(stringResource(Res.string.guided_ai_no_matches)) }
                    }
                    items(visibleDecisions, key = { it.paperId }) { decision ->
                        AiDecisionCard(
                            decision = decision,
                            candidate = candidatesById[decision.paperId],
                            userDecision = aiReview.userDecisions[decision.paperId],
                            enabled = !isEvaluating && !isSaving && saveError == null && decision.paperId in candidatesById,
                            onResolve = { onResolve(decision.paperId, it) },
                        )
                    }
                }
            } else if (candidates.isEmpty()) {
                item(key = "empty") { Text(stringResource(Res.string.guided_ai_no_connections)) }
            }
        }
    }
}

@Composable
private fun GuidedFocusForm(
    focus: GuidedReviewFocus,
    paper: com.paperconnekt.domain.model.Paper,
    agent: ResearchAgent,
    onFocusChanged: (GuidedReviewFocus) -> Unit,
    onRun: () -> Unit,
    isBusy: Boolean,
    canRun: Boolean,
) {
    val scope = rememberCoroutineScope()
    var instruction by remember(paper.id) { mutableStateOf("") }
    var proposal by remember(paper.id) { mutableStateOf<GuidedReviewFocus?>(null) }
    var proposalBase by remember(paper.id) { mutableStateOf<GuidedReviewFocus?>(null) }
    var proposalInstruction by remember(paper.id) { mutableStateOf("") }
    var proposing by remember(paper.id) { mutableStateOf(false) }
    var proposalError by remember(paper.id) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.guided_review_focus), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.guided_review_ai_description), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(Res.string.guided_ai_focus_reused), style = MaterialTheme.typography.labelSmall)
        OutlinedTextField(
            value = instruction,
            onValueChange = { instruction = it },
            label = { Text(stringResource(Res.string.focus_assistant_instruction)) },
            enabled = !isBusy && !proposing,
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = instruction.isNotBlank() && !isBusy && !proposing,
            onClick = {
                val base = focus
                val request = instruction.trim()
                proposing = true
                proposal = null
                proposalError = null
                scope.launch {
                    try {
                        val response = agent.respond(
                            AgentRequest(
                                systemPrompt = FOCUS_ASSISTANT_PROMPT,
                                history = emptyList(),
                                message = "Existing focus:\n${base.toPrompt()}\n\nSelected paper:\n" +
                                    "Title: ${paper.title}\nAbstract: ${paper.abstractText.orEmpty().take(2_000)}\n\n" +
                                    "Researcher's request:\n$request",
                                tools = emptyList(),
                            )
                        )
                        proposal = parseFocusProposal(response)
                        proposalBase = base
                        proposalInstruction = request
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (exception: Exception) {
                        proposalError = providerFailureMessage(exception, "AI provider")
                            ?: exception.message ?: "The focus proposal failed."
                    } finally {
                        proposing = false
                    }
                }
            },
        ) { Text(stringResource(if (proposing) Res.string.focus_assistant_working else Res.string.focus_assistant_propose)) }
        proposalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        proposal?.let { suggested ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.focus_assistant_preview), style = MaterialTheme.typography.titleSmall)
                    Text(suggested.toPrompt(), style = MaterialTheme.typography.bodySmall)
                    if (focus != proposalBase || instruction.trim() != proposalInstruction) {
                        Text(stringResource(Res.string.focus_assistant_stale), color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isBusy && !proposing && focus == proposalBase && instruction.trim() == proposalInstruction,
                            onClick = { onFocusChanged(suggested); proposal = null },
                        ) { Text(stringResource(Res.string.focus_assistant_apply)) }
                        TextButton(onClick = { proposal = null }) { Text(stringResource(Res.string.cancel)) }
                    }
                }
            }
        }
        OutlinedTextField(
            value = focus.context,
            onValueChange = { onFocusChanged(focus.copy(context = it)) },
            label = { Text(stringResource(Res.string.guided_review_context)) },
            enabled = !isBusy && !proposing,
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
        OutlinedTextField(
            value = focus.language,
            onValueChange = { onFocusChanged(focus.copy(language = it)) },
            label = { Text(stringResource(Res.string.guided_review_language)) },
            enabled = !isBusy && !proposing,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = focus.applicationDomain,
            onValueChange = { onFocusChanged(focus.copy(applicationDomain = it)) },
            label = { Text(stringResource(Res.string.guided_review_application_domain)) },
            enabled = !isBusy && !proposing,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = focus.keywords,
            onValueChange = { onFocusChanged(focus.copy(keywords = it)) },
            label = { Text(stringResource(Res.string.guided_review_keywords)) },
            enabled = !isBusy && !proposing,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = focus.details,
            onValueChange = { onFocusChanged(focus.copy(details = it)) },
            label = { Text(stringResource(Res.string.guided_review_details)) },
            enabled = !isBusy && !proposing,
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = onRun, enabled = canRun && !isBusy && !proposing && !focus.isEmpty, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(Res.drawable.filled_auto_awesome), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (isBusy) Res.string.guided_review_ai_filtering else Res.string.guided_review_ai_filter))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiDecisionCard(
    decision: GraphAiDecision,
    candidate: GuidedCandidate?,
    userDecision: GraphReviewVerdict?,
    enabled: Boolean,
    onResolve: (GraphReviewVerdict?) -> Unit,
) {
    var showAbstract by remember(decision.paperId) { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestionLabel(
                stringResource(if (decision.verdict == GraphReviewVerdict.KEEP) Res.string.guided_ai_keep else Res.string.guided_ai_disqualify),
                decision.verdict == GraphReviewVerdict.DISQUALIFY,
            )
            Text(candidate?.node?.paper?.title ?: decision.paperId, fontWeight = FontWeight.SemiBold)
            candidate?.let {
                Text(
                    listOfNotNull(
                        it.node.paper.authors.takeIf { authors -> authors.isNotEmpty() }?.joinToString(),
                        it.node.paper.year?.toString(),
                    ).joinToString(" - "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(if (it.relation == GuidedRelation.REFERENCE) Res.string.reference else Res.string.citation),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(decision.reason, style = MaterialTheme.typography.bodySmall)
            val abstract = candidate?.node?.paper?.abstractText
            if (!abstract.isNullOrBlank()) {
                TextButton(onClick = { showAbstract = !showAbstract }) {
                    Text(stringResource(if (showAbstract) Res.string.guided_ai_hide_abstract else Res.string.guided_ai_read_abstract))
                }
                AnimatedVisibility(showAbstract) { Text(abstract, style = MaterialTheme.typography.bodySmall) }
            }
            if (userDecision != null) {
                Text(
                    stringResource(
                        when {
                            userDecision == decision.verdict -> Res.string.guided_ai_accepted
                            userDecision == GraphReviewVerdict.KEEP -> Res.string.guided_ai_overridden_keep
                            else -> Res.string.guided_ai_overridden_disqualify
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = { onResolve(null) }, enabled = enabled) {
                    Text(stringResource(Res.string.guided_ai_undo_decision))
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onResolve(decision.verdict) }, enabled = enabled) {
                        Text(stringResource(Res.string.guided_ai_accept))
                    }
                    OutlinedButton(
                        onClick = {
                            onResolve(if (decision.verdict == GraphReviewVerdict.KEEP) GraphReviewVerdict.DISQUALIFY else GraphReviewVerdict.KEEP)
                        },
                        enabled = enabled,
                    ) {
                        Text(stringResource(
                            if (decision.verdict == GraphReviewVerdict.KEEP) Res.string.guided_ai_override_disqualify
                            else Res.string.guided_ai_override_keep
                        ))
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionLabel(text: String, disqualify: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (disqualify) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (disqualify) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
    }
}
