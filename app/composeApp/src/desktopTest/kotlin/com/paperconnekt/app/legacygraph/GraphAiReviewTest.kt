package com.paperconnekt.app.legacygraph

import com.paperconnekt.domain.model.ConnectionType
import com.paperconnekt.domain.model.GraphAiDecision
import com.paperconnekt.domain.model.GraphAiReview
import com.paperconnekt.domain.model.GraphConnection
import com.paperconnekt.domain.model.GraphReviewFocus
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GraphAiReviewTest {
    private val proposals = listOf(
        GraphAiDecision("keep", GraphReviewVerdict.KEEP, "Uses the required method."),
        GraphAiDecision("discard", GraphReviewVerdict.DISQUALIFY, "Studies an unrelated domain."),
    )
    private val review = GraphAiReview(GraphReviewFocus(context = "Required method"), proposals)
    private val graph = ResearchGraph(
        id = "graph",
        name = "Research",
        paperIds = listOf("seed", "keep", "discard"),
        seedPaperIds = listOf("seed"),
        connections = listOf(
            GraphConnection("seed", "keep", ConnectionType.CITATION),
            GraphConnection("seed", "discard", ConnectionType.CITATION),
        ),
        discoveredPapers = listOf(
            Paper("seed", "Seed"),
            Paper("keep", "Relevant paper"),
            Paper("discard", "Unrelated paper"),
        ),
        aiReviews = mapOf("seed" to review),
    )

    @Test
    fun everyAiVerdictAndExplanationIsParsedWithoutUsingSimilarity() {
        val response = """{"decisions":[
            {"paperId":"keep","verdict":"KEEP","reason":"Uses the required method."},
            {"paperId":"discard","verdict":"DISQUALIFY","reason":"Studies an unrelated domain."}
        ]}"""
        assertEquals(proposals, parseGuidedReviewDecisions(response, setOf("keep", "discard")))
    }

    @Test
    fun incompleteUnknownDuplicateAndUnexplainedDecisionsAreRejected() {
        val keep = """{"paperId":"keep","verdict":"KEEP","reason":"Relevant."}"""
        val unknown = """{"paperId":"unknown","verdict":"DISQUALIFY","reason":"Unrelated."}"""
        val unexplained = """{"paperId":"discard","verdict":"DISQUALIFY","reason":" "}"""
        listOf(
            """{"decisions":[$keep]}""",
            """{"decisions":[$keep,$unknown]}""",
            """{"decisions":[$keep,$keep]}""",
            """{"decisions":[$keep,$unexplained]}""",
        ).forEach { response ->
            assertFailsWith<IllegalArgumentException> {
                parseGuidedReviewDecisions(response, setOf("keep", "discard"))
            }
        }
        assertFailsWith<IllegalArgumentException> {
            parseGuidedReviewDecisions("""{"discard_ids":["discard"],"keep_ids":["keep"]}""", setOf("keep", "discard"))
        }
    }

    @Test
    fun savingAiProposalsDoesNotApplyDisqualifications() {
        assertTrue(graph.disqualifiedPaperIds.isEmpty())
        assertTrue(graph.guidedKeptPaperIds.isEmpty())
        assertEquals(setOf("seed", "keep", "discard"), visibleIds(graph))
        assertEquals(1, review.keepCount)
        assertEquals(1, review.disqualifyCount)
        assertEquals(2, review.pendingCount)
    }

    @Test
    fun acceptingAllAppliesBothVerdictsAndKeepsSeedVisible() {
        val applied = graph.withReviewDecisions(review.pendingDecisions())
        assertEquals(setOf("keep"), applied.guidedKeptPaperIds)
        assertEquals(setOf("discard"), applied.disqualifiedPaperIds)
        assertEquals(setOf("seed", "keep"), visibleIds(applied))
        assertEquals(0, applied.aiReviews.getValue("seed").pendingCount)
        assertEquals(setOf("seed", "keep", "discard"), visibleIds(applied.copy(showDisqualified = true)))
    }

    @Test
    fun acceptingAllPendingProposalsPreservesIndividualOverrides() {
        val overridden = graph.withReviewDecisions(mapOf("discard" to GraphReviewVerdict.KEEP))
        val pending = overridden.aiReviews.getValue("seed").pendingDecisions()
        assertEquals(mapOf("keep" to GraphReviewVerdict.KEEP), pending)
        val applied = overridden.withReviewDecisions(pending)
        assertTrue(applied.disqualifiedPaperIds.isEmpty())
        assertEquals(setOf("keep", "discard"), applied.guidedKeptPaperIds)
        assertEquals(GraphReviewVerdict.KEEP, applied.aiReviews.getValue("seed").userDecisions["discard"])
    }

    @Test
    fun rejectingAnAiKeepCanDisqualifyAndUndoRestoresPendingVisibility() {
        val overridden = graph.withReviewDecisions(mapOf("keep" to GraphReviewVerdict.DISQUALIFY))
        assertEquals(setOf("seed", "discard"), visibleIds(overridden))
        val undone = overridden.withReviewDecisions(mapOf("keep" to null))
        assertEquals(setOf("seed", "keep", "discard"), visibleIds(undone))
        assertEquals(2, undone.aiReviews.getValue("seed").pendingCount)
    }

    @Test
    fun manualRestorationUpdatesEveryReviewOfTheSamePaper() {
        val twoReviews = graph.copy(aiReviews = graph.aiReviews + ("keep" to review))
            .withReviewDecisions(review.pendingDecisions())
        val restored = twoReviews.withReviewDecisions(mapOf("discard" to GraphReviewVerdict.KEEP))
        assertTrue(restored.disqualifiedPaperIds.isEmpty())
        restored.aiReviews.values.forEach {
            assertEquals(GraphReviewVerdict.KEEP, it.userDecisions["discard"])
        }
    }

    @Test
    fun seedAndMissingPaperDecisionsFailWithoutChangingGraph() {
        assertFailsWith<IllegalArgumentException> {
            graph.withReviewDecisions(mapOf("seed" to GraphReviewVerdict.DISQUALIFY))
        }
        assertFailsWith<IllegalArgumentException> {
            graph.withReviewDecisions(mapOf("missing" to GraphReviewVerdict.KEEP))
        }
        assertTrue(graph.disqualifiedPaperIds.isEmpty())
    }

    @Test
    fun olderGraphJsonLoadsWithPendingReviewDefaults() {
        val restored = Json.decodeFromString<ResearchGraph>("""{"id":"old","name":"Existing graph"}""")
        assertTrue(restored.aiReviews.isEmpty())
        assertTrue(restored.disqualifiedPaperIds.isEmpty())
        assertTrue(restored.guidedKeptPaperIds.isEmpty())
        assertEquals("", restored.guidedReviewContext)
    }

    @Test
    fun focusProposalRequiresAllFieldsAndNonemptyCriteria() {
        val response = """{"context":"Research question","language":"","applicationDomain":"Health","keywords":"AI","details":"Exclude editorials"}"""
        val focus = parseFocusProposal(response)
        assertEquals("Research question", focus.context)
        assertEquals("Health", focus.applicationDomain)
        assertEquals("Exclude editorials", focus.details)
        assertFailsWith<IllegalArgumentException> { parseFocusProposal("""{"context":"Only one field"}""") }
        assertFailsWith<IllegalArgumentException> {
            parseFocusProposal("""{"context":"","language":"","applicationDomain":"","keywords":"","details":""}""")
        }
    }

    @Test
    fun removingDisqualifiedPapersPreservesSeedsAndCleansGraphReferences() {
        val reviewed = graph.withReviewDecisions(review.pendingDecisions()).copy(
            disqualifiedPaperIds = setOf("seed", "discard"),
            hiddenReferencePaperIds = setOf("discard"),
            hiddenCitationPaperIds = setOf("discard"),
        )
        val result = reviewed.withoutDisqualifiedPapers()
        assertEquals(listOf("seed", "keep"), result.paperIds)
        assertEquals(listOf("seed", "keep"), result.discoveredPapers.map { it.id })
        assertEquals(listOf(GraphConnection("seed", "keep", ConnectionType.CITATION)), result.connections)
        assertTrue("discard" !in result.disqualifiedPaperIds)
        assertTrue(result.hiddenReferencePaperIds.isEmpty())
        assertTrue(result.hiddenCitationPaperIds.isEmpty())
        assertEquals(listOf("keep"), result.aiReviews.getValue("seed").decisions.map { it.paperId })
        assertEquals(setOf("keep"), result.aiReviews.getValue("seed").userDecisions.keys)
        assertEquals(listOf("seed", "keep", "discard"), graph.paperIds)
    }

    private fun visibleIds(current: ResearchGraph): Set<String> = filterGraph(
        graph = current.toLegacyGraph(current.discoveredPapers),
        includeCiting = current.filterCiting,
        includeCited = current.filterCited,
        minCitations = current.minimumCitations,
        maxCitations = current.maximumCitations,
        minimumSimilarityPercent = current.minimumSimilarityPercent,
        showInterconnections = current.showInterconnections,
        showDisqualified = current.showDisqualified,
        disqualifiedPaperIds = current.disqualifiedPaperIds,
    ).nodes.map { it.paper.id }.toSet()
}
