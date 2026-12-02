package com.akram.bensalem.paper.connekt.feature.assistant

import com.akram.bensalem.bistosh.core.designsystem.component.interactivePointer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.akram.bensalem.paper.connekt.feature.assistant.component.ResearchDashboard
import com.akram.bensalem.paper.connekt.feature.assistant.component.Workplace
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.Clock
import com.paperconnekt.app.resources.Res
import org.jetbrains.compose.resources.stringResource
import com.paperconnekt.app.resources.discard_and_exit
import com.paperconnekt.app.resources.discard_unsynchronized_changes
import com.paperconnekt.app.resources.discard_unsynchronized_changes_message
import com.paperconnekt.app.resources.keep_editing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel,
    pdfWorkspace: PdfWorkspaceViewModel? = null,
    onOpenZotero: () -> Unit = {},
    onOpenPaper: (ZoteroPdfTarget) -> Unit = {},
    onExitWorkspace: (() -> Unit)? = null
) {
    val state = viewModel.state
    var confirmExit by remember { mutableStateOf(false) }
    val exitWorkspace = {
        pdfWorkspace?.close()
        viewModel.exitWorkplace()
        confirmExit = false
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(Res.string.discard_unsynchronized_changes)) },
            text = { Text(stringResource(Res.string.discard_unsynchronized_changes_message)) },
            confirmButton = { TextButton(onClick = exitWorkspace, modifier = Modifier.interactivePointer()) { Text(stringResource(Res.string.discard_and_exit)) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }, modifier = Modifier.interactivePointer()) { Text(stringResource(Res.string.keep_editing)) } }
        )
    }
    val paper = state.selectedPaper
    if (state.isWorkplaceActive && paper != null) {
        val activeTarget = pdfWorkspace?.state?.target
        val activeStudy = activeTarget?.let { target ->
            state.history.papers.firstOrNull {
                it.target.attachment.key == target.attachment.key && it.target.groupId == target.groupId
            }
        }
        val usagePaperId = activeStudy?.id ?: activeTarget?.let { target ->
            target.groupId?.let { "group:$it:${target.attachment.key}" } ?: "personal:${target.attachment.key}"
        }
        val today = Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        Box(modifier.fillMaxSize()) {
            Workplace(
                paper = paper, notes = state.notes, chatMessages = state.chatMessages, ideas = state.ideas,
                chatError = state.chatError,
                onAddNote = viewModel::addNote, onDeleteNote = viewModel::deleteNote,
                onSendMessage = viewModel::sendMessage, onAddIdea = viewModel::addIdea,
                onUpdateIdea = viewModel::updateIdea,
                onDeleteIdea = viewModel::deleteIdea,
                ideasLoading = state.ideasLoading,
                ideaError = state.ideaError,
                ideaBoard = viewModel,
                usageRecorder = viewModel::recordUsage,
                pdfWorkspace = pdfWorkspace,
                studyTimeToday = activeStudy?.dailyStudyMillis?.get(today) ?: 0L,
                totalStudyTime = activeStudy?.totalStudyMillis ?: 0L,
                onExit = onExitWorkspace ?: {
                    if (pdfWorkspace?.state?.draft != null || (pdfWorkspace?.state?.pendingWrites ?: 0) > 0) confirmExit = true else exitWorkspace()
                }
            )
        }
        return
    }

    Scaffold(
        modifier = modifier,
    ) { padding ->
        ResearchDashboard(
            state = state,
            onOpenPaper = onOpenPaper,
            onOpenZotero = onOpenZotero,
            onRetry = viewModel::refreshHistory,
            modifier = Modifier.padding(padding).fillMaxSize()
        )
    }
}
