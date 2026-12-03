package com.paperconnekt.idea

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.paperconnekt.app.legacygraph.*
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import java.util.Locale

@Composable
internal fun NativeGraphInsights(
    graph: ResearchGraph,
    library: List<Paper>,
    store: NativeContestStore,
    onOpenPaper: (Paper) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val papers = (library + graph.discoveredPapers).distinctBy(Paper::id)
    val legacy = graph.toLegacyGraph(papers)
    var mode by remember { mutableStateOf("Impact") }
    var keptOnly by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val firstYear = rememberTextFieldState()
    val lastYear = rememberTextFieldState()
    val minCitations = rememberTextFieldState()
    val maxCitations = rememberTextFieldState()
    val bounds = listOf(firstYear, lastYear, minCitations, maxCitations)
    val valid = bounds.all { it.text.isBlank() || it.text.toString().toIntOrNull()?.let { value -> value >= 0 } == true } &&
        (firstYear.text.toString().toIntOrNull() ?: 0) <= (lastYear.text.toString().toIntOrNull() ?: Int.MAX_VALUE) &&
        (minCitations.text.toString().toIntOrNull() ?: 0) <= (maxCitations.text.toString().toIntOrNull() ?: Int.MAX_VALUE)
    val interval = InsightInterval(firstYear.text.toString().toIntOrNull(), lastYear.text.toString().toIntOrNull(),
        minCitations.text.toString().toIntOrNull(), maxCitations.text.toString().toIntOrNull())
    val candidates = legacy.nodes.map { node ->
        GuidedCandidate(node, if (node.connectionType == com.paperconnekt.app.legacygraph.ConnectionType.CITES_CENTRAL)
            GuidedRelation.CITATION else GuidedRelation.REFERENCE,
            legacy.seedNodes.maxOfOrNull { paperContentSimilarity(it.paper, node.paper) } ?: 0f)
    }.filter { interval.includes(it) && (!keptOnly || it.node.paper.id in graph.guidedKeptPaperIds ||
        it.node.connectionType == com.paperconnekt.app.legacygraph.ConnectionType.CENTRAL) }
    val insights = buildGuidedInsights(
        GuidedReviewState(keptIds = graph.guidedKeptPaperIds, skippedIds = graph.disqualifiedPaperIds),
        candidates, graph.guidedKeptPaperIds, currentInsightYear(),
    )
    val selected = insights.papers.firstOrNull { it.id == selectedId }
    fun act(operation: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                reportNativeLibraryError("Could not save insight action", exception)
                error = exception.message ?: "Could not save this change."
            } finally {
                busy = false
            }
        }
    }

    NativeDialog("Graph insights", onClose = { if (!busy) onClose() }, maxDialogWidth = 900.dp, maxDialogHeight = 760.dp) {
        NativeActions {
            NativeMenu(mode, listOf("Impact", "Relevance", "Timeline", "Rising", "Authors and sources").map { label ->
                NativeMenuAction(label, NativeIcon.Chart, selected = mode == label) { mode = label }
            }, icon = NativeIcon.Chart, showLabel = true)
            NativeToolButton("Kept papers only", NativeIcon.Check, selected = keptOnly, showLabel = true) { keptOnly = !keptOnly }
            NativeMeta("${insights.papers.size} papers | ${insights.missingYear} without a year")
        }
        NativeActions {
            listOf("From year" to firstYear, "To year" to lastYear, "Min citations" to minCitations, "Max citations" to maxCitations)
                .forEach { (label, state) ->
                    Column(Modifier.width(110.dp)) {
                        NativeMeta(label)
                        TextField(state, Modifier.fillMaxWidth())
                    }
                }
        }
        if (!valid) Text("Enter non-negative integers and ordered ranges.", color = Color(0xFFE5534B))
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (mode) {
                "Impact", "Relevance" -> item {
                    val relevance = mode == "Relevance"
                    NativeMeta(if (relevance) "X: local text similarity (not an AI verdict). Y: citations, logarithmic."
                        else "X: publication year. Y: citations, logarithmic.", maxLines = 2)
                    NativeInsightScatter(insights, relevance, selectedId) { selectedId = it }
                    NativeMeta("Click a point to select a paper. Green: kept. Red: disqualified. Blue: not reviewed.", maxLines = 2)
                }
                "Timeline" -> {
                    val max = (insights.years.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
                    items(insights.years) { bucket ->
                        NativeCard {
                            NativeCardTitle("${bucket.year}: ${bucket.total} papers")
                            NativeMeta("${bucket.references} references | ${bucket.citations} citing papers | ${bucket.kept} kept")
                            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                                drawRect(nativeAccent, size = Size(size.width * bucket.total / max, size.height))
                            }
                        }
                    }
                }
                "Authors and sources" -> {
                    item { NativeSectionLabel("Repeated authors") }
                    items(insights.topAuthors) { NativeMeta("${it.label}: ${it.count} papers (${it.kept} kept)", maxLines = 2) }
                    item { NativeSectionLabel("Repeated sources") }
                    items(insights.topVenues) { NativeMeta("${it.label}: ${it.count} papers (${it.kept} kept)", maxLines = 2) }
                }
            }
            val ranked = if (mode == "Rising") insights.rising else insights.papers
            items(ranked, key = { it.id }) { paper ->
                NativeCard(selected = paper.id == selectedId, onClick = { selectedId = paper.id }) {
                    NativeCardTitle(paper.candidate.node.paper.title)
                    NativeMeta("${paper.year ?: "Unknown year"} | ${paper.citations} citations | ${paper.status.label}")
                    if (mode == "Rising") NativeMeta("${String.format(Locale.US, "%.1f", paper.citationsPerYear ?: 0.0)} citations per year")
                    else NativeMeta(if (mode == "Impact") insights.impactOf(paper)?.label ?: "No impact quadrant"
                        else insights.relevanceOf(paper)?.label ?: "No relevance quadrant")
                }
            }
        }
        selected?.let { paper ->
            NativeCard {
                NativeCardTitle(paper.candidate.node.paper.title)
                NativeActions {
                    NativeToolButton("Open paper", NativeIcon.Book, enabled = !busy, showLabel = true) {
                        onClose()
                        onOpenPaper(paper.candidate.node.paper)
                    }
                    NativeToolButton("Save to Library", NativeIcon.Library, enabled = !busy, showLabel = true) {
                        act { store.addLibraryPaper(paper.candidate.node.paper) }
                    }
                    NativeToolButton("Keep", NativeIcon.Check, enabled = !busy, showLabel = true) {
                        act { store.editGraph(graph.id) { it.withReviewDecisions(mapOf(paper.id to GraphReviewVerdict.KEEP)) } }
                    }
                    NativeToolButton("Disqualify", NativeIcon.Close, enabled = !busy &&
                        paper.candidate.node.connectionType != com.paperconnekt.app.legacygraph.ConnectionType.CENTRAL, showLabel = true) {
                        act { store.editGraph(graph.id) { it.withReviewDecisions(mapOf(paper.id to GraphReviewVerdict.DISQUALIFY)) } }
                    }
                    NativeToolButton("Undo decision", NativeIcon.Refresh, enabled = !busy, showLabel = true) {
                        act { store.editGraph(graph.id) { it.withReviewDecisions(mapOf(paper.id to null)) } }
                    }
                }
            }
        }
        error?.let { Text(it, color = Color(0xFFE5534B)) }
    }
}

@Composable
private fun NativeInsightScatter(insights: GuidedInsights, relevance: Boolean, selectedId: String?, onSelect: (String) -> Unit) {
    var dimensions by remember { mutableStateOf(IntSize.Zero) }
    val plotted = insights.papers.filter { relevance || it.year != null }
    val minX = if (relevance) 0.0 else plotted.minOfOrNull { it.year!!.toDouble() } ?: 0.0
    val maxX = if (relevance) 1.0 else plotted.maxOfOrNull { it.year!!.toDouble() } ?: 1.0
    val maxY = (plotted.maxOfOrNull { insightCitationScale(it.citations) } ?: 1.0).coerceAtLeast(1.0)
    val points = plotted.map { paper ->
        val x = if (relevance) paper.similarity.toDouble() else paper.year!!.toDouble()
        paper to Offset(
            (12 + (x - minX) / (maxX - minX).coerceAtLeast(1.0) * (dimensions.width - 24).coerceAtLeast(0)).toFloat(),
            (dimensions.height - 12 - insightCitationScale(paper.citations) / maxY * (dimensions.height - 24).coerceAtLeast(0)).toFloat(),
        )
    }
    val foreground = nativeForeground
    Canvas(Modifier.fillMaxWidth().height(240.dp).onSizeChanged { dimensions = it }
        .pointerInput(points) {
            detectTapGestures { point ->
                points.minByOrNull { (_, position) -> (position - point).getDistance() }
                    ?.takeIf { (_, position) -> (position - point).getDistance() < 18.dp.toPx() }
                    ?.let { onSelect(it.first.id) }
            }
        }) {
        drawLine(foreground.copy(alpha = .3f), Offset(12f, size.height - 12f), Offset(size.width - 12f, size.height - 12f))
        drawLine(foreground.copy(alpha = .3f), Offset(12f, 12f), Offset(12f, size.height - 12f))
        points.forEach { (paper, point) ->
            val color = when (paper.status) {
                InsightStatus.KEPT -> Color(0xFF3FA36C)
                InsightStatus.SKIPPED -> Color(0xFFE5534B)
                else -> nativeAccent
            }
            if (paper.id == selectedId) drawCircle(foreground, 7.dp.toPx(), point)
            drawCircle(color, 4.dp.toPx(), point)
        }
    }
}
