package com.paperconnekt.idea

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.akram.bensalem.paper.connekt.feature.assistant.ZoteroPdfTarget
import com.akram.bensalem.paper.connekt.shared.dto.request.zotero.ZoteroCreator
import com.akram.bensalem.paper.connekt.shared.dto.request.zotero.ZoteroJournalArticleRequest
import com.akram.bensalem.paper.connekt.shared.dto.request.zotero.ZoteroTag
import com.akram.bensalem.paper.connekt.shared.zotero.ZoteroItemUpdate
import com.akram.bensalem.paper.connekt.shared.zotero.model.zotero.ZoteroCollection
import com.akram.bensalem.paper.connekt.shared.zotero.model.zotero.ZoteroItem
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.paperconnekt.domain.model.LibraryEntry
import com.paperconnekt.domain.model.LibraryEntryKind
import com.paperconnekt.domain.model.LibraryUiState
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.plugins.common.PluginWorkspaceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import java.util.UUID

private const val NATIVE_LIBRARY_PAGE_SIZE = 10

@Composable
internal fun NativeLibrary(
    project: Project,
    snapshot: PluginWorkspaceSnapshot,
    store: NativeContestStore,
    browsingState: MutableState<LibraryUiState>,
    features: NativeFeatures,
    zotero: NativeZoteroLibrary,
    onOpen: (Paper) -> Unit,
    onOpenZotero: (ZoteroPdfTarget) -> Unit,
    onImport: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var ui by browsingState
    var persistedUi by remember { mutableStateOf(store.settings.value.libraryUiState) }
    val query = rememberTextFieldState(ui.query)
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Paper?>(null) }
    var detailsId by remember { mutableStateOf<String?>(null) }
    var folderDialog by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf(false) }
    var trash by remember { mutableStateOf<List<ZoteroItem>?>(null) }
    val remote = ui.source == "ZOTERO"
    val folders = snapshot.libraryEntries.filter { it.kind == LibraryEntryKind.FOLDER }
    val paperEntries = snapshot.libraryEntries.filter { it.kind == LibraryEntryKind.PAPER }
    val selectedFolder = folders.firstOrNull { it.id == ui.selectedFolderId }
    val selectedCollection = zotero.collections.firstOrNull { it.key == ui.selectedZoteroCollectionKey }

    fun act(message: String, operation: suspend () -> Unit) {
        if (busy) {
            error = "Another Library operation is still running. Wait for it to finish before retrying."
            return
        }
        busy = true
        error = null
        scope.launch(NonCancellable) {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                reportNativeLibraryError(message, exception)
                error = "$message: ${exception.message.orEmpty()}"
            } finally {
                busy = false
            }
        }
    }

    fun updateUi(value: LibraryUiState) {
        ui = value
    }

    suspend fun persistUi(value: LibraryUiState) {
        try {
            store.updateSettings { current -> current.copy(libraryUiState = value) }
            persistedUi = value
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            reportNativeLibraryError("Could not save Library browsing state", exception)
            error = "Could not save Library browsing state: ${exception.message.orEmpty()}"
        }
    }

    LaunchedEffect(ui) {
        val value = ui
        delay(300)
        persistUi(value)
    }
    val latestUi by rememberUpdatedState(ui)
    DisposableEffect(store) {
        onDispose {
            if (latestUi != persistedUi) scope.launch(NonCancellable) { persistUi(latestUi) }
        }
    }
    LaunchedEffect(query) {
        snapshotFlow { query.text.toString() }.collect { value ->
            if (value != ui.query) updateUi(ui.copy(query = value, localPage = 0, zoteroPage = 0))
        }
    }
    LaunchedEffect(remote) {
        if (remote && zotero.items.isEmpty() && !zotero.loading) zotero.refresh()
    }

    fun switchGroup(group: String?) {
        if (busy) {
            error = "Wait for the current Library operation before switching groups."
            return
        }
        trash = null
        updateUi(ui.copy(selectedZoteroGroupId = group, selectedZoteroCollectionKey = null,
            selectedZoteroPaperKey = null, expandedZoteroCollectionIds = emptyList(), zoteroPage = 0))
        act("Could not switch library") { zotero.selectGroup(group) }
    }

    suspend fun addPaper(paper: Paper) {
        if (remote) {
            zotero.client.createItem(zotero.config(), ZoteroJournalArticleRequest(
                title = paper.title,
                creators = paper.authors.map { ZoteroCreator("author", name = it) },
                date = paper.year?.toString(),
                DOI = paper.doi,
                abstractNote = paper.abstractText,
                url = paper.sourceUrl,
                tags = paper.tags.map { ZoteroTag(it) },
                collections = listOfNotNull(ui.selectedZoteroCollectionKey),
            ))
            zotero.refresh()
        } else {
            store.addLibraryPaper(paper)
            updateUi(ui.copy(view = "ALL", selectedFolderId = null, selectedPaperId = paper.id, query = "", localPage = 0))
            query.edit { replace(0, length, "") }
        }
    }

    val localScope = descendantIds(ui.selectedFolderId, folders.map { it.id to it.parentId })
    val collectionScope = descendantIds(ui.selectedZoteroCollectionKey, zotero.collections.map { it.key to it.data.parentCollectionKey })
    val normalized = query.text.toString().trim()
    val remoteById = zotero.items.associateBy { zotero.paper(it).id }
    val allPapers = if (remote) {
        (trash ?: zotero.items).filter { item ->
            trash != null || ui.selectedZoteroCollectionKey == null || item.data.collections.any(collectionScope::contains)
        }.map(zotero::paper)
    } else snapshot.papers.filter { paper ->
        val entries = paperEntries.filter { it.paperId == paper.id }
        (ui.selectedFolderId == null || entries.any { it.parentId in localScope }) &&
            when (ui.view) {
                "ARCHIVE" -> paper.archived
                "UNFILED" -> !paper.archived && entries.none { it.parentId != null }
                else -> !paper.archived
            }
    }
    val orderedPapers = if (remote) {
        val dates = (trash ?: zotero.items).associate { zotero.paper(it).id to it.data.dateAdded.orEmpty() }
        allPapers.sortedByDescending { dates[it.id] }
    } else allPapers.asReversed()
    val filtered = orderedPapers.filter { paper ->
        (normalized.isEmpty() || paper.title.contains(normalized, true) ||
            paper.authors.any { it.contains(normalized, true) } || paper.doi?.contains(normalized, true) == true ||
            paper.tags.any { it.contains(normalized, true) }) &&
            when (ui.view) {
                "WITH_PDF" -> if (remote) remoteById[paper.id]?.let(zotero::attachment) != null else paper.pdfPath != null
                "COMPLETED" -> paper.completed
                else -> true
            }
    }.let { if (ui.view == "RECENT") it.take(8) else it }
    val page = (if (remote) ui.zoteroPage else ui.localPage).coerceIn(0, ((filtered.size - 1) / NATIVE_LIBRARY_PAGE_SIZE).coerceAtLeast(0))
    val collectionCounts = if (remote) zotero.collections.associate { collection ->
        val descendants = descendantIds(collection.key, zotero.collections.map { it.key to it.data.parentCollectionKey })
        collection.key to zotero.items.count { item -> item.data.collections.any(descendants::contains) }
    } else folders.associate { folder ->
        val descendants = descendantIds(folder.id, folders.map { it.id to it.parentId })
        folder.id to paperEntries.filter { it.parentId in descendants }.mapNotNull { it.paperId }.distinct().size
    }
    val selectedPaper = (if (remote) (trash ?: zotero.items).map(zotero::paper) else snapshot.papers)
        .firstOrNull { it.id == detailsId }

    val deleteCollection: () -> Unit = {
        val name = if (remote) selectedCollection?.data?.name else selectedFolder?.label
        if (name != null && confirmNative("Delete collection \"$name\" and its subcollections? Papers are kept.")) {
            act("Could not delete collection") {
                if (remote && selectedCollection != null) {
                    zotero.client.deleteCollection(zotero.config(), selectedCollection.key, selectedCollection.version)
                    zotero.refresh()
                } else if (selectedFolder != null) store.removeLibraryEntry(selectedFolder.id)
                updateUi(ui.copy(selectedFolderId = null, selectedZoteroCollectionKey = null))
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 760.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NativeActions {
                NativeToolButton("Local Library", NativeIcon.Library, selected = !remote, enabled = !busy, showLabel = true) {
                    trash = null
                    updateUi(ui.copy(source = "LOCAL", view = "ALL"))
                }
                NativeToolButton("Zotero", NativeIcon.Library, selected = remote, enabled = !busy, showLabel = true) {
                    updateUi(ui.copy(source = "ZOTERO", view = "ALL"))
                }
                NativeToolButton("Collections", NativeIcon.Folder, selected = ui.showCollections, showLabel = true) {
                    updateUi(ui.copy(showCollections = !ui.showCollections))
                }
                NativeMenu("Add paper", listOf(
                    NativeMenuAction("Find on OpenAlex", NativeIcon.Search, enabled = !busy) { showSearch = true },
                    NativeMenuAction("Add manually", NativeIcon.Edit, enabled = !busy) { showManual = true },
                    NativeMenuAction("Import local PDF", NativeIcon.File, enabled = !busy) { onImport() },
                ), icon = NativeIcon.Add, showLabel = true)
                if (remote) {
                    NativeMenu(zotero.groups.firstOrNull { it.id.toString() == zotero.groupId }?.data?.name ?: "Personal library",
                        listOf(NativeMenuAction("Personal library", NativeIcon.Library, enabled = !busy && !zotero.loading) {
                            switchGroup(null)
                        }) + zotero.groups.map { group ->
                            NativeMenuAction(group.data.name, NativeIcon.Library, enabled = !busy && !zotero.loading) {
                                switchGroup(group.id.toString())
                            }
                        }, icon = NativeIcon.Library, showLabel = true)
                    NativeToolButton("Refresh Zotero", NativeIcon.Refresh, enabled = !busy && !zotero.loading) {
                        act("Could not refresh Zotero") { zotero.refresh(); trash = null }
                    }
                    NativeToolButton(if (trash == null) "Zotero trash" else "Back to library", NativeIcon.Trash, enabled = !busy, showLabel = true) {
                        if (trash != null) trash = null else act("Could not load Zotero trash") {
                            trash = zotero.client.listTrashItems(zotero.config()).filter { it.data.itemType != "attachment" }
                        }
                    }
                }
            }
            TextField(query, Modifier.fillMaxWidth(), placeholder = { Text("Search title, author, DOI or tags") })
            NativeActions {
                val views = if (remote) listOf("ALL" to "All papers", "WITH_PDF" to "With PDF", "RECENT" to "Recent")
                else listOf("ALL" to "All papers", "WITH_PDF" to "With PDF", "RECENT" to "Recent", "UNFILED" to "Unfiled", "COMPLETED" to "Completed", "ARCHIVE" to "Archived")
                NativeMenu("View: ${views.firstOrNull { it.first == ui.view }?.second ?: "All papers"}",
                    views.map { (id, label) ->
                        NativeMenuAction(label, NativeIcon.Filter, selected = ui.view == id) {
                            updateUi(ui.copy(view = id, localPage = 0, zoteroPage = 0))
                        }
                    }, icon = NativeIcon.Filter, showLabel = true)
                NativeMeta("${filtered.size} papers")
                val collectionName = if (remote) selectedCollection?.data?.name else selectedFolder?.label
                collectionName?.let {
                    NativeToolButton(it, NativeIcon.Folder, showLabel = true) {
                        updateUi(ui.copy(selectedFolderId = null, selectedZoteroCollectionKey = null))
                    }
                }
            }
            (error ?: if (remote) zotero.error else null)?.let { Text(it, color = Color(0xFFE5534B)) }
            if (zotero.loading && remote) NativeMeta("Loading Zotero. Saved results remain available...")
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ui.showCollections && !compact) {
                    NativeLibraryCollections(
                        ui, folders, zotero.collections, remote, selectedFolder, selectedCollection, collectionCounts,
                        onUi = ::updateUi, onCreate = { folderDialog = true }, onRename = { renameFolder = true },
                        onDelete = deleteCollection,
                        modifier = Modifier.width(220.dp).fillMaxHeight(),
                    )
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (filtered.isEmpty()) item {
                        NativeEmptyState(if (remote) "No matching Zotero items. Connect Zotero in Provider settings, then refresh."
                            else "No matching papers. Add a paper manually, find one on OpenAlex, or import a PDF.")
                    }
                    items(filtered.drop(page * NATIVE_LIBRARY_PAGE_SIZE).take(NATIVE_LIBRARY_PAGE_SIZE), key = Paper::id) { paper ->
                        val pdfAvailable = if (remote) remoteById[paper.id]?.let(zotero::attachment) != null else paper.pdfPath != null
                        NativeCard(selected = if (remote) remoteById[paper.id]?.key == ui.selectedZoteroPaperKey else paper.id == ui.selectedPaperId, onClick = {
                            detailsId = paper.id
                            updateUi(if (remote) ui.copy(selectedZoteroPaperKey = remoteById[paper.id]?.key) else ui.copy(selectedPaperId = paper.id))
                        }) {
                            NativeCardTitle(paper.title)
                            NativeMeta(paper.authors.joinToString(", ").ifBlank { "Unknown authors" }, maxLines = 2)
                            NativeActions {
                                paper.year?.let { NativeChip(it.toString()) }
                                NativeChip(if (pdfAvailable) "PDF available" else "No PDF", NativeIcon.File)
                                if (paper.completed) NativeChip("Completed", NativeIcon.Check)
                                if (paper.archived) NativeChip("Archived", NativeIcon.Folder)
                            }
                        }
                    }
                }
            }
            NativeActions {
                OutlinedButton(enabled = page > 0, onClick = {
                    updateUi(if (remote) ui.copy(zoteroPage = page - 1) else ui.copy(localPage = page - 1))
                }) { Text("Previous") }
                NativeMeta("Page ${page + 1} of ${((filtered.size + NATIVE_LIBRARY_PAGE_SIZE - 1) / NATIVE_LIBRARY_PAGE_SIZE).coerceAtLeast(1)}")
                OutlinedButton(enabled = (page + 1) * NATIVE_LIBRARY_PAGE_SIZE < filtered.size, onClick = {
                    updateUi(if (remote) ui.copy(zoteroPage = page + 1) else ui.copy(localPage = page + 1))
                }) { Text("Next") }
            }
        }
        if (compact && ui.showCollections) {
            NativeDialog("Collections", onClose = { updateUi(ui.copy(showCollections = false)) }) {
                NativeLibraryCollections(ui, folders, zotero.collections, remote, selectedFolder, selectedCollection, collectionCounts,
                    onUi = ::updateUi, onCreate = { folderDialog = true }, onRename = { renameFolder = true },
                    onDelete = deleteCollection, modifier = Modifier.fillMaxSize())
            }
        }
        selectedPaper?.let { paper ->
            val item = if (remote) (trash ?: zotero.items).firstOrNull { zotero.paper(it).id == paper.id } else null
            val hasPdf = if (remote) item?.let(zotero::attachment) != null else paper.pdfPath != null
            NativeDialog("Paper details", onClose = { detailsId = null }) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NativeHeading(paper.title, paper.authors.joinToString(", "))
                    NativeActions {
                        DefaultButton(enabled = hasPdf && trash == null, onClick = {
                            if (remote && item != null) onOpenZotero(zotero.target(item)) else onOpen(paper)
                            detailsId = null
                        }) { Text(if (hasPdf) "Open PDF" else "No PDF attached") }
                        NativeToolButton("Edit metadata", NativeIcon.Edit, enabled = !busy && trash == null, showLabel = true) { editing = paper }
                        paper.sourceUrl?.let { url ->
                            NativeToolButton("Open website", NativeIcon.External, showLabel = true) { BrowserUtil.browse(url) }
                        }
                        paper.doi?.let { doi ->
                            NativeToolButton("Open DOI", NativeIcon.External, showLabel = true) {
                                BrowserUtil.browse(if (doi.startsWith("https://")) doi else "https://doi.org/$doi")
                            }
                        }
                    }
                    if (!remote) {
                        NativeActions {
                            NativeToolButton(if (hasPdf) "Replace PDF" else "Attach PDF", NativeIcon.File, enabled = !busy, showLabel = true) {
                                if (!hasPdf || confirmNative("Replace this paper's PDF? The previous managed copy is kept.")) {
                                    FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFileDescriptor("pdf"), project, null)?.let { file ->
                                        act("Could not attach PDF") { features.attachPdf(paper.id, file.path) }
                                    }
                                }
                            }
                            NativeToolButton(if (paper.completed) "Mark unread" else "Mark completed", NativeIcon.Check, showLabel = true) {
                                act("Could not update reading status") { store.updatePaper(paper.id) { it.copy(completed = !it.completed) } }
                            }
                            NativeToolButton(if (paper.archived) "Restore from archive" else "Archive", NativeIcon.Folder, showLabel = true) {
                                act("Could not archive paper") { store.updatePaper(paper.id) { it.copy(archived = !it.archived) } }
                            }
                        }
                        NativeMenu("Move to collection",
                            listOf(NativeMenuAction("Unfiled", NativeIcon.Library) {
                                act("Could not move paper") { store.moveLibraryPaper(paper, null) }
                            }) + folders.map { folder ->
                                NativeMenuAction(folder.label, NativeIcon.Folder) {
                                    act("Could not move paper") { store.moveLibraryPaper(paper, folder.id) }
                                }
                            }, icon = NativeIcon.Folder, showLabel = true)
                        NativeToolButton("Delete local paper", NativeIcon.Trash, showLabel = true) {
                            if (confirmNative("Remove \"${paper.title}\" from the Library? Graphs and managed PDF files are kept.")) {
                                act("Could not remove paper") { store.removePaper(paper.id); detailsId = null }
                            }
                        }
                    } else if (item != null) {
                        NativeActions {
                            if (trash != null) {
                                NativeToolButton("Restore from Zotero trash", NativeIcon.Refresh, enabled = !busy, showLabel = true) {
                                    act("Could not restore item") {
                                        zotero.client.restoreItem(zotero.config(), item.key, item.requiredVersion())
                                        trash = zotero.client.listTrashItems(zotero.config()).filter { it.data.itemType != "attachment" }
                                        zotero.refresh()
                                        detailsId = null
                                    }
                                }
                            } else {
                                NativeToolButton("Save local metadata copy", NativeIcon.Download, showLabel = true) {
                                    act("Could not save local copy") { store.addLibraryPaper(paper) }
                                }
                                NativeToolButton("Duplicate in Zotero", NativeIcon.Copy, enabled = !busy, showLabel = true) {
                                    act("Could not duplicate item") {
                                        zotero.client.duplicateItem(zotero.config(), item.key, item.requiredVersion(), item.data.collections)
                                        zotero.refresh()
                                    }
                                }
                                NativeToolButton("Move to Zotero trash", NativeIcon.Trash, enabled = !busy, showLabel = true) {
                                    if (confirmNative("Move \"${paper.title}\" to Zotero trash?")) act("Could not trash item") {
                                        zotero.client.trashItem(zotero.config(), item.key, item.requiredVersion())
                                        zotero.refresh()
                                        detailsId = null
                                    }
                                }
                                NativeToolButton("Upload PDF to Zotero", NativeIcon.Upload, enabled = !busy, showLabel = true) {
                                    FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFileDescriptor("pdf"), project, null)?.let { file ->
                                        act("Could not upload PDF") { zotero.uploadPdf(item, file.path); zotero.refresh() }
                                    }
                                }
                            }
                        }
                        if (trash == null) NativeMenu("Move to collection",
                            listOf(NativeMenuAction("Unfiled", NativeIcon.Library) {
                                act("Could not move Zotero item") {
                                    zotero.client.setItemCollections(zotero.config(), item.key, item.requiredVersion(), emptyList())
                                    zotero.refresh()
                                }
                            }) + zotero.collections.map { collection ->
                                NativeMenuAction(collection.data.name, NativeIcon.Folder) {
                                    act("Could not move Zotero item") {
                                        zotero.client.setItemCollections(zotero.config(), item.key, item.requiredVersion(), listOf(collection.key))
                                        zotero.refresh()
                                    }
                                }
                            }, icon = NativeIcon.Folder, showLabel = true)
                    }
                    NativeMeta(listOfNotNull(paper.source, paper.year?.toString(), paper.doi).joinToString(" | "), maxLines = 3)
                    if (paper.tags.isNotEmpty()) Text("Tags: ${paper.tags.joinToString(", ")}")
                    NativeSectionLabel("Abstract")
                    Text(paper.abstractText?.takeIf(String::isNotBlank) ?: "No abstract available.")
                    paper.pdfPath?.let { NativeMeta(it, maxLines = 3) }
                    error?.let { Text(it, color = Color(0xFFE5534B)) }
                }
            }
        }
        if (showManual || editing != null) {
            val original = editing
            NativePaperEditor(project, features, original, allowAttachment = !remote,
                onClose = { showManual = false; editing = null }) { paper ->
                if (original == null) addPaper(paper)
                else if (!remote) store.updatePaper(paper.id) { current ->
                    paper.copy(
                        pdfPath = if (paper.pdfPath == original.pdfPath) current.pdfPath else paper.pdfPath,
                        completed = current.completed, archived = current.archived, lastOpenedAt = current.lastOpenedAt,
                    )
                } else {
                    val item = requireNotNull(remoteById[original.id]) { "Refresh Zotero before editing this item." }
                    val result = zotero.client.updateItems(zotero.config(), listOf(
                        ZoteroItemUpdate(item.key, item.requiredVersion(), buildMap {
                            if (paper.title != original.title) put("title", paper.title)
                            if (paper.year != original.year) put("date", paper.year?.toString().orEmpty())
                            if (paper.doi != original.doi) put("DOI", paper.doi.orEmpty())
                            if (paper.sourceUrl != original.sourceUrl) put("url", paper.sourceUrl.orEmpty())
                            if (paper.abstractText != original.abstractText) put("abstractNote", paper.abstractText.orEmpty())
                        }, structuredFields = buildMap {
                            if (paper.authors != original.authors) put("creators",
                                Json.encodeToJsonElement(paper.authors.map { ZoteroCreator("author", name = it) }))
                            if (paper.tags != original.tags) put("tags", Json.encodeToJsonElement(paper.tags.map { ZoteroTag(it) }))
                        })
                    ))
                    check(result.failed.isEmpty()) { result.failed.values.joinToString("\n") }
                    zotero.refresh()
                }
            }
        }
        if (showSearch) NativeLibrarySearch(features, if (remote) emptySet() else snapshot.papers.mapTo(mutableSetOf(), Paper::id),
            onClose = { showSearch = false }, onSave = ::addPaper)
        if (folderDialog || renameFolder) {
            val renaming = renameFolder
            val name = rememberTextFieldState(if (renaming) {
                if (remote) selectedCollection?.data?.name.orEmpty() else selectedFolder?.label.orEmpty()
            } else "")
            var saving by remember { mutableStateOf(false) }
            var saveError by remember { mutableStateOf<String?>(null) }
            NativeDialog(if (renaming) "Rename collection" else "New collection",
                onClose = { if (!saving) { folderDialog = false; renameFolder = false } }, maxDialogHeight = 250.dp) {
                TextField(name, Modifier.fillMaxWidth())
                saveError?.let { Text(it, color = Color(0xFFE5534B)) }
                DefaultButton(enabled = !saving && name.text.isNotBlank(), onClick = {
                    saving = true
                    saveError = null
                    scope.launch(NonCancellable) {
                        try {
                            val label = name.text.toString().trim()
                            if (remote) {
                                val config = zotero.config()
                                if (renaming && selectedCollection != null) {
                                    zotero.client.renameCollection(config, selectedCollection.key, label,
                                        selectedCollection.data.parentCollectionKey,
                                        requireNotNull(selectedCollection.version) { "Refresh Zotero first." })
                                } else zotero.client.createCollection(config, label, ui.selectedZoteroCollectionKey,
                                    zotero.client.fetchLibraryVersion(config))
                                zotero.refresh()
                            } else if (renaming && selectedFolder != null) {
                                store.saveLibraryEntry(selectedFolder.copy(label = label))
                            } else store.saveLibraryEntry(LibraryEntry(
                                UUID.randomUUID().toString(), parentId = ui.selectedFolderId, label = label, kind = LibraryEntryKind.FOLDER,
                            ))
                            folderDialog = false
                            renameFolder = false
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (exception: Exception) {
                            reportNativeLibraryError("Could not save collection", exception)
                            saveError = exception.message ?: "Could not save collection."
                        } finally {
                            saving = false
                        }
                    }
                }) { Text(if (saving) "Saving..." else "Save") }
            }
        }
    }
}

@Composable
private fun NativeLibraryCollections(
    ui: LibraryUiState,
    folders: List<LibraryEntry>,
    collections: List<ZoteroCollection>,
    remote: Boolean,
    selectedFolder: LibraryEntry?,
    selectedCollection: ZoteroCollection?,
    counts: Map<String, Int>,
    onUi: (LibraryUiState) -> Unit,
    onCreate: () -> Unit,
    onRename: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier,
) {
    NativeCard(modifier) {
        NativeHeading("Collections")
        NativeActions {
            NativeToolButton("New collection", NativeIcon.Add, onClick = onCreate)
            NativeToolButton("Rename collection", NativeIcon.Edit, enabled = if (remote) selectedCollection != null else selectedFolder != null, onClick = onRename)
            if (onDelete != null) NativeToolButton("Delete collection", NativeIcon.Trash,
                enabled = if (remote) selectedCollection != null else selectedFolder != null, onClick = onDelete)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            NativeToolButton("All papers", NativeIcon.Library, showLabel = true) {
                onUi(ui.copy(selectedFolderId = null, selectedZoteroCollectionKey = null, localPage = 0, zoteroPage = 0))
            }
            val entries = if (remote) collections.map { Triple(it.key, it.data.parentCollectionKey, it.data.name) }
                else folders.map { Triple(it.id, it.parentId, it.label) }
            val expanded = if (remote) ui.expandedZoteroCollectionIds else ui.expandedFolderIds
            collectionRows(entries, expanded.toSet()).forEach { (entry, depth) ->
                Row(Modifier.fillMaxWidth().padding(start = (depth * 10).dp)) {
                    val hasChildren = entries.any { it.second == entry.first }
                    if (hasChildren) NativeToolButton("Expand ${entry.third}",
                        if (entry.first in expanded) NativeIcon.Down else NativeIcon.Next, compact = true) {
                        val updated = if (entry.first in expanded) expanded - entry.first else expanded + entry.first
                        onUi(if (remote) ui.copy(expandedZoteroCollectionIds = updated) else ui.copy(expandedFolderIds = updated))
                    }
                    NativeToolButton("${entry.third} (${counts[entry.first] ?: 0})", NativeIcon.Folder, showLabel = true,
                        selected = entry.first == if (remote) ui.selectedZoteroCollectionKey else ui.selectedFolderId) {
                        onUi(if (remote) ui.copy(selectedZoteroCollectionKey = entry.first, zoteroPage = 0)
                            else ui.copy(selectedFolderId = entry.first, localPage = 0))
                    }
                }
            }
        }
    }
}

private fun collectionRows(entries: List<Triple<String, String?, String>>, expanded: Set<String>): List<Pair<Triple<String, String?, String>, Int>> {
    val rows = mutableListOf<Pair<Triple<String, String?, String>, Int>>()
    val visited = mutableSetOf<String>()
    fun append(parent: String?, depth: Int) {
        entries.filter { it.second == parent }.sortedBy { it.third.lowercase() }.forEach {
            if (visited.add(it.first)) {
                rows += it to depth
                if (it.first in expanded) append(it.first, depth + 1)
            }
        }
    }
    append(null, 0)
    return rows
}

private fun descendantIds(root: String?, entries: List<Pair<String, String?>>): Set<String> {
    if (root == null) return emptySet()
    val result = mutableSetOf(root)
    var changed: Boolean
    do {
        changed = false
        entries.forEach { (id, parent) -> if (parent in result && result.add(id)) changed = true }
    } while (changed)
    return result
}

private fun ZoteroItem.requiredVersion(): Int = requireNotNull(version) { "Refresh Zotero to load the latest item version." }
