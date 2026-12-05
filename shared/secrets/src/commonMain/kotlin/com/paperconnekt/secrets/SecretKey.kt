package com.paperconnekt.secrets

enum class SecretKey {
    OPENAI,
    MISTRAL,
    ZOTERO,
    OPENALEX,
    /** Records that the optional jury defaults have already been installed on this device. */
    JURY_DEFAULTS_INITIALIZED,
    /** Bearer token MCP clients present to the local PaperConnekt MCP server; generated on this device. */
    MCP_TOKEN,
}
