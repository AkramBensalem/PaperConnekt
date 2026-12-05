package com.paperconnekt.app

import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.secrets.SecretStore
import com.paperconnekt.storage.InMemoryResearchStore
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JuryProviderDefaultsTest {
    private val defaults = JuryProviderValues("open", "mistral", "zotero", "123", "alex")

    @Test
    fun installsDefaultsWithoutReplacingUserCredentials() = runTest {
        val store = InMemoryResearchStore()
        val secrets = MemorySecrets()
        secrets.write(SecretKey.OPENAI, "personal")

        installJuryProviderDefaults(store, secrets, defaults)

        assertEquals("personal", secrets.read(SecretKey.OPENAI))
        assertEquals("mistral", secrets.read(SecretKey.MISTRAL))
        assertEquals("alex", secrets.read(SecretKey.OPENALEX))
        assertEquals("zotero", secrets.read(SecretKey.ZOTERO))
        assertEquals("123", store.settings.value.zoteroUserId)
        assertNull(secrets.read(SecretKey.MCP_TOKEN))
    }

    @Test
    fun clearingAKeyRemainsAnOptOut() = runTest {
        val store = InMemoryResearchStore()
        val secrets = MemorySecrets()
        installJuryProviderDefaults(store, secrets, defaults)
        secrets.delete(SecretKey.MISTRAL)
        installJuryProviderDefaults(store, secrets, defaults)
        assertNull(secrets.read(SecretKey.MISTRAL))
    }

    @Test
    fun doesNotMixZoteroAccounts() = runTest {
        val store = InMemoryResearchStore()
        val secrets = MemorySecrets()
        store.updateSettings { it.copy(zoteroUserId = "456") }
        installJuryProviderDefaults(store, secrets, defaults)
        assertNull(secrets.read(SecretKey.ZOTERO))
        assertEquals("456", store.settings.value.zoteroUserId)

        val otherStore = InMemoryResearchStore()
        val otherSecrets = MemorySecrets()
        otherSecrets.write(SecretKey.ZOTERO, "personal")
        installJuryProviderDefaults(otherStore, otherSecrets, defaults)
        assertEquals("", otherStore.settings.value.zoteroUserId)
        assertEquals("personal", otherSecrets.read(SecretKey.ZOTERO))
    }

    @Test
    fun emptyBuildDoesNotMarkDefaultsInstalled() = runTest {
        val secrets = MemorySecrets()
        installJuryProviderDefaults(InMemoryResearchStore(), secrets, JuryProviderValues("", "", "", "", ""))
        assertNull(secrets.read(SecretKey.JURY_DEFAULTS_INITIALIZED))
    }

    private class MemorySecrets : SecretStore {
        private val values = mutableMapOf<SecretKey, String>()
        override suspend fun read(key: SecretKey): String? = values[key]
        override suspend fun write(key: SecretKey, value: String) { values[key] = value }
        override suspend fun delete(key: SecretKey) { values.remove(key) }
    }
}
