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
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.storage.OpenAlexPaperSearchProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextArea
import org.jetbrains.jewel.ui.component.TextField
import java.util.UUID

@Composable
internal fun NativePaperEditor(
    project: Project,
    features: NativeFeatures,
    initial: Paper? = null,
    allowAttachment: Boolean = true,
    onClose: () -> Unit,
    onSave: suspend (Paper) -> Unit,
) {
    val title = rememberTextFieldState(initial?.title.orEmpty())
    val authors = rememberTextFieldState(initial?.authors?.joinToString(", ").orEmpty())
    val year = rememberTextFieldState(initial?.year?.toString().orEmpty())
    val doi = rememberTextFieldState(initial?.doi.orEmpty())
    val url = rememberTextFieldState(initial?.sourceUrl.orEmpty())
    val tags = rememberTextFieldState(initial?.tags?.joinToString(", ").orEmpty())
    val abstract = rememberTextFieldState(initial?.abstractText.orEmpty())
    val id = remember { initial?.id ?: "manual-${UUID.randomUUID()}" }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attachment by remember { mutableStateOf(initial?.pdfPath) }
    val validYear = year.text.isBlank() || year.text.toString().toIntOrNull()?.let { it in 1..9999 } == true
    NativeDialog(if (initial == null) "Add paper manually" else "Edit paper", onClose = { if (!saving) onClose() }) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NativeMeta("Title *")
            TextField(title, Modifier.fillMaxWidth(), enabled = !saving)
            NativeMeta("Authors (comma-separated)")
            TextField(authors, Modifier.fillMaxWidth(), enabled = !saving)
            NativeMeta("Publication year")
            TextField(year, Modifier.fillMaxWidth(), enabled = !saving)
            if (!validYear) Text("Enter a year between 1 and 9999.", color = Color(0xFFE5534B))
            NativeMeta("DOI")
            TextField(doi, Modifier.fillMaxWidth(), enabled = !saving)
            NativeMeta("Website")
            TextField(url, Modifier.fillMaxWidth(), enabled = !saving)
            NativeMeta("Tags (comma-separated)")
            TextField(tags, Modifier.fillMaxWidth(), enabled = !saving)
            NativeMeta("Abstract")
            TextArea(abstract, Modifier.fillMaxWidth().height(100.dp), enabled = !saving)
            if (allowAttachment) {
                NativeMeta(attachment ?: "No PDF attached")
                OutlinedButton(enabled = !saving, onClick = {
                    FileChooser.chooseFile(FileChooserDescriptorFactory.createSingleFileDescriptor("pdf"), project, null)?.let { file ->
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                attachment = features.importAttachment(file.path)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (exception: Exception) {
                                reportNativeLibraryError("Could not import PDF", exception)
                                error = exception.message ?: "Could not import PDF."
                            } finally {
                                saving = false
                            }
                        }
                    }
                }) { Text("Choose PDF (managed copy)") }
            }
        }
        error?.let { Text(it, color = Color(0xFFE5534B)) }
        NativeActions {
            OutlinedButton(enabled = !saving, onClick = onClose) { Text("Cancel") }
            DefaultButton(enabled = !saving && validYear && title.text.isNotBlank(), onClick = {
                saving = true
                error = null
                scope.launch {
                    try {
                        onSave((initial ?: Paper(id, title.text.toString())).copy(
                            title = title.text.toString().trim(),
                            authors = if (initial != null && authors.text.toString() == initial.authors.joinToString(", ")) initial.authors
                                else authors.text.toString().split(',').map(String::trim).filter(String::isNotBlank),
                            year = year.text.toString().toIntOrNull(),
                            doi = doi.text.toString().trim().ifEmpty { null },
                            sourceUrl = url.text.toString().trim().ifEmpty { null },
                            tags = if (initial != null && tags.text.toString() == initial.tags.joinToString(", ")) initial.tags
                                else tags.text.toString().split(',').map(String::trim).filter(String::isNotBlank),
                            abstractText = abstract.text.toString().trim().ifEmpty { null },
                            pdfPath = attachment,
                        ))
                        onClose()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (exception: Exception) {
                        reportNativeLibraryError("Could not save paper", exception)
                        error = exception.message ?: "Could not save paper. Retry without closing this dialog."
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) "Saving..." else "Save") }
        }
    }
}

@Composable
internal fun NativeLibrarySearch(
    features: NativeFeatures,
    savedIds: Set<String>,
    onClose: () -> Unit,
    onSave: suspend (Paper) -> Unit,
) {
    val query = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val client = remember { HttpClient(CIO) { expectSuccess = true } }
    DisposableEffect(client) { onDispose { client.close() } }
    var results by remember { mutableStateOf(emptyList<Paper>()) }
    var page by remember { mutableIntStateOf(0) }
    var searchedQuery by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var savingId by remember { mutableStateOf<String?>(null) }
    var savedHere by remember { mutableStateOf(emptySet<String>()) }
    var error by remember { mutableStateOf<String?>(null) }
    fun search(requestedPage: Int, text: String) {
        busy = true
        error = null
        scope.launch {
            try {
                val found = OpenAlexPaperSearchProvider(client, features.secrets.read(SecretKey.OPENALEX))
                    .search(text, requestedPage)
                results = found
                searchedQuery = text
                page = requestedPage
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                reportNativeLibraryError("Could not search OpenAlex", exception)
                error = exception.message ?: "Could not search OpenAlex."
            } finally {
                busy = false
            }
        }
    }
    NativeDialog("Find papers on OpenAlex", onClose = { if (savingId == null) onClose() }, maxDialogWidth = 680.dp) {
        TextField(query, Modifier.fillMaxWidth(), placeholder = { Text("Title, author, keywords or DOI") })
        DefaultButton(enabled = !busy && query.text.isNotBlank(), onClick = { search(0, query.text.toString().trim()) }) {
            Text(if (busy) "Searching..." else "Search OpenAlex")
        }
        NativeMeta("Online discovery is optional. Only Save adds a result to your Library.")
        error?.let { Text(it, color = Color(0xFFE5534B)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = Paper::id) { paper ->
                val saved = paper.id in savedIds || paper.id in savedHere
                NativeCard {
                    NativeCardTitle(paper.title)
                    NativeMeta(paper.authors.joinToString(", "), maxLines = 2)
                    NativeMeta(listOfNotNull(paper.year?.toString(), paper.doi).joinToString(" | "))
                    DefaultButton(enabled = !saved && savingId == null, onClick = {
                        savingId = paper.id
                        error = null
                        scope.launch {
                            try {
                                onSave(paper)
                                savedHere = savedHere + paper.id
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (exception: Exception) {
                                reportNativeLibraryError("Could not save search result", exception)
                                error = exception.message ?: "Could not save paper."
                            } finally {
                                savingId = null
                            }
                        }
                    }) { Text(if (saved) "Saved" else if (savingId == paper.id) "Saving..." else "Save to Library") }
                }
            }
            if (!busy && searchedQuery.isNotBlank() && results.isEmpty()) item { Text("No matching papers.") }
        }
        NativeActions {
            OutlinedButton(enabled = !busy && page > 0, onClick = { search(page - 1, searchedQuery) }) { Text("Previous") }
            NativeMeta("Page ${page + 1}")
            OutlinedButton(enabled = !busy && results.size == 10, onClick = { search(page + 1, searchedQuery) }) { Text("Next") }
        }
    }
}

internal fun reportNativeLibraryError(message: String, exception: Exception) {
    com.intellij.openapi.diagnostic.Logger.getInstance("com.paperconnekt.idea.Library").warn(message, exception)
}
