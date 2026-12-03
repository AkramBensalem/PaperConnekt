package com.akram.bensalem.paper.connekt.feature.assistant

import com.akram.bensalem.paper.connekt.core.aiassistant.AgentRequest
import com.akram.bensalem.paper.connekt.core.aiassistant.ResearchAgent
import com.akram.bensalem.paper.connekt.core.aiassistant.ResearchAgentModels
import com.akram.bensalem.paper.connekt.core.settings.ApiKeys
import com.akram.bensalem.paper.connekt.core.settings.ApiKeysStore
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.secrets.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PaperAgentAnnotationTest {
    @Test
    fun generatesWithoutOpeningChatUsingSavedProvider() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val secrets = MemorySecrets().apply { write(SecretKey.MISTRAL, "saved-key") }
            val responder = RecordingAgent()
            val agent = PaperAgentViewModel(
                workspace = PdfWorkspaceViewModel(),
                secretStore = secrets,
                agent = responder,
                agentContext = dispatcher,
                store = InMemoryPaperAgentChatStore(),
                apiKeysStore = MemoryApiKeys(ApiKeys(researchModel = ResearchAgentModels.MISTRAL_MEDIUM_31.id)),
            )
            var result: String? = null

            generate(agent) { result = it }
            assertTrue(agent.annotationAiRunning)
            runCurrent()

            assertEquals("Generated details", result)
            assertEquals(ResearchAgentModels.MISTRAL_MEDIUM_31, agent.selectedModel)
            assertEquals(listOf(SecretKey.MISTRAL), secrets.reads)
            assertEquals(1, responder.requests.size)
            assertTrue(responder.requests.single().message.contains("Selected passage"))
            assertFalse(agent.storageReady)
            assertFalse(agent.annotationAiRunning)
            assertNull(agent.annotationAiError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun missingKeyCanBeAddedAndRetriedWithoutOpeningChat() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val secrets = MemorySecrets()
            val responder = RecordingAgent()
            val agent = PaperAgentViewModel(
                workspace = PdfWorkspaceViewModel(),
                secretStore = secrets,
                agent = responder,
                agentContext = dispatcher,
                store = InMemoryPaperAgentChatStore(),
                apiKeysStore = MemoryApiKeys(ApiKeys()),
            )
            var result: String? = null
            generate(agent) { result = it }
            runCurrent()

            assertNull(result)
            assertTrue(responder.requests.isEmpty())
            assertTrue(agent.annotationAiError.orEmpty().contains("Add your OpenAI API key"))
            assertFalse(agent.annotationAiRunning)

            secrets.write(SecretKey.OPENAI, "saved-key")
            generate(agent) { result = it }
            runCurrent()

            assertEquals("Generated details", result)
            assertEquals(1, responder.requests.size)
            assertTrue(agent.providerKeyAvailable)
            assertNull(agent.annotationAiError)
            assertFalse(agent.annotationAiRunning)

            secrets.delete(SecretKey.OPENAI)
            result = null
            generate(agent) { result = it }
            runCurrent()

            assertNull(result)
            assertEquals(1, responder.requests.size)
            assertFalse(agent.providerKeyAvailable)
            assertTrue(agent.annotationAiError.orEmpty().contains("Add your OpenAI API key"))
            assertFalse(agent.annotationAiRunning)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun unreadableKeyReportsFailureWithoutContactingProvider() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val secrets = MemorySecrets().apply { failRead = true }
            val responder = RecordingAgent()
            val agent = PaperAgentViewModel(
                workspace = PdfWorkspaceViewModel(),
                secretStore = secrets,
                agent = responder,
                agentContext = dispatcher,
                store = InMemoryPaperAgentChatStore(),
                apiKeysStore = MemoryApiKeys(ApiKeys()),
            )
            generate(agent) { error("No result expected when key storage fails") }
            runCurrent()

            assertTrue(responder.requests.isEmpty())
            assertTrue(agent.annotationAiError.orEmpty().contains("Could not check the saved OpenAI key"))
            assertFalse(agent.annotationAiRunning)
            assertFalse(agent.providerKeyAvailable)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun generate(agent: PaperAgentViewModel, onResult: (String) -> Unit) {
        agent.generateAnnotationComment(
            selectedText = "Selected passage",
            existingComment = "Existing note",
            pageIndex = 2,
            includePage = false,
            includePaper = false,
            action = AnnotationAiAction.AddDetails,
            brief = false,
            onResult = onResult,
        )
    }

    private class RecordingAgent : ResearchAgent {
        val requests = mutableListOf<AgentRequest>()
        override suspend fun respond(request: AgentRequest): String {
            requests += request
            return "Generated details"
        }
    }

    private class MemoryApiKeys(initial: ApiKeys) : ApiKeysStore {
        override val apiKeys = MutableStateFlow(initial)
        override suspend fun save(keys: ApiKeys) { apiKeys.value = keys }
    }

    private class MemorySecrets : SecretStore {
        private val values = mutableMapOf<SecretKey, String>()
        val reads = mutableListOf<SecretKey>()
        var failRead = false
        override suspend fun read(key: SecretKey): String? {
            reads += key
            check(!failRead) { "Key storage unavailable" }
            return values[key]
        }
        override suspend fun write(key: SecretKey, value: String) { values[key] = value }
        override suspend fun delete(key: SecretKey) { values.remove(key) }
    }
}
