package com.paperconnekt.idea

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akram.bensalem.paper.connekt.feature.assistant.AiUsageEvent
import com.akram.bensalem.paper.connekt.feature.assistant.AiUsageService
import com.akram.bensalem.paper.connekt.feature.assistant.AssistantRepository
import com.akram.bensalem.paper.connekt.feature.assistant.LOCAL_RESEARCH_ACCOUNT
import com.akram.bensalem.paper.connekt.feature.assistant.ResearchHistory
import com.intellij.openapi.diagnostic.Logger
import com.paperconnekt.domain.model.AssistantSession
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import com.paperconnekt.plugins.common.PluginWorkspaceSnapshot
import kotlinx.coroutines.CancellationException
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private enum class NativeDashboardRange(val label: String, val days: Long?) {
    TODAY("Today", 1), WEEK("7 days", 7), TWO_WEEKS("14 days", 14),
    MONTH("30 days", 30), QUARTER("90 days", 90), ALL("All time", null), DAY("Choose day", 1),
}

private val dashboardServiceColors = listOf(
    Color(0xFF3574F0), Color(0xFF9B68D5), Color(0xFF299C83),
    Color(0xFFD87B54), Color(0xFFBF9A35),
)

@Composable
internal fun NativeDashboard(
    snapshot: PluginWorkspaceSnapshot,
    onPaperClick: (Paper) -> Unit,
    onGraphClick: (ResearchGraph) -> Unit,
    onAssistantClick: (AssistantSession) -> Unit,
    onLibrary: () -> Unit,
    onAssistant: () -> Unit,
    zoteroUserId: String,
) {
    val account = zoteroUserId.trim().ifEmpty { LOCAL_RESEARCH_ACCOUNT }
    var history by remember(account) { mutableStateOf<ResearchHistory?>(null) }
    var loading by remember(account) { mutableStateOf(true) }
    var error by remember(account) { mutableStateOf(false) }
    var revision by remember(account) { mutableIntStateOf(0) }
    LaunchedEffect(account, revision) {
        loading = true
        error = false
        try {
            history = AssistantRepository().loadUsageHistory(account)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            Logger.getInstance("com.paperconnekt.idea.NativeDashboard")
                .warn("Could not load dashboard analytics", exception)
            error = true
        } finally {
            loading = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth < 500.dp) 1 else if (maxWidth < 850.dp) 2 else 3
        val chartsSideBySide = maxWidth >= 740.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NativeCardTitle("Research dashboard")
            NativeMeta("Your local-first research workspace", maxLines = 2)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DefaultButton(onClick = onLibrary) { Text("Open library") }
                OutlinedButton(onClick = onAssistant) { Text("Open assistant") }
            }
            NativeSectionLabel("Research insights")
            val metrics = listOf(
                "Saved papers" to snapshot.papers.size.toString(),
                "Researchers" to snapshot.papers.flatMap { it.authors }.distinct().size.toString(),
                "Connected graphs" to snapshot.graphs.size.toString(),
                "Filed entries" to snapshot.libraryEntries.size.toString(),
                "AI operations · all time" to (if (loading || error) "—" else history?.usage?.size?.toString() ?: "—"),
                "Estimated AI cost · all time" to (if (loading || error) "—" else history?.usageSummary?.totalCostUsd?.let(::dashboardUsd) ?: "—"),
            )
            metrics.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (label, value) ->
                        NativeCard(Modifier.weight(1f)) {
                            Text(value, fontSize = 20.sp)
                            NativeMeta(label, maxLines = 2)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            NativeDashboardRecent(snapshot, onPaperClick, onGraphClick, onAssistantClick)

            NativeSectionLabel("Workspace analytics")
            when {
                loading -> NativeCard { NativeMeta("Loading analytics…") }
                error -> NativeCard {
                    NativeCardTitle("Analytics unavailable")
                    NativeMeta("Could not load research history. Your local workspace is still available.", maxLines = 3)
                    OutlinedButton(onClick = { revision++ }) { Text("Retry") }
                }
                history != null -> NativeDashboardAnalytics(history!!, snapshot, chartsSideBySide)
            }
        }
    }
}

@Composable
private fun NativeDashboardRecent(
    snapshot: PluginWorkspaceSnapshot,
    onPaperClick: (Paper) -> Unit,
    onGraphClick: (ResearchGraph) -> Unit,
    onAssistantClick: (AssistantSession) -> Unit,
) {
    NativeSectionLabel("Recent papers")
    val papers = snapshot.papers.asReversed().sortedByDescending { it.lastOpenedAt }.take(5)
    if (papers.isEmpty()) NativeMeta("No papers in the local library.")
    papers.forEach { paper ->
        NativeCard(onClick = { onPaperClick(paper) }) {
            NativeCardTitle(paper.title)
            NativeMeta(listOfNotNull(paper.authors.takeIf { it.isNotEmpty() }?.joinToString(", "), paper.year?.toString()).joinToString(" · ").ifBlank { paper.source })
        }
    }
    NativeSectionLabel("Recent graphs")
    val graphs = snapshot.graphs.sortedByDescending { it.updatedAt }.take(5)
    if (graphs.isEmpty()) NativeMeta("No research graphs yet.")
    graphs.forEach { graph ->
        NativeCard(onClick = { onGraphClick(graph) }) {
            NativeCardTitle(graph.name)
            NativeMeta("${graph.paperIds.size} papers · ${graph.connections.size} connections")
        }
    }
    NativeSectionLabel("Recent assistant sessions")
    val sessions = snapshot.assistantSessions.sortedByDescending { it.updatedAt }.take(4)
    if (sessions.isEmpty()) NativeMeta("No assistant sessions yet.")
    sessions.forEach { session ->
        NativeCard(onClick = { onAssistantClick(session) }) {
            NativeCardTitle(session.title)
            NativeMeta("${session.messages.size} messages")
        }
    }
}

private fun dashboardDate(timestamp: Long): LocalDate =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()

private fun dashboardParsedDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()

@Composable
private fun NativeDashboardAnalytics(history: ResearchHistory, snapshot: PluginWorkspaceSnapshot, sideBySide: Boolean) {
    var range by remember { mutableStateOf(NativeDashboardRange.TWO_WEEKS) }
    val dayInput = rememberTextFieldState(LocalDate.now().toString())
    val chosenDay = dashboardParsedDate(dayInput.text.toString())
    val today = LocalDate.now()
    val allUsage = remember(history) { history.usage }
    val datedUsage = remember(allUsage) { allUsage.map { dashboardDate(it.timestamp) to it } }
    val opens = remember(history) {
        history.dailyOpens.mapNotNull { (date, count) -> dashboardParsedDate(date)?.let { it to count } }
    }
    val earliest = (datedUsage.map { it.first } + opens.map { it.first })
        .filter { it <= today }.minOrNull() ?: today
    val end = if (range == NativeDashboardRange.DAY) chosenDay ?: today else today
    val start = when (range) {
        NativeDashboardRange.ALL -> earliest
        NativeDashboardRange.DAY -> end
        else -> end.minusDays(range.days!! - 1)
    }
    val visible = remember(datedUsage, start, end) {
        datedUsage.filter { (day, _) -> day >= start && day <= end }.map { it.second }
    }
    NativeMeta("Filters apply to activity and AI charts; summary totals above are all time.", maxLines = 2)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NativeDashboardRange.entries.forEach { option ->
            if (option == range) {
                DefaultButton(onClick = { range = option }) { Text(option.label) }
            } else {
                OutlinedButton(onClick = { range = option }) { Text(option.label) }
            }
        }
    }
    if (range == NativeDashboardRange.DAY) {
        NativeMeta("Choose a day (YYYY-MM-DD)")
        TextField(dayInput, Modifier.fillMaxWidth())
        NativeMeta(if (chosenDay == null) "Enter a valid date (YYYY-MM-DD)." else "Showing $chosenDay.")
    }
    if (range == NativeDashboardRange.DAY && chosenDay == null) return

    val buckets = remember(start, end, opens, datedUsage) { dashboardBuckets(start, end, opens, datedUsage) }
    NativeDashboardChartPair(sideBySide,
        first = { NativeActivityCard(buckets, start, end) },
        second = { NativeCostCard(buckets, visible, start, end) },
    )
    NativeDashboardChartPair(sideBySide,
        first = { NativeUnitsCard(visible) },
        second = { NativeServiceCard(visible) },
    )
    NativeDashboardChartPair(sideBySide,
        first = { NativeShareCard(visible) },
        second = { NativeCollectionCard(snapshot) },
    )
    NativeDashboardModels(visible)
}

private data class DashboardBuckets(
    val opens: List<Double>,
    val costs: List<List<Double>>,
    val bucketDays: Long,
)

// Bound chart work for long histories while preserving the total in each time bucket.
private fun dashboardBuckets(
    start: LocalDate,
    end: LocalDate,
    opens: List<Pair<LocalDate, Int>>,
    usage: List<Pair<LocalDate, AiUsageEvent>>,
): DashboardBuckets {
    val span = end.toEpochDay() - start.toEpochDay() + 1
    val bucketDays = ceil(span / 90.0).toLong().coerceAtLeast(1)
    val count = ((span + bucketDays - 1) / bucketDays).toInt()
    val activity = DoubleArray(count)
    val costs = AiUsageService.entries.map { DoubleArray(count) }
    fun index(day: LocalDate): Int = ((day.toEpochDay() - start.toEpochDay()) / bucketDays).toInt()
    opens.filter { it.first >= start && it.first <= end }.forEach { (day, value) ->
        activity[index(day)] += value.coerceAtLeast(0)
    }
    usage.filter { it.first >= start && it.first <= end }.forEach { (day, event) ->
        costs[event.service.ordinal][index(day)] += event.estimatedCostUsd
    }
    return DashboardBuckets(activity.toList(), costs.map { it.toList() }, bucketDays)
}

@Composable
private fun NativeDashboardChartPair(
    sideBySide: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    if (sideBySide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { first() }
            Column(Modifier.weight(1f)) { second() }
        }
    } else {
        first()
        second()
    }
}

@Composable
private fun NativeActivityCard(buckets: DashboardBuckets, start: LocalDate, end: LocalDate) {
    val total = buckets.opens.sum().toLong()
    NativeCard {
        NativeCardTitle("Research rhythm")
        NativeMeta("$total workspace opens · $start to $end")
        if (total == 0L) NativeMeta("No activity in this period.")
        else NativeDashboardBars(buckets.opens, nativeAccent, "$total workspace opens from $start to $end")
        if (buckets.bucketDays > 1) NativeMeta("Each bar represents up to ${buckets.bucketDays} days.")
    }
}

@Composable
private fun NativeCostCard(buckets: DashboardBuckets, events: List<AiUsageEvent>, start: LocalDate, end: LocalDate) {
    val total = events.sumOf { it.estimatedCostUsd }
    NativeCard {
        NativeCardTitle("AI cost trend")
        NativeMeta("${dashboardUsd(total)} estimated · $start to $end", maxLines = 2)
        if (total <= 0.0) NativeMeta("No estimated cost in this period.")
        else {
            val totals = buckets.opens.indices.map { index -> buckets.costs.sumOf { it[index] } }
            NativeDashboardLines(buckets.costs + listOf(totals), dashboardServiceColors + nativeForeground,
                "Estimated AI cost ${dashboardUsd(total)} from $start to $end")
            NativeMeta("Total and service costs${if (buckets.bucketDays > 1) " · up to ${buckets.bucketDays} days per point" else " · daily"}", maxLines = 2)
            NativeDashboardLegend("Total", dashboardUsd(total), nativeForeground)
            AiUsageService.entries.forEachIndexed { index, service ->
                if (buckets.costs[index].any { it > 0.0 }) NativeDashboardLegend(service.label, dashboardUsd(buckets.costs[index].sum()), dashboardServiceColors[index])
            }
        }
    }
}

@Composable
private fun NativeUnitsCard(events: List<AiUsageEvent>) {
    val input = events.sumOf { it.inputUnits.coerceAtLeast(0) }
    val output = events.sumOf { it.outputUnits.coerceAtLeast(0) }
    NativeCard {
        NativeCardTitle("Token flow")
        NativeMeta("${dashboardNumber(input + output)} tracked units (OCR input is pages)", maxLines = 2)
        if (input + output == 0L) NativeMeta("No tracked units in this period.")
        else {
            NativeDashboardProgress("Input", dashboardNumber(input), input.toDouble() / (input + output), nativeAccent)
            NativeDashboardProgress("Output", dashboardNumber(output), output.toDouble() / (input + output), dashboardServiceColors[1])
        }
    }
}

@Composable
private fun NativeServiceCard(events: List<AiUsageEvent>) {
    val total = events.sumOf { it.estimatedCostUsd }
    NativeCard {
        NativeCardTitle("Cost by service")
        NativeMeta("Estimated spend · ${dashboardUsd(total)}")
        if (events.isEmpty()) NativeMeta("No service usage in this period.")
        else AiUsageService.entries.forEachIndexed { index, service ->
            val serviceEvents = events.filter { it.service == service }
            if (serviceEvents.isNotEmpty()) {
                val cost = serviceEvents.sumOf { it.estimatedCostUsd }
                val input = serviceEvents.sumOf { it.inputUnits.coerceAtLeast(0) }
                val units = if (service == AiUsageService.OCR) "pages" else "input units"
                NativeDashboardProgress(service.label, "${dashboardUsd(cost)} · ${dashboardNumber(input)} $units",
                    if (total > 0) cost / total else 0.0, dashboardServiceColors[index])
            }
        }
    }
}

@Composable
private fun NativeShareCard(events: List<AiUsageEvent>) {
    var cost by remember { mutableStateOf(false) }
    val values = AiUsageService.entries.map { service ->
        events.filter { it.service == service }.sumOf {
            if (cost) it.estimatedCostUsd else it.inputUnits.coerceAtLeast(0).toDouble() + it.outputUnits.coerceAtLeast(0)
        }
    }
    val total = values.sum()
    NativeCard {
        NativeCardTitle("AI usage share")
        NativeMeta(if (cost) "${dashboardUsd(total)} estimated cost" else "${dashboardNumber(total.toLong())} tracked units (including OCR pages)", maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!cost) DefaultButton(onClick = { cost = false }) { Text("Units") }
            else OutlinedButton(onClick = { cost = false }) { Text("Units") }
            if (cost) DefaultButton(onClick = { cost = true }) { Text("Cost") }
            else OutlinedButton(onClick = { cost = true }) { Text("Cost") }
        }
        if (total <= 0.0) NativeMeta("No usage to show in this period.")
        else {
            val description = AiUsageService.entries.mapIndexedNotNull { i, service ->
                if (values[i] > 0) "${service.label}: ${dashboardPercent(values[i] / total)}" else null
            }.joinToString()
            Canvas(Modifier.size(120.dp).align(Alignment.CenterHorizontally).semantics { contentDescription = description }) {
                var angle = -90f
                values.forEachIndexed { index, value ->
                    val sweep = (value / total * 360).toFloat()
                    drawArc(dashboardServiceColors[index], angle, sweep, useCenter = true)
                    angle += sweep
                }
            }
            AiUsageService.entries.forEachIndexed { index, service ->
                if (values[index] > 0) NativeDashboardLegend(service.label, dashboardPercent(values[index] / total), dashboardServiceColors[index])
            }
        }
    }
}

@Composable
private fun NativeCollectionCard(snapshot: PluginWorkspaceSnapshot) {
    val years = snapshot.papers.mapNotNull { it.year }.groupingBy { it }.eachCount().toList().sortedBy { it.first }.takeLast(8)
    val sources = snapshot.papers.groupingBy { it.source.ifBlank { "Local" } }.eachCount().toList().sortedByDescending { it.second }.take(5)
    NativeCard {
        NativeCardTitle("Collection shape")
        NativeMeta("${snapshot.papers.size} papers · ${snapshot.graphs.size} graphs")
        if (snapshot.papers.isEmpty()) NativeMeta("Add papers to see collection trends.")
        else {
            NativeMeta("Papers by publication year")
            if (years.isEmpty()) NativeMeta("No publication years recorded.")
            else {
                NativeDashboardBars(years.map { it.second.toDouble() }, nativeAccent,
                    years.joinToString { "${it.first}: ${it.second} papers" })
                years.forEach { (year, count) -> NativeDashboardLegend(year.toString(), "$count papers", nativeAccent) }
            }
            NativeMeta("Top sources")
            sources.forEach { (source, count) -> NativeDashboardLegend(source, "$count", nativeAccent) }
        }
    }
}

@Composable
private fun NativeDashboardModels(events: List<AiUsageEvent>) {
    val models = events.groupingBy { it.model.ifBlank { "Unspecified model" } }.eachCount()
        .entries.sortedByDescending { it.value }.take(6)
    NativeCard {
        NativeCardTitle("AI model activity")
        if (models.isEmpty()) NativeMeta("No model activity in this period.")
        models.forEach { (model, count) -> NativeDashboardLegend(model, "$count operations", nativeAccent) }
    }
}

@Composable
private fun NativeDashboardLegend(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp)) { drawCircle(color) }
        Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        NativeMeta(value)
    }
}

@Composable
private fun NativeDashboardProgress(label: String, value: String, fraction: Double, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        NativeDashboardLegend(label, value, color)
        Canvas(Modifier.fillMaxWidth().height(6.dp).semantics { contentDescription = "$label: $value" }) {
            drawRect(color.copy(alpha = .15f))
            drawRect(color, size = Size(size.width * fraction.coerceIn(0.0, 1.0).toFloat(), size.height))
        }
    }
}

@Composable
private fun NativeDashboardBars(values: List<Double>, color: Color, description: String) {
    val grid = nativeForeground.copy(alpha = .15f)
    Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = description }) {
        val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        val width = size.width / values.size.coerceAtLeast(1)
        values.forEachIndexed { i, value ->
            val height = (value / max).toFloat() * (size.height - 2.dp.toPx())
            drawRect(color, Offset(i * width + width * .12f, size.height - height),
                Size(width * .76f, height.coerceAtLeast(0f)))
        }
    }
}

@Composable
private fun NativeDashboardLines(series: List<List<Double>>, colors: List<Color>, description: String) {
    val grid = nativeForeground.copy(alpha = .15f)
    Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = description }) {
        val max = series.flatten().maxOrNull()?.takeIf { it > 0 } ?: 1.0
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        series.forEachIndexed { index, values ->
            if (values.none { it > 0 }) return@forEachIndexed
            val path = Path()
            values.forEachIndexed { i, value ->
                val x = if (values.size == 1) size.width / 2 else i * size.width / (values.size - 1)
                val y = size.height - (value / max).toFloat() * (size.height - 4.dp.toPx())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                if (values.size == 1) drawCircle(colors[index], 3.dp.toPx(), Offset(x, y))
            }
            drawPath(path, colors[index], style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        }
    }
}

private fun dashboardUsd(value: Double): String =
    if (value > 0 && value < 0.0001) "<\$0.0001" else String.format(Locale.US, "\$%.4f", value.coerceAtLeast(0.0))

private fun dashboardNumber(value: Long): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

private fun dashboardPercent(value: Double): String = "${(value * 100).roundToInt()}%"
