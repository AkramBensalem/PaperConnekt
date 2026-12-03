package com.paperconnekt.idea

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.akram.bensalem.paper.connekt.feature.assistant.ZoteroPdfTarget
import com.akram.bensalem.paper.connekt.models.ZoteroConfig
import com.akram.bensalem.paper.connekt.shared.dto.request.zotero.ZoteroImportDocumentRequest
import com.akram.bensalem.paper.connekt.shared.zotero.KtorZoteroClient
import com.akram.bensalem.paper.connekt.shared.zotero.model.zotero.ZoteroCollection
import com.akram.bensalem.paper.connekt.shared.zotero.model.zotero.ZoteroGroup
import com.akram.bensalem.paper.connekt.shared.zotero.model.zotero.ZoteroItem
import com.paperconnekt.domain.model.Paper
import com.paperconnekt.domain.model.ZoteroLibraryCache
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.secrets.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import com.paperconnekt.storage.requirePdfHeader
import java.io.File
import java.security.MessageDigest

internal class NativeZoteroLibrary(
    private val store: NativeContestStore,
    private val secrets: SecretStore,
) {
    val client = KtorZoteroClient()
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    var groups by mutableStateOf(emptyList<ZoteroGroup>())
        private set
    var collections by mutableStateOf(emptyList<ZoteroCollection>())
        private set
    var items by mutableStateOf(emptyList<ZoteroItem>())
        private set
    var attachments by mutableStateOf(emptyList<ZoteroItem>())
        private set
    var groupId by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var lastSyncedAt by mutableStateOf<Long?>(null)
        private set

    private fun accountKey(group: String?) =
        "${store.settings.value.zoteroUserId}:${store.settings.value.zoteroLibraryId}:${group ?: "personal"}"

    suspend fun restore() = mutex.withLock {
        val settings = store.settings.value
        groupId = settings.libraryUiState.selectedZoteroGroupId
            ?: settings.zoteroLibraryId.takeIf { it.isNotBlank() && it != settings.zoteroUserId }
        restoreCache(groupId)
    }

    private fun restoreCache(group: String?) {
        items = emptyList()
        attachments = emptyList()
        collections = emptyList()
        groups = emptyList()
        error = null
        lastSyncedAt = null
        val cache = store.settings.value.zoteroLibraryCache
        if (cache.accountKey != accountKey(group)) return
        try {
            groups = cache.groupsJson.takeIf(String::isNotBlank)?.let { json.decodeFromString<List<ZoteroGroup>>(it) }.orEmpty()
            collections = cache.collectionsJson.takeIf(String::isNotBlank)?.let { json.decodeFromString<List<ZoteroCollection>>(it) }.orEmpty()
            items = cache.itemsJson.takeIf(String::isNotBlank)?.let { json.decodeFromString<List<ZoteroItem>>(it) }.orEmpty()
            attachments = cache.attachmentsJson.takeIf(String::isNotBlank)?.let { json.decodeFromString<List<ZoteroItem>>(it) }.orEmpty()
            lastSyncedAt = cache.lastSyncedAtEpochMillis
            error = cache.error
        } catch (exception: Exception) {
            report("Could not read the saved Zotero library. Refresh to retry.", exception)
        }
    }

    suspend fun config(): ZoteroConfig {
        require(store.settings.value.zoteroEnabled) { "Enable Zotero in Provider settings first." }
        val key = secrets.read(SecretKey.ZOTERO).orEmpty()
        val userId = store.settings.value.zoteroUserId.trim()
        require(key.isNotBlank() && userId.isNotBlank()) { "Connect Zotero in Provider settings first." }
        return ZoteroConfig(apiKey = key, userId = userId, groupId = groupId)
    }

    suspend fun selectGroup(group: String?) {
        mutex.withLock {
            store.updateSettings {
                it.copy(libraryUiState = it.libraryUiState.copy(
                    selectedZoteroGroupId = group,
                    selectedZoteroCollectionKey = null,
                    selectedZoteroPaperKey = null,
                    expandedZoteroCollectionIds = emptyList(),
                ))
            }
            groupId = group
            restoreCache(group)
        }
        refresh()
    }

    suspend fun refresh() = mutex.withLock {
        loading = true
        error = null
        try {
            val config = config()
            val loadedGroups = client.listGroups(config.copy(groupId = null))
            val loadedItems = client.listLibraryItems(config).filter { it.data.itemType != "attachment" }
            val loadedAttachments = client.listAttachments(config).filter {
                it.data.parentItem != null &&
                    (it.data.contentType.equals("application/pdf", true) || it.data.filename?.endsWith(".pdf", true) == true)
            }
            val loadedCollections = client.listCollections(config)
            val syncedAt = System.currentTimeMillis()
            store.updateSettings {
                it.copy(zoteroLibraryCache = ZoteroLibraryCache(
                    accountKey = accountKey(groupId),
                    groupsJson = json.encodeToString(loadedGroups),
                    collectionsJson = json.encodeToString(loadedCollections),
                    itemsJson = json.encodeToString(loadedItems),
                    attachmentsJson = json.encodeToString(loadedAttachments),
                    syncState = "SYNCED",
                    lastSyncedAtEpochMillis = syncedAt,
                ))
            }
            groups = loadedGroups
            items = loadedItems
            attachments = loadedAttachments
            collections = loadedCollections
            lastSyncedAt = syncedAt
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            report("Could not refresh Zotero", exception)
        } finally {
            loading = false
        }
    }

    fun attachment(item: ZoteroItem): ZoteroItem? =
        attachments.firstOrNull { it.data.parentItem == item.key }

    fun target(item: ZoteroItem): ZoteroPdfTarget =
        ZoteroPdfTarget(item, requireNotNull(attachment(item)) { "This Zotero item has no PDF attachment." }, groupId)

    fun paper(item: ZoteroItem): Paper = item.toNativePaper(groupId)

    suspend fun uploadPdf(item: ZoteroItem, source: String) {
        val (file, bytes) = withContext(Dispatchers.IO) {
            val file = File(source)
            require(file.isFile && file.canRead()) { "The selected file cannot be read." }
            file.inputStream().use { requirePdfHeader(it.readNBytes(5)) }
            file to file.readBytes()
        }
        val config = config()
        val key = client.importDocuments(config, listOf(ZoteroImportDocumentRequest(
            filename = file.name, title = file.name, parentItem = item.key,
        )))
        val md5 = withContext(Dispatchers.Default) {
            MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
        }
        val authorization = client.uploadFileAuthorization(config, key, file.name, bytes.size, file.lastModified(), md5)
        if (authorization["exists"]?.jsonPrimitive?.intOrNull != 1) {
            fun field(name: String): String = authorization[name]?.jsonPrimitive?.content
                ?: error("Zotero upload authorization did not return $name.")
            val uploadUrl = field("url")
            val contentType = field("contentType")
            client.postFileS3(uploadUrl, contentType, field("prefix").encodeToByteArray() + bytes + field("suffix").encodeToByteArray())
            client.registerUploadedFile(config, key, uploadUrl, contentType, field("uploadKey"))
        }
    }

    private fun report(message: String, exception: Exception) {
        error = "$message: ${exception.message.orEmpty()}"
        com.intellij.openapi.diagnostic.Logger.getInstance(NativeZoteroLibrary::class.java).warn(message, exception)
    }
}

internal fun ZoteroItem.toNativePaper(groupId: String?): Paper = Paper(
    id = "zotero:${groupId ?: "personal"}:$key",
    title = data.title ?: data.filename ?: "Untitled Zotero item",
    authors = data.creators.mapNotNull {
        it.name ?: listOfNotNull(it.firstName, it.lastName).joinToString(" ").takeIf(String::isNotBlank)
    },
    year = data.date?.let { Regex("""\b\d{4}\b""").find(it)?.value?.toIntOrNull() },
    doi = data.doi,
    abstractText = data.abstractNote,
    source = "Zotero",
    sourceUrl = data.url,
    tags = data.tags.map { it.tag },
)
