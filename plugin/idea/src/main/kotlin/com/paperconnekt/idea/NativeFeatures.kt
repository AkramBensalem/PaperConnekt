package com.paperconnekt.idea

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.akram.bensalem.paper.connekt.feature.assistant.*
import com.akram.bensalem.paper.connekt.models.Paper as AssistantPaper
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.AppSettings
import com.paperconnekt.domain.model.SavedPdfReadingPosition
import com.akram.bensalem.paper.connekt.models.ZoteroConfig
import com.paperconnekt.app.GlobalResearchAgentViewModel
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.storage.DesktopPdfAttachmentStorage
import com.paperconnekt.storage.LocalResearchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

internal class NativeFeatures(
    private val store: LocalResearchStore,
    private val scope: CoroutineScope,
) : AutoCloseable {
    private val models = ViewModelStore()
    val secrets = IdeaSecretStore()
    private val attachments = DesktopPdfAttachmentStorage()
    private fun <T : ViewModel> own(key: String, model: T): T = model.also { models.put(key, it) }
    val assistant = own("assistant", AssistantViewModel(AssistantRepository()))
    val reader = own("reader", PdfWorkspaceViewModel(
        localAnnotationStore = StoredLocalPdfAnnotations(attachments),
        mistralApiKey = { secrets.read(SecretKey.MISTRAL).orEmpty() },
        usageRecorder = assistant::recordUsage,
        pdfCache = attachments,
    ))
    val globalAgent = own("global-agent", GlobalResearchAgentViewModel(store, secrets))
    var agent by mutableStateOf(createAgent())
        private set
    private fun createAgent() = own("agent", PaperAgentViewModel(
        workspace = reader,
        ideaBoard = assistant,
        usageRecorder = assistant::recordUsage,
        secretStore = secrets,
    )).also { it.semanticSearchEnabled = store.settings.value.semanticSearchEnabled }
    private var document: PdfDocument? = null
    private var opening: Job? = null
    private var documentVersion = 0
    var paper by mutableStateOf<Paper?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var openingPdf by mutableStateOf(false)
        private set
    var zoteroTarget by mutableStateOf<ZoteroPdfTarget?>(null)
        private set
    private var positionKey: String? = null

    suspend fun zoteroUserId(): String = store.settings.value.zoteroUserId

    fun workspaceSettings(): AppSettings = store.settings.value

    suspend fun saveWorkspaceSettings(name: String, userId: String, zoteroEnabled: Boolean, discoveryEnabled: Boolean, semanticSearch: Boolean) {
        store.updateSettings {
            it.copy(workspaceName = name, zoteroUserId = userId, zoteroEnabled = zoteroEnabled,
                openAlexDiscoveryEnabled = discoveryEnabled, semanticSearchEnabled = semanticSearch)
        }
        agent.semanticSearchEnabled = semanticSearch
    }

    fun open(paper: Paper): Boolean {
        if (reader.state.draft != null || reader.state.pendingWrites > 0) {
            if (!confirmNative("Discard the unsaved annotation draft and pending changes before opening another PDF?")) return false
        }
        val version = ++documentVersion
        flushReadingPosition()
        opening?.cancel()
        zoteroTarget = null
        positionKey = "pdf/local/${paper.id}"
        this.paper = paper
        error = null
        agent.stop()
        agent = createAgent()
        reader.close()
        document?.close()
        document = null
        openingPdf = true
        opening = scope.launch {
            var opened: PdfDocument? = null
            try {
                val path = requireNotNull(paper.pdfPath) { "Attach a PDF before opening the reader." }
                val bytes = attachments.readPdf(path)
                val position = store.settings.value.pdfReadingPositions["pdf/local/${paper.id}"]
                    ?: SavedPdfReadingPosition()
                // Keep ownership even when cancellation arrives as PDFBox opens the file.
                withContext(kotlinx.coroutines.NonCancellable) { opened = openJvmPdfDocument(bytes) }
                ensureActive()
                val activeDocument = checkNotNull(opened)
                document = opened
                reader.openLocal(
                    bytes, paper.title, "local/${paper.id}/$path",
                    PdfReadingPosition(position.pageIndex, position.fraction), position.zoom,
                )
                reader.attachPageProvider(activeDocument.pageCount) { index ->
                    activeDocument.render(index, maxOf(1.5f, reader.state.zoom * 1.5f))
                }
                assistant.updateHistoryAccount(LOCAL_RESEARCH_ACCOUNT)
                assistant.selectPaper(AssistantPaper(
                    id = paper.id, title = paper.title, authors = paper.authors,
                    abstract = paper.abstractText, doi = paper.doi, tags = paper.tags,
                    publicationDate = paper.year?.toString(), url = paper.sourceUrl,
                    filePath = path, createdAt = 0L, updatedAt = 0L,
                    visitedAt = System.currentTimeMillis(),
                ))
                if (store.papers.value.any { it.id == paper.id }) {
                    store.updatePaper(paper.id) { it.copy(lastOpenedAt = System.currentTimeMillis()) }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                opened?.close()
                throw cancelled
            } catch (exception: Exception) {
                com.intellij.openapi.diagnostic.Logger.getInstance(NativeFeatures::class.java)
                    .warn("Could not open the local PDF", exception)
                error = exception.message ?: "Could not open the local PDF."
            } finally {
                if (version == documentVersion) openingPdf = false
            }
        }
        return true
    }

    fun openZotero(target: ZoteroPdfTarget): Boolean {
        if (reader.state.draft != null || reader.state.pendingWrites > 0) {
            if (!confirmNative("Discard the annotation draft and pending changes before opening another PDF?")) return false
        }
        val version = ++documentVersion
        flushReadingPosition()
        opening?.cancel()
        positionKey = null
        paper = target.item.toNativePaper(target.groupId)
        zoteroTarget = target
        error = null
        agent.stop()
        agent = createAgent()
        reader.close()
        document?.close()
        document = null
        openingPdf = true
        opening = scope.launch {
            var opened: PdfDocument? = null
            try {
                val userId = store.settings.value.zoteroUserId.trim()
                val apiKey = secrets.read(SecretKey.ZOTERO).orEmpty()
                require(store.settings.value.zoteroEnabled) { "Enable Zotero in Provider settings first." }
                require(apiKey.isNotBlank() && userId.isNotBlank()) { "Connect Zotero in Provider settings first." }
                positionKey = "pdf/zotero/$userId/${target.groupId ?: "personal"}/${target.attachment.key}"
                val position = store.settings.value.pdfReadingPositions[positionKey] ?: SavedPdfReadingPosition()
                reader.updateConfig(ZoteroConfig(apiKey = apiKey, userId = userId, groupId = target.groupId))
                assistant.updateHistoryAccount(userId)
                assistant.selectZoteroPaper(target)
                reader.open(target, PdfReadingPosition(position.pageIndex, position.fraction), position.zoom)
                snapshotFlow { reader.loadedPdfBytes() to reader.state.loading }
                    .first { (bytes, loading) -> bytes != null || !loading }
                val bytes = requireNotNull(reader.loadedPdfBytes()) { reader.state.error ?: "Could not download the Zotero PDF." }
                withContext(NonCancellable) { opened = openJvmPdfDocument(bytes) }
                ensureActive()
                val activeDocument = checkNotNull(opened)
                document = activeDocument
                reader.attachPageProvider(activeDocument.pageCount) { index ->
                    activeDocument.render(index, maxOf(1.5f, reader.state.zoom * 1.5f))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                opened?.close()
                throw cancelled
            } catch (exception: Exception) {
                reportError("Could not open the Zotero PDF", exception)
            } finally {
                if (version == documentVersion) openingPdf = false
            }
        }
        return true
    }

    fun retryOpen() {
        val target = zoteroTarget
        if (target != null) openZotero(target) else paper?.let(::open)
    }

    suspend fun attachPdf(paperId: String, source: String) {
        val path = attachments.importPdf(source)
        store.updatePaper(paperId) { it.copy(pdfPath = path) }
    }

    suspend fun importAttachment(source: String): String = attachments.importPdf(source)

    suspend fun importPdf(source: String): Paper {
        val path = attachments.importPdf(source)
        val paper = Paper(
            id = UUID.randomUUID().toString(),
            title = File(source).nameWithoutExtension,
            pdfPath = path,
        )
        store.savePaper(paper)
        return paper
    }

    fun closeReader(): Boolean {
        if (reader.state.draft != null || reader.state.pendingWrites > 0) {
            if (!confirmNative("Discard the unsaved annotation draft and pending changes before closing the reader?")) return false
        }
        flushReadingPosition()
        documentVersion++
        opening?.cancel()
        agent.stop()
        reader.close()
        assistant.exitWorkplace()
        document?.close()
        document = null
        paper = null
        zoteroTarget = null
        positionKey = null
        openingPdf = false
        return true
    }

    suspend fun saveReadingPosition() {
        val key = positionKey ?: return
        if (reader.state.pageCount == 0) return
        val state = reader.state
        store.updateSettings {
            it.copy(pdfReadingPositions = (it.pdfReadingPositions + (
                key to SavedPdfReadingPosition(
                    state.readingPosition.pageIndex, state.readingPosition.fraction, state.zoom,
                )
            )).toList().takeLast(200).toMap())
        }
    }

    private fun flushReadingPosition() {
        scope.launch(NonCancellable, start = CoroutineStart.UNDISPATCHED) {
            try {
                saveReadingPosition()
            } catch (exception: Exception) {
                reportError("Could not save reading position", exception)
            }
        }
    }

    fun reportError(message: String, exception: Exception) {
        error = "$message: ${exception.message ?: "Unknown error"}"
        com.intellij.openapi.diagnostic.Logger.getInstance(NativeFeatures::class.java).warn(message, exception)
    }

    fun createIdea(title: String, content: String, color: String) {
        val paperId = assistant.state.selectedPaper?.id ?: return
        scope.launch {
            try {
                val idea = assistant.createIdeaNote(paperId, title, content)
                assistant.updateIdeaNote(paperId, idea.id, null, null, color)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.message ?: "Could not save the idea."
                com.intellij.openapi.diagnostic.Logger.getInstance(NativeFeatures::class.java)
                    .warn("Could not save idea", exception)
            }
        }
    }

    override fun close() {
        flushReadingPosition()
        documentVersion++
        opening?.cancel()
        models.clear()
        document?.close()
        document = null
    }
}
