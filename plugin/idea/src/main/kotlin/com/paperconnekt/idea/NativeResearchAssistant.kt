package com.paperconnekt.idea

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRole
import com.akram.bensalem.paper.connekt.core.aiassistant.ResearchAgentModels
import com.akram.bensalem.paper.connekt.feature.assistant.component.ChatMarkdown
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.paperconnekt.app.GlobalResearchAgentViewModel
import com.paperconnekt.domain.model.AssistantSession
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextArea

@Composable
internal fun NativeResearchAssistant(
    agent: GlobalResearchAgentViewModel,
    sessions: List<AssistantSession>,
    selectedSessionId: String?,
) {
    val input = rememberTextFieldState()
    var history by remember { mutableStateOf(false) }
    var legacySession by remember(selectedSessionId) { mutableStateOf(sessions.firstOrNull { it.id == selectedSessionId }) }
    LaunchedEffect(agent) { agent.load() }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NativeHeading("Research assistant", "Chat across your Library, Zotero collections, saved graphs and Idea Boards.")
        NativeActions {
            NativeToolButton("New conversation", NativeIcon.Add, enabled = !agent.running && agent.storageReady, showLabel = true) {
                agent.newChat()
                history = false
                legacySession = null
            }
            NativeToolButton("Conversations", NativeIcon.History, selected = history, showLabel = true) { history = !history }
            NativeMenu(agent.selectedModel.label, ResearchAgentModels.all.map { model ->
                NativeMenuAction(model.label, NativeIcon.Assistant, enabled = !agent.running, selected = model == agent.selectedModel) {
                    agent.selectModel(model)
                }
            }, icon = NativeIcon.Assistant, showLabel = true)
        }
        agent.storageError?.let {
            Text(it, color = Color(0xFFE5534B))
            OutlinedButton(onClick = agent::refresh) { Text("Retry loading history") }
        }
        if (!agent.providerKeyAvailable) {
            Text(agent.providerKeyMessage)
            OutlinedButton(onClick = agent::recheckProviderKey) { Text("Recheck provider key") }
        }
        if (history) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(agent.conversations, key = { it.id }) { conversation ->
                    NativeCard(onClick = if (agent.running) null else ({
                        agent.selectConversation(conversation.id)
                        legacySession = null
                        history = false
                    })) {
                        NativeCardTitle(conversation.title)
                        NativeMeta("${conversation.messages.size} messages")
                        NativeToolButton("Delete conversation", NativeIcon.Trash, enabled = !agent.running) {
                            if (confirmNative("Delete this conversation?")) agent.deleteConversation(conversation.id)
                        }
                    }
                }
                items(sessions, key = { "session-${it.id}" }) { session ->
                    NativeCard(onClick = { legacySession = session; history = false }) {
                        NativeCardTitle(session.title)
                        NativeMeta("${session.messages.size} saved session messages")
                    }
                }
            }
        } else {
            val savedSession = legacySession
            if (savedSession != null) {
                NativeMeta("Saved session: ${savedSession.title}. Start a new conversation to ask the research agent.")
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(savedSession.messages) { message -> NativeCard { Text(message.content) } }
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (agent.conversation.messages.isEmpty()) item {
                        NativeEmptyState("Ask for a literature overview, compare saved papers, find evidence in converted PDFs, or inspect a research graph.")
                    }
                    items(agent.conversation.messages) { message ->
                        NativeCard {
                            NativeMeta(if (message.role == AgentRole.USER) "You" else "Assistant")
                            ChatMarkdown(message.text, imageTransformer = Coil3ImageTransformerImpl)
                        }
                    }
                    if (agent.running) item {
                        NativeCard {
                            agent.liveSteps.forEach { NativeMeta("${if (it.done) "Done" else "Working"}: ${it.label}", maxLines = 2) }
                            if (agent.streamingText.isNotBlank()) ChatMarkdown(agent.streamingText, imageTransformer = Coil3ImageTransformerImpl)
                            else Text("Thinking...")
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextArea(input, Modifier.weight(1f).height(90.dp), placeholder = { Text("Ask about your research...") })
                    if (agent.running) OutlinedButton(onClick = agent::stop) { Text("Stop") }
                    else DefaultButton(enabled = agent.storageReady && agent.providerKeyAvailable && input.text.isNotBlank(), onClick = {
                        agent.send(input.text.toString())
                        input.setTextAndPlaceCursorAtEnd("")
                    }) { Text("Send") }
                }
            }
        }
    }
}
