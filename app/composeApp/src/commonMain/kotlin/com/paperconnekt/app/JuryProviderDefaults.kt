package com.paperconnekt.app

import com.paperconnekt.secrets.JuryDefaults
import com.paperconnekt.secrets.SecretKey
import com.paperconnekt.secrets.SecretStore
import com.paperconnekt.storage.LocalResearchStore

internal data class JuryProviderValues(
    val openAi: String,
    val mistral: String,
    val zotero: String,
    val zoteroUserId: String,
    val openAlex: String,
)

/**
 * Installs jury credentials once per credential store, without replacing user-provided values.
 * Clearing a credential afterwards remains an explicit opt-out.
 */
suspend fun installJuryProviderDefaults(store: LocalResearchStore, secrets: SecretStore) {
    installJuryProviderDefaults(store, secrets, JuryProviderValues(
        JuryDefaults.openAi, JuryDefaults.mistral, JuryDefaults.zotero,
        JuryDefaults.zoteroUserId, JuryDefaults.openAlex,
    ))
}

internal suspend fun installJuryProviderDefaults(
    store: LocalResearchStore,
    secrets: SecretStore,
    values: JuryProviderValues,
) {
    val defaults = listOf(
        SecretKey.OPENAI to values.openAi,
        SecretKey.MISTRAL to values.mistral,
        SecretKey.OPENALEX to values.openAlex,
    )
    if (defaults.all { it.second.isBlank() } && values.zotero.isBlank()) return
    if (secrets.read(SecretKey.JURY_DEFAULTS_INITIALIZED) != null) return

    for ((key, value) in defaults) {
        if (value.isNotBlank() && secrets.read(key).isNullOrBlank()) secrets.write(key, value)
    }

    val zoteroKey = secrets.read(SecretKey.ZOTERO)
    val userId = store.settings.value.zoteroUserId
    if (values.zotero.isNotBlank() && values.zoteroUserId.isNotBlank() &&
        (zoteroKey.isNullOrBlank() || zoteroKey == values.zotero) &&
        (userId.isBlank() || userId == values.zoteroUserId)
    ) {
        if (userId.isBlank()) store.updateSettings { it.copy(zoteroUserId = values.zoteroUserId) }
        if (zoteroKey.isNullOrBlank()) secrets.write(SecretKey.ZOTERO, values.zotero)
    }
    secrets.write(SecretKey.JURY_DEFAULTS_INITIALIZED, "1")
}
