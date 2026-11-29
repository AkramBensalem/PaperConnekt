package com.paperconnekt.app.legacygraph.components

import org.jetbrains.compose.resources.stringResource
import com.paperconnekt.app.resources.Res
import com.paperconnekt.app.resources.filled_arrow_back
import com.paperconnekt.app.resources.filled_arrow_forward
import com.paperconnekt.app.resources.filled_auto_awesome
import com.paperconnekt.app.resources.filled_check
import com.paperconnekt.app.resources.filled_check_circle
import com.paperconnekt.app.resources.filled_close
import com.paperconnekt.app.resources.filled_description
import com.paperconnekt.app.resources.filled_expand_less
import com.paperconnekt.app.resources.filled_expand_more
import com.paperconnekt.app.resources.filled_explore
import com.paperconnekt.app.resources.filled_info
import com.paperconnekt.app.resources.filled_insights
import com.paperconnekt.app.resources.filled_refresh
import com.paperconnekt.app.resources.filled_task_alt
import com.paperconnekt.app.resources.filled_undo
import org.jetbrains.compose.resources.painterResource
import com.paperconnekt.app.legacygraph.clipChipInteraction
import com.paperconnekt.app.legacygraph.interactivePointer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paperconnekt.app.legacygraph.ConnectionType
import com.paperconnekt.app.legacygraph.GuidedAiVerdict
import com.paperconnekt.app.legacygraph.GuidedRelation
import com.paperconnekt.app.legacygraph.GuidedReviewFocus
import com.paperconnekt.app.legacygraph.GuidedReviewState
import com.paperconnekt.app.legacygraph.GuidedSuggestion
import com.paperconnekt.app.legacygraph.PaperNode
import kotlin.math.roundToInt
import com.paperconnekt.app.resources.all_connections_reviewed
import com.paperconnekt.app.resources.citations
import com.paperconnekt.app.resources.dismiss
import com.paperconnekt.app.resources.kept_count
import com.paperconnekt.app.resources.kept_from_paper
import com.paperconnekt.app.resources.kept_in_graph
import com.paperconnekt.app.resources.left_count
import com.paperconnekt.app.resources.manual_connection_browsing
import com.paperconnekt.app.resources.next_connections
import com.paperconnekt.app.resources.references
import com.paperconnekt.app.resources.review_links
import com.paperconnekt.app.resources.review_this_paper
import com.paperconnekt.app.resources.revisit_skipped
import com.paperconnekt.app.resources.show_top_connections
import com.paperconnekt.app.resources.skipped
import com.paperconnekt.app.resources.skipped_count
import com.paperconnekt.app.resources.top_connections
import com.paperconnekt.app.resources.undecided_skip_message
import com.paperconnekt.app.resources.undo
import com.paperconnekt.app.resources.working
import com.paperconnekt.app.resources.guided_review_ai_description
import com.paperconnekt.app.resources.guided_review_ai_filter
import com.paperconnekt.app.resources.guided_review_ai_filtering
import com.paperconnekt.app.resources.guided_review_application_domain
import com.paperconnekt.app.resources.guided_review_context
import com.paperconnekt.app.resources.guided_review_details
import com.paperconnekt.app.resources.guided_review_keywords
import com.paperconnekt.app.resources.guided_review_language
import com.paperconnekt.app.resources.guided_review_focus
import com.paperconnekt.app.resources.guided_review_ai_discarded

/**
 * AI-directed review of a paper's direct references and citing papers.
 */
@Composable
fun GuidedReviewPanel(
    node: PaperNode,
    review: GuidedReviewState,
    isEvaluating: Boolean,
    keptPapers: List<PaperNode>,
    onClose: () -> Unit,
    onShowDetails: () -> Unit,
    onShowInsights: () -> Unit,
    onShowNext: () -> Unit,
    onKeep: (String) -> Unit,
    onSkip: (String) -> Unit,
    onUndo: (String) -> Unit,
    onRevisitSkipped: () -> Unit,
    onReviewPaper: (String) -> Unit,
    onDismissError: () -> Unit,
    reviewFocus: GuidedReviewFocus,
    onReviewFocusChanged: (GuidedReviewFocus) -> Unit,
    onRunAiReview: () -> Unit,
    aiFilterError: String? = null,
    aiFilteredCount: Int? = null,
    modifier: Modifier = Modifier
) {
    var showSettings by remember(node.paper.id) { mutableStateOf(true) }
    val undecided = review.undecided.size
    val isAiBusy = review.isAiEvaluating || isEvaluating

    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(Res.drawable.filled_explore), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (node.connectionType == ConnectionType.CENTRAL) "Guided review · Seed" else "Guided review",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    GraphAction(painterResource(Res.drawable.filled_insights), "Neighborhood insights", onShowInsights)
                    GraphAction(painterResource(Res.drawable.filled_info), "Paper details", onShowDetails)
                    GraphAction(painterResource(Res.drawable.filled_close), "Close guided review", onClose)
                }
                Text(
                    node.paper.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    paperMeta(node),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GuidedProgress(review)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
                item(key = "settings") {
                    GuidedSettings(
                        expanded = showSettings,
                        onToggle = { showSettings = !showSettings },
                        isBusy = review.isLoading || isAiBusy,
                        reviewFocus = reviewFocus,
                        onReviewFocusChanged = onReviewFocusChanged,
                        onRunAiReview = onRunAiReview,
                        aiFilterError = aiFilterError,
                        aiFilteredCount = aiFilteredCount,
                    )
                }

                review.error?.let { error ->
                    item(key = "error") {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                                )
                                IconButton(onClick = onDismissError, modifier = Modifier.interactivePointer()) {
                                    Icon(painterResource(Res.drawable.filled_close), contentDescription = stringResource(Res.string.dismiss), tint = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                    }
                }

                if (review.batch.isEmpty() && !review.isLoading) {
                    item(key = "empty") { GuidedEmptyState(review) }
                }

                itemsIndexed(review.batch, key = { _, suggestion -> "suggestion-${suggestion.paperId}" }) { index, suggestion ->
                    GuidedSuggestionCard(
                        rank = index + 1,
                        suggestion = suggestion,
                        isKept = suggestion.paperId in review.keptIds,
                        isSkipped = suggestion.paperId in review.skippedIds,
                        onKeep = { onKeep(suggestion.paperId) },
                        onSkip = { onSkip(suggestion.paperId) },
                        onUndo = { onUndo(suggestion.paperId) },
                        onReview = { onReviewPaper(suggestion.paperId) }
                    )
                }

                if (keptPapers.isNotEmpty()) {
                    item(key = "kept") { KeptPapersSection(keptPapers, onReviewPaper) }
                }
            item(key = "actions") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Footer actions
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (review.isLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        review.loadingMessage ?: stringResource(Res.string.working),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(stringResource(Res.string.manual_connection_browsing), style = MaterialTheme.typography.titleSmall)
                val canShowNext = !review.isLoading && !isAiBusy && !review.isExhausted
                val nextLabel = when {
                    review.isExhausted -> stringResource(Res.string.all_connections_reviewed)
                    review.batch.isEmpty() -> stringResource(Res.string.show_top_connections, review.batchSize)
                    else -> stringResource(Res.string.next_connections, review.batchSize)
                }
                    Button(
                        onClick = onShowNext,
                        enabled = canShowNext,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = canShowNext)
                    ) {
                        Icon(painterResource(Res.drawable.filled_arrow_forward), null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(nextLabel)
                    }
                if (undecided > 0 && !review.isLoading && !isAiBusy) {
                    Text(
                        stringResource(Res.string.undecided_skip_message, undecided),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (review.skippedIds.isNotEmpty() && !review.isLoading && !isAiBusy) {
                    OutlinedButton(
                        onClick = onRevisitSkipped,
                        modifier = Modifier.fillMaxWidth().interactivePointer()
                    ) {
                        Icon(painterResource(Res.drawable.filled_refresh), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.revisit_skipped, review.skippedIds.size))
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuidedProgress(review: GuidedReviewState) {
    val available = review.availableCount
    if (review.isQueueLoaded && available > 0) {
        val reviewed = (available - review.remainingCount).coerceIn(0, available)
        LinearProgressIndicator(
            progress = { reviewed.toFloat() / available },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatPill(stringResource(Res.string.kept_count, review.keptIds.size), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        StatPill(stringResource(Res.string.skipped_count, review.skippedIds.size), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        if (review.isQueueLoaded) {
            StatPill(stringResource(Res.string.left_count, review.remainingCount), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun StatPill(text: String, container: Color, content: Color) {
    Surface(shape = RoundedCornerShape(50), color = container, contentColor = content) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GuidedSettings(
    expanded: Boolean,
    onToggle: () -> Unit,
    isBusy: Boolean,
    reviewFocus: GuidedReviewFocus,
    onReviewFocusChanged: (GuidedReviewFocus) -> Unit,
    onRunAiReview: () -> Unit,
    aiFilterError: String?,
    aiFilteredCount: Int?,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(Res.drawable.filled_auto_awesome), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.guided_review_focus), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(Res.string.guided_review_ai_description),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggle, modifier = Modifier.interactivePointer()) {
                    Icon(
                        if (expanded) painterResource(Res.drawable.filled_expand_less) else painterResource(Res.drawable.filled_expand_more),
                        contentDescription = if (expanded) "Hide review settings" else "Show review settings"
                    )
                }
            }
            AnimatedVisibility(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(Res.string.guided_review_focus),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(Res.string.guided_review_ai_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reviewFocus.context,
                        onValueChange = { onReviewFocusChanged(reviewFocus.copy(context = it)) },
                        enabled = !isBusy,
                        label = { Text(stringResource(Res.string.guided_review_context)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy),
                    )
                    OutlinedTextField(
                        value = reviewFocus.language,
                        onValueChange = { onReviewFocusChanged(reviewFocus.copy(language = it)) },
                        enabled = !isBusy,
                        label = { Text(stringResource(Res.string.guided_review_language)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy),
                    )
                    OutlinedTextField(
                        value = reviewFocus.applicationDomain,
                        onValueChange = { onReviewFocusChanged(reviewFocus.copy(applicationDomain = it)) },
                        enabled = !isBusy,
                        label = { Text(stringResource(Res.string.guided_review_application_domain)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy),
                    )
                    OutlinedTextField(
                        value = reviewFocus.keywords,
                        onValueChange = { onReviewFocusChanged(reviewFocus.copy(keywords = it)) },
                        enabled = !isBusy,
                        label = { Text(stringResource(Res.string.guided_review_keywords)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy),
                    )
                    OutlinedTextField(
                        value = reviewFocus.details,
                        onValueChange = { onReviewFocusChanged(reviewFocus.copy(details = it)) },
                        enabled = !isBusy,
                        label = { Text(stringResource(Res.string.guided_review_details)) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy),
                    )
                    Button(
                        onClick = onRunAiReview,
                        enabled = !isBusy && !reviewFocus.isEmpty,
                        modifier = Modifier.fillMaxWidth().interactivePointer(enabled = !isBusy && !reviewFocus.isEmpty),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(painterResource(Res.drawable.filled_auto_awesome), null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (isBusy) Res.string.guided_review_ai_filtering else Res.string.guided_review_ai_filter))
                    }
                    aiFilteredCount?.let { count ->
                        Text(
                            stringResource(Res.string.guided_review_ai_discarded, count),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    aiFilterError?.let { error ->
                        Text(
                            error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidedEmptyState(review: GuidedReviewState) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(52.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (review.isExhausted) painterResource(Res.drawable.filled_task_alt) else painterResource(Res.drawable.filled_auto_awesome),
                    null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Text(
            if (review.isExhausted) "Every connection has been reviewed" else "Review only what matters",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            if (review.isExhausted)
                "Revisit skipped papers, or select another paper on the graph to continue."
            else "Add your research focus above, then ask the AI agent to discard unrelated citations and references. You can still review the remaining papers manually.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuidedSuggestionCard(
    rank: Int,
    suggestion: GuidedSuggestion,
    isKept: Boolean,
    isSkipped: Boolean,
    onKeep: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onReview: () -> Unit
) {
    val node = suggestion.candidate.node
    var showAbstract by remember(suggestion.paperId) { mutableStateOf(false) }
    val containerColor = when {
        isKept -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        isSkipped -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surface
    }
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        border = BorderStroke(
            1.dp,
            if (isKept) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "#$rank",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                RelationChip(suggestion.candidate.relation)
                Spacer(Modifier.weight(1f))
                SimilarityBadge(suggestion)
            }
            Text(
                node.paper.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
            Text(
                paperMeta(node),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            AiProposal(suggestion, isDecided = isKept || isSkipped)
            val abstract = node.paper.abstractText
            if (!abstract.isNullOrBlank()) {
                TextButton(
                    onClick = { showAbstract = !showAbstract },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp).interactivePointer()
                ) {
                    Text(if (showAbstract) "Hide abstract" else "Read abstract", style = MaterialTheme.typography.labelMedium)
                    Icon(if (showAbstract) painterResource(Res.drawable.filled_expand_less) else painterResource(Res.drawable.filled_expand_more), null, Modifier.size(16.dp))
                }
                AnimatedVisibility(showAbstract) {
                    Text(abstract, style = MaterialTheme.typography.bodySmall)
                }
            }
            when {
                isKept -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(Res.drawable.filled_check_circle), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(Res.string.kept_in_graph), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onUndo, modifier = Modifier.interactivePointer()) {
                        Icon(painterResource(Res.drawable.filled_undo), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.undo))
                    }
                    FilledTonalButton(onClick = onReview, modifier = Modifier.interactivePointer()) {
                        Text(stringResource(Res.string.review_links))
                        Spacer(Modifier.width(4.dp))
                        Icon(painterResource(Res.drawable.filled_arrow_forward), null, Modifier.size(16.dp))
                    }
                }
                isSkipped -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.skipped), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onUndo, modifier = Modifier.interactivePointer()) {
                        Icon(painterResource(Res.drawable.filled_undo), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.undo))
                    }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val verdict = suggestion.aiVerdict
                    val skipLabel = if (verdict == GuidedAiVerdict.SKIP) "Skip · AI" else "Skip"
                    val keepLabel = if (verdict == GuidedAiVerdict.KEEP) "Keep · AI" else "Keep"
                    if (verdict == GuidedAiVerdict.SKIP) {
                        FilledTonalButton(onClick = onSkip, modifier = Modifier.weight(1f).interactivePointer()) {
                            Icon(painterResource(Res.drawable.filled_close), null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(skipLabel)
                        }
                    } else {
                        OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f).interactivePointer()) {
                            Icon(painterResource(Res.drawable.filled_close), null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(skipLabel)
                        }
                    }
                    if (verdict == GuidedAiVerdict.SKIP) {
                        OutlinedButton(onClick = onKeep, modifier = Modifier.weight(1f).interactivePointer()) {
                            Icon(painterResource(Res.drawable.filled_check), null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(keepLabel)
                        }
                    } else {
                        Button(onClick = onKeep, modifier = Modifier.weight(1f).interactivePointer()) {
                            Icon(painterResource(Res.drawable.filled_check), null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(keepLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelationChip(relation: GuidedRelation) {
    val isReference = relation == GuidedRelation.REFERENCE
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isReference) Color(0xFFCCFBF1) else Color(0xFFFEF3C7)
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isReference) painterResource(Res.drawable.filled_arrow_back) else painterResource(Res.drawable.filled_arrow_forward),
                null,
                Modifier.size(12.dp),
                tint = if (isReference) Color(0xFF0F766E) else Color(0xFFB45309)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (isReference) "Reference" else "Cites this",
                style = MaterialTheme.typography.labelSmall,
                color = if (isReference) Color(0xFF0F766E) else Color(0xFFB45309)
            )
        }
    }
}

@Composable
private fun SimilarityBadge(suggestion: GuidedSuggestion) {
    val percent = (suggestion.candidate.localScore * 100).roundToInt()
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            "$percent% similar",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/** Shows the AI's Keep/Skip proposal and rationale, or the free similarity reason without AI. */
@Composable
private fun AiProposal(suggestion: GuidedSuggestion, isDecided: Boolean) {
    val verdict = suggestion.aiVerdict
    when {
        suggestion.isAiEvaluating -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                "Waiting for GPT-6 Luna's decision…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        verdict != null -> {
            val keep = verdict == GuidedAiVerdict.KEEP
            val container = if (keep) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
            val content = if (keep) Color(0xFF166534) else Color(0xFF991B1B)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = container.copy(alpha = if (isDecided) 0.5f else 1f),
                contentColor = content,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.filled_auto_awesome), null, Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (keep) "AI proposes: Keep" else "AI proposes: Skip",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    suggestion.aiRationale?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic)
                    }
                }
            }
        }
        else -> Row(verticalAlignment = Alignment.Top) {
            Icon(
                painterResource(Res.drawable.filled_description),
                null,
                Modifier.size(14.dp).padding(top = 2.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                suggestion.reason,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KeptPapersSection(keptPapers: List<PaperNode>, onReviewPaper: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.interactivePointer()) {
            Text(stringResource(Res.string.kept_from_paper, keptPapers.size), style = MaterialTheme.typography.labelLarge)
            Icon(if (expanded) painterResource(Res.drawable.filled_expand_less) else painterResource(Res.drawable.filled_expand_more), null, Modifier.size(18.dp))
        }
        if (expanded) {
            keptPapers.forEach { kept ->
                Surface(
                    onClick = { onReviewPaper(kept.paper.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().interactivePointer()
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.filled_check_circle), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            kept.paper.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(painterResource(Res.drawable.filled_arrow_forward), contentDescription = stringResource(Res.string.review_this_paper), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun paperMeta(node: PaperNode): String = listOfNotNull(
    node.paper.authors.firstOrNull()?.let { if (node.paper.authors.size > 1) "$it et al." else it },
    node.paper.year?.toString(),
    "${node.citationCount} citations"
).joinToString(" · ")
