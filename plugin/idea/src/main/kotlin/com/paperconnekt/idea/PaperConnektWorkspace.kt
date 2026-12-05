package com.paperconnekt.idea

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.akram.bensalem.paper.connekt.feature.assistant.AssistantRepository
import com.akram.bensalem.paper.connekt.feature.assistant.ZoteroPdfTarget
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.LibraryUiState
import com.paperconnekt.app.installJuryProviderDefaults
import com.paperconnekt.plugins.common.PluginWorkspaceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text

private enum class WorkspaceTab(val title: String, val icon: NativeIcon) {
    HOME("Home", NativeIcon.Home),
    ASSISTANT("Assistant", NativeIcon.Assistant),
    LIBRARY("Library", NativeIcon.Library),
    GRAPH("Graph", NativeIcon.Graph),
    READER("Reader", NativeIcon.Book),
}

@Composable
@OptIn(FlowPreview::class)
internal fun PaperConnektWorkspace(project: Project) {
    val store = remember { NativeContestStore() }
    val scope = rememberCoroutineScope()
    val features = remember(store, scope) { NativeFeatures(store, scope) }
    val zotero = remember(store, features) { NativeZoteroLibrary(store, features.secrets) }
    val settings by store.settings.collectAsState()
    var snapshot by remember { mutableStateOf(PluginWorkspaceSnapshot()) }
    var initialized by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(WorkspaceTab.HOME) }
    var selectedGraphId by remember { mutableStateOf<String?>(null) }
    var selectedSessionId by remember { mutableStateOf<String?>(null) }
    var libraryRevision by remember { mutableIntStateOf(0) }
    val libraryBrowsingState = remember { mutableStateOf(LibraryUiState()) }
    var paperDetails by remember { mutableStateOf<Paper?>(null) }

    fun report(message: String, exception: Exception) {
        error = "$message: ${exception.message ?: "Unknown error"}"
        com.intellij.openapi.diagnostic.Logger.getInstance("com.paperconnekt.idea.Workspace").warn(message, exception)
    }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                store.initialize()
                installJuryProviderDefaults(store, features.secrets)
                if (!initialized) {
                    libraryBrowsingState.value = store.settings.value.libraryUiState
                    try {
                        AssistantRepository().recordWorkspaceOpen(System.currentTimeMillis())
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (exception: Exception) {
                        report("Could not record workspace activity", exception)
                    }
                }
                zotero.restore()
                libraryRevision++
                initialized = true
                if (tab == WorkspaceTab.LIBRARY && settings.libraryUiState.source == "ZOTERO") zotero.refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                report("Could not read the local workspace", exception)
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(store) {
        combine(store.papers, store.graphs, store.assistantSessions, store.libraryEntries) { papers, graphs, sessions, entries ->
            PluginWorkspaceSnapshot(papers, graphs, sessions, entries)
        }.collect { snapshot = it }
    }
    LaunchedEffect(store) { refresh() }
    DisposableEffect(features) { onDispose { features.close() } }
    LaunchedEffect(features) {
        snapshotFlow { Triple(features.paper?.id, features.reader.state.readingPosition, features.reader.state.zoom) }
            .debounce(500).collect {
                try {
                    features.saveReadingPosition()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    features.reportError("Could not save reading position", exception)
                }
            }
    }

    val openReader: (Paper) -> Unit = { paper ->
        val remote = zotero.items.firstOrNull { zotero.paper(it).id == paper.id && zotero.attachment(it) != null }
        if (paper.pdfPath.isNullOrBlank() && remote != null) {
            if (features.openZotero(zotero.target(remote))) tab = WorkspaceTab.READER
        } else if (paper.pdfPath.isNullOrBlank()) {
            paperDetails = paper
        } else if (features.open(paper)) {
            tab = WorkspaceTab.READER
        }
    }
    val openZotero: (ZoteroPdfTarget) -> Unit = { target ->
        if (features.openZotero(target)) tab = WorkspaceTab.READER
    }
    val importPdf: () -> Unit = {
        FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFileDescriptor("pdf"), project, null)?.let { file ->
            scope.launch {
                try {
                    openReader(features.importPdf(file.path))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    report("Could not import PDF", exception)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labels = maxWidth >= 520.dp
            NativeActions {
                WorkspaceTab.entries.filter { it != WorkspaceTab.READER || features.paper != null }.forEach { destination ->
                    NativeToolButton(destination.title, destination.icon, selected = tab == destination, showLabel = labels) {
                        tab = destination
                        if (destination == WorkspaceTab.ASSISTANT) selectedSessionId = null
                    }
                }
                if (features.paper != null) NativeToolButton("Close reader", NativeIcon.Close) {
                    if (features.closeReader() && tab == WorkspaceTab.READER) tab = WorkspaceTab.LIBRARY
                }
                NativeToolButton("Refresh workspace", NativeIcon.Refresh, enabled = !loading, onClick = ::refresh)
                NativeMenu("Workspace actions", listOf(
                    NativeMenuAction("Provider settings", NativeIcon.Settings) {
                        scope.launch {
                            try {
                                editNativeProviderSettings(project, features)
                                features.globalAgent.refreshProviderKey()
                                refresh()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (exception: Exception) {
                                report("Could not save provider settings", exception)
                            }
                        }
                    },
                    NativeMenuAction("Import local PDF", NativeIcon.File, action = importPdf),
                    NativeMenuAction("Refresh local data", NativeIcon.Refresh, enabled = !loading, action = ::refresh),
                ), icon = NativeIcon.Settings)
            }
        }
        NativeDivider()
        if (!initialized) {
            NativeEmptyState(error ?: "Loading your local workspace...", Modifier.weight(1f).fillMaxWidth()) {
                if (!loading) OutlinedButton(onClick = ::refresh) { Text("Retry") }
            }
        } else Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                WorkspaceTab.HOME -> NativeDashboard(
                    snapshot = snapshot,
                    onPaperClick = openReader,
                    onGraphClick = { selectedGraphId = it.id; tab = WorkspaceTab.GRAPH },
                    onAssistantClick = { selectedSessionId = it.id; tab = WorkspaceTab.ASSISTANT },
                    onLibrary = { tab = WorkspaceTab.LIBRARY },
                    onAssistant = { selectedSessionId = null; tab = WorkspaceTab.ASSISTANT },
                    zoteroUserId = settings.zoteroUserId,
                )
                WorkspaceTab.LIBRARY -> key(libraryRevision) {
                    NativeLibrary(project, snapshot, store, libraryBrowsingState, features, zotero, openReader, openZotero, importPdf)
                }
                WorkspaceTab.GRAPH -> NativeGraphWorkspace(
                    snapshot = snapshot,
                    store = store,
                    secrets = features.secrets,
                    selectedGraphId = selectedGraphId,
                    onSelectGraph = { selectedGraphId = it },
                    onOpenPaper = openReader,
                    onError = ::report,
                    onPersistPositions = { id, positions ->
                        scope.launch {
                            try {
                                if (store.graphs.value.any { it.id == id }) store.savePositions(id, positions)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (exception: Exception) {
                                report("Could not save graph layout", exception)
                            }
                        }
                    },
                )
                WorkspaceTab.ASSISTANT -> NativeResearchAssistant(features.globalAgent, snapshot.assistantSessions, selectedSessionId)
                WorkspaceTab.READER -> {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        features.error?.let {
                            Text(it, color = Color(0xFFE5534B))
                            OutlinedButton(onClick = features::retryOpen) { Text("Retry opening PDF") }
                        }
                        if (features.openingPdf) Text("Opening PDF...")
                        if (features.paper == null) NativeEmptyState("Select a paper to open the reader.")
                        else Box(Modifier.weight(1f).fillMaxWidth()) {
                            key(features.paper?.id, features.paper?.pdfPath, features.zoteroTarget?.attachment?.key) {
                                NativePdfWorkspace(features)
                            }
                        }
                    }
                }
            }
            paperDetails?.let { paper ->
                NativeDialog("Paper without a local PDF", onClose = { paperDetails = null }) {
                    NativeHeading(paper.title, paper.authors.joinToString(", "))
                    Text(paper.abstractText ?: "No abstract available.")
                    Text("Open the Library to attach a local PDF, or browse Zotero for its remote attachment.")
                    OutlinedButton(onClick = { paperDetails = null; tab = WorkspaceTab.LIBRARY }) { Text("Open Library") }
                }
            }
        }
        error?.takeIf { initialized }?.let {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f), color = Color(0xFFE5534B))
                NativeToolButton("Dismiss error", NativeIcon.Close) { error = null }
            }
        }
    }
}
