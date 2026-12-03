package com.paperconnekt.app

import com.akram.bensalem.paper.connekt.feature.assistant.FileIdeaNoteStore
import com.akram.bensalem.paper.connekt.feature.assistant.FilePaperAgentChatStore
import com.akram.bensalem.paper.connekt.feature.assistant.Idea
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ResearchGraph
import com.paperconnekt.domain.model.GraphAiDecision
import com.paperconnekt.domain.model.GraphAiReview
import com.paperconnekt.domain.model.GraphNodePosition
import com.paperconnekt.domain.model.GraphReviewFocus
import com.paperconnekt.domain.model.GraphReviewVerdict
import com.paperconnekt.app.legacygraph.pendingDecisions
import com.paperconnekt.app.legacygraph.withReviewDecisions
import com.paperconnekt.storage.DesktopPdfAttachmentStorage
import com.paperconnekt.storage.DesktopWorkspaceStorage
import com.paperconnekt.storage.PersistentResearchStore
import com.paperconnekt.storage.WorkspaceStorage
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResearchPersistenceTest {
    @Test
    fun aiProposalsOverridesFocusAndAppliedFiltersSurviveReopeningAndLayoutSaves() = runTest {
        withTemporaryDirectory { directory ->
            val storage = DesktopWorkspaceStorage(directory.toFile())
            val store = PersistentResearchStore(storage)
            store.initialize()
            val focus = GraphReviewFocus(
                context = "Literature review",
                language = "English",
                applicationDomain = "Healthcare",
                keywords = "Transformers",
                details = "Keep empirical studies.",
            )
            val review = GraphAiReview(
                focus = focus,
                decisions = listOf(
                    GraphAiDecision("relevant", GraphReviewVerdict.KEEP, "Fits the requested domain."),
                    GraphAiDecision("unrelated", GraphReviewVerdict.DISQUALIFY, "Outside the requested domain."),
                    GraphAiDecision("override", GraphReviewVerdict.DISQUALIFY, "Different application."),
                ),
            )
            val initial = ResearchGraph(
                id = "graph",
                name = "Research",
                paperIds = listOf("seed", "relevant", "unrelated", "override"),
                seedPaperIds = listOf("seed"),
                aiReviews = mapOf("seed" to review),
                guidedReviewContext = focus.context,
                guidedReviewLanguage = focus.language,
                guidedReviewApplicationDomain = focus.applicationDomain,
                guidedReviewKeywords = focus.keywords,
                guidedReviewDetails = focus.details,
                minimumCitations = 12,
                minimumSimilarityPercent = 20,
                showInterconnections = false,
                hiddenReferencePaperIds = setOf("relevant"),
                hiddenCitationPaperIds = setOf("override"),
            )
            store.saveGraph(initial)
            val proposalStore = PersistentResearchStore(storage)
            proposalStore.initialize()
            val pending = proposalStore.graphs.value.single()
            assertEquals(review, pending.aiReviews.getValue("seed"))
            assertTrue(pending.disqualifiedPaperIds.isEmpty())
            val overridden = pending.withReviewDecisions(mapOf("override" to GraphReviewVerdict.KEEP))
            val applied = overridden.withReviewDecisions(overridden.aiReviews.getValue("seed").pendingDecisions())
            proposalStore.saveGraph(applied)
            val layoutUpdate = applied.copy(nodePositions = mapOf("relevant" to GraphNodePosition(32f, 48f)))
            proposalStore.saveGraph(layoutUpdate)
            val reopened = PersistentResearchStore(storage)
            reopened.initialize()
            val restored = reopened.graphs.value.single()
            assertEquals(layoutUpdate, restored)
            assertEquals(setOf("unrelated"), restored.disqualifiedPaperIds)
            assertEquals(setOf("relevant", "override"), restored.guidedKeptPaperIds)
            assertEquals(0, restored.aiReviews.getValue("seed").pendingCount)
            assertEquals(GraphReviewVerdict.KEEP, restored.aiReviews.getValue("seed").userDecisions["override"])
            assertTrue(reopened.papers.value.isEmpty())
        }
    }

    @Test
    fun graphDecisionWriteFinishesWhenInitiatingScreenIsCancelled() = runTest {
        var content: String? = null
        val writeStarted = CompletableDeferred<Unit>()
        val allowWrite = CompletableDeferred<Unit>()
        val storage = object : WorkspaceStorage {
            override suspend fun read(): String? = content
            override suspend fun write(updated: String) {
                writeStarted.complete(Unit)
                allowWrite.await()
                content = updated
            }
            override suspend fun quarantineCorruptData() = error("Unexpected corrupt data")
        }
        val store = PersistentResearchStore(storage)
        store.initialize()
        val graph = ResearchGraph(
            id = "graph",
            name = "Research",
            paperIds = listOf("seed", "discard"),
            seedPaperIds = listOf("seed"),
            disqualifiedPaperIds = setOf("discard"),
        )
        val screenWrite = launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) { store.saveGraph(graph) }
        }
        writeStarted.await()
        screenWrite.cancel()
        allowWrite.complete(Unit)
        screenWrite.join()
        val reopened = PersistentResearchStore(storage)
        reopened.initialize()
        assertEquals(graph, reopened.graphs.value.single())
    }

    @Test
    fun discoveredPapersStayInTheirGraphUntilExplicitlySaved() = runTest {
        withTemporaryDirectory { directory ->
            val storage = DesktopWorkspaceStorage(directory.toFile())
            val store = PersistentResearchStore(storage)
            store.initialize()
            val result = Paper(id = "W123", title = "Discovery")
            store.saveGraph(
                ResearchGraph(
                    id = "graph",
                    name = "Research",
                    paperIds = listOf(result.id),
                    discoveredPapers = listOf(result),
                ),
            )
            val reopened = PersistentResearchStore(storage)
            reopened.initialize()
            assertTrue(reopened.papers.value.isEmpty())
            assertEquals(listOf(result), reopened.graphs.value.single().discoveredPapers)
            reopened.savePaper(result)
            assertEquals(listOf(result), reopened.papers.value)
        }
    }

    @Test
    fun copiedPdfAndItsAssociationSurviveSourceDeletionAndReopening() = runTest {
        withTemporaryDirectory { directory ->
            val storage = DesktopWorkspaceStorage(directory.resolve("data").toFile())
            val attachments = DesktopPdfAttachmentStorage(directory.resolve("data/attachments").toFile())
            val source = directory.resolve("source.pdf")
            val bytes = "%PDF-1.7\nsample".toByteArray()
            Files.write(source, bytes)
            val path = attachments.importPdf(source.toString())
            val store = PersistentResearchStore(storage)
            store.initialize()
            store.savePaper(Paper(id = "paper", title = "Saved item"))
            store.updatePaper("paper") { it.copy(pdfPath = path) }
            store.savePaper(Paper(id = "paper", title = "Refreshed metadata"))
            store.updatePaper("paper") { it.copy(completed = true) }
            Files.delete(source)
            val reopened = PersistentResearchStore(storage)
            reopened.initialize()
            assertEquals(path, reopened.papers.value.single().pdfPath)
            assertTrue(reopened.papers.value.single().completed)
            assertTrue(bytes.contentEquals(attachments.readPdf(path)))
            if (directory.fileSystem.supportedFileAttributeViews().contains("posix")) {
                assertEquals(
                    PosixFilePermissions.fromString("rwx------"),
                    Files.getPosixFilePermissions(directory.resolve("data")),
                )
                assertEquals(
                    PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(Path.of(path)),
                )
            }
        }
    }

    @Test
    fun failedWorkspaceWriteDoesNotPublishOrLosePreviouslySavedItems() = runTest {
        val storage = FailingWorkspaceStorage()
        val store = PersistentResearchStore(storage)
        store.initialize()
        val paper = Paper(id = "paper", title = "Saved")
        store.savePaper(paper)
        storage.failWrites = true
        assertFailsWith<IllegalStateException> {
            store.updatePaper(paper.id) { it.copy(pdfPath = "/managed/document.pdf") }
        }
        assertEquals(listOf(paper), store.papers.value)
        storage.failWrites = false
        store.updatePaper(paper.id) { it.copy(completed = true) }
        val reopened = PersistentResearchStore(storage)
        reopened.initialize()
        assertTrue(reopened.papers.value.single().completed)
        assertEquals(paper.id, reopened.papers.value.single().id)
    }

    @Test
    fun ideaMarkdownPreservesPaperAssociationPositionAndColor() = runTest {
        withTemporaryDirectory { directory ->
            val store = FileIdeaNoteStore(directory.resolve("ideas"))
            val idea = Idea("idea", "Title", "A note", x = 132f, y = 247f, pageColor = "sage")
            store.save("paper-one", listOf(idea))
            val reopened = FileIdeaNoteStore(directory.resolve("ideas"))
            assertEquals(listOf(idea), reopened.load("paper-one"))
            assertTrue(reopened.load("paper-two").isEmpty())
        }
    }

    @Test
    fun corruptChatHistoryFailsWithoutBecomingAnEmptySuccessfulLoad() = runTest {
        withTemporaryDirectory { directory ->
            val file = directory.resolve("local/paper.json")
            Files.createDirectories(file.parent)
            Files.writeString(file, "not valid JSON")
            val store = FilePaperAgentChatStore(directory)
            assertTrue(runCatching { store.load("local/paper") }.isFailure)
            assertEquals("not valid JSON", Files.readString(file))
        }
    }

    @Test
    fun readerRejectsUnmanagedFilesWithoutDeletingThem() = runTest {
        withTemporaryDirectory { directory ->
            val source = directory.resolve("original.pdf")
            Files.writeString(source, "%PDF-1.7\nsample")
            val storage = DesktopPdfAttachmentStorage(directory.resolve("attachments").toFile())
            assertFailsWith<IllegalArgumentException> { storage.readPdf(source.toString()) }
            assertTrue(Files.exists(source))
            assertFalse(Files.exists(directory.resolve("attachments")))
        }
    }

    private suspend fun withTemporaryDirectory(block: suspend (Path) -> Unit) {
        val directory = Files.createTempDirectory("paperconnekt-persistence-")
        try {
            block(directory)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    private class FailingWorkspaceStorage : WorkspaceStorage {
        private var content: String? = null
        var failWrites = false
        override suspend fun read(): String? = content
        override suspend fun write(content: String) {
            check(!failWrites) { "Disk unavailable" }
            this.content = content
        }
        override suspend fun quarantineCorruptData() = error("Unexpected corrupt data")
    }
}
