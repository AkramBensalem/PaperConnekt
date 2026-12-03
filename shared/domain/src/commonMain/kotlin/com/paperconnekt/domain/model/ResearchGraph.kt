package com.paperconnekt.domain.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class ResearchGraph(
    val id: String,
    val name: String,
    val paperIds: List<String> = emptyList(),
    /** Papers explicitly chosen as graph seeds. Older graphs fall back to the first paper id. */
    val seedPaperIds: List<String> = emptyList(),
    val connections: List<GraphConnection> = emptyList(),
    val nodePositions: Map<String, GraphNodePosition> = emptyMap(),
    val updatedAt: Instant? = null,
    /** Discovery metadata belongs to the graph, not the user's saved Library. */
    val discoveredPapers: List<Paper> = emptyList(),
    val disqualifiedPaperIds: Set<String> = emptySet(),
    val filterCiting: Boolean = true,
    val filterCited: Boolean = true,
    val minimumCitations: Int = 0,
    val maximumCitations: Int = Int.MAX_VALUE,
    val minimumSimilarityPercent: Int = 0,
    val showInterconnections: Boolean = true,
    val showDisqualified: Boolean = false,
    val guidedReviewContext: String = "",
    val guidedReviewLanguage: String = "",
    val guidedReviewApplicationDomain: String = "",
    val guidedReviewKeywords: String = "",
    val guidedReviewDetails: String = "",
    val guidedKeptPaperIds: Set<String> = emptySet(),
    val aiReviews: Map<String, GraphAiReview> = emptyMap(),
    val hiddenReferencePaperIds: Set<String> = emptySet(),
    val hiddenCitationPaperIds: Set<String> = emptySet(),
)

@Serializable
data class GraphNodePosition(
    val x: Float,
    val y: Float,
)

@Serializable
data class GraphConnection(
    val fromPaperId: String,
    val toPaperId: String,
    val type: ConnectionType,
)

@Serializable
enum class ConnectionType {
    CITATION,
    SHARED_REFERENCE,
    RELATED_TOPIC,
}
