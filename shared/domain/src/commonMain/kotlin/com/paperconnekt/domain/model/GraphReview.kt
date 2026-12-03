package com.paperconnekt.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class GraphReviewFocus(
    val context: String = "",
    val language: String = "",
    val applicationDomain: String = "",
    val keywords: String = "",
    val details: String = "",
) {
    val isEmpty: Boolean
        get() = listOf(context, language, applicationDomain, keywords, details).all(String::isBlank)

    fun toPrompt(): String = buildString {
        fun appendField(label: String, value: String) {
            value.trim().takeIf(String::isNotEmpty)?.let {
                append(label).append(": ").appendLine(it)
            }
        }
        appendField("Context", context)
        appendField("Language", language)
        appendField("Application domain", applicationDomain)
        appendField("Keywords", keywords)
        appendField("Details", details)
    }.trim()
}

@Serializable
enum class GraphReviewVerdict { KEEP, DISQUALIFY }

@Serializable
data class GraphAiDecision(
    val paperId: String,
    val verdict: GraphReviewVerdict,
    val reason: String,
)

/** Proposals are separate from the user's applied decisions, and belong to the reviewed source paper. */
@Serializable
data class GraphAiReview(
    val focus: GraphReviewFocus,
    val decisions: List<GraphAiDecision>,
    val userDecisions: Map<String, GraphReviewVerdict> = emptyMap(),
) {
    val keepCount: Int get() = decisions.count { it.verdict == GraphReviewVerdict.KEEP }
    val disqualifyCount: Int get() = decisions.count { it.verdict == GraphReviewVerdict.DISQUALIFY }
    val pendingCount: Int get() = decisions.count { it.paperId !in userDecisions }
}
