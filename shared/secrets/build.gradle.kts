plugins {
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.multiplatform)
}

val juryEnv = rootProject.layout.projectDirectory.file(".env")
val juryEnvContent = providers.fileContents(juryEnv).asText.orElse("")
val generateJuryDefaults = tasks.register("generateJuryDefaults") {
    val output = layout.buildDirectory.dir("generated/juryDefaults")
    inputs.property("juryEnv", juryEnvContent)
    outputs.dir(output)
    outputs.cacheIf { false }
    doLast {
        val names = setOf("OPEN_AI", "MISTRAL_AI", "ZOTERO", "ZOTERO_ID", "OPENALEX")
        val values = mutableMapOf<String, String>()
        juryEnvContent.get().lineSequence().forEachIndexed { index, raw ->
            val line = raw.trim().removePrefix("export ").trim()
            if (line.isNotEmpty() && !line.startsWith("#")) {
                val separator = line.indexOf('=')
                require(separator > 0) { "Invalid .env entry on line ${index + 1}" }
                val name = line.substring(0, separator).trim()
                if (name in names) {
                    var value = line.substring(separator + 1).trim()
                    if (value.startsWith("\"") || value.startsWith("'")) {
                        require(value.length >= 2 && value.last() == value.first()) {
                            "Unclosed .env value on line ${index + 1}"
                        }
                        value = value.substring(1, value.length - 1)
                    }
                    require(values.put(name, value) == null) { "Duplicate .env entry: $name" }
                }
            }
        }
        fun kotlinString(name: String): String =
            values[name].orEmpty().map { "${it.code}.toChar()" }.joinToString(", ", "charArrayOf(", ").concatToString()")
        val target = output.get().file("com/paperconnekt/secrets/JuryDefaults.kt").asFile
        target.parentFile.mkdirs()
        target.writeText(
            """
            package com.paperconnekt.secrets

            object JuryDefaults {
                val openAi = ${kotlinString("OPEN_AI")}
                val mistral = ${kotlinString("MISTRAL_AI")}
                val zotero = ${kotlinString("ZOTERO")}
                val zoteroUserId = ${kotlinString("ZOTERO_ID")}
                val openAlex = ${kotlinString("OPENALEX")}
            }
            """.trimIndent(),
        )
    }
}

kotlin {
    jvmToolchain(17)
    androidLibrary {
        namespace = "com.paperconnekt.shared.secrets"
        compileSdk = 37
        minSdk = 26
        androidResources.enable = true
    }
    jvm("desktop")
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateJuryDefaults)
        }
        commonMain.dependencies {
            api(project(":shared:domain"))
            implementation(kotlin("stdlib"))
        }
    }
}
