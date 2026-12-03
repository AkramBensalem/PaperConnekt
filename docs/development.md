# Development

PaperConnekt is a Kotlin Multiplatform project. Keep reusable product logic
and contracts shared, and keep platform launchers and native integrations at
their platform boundary.

## Repository layout

| Path | Responsibility |
| --- | --- |
| `app/composeApp` | Shared Compose UI and application flow |
| `app/android` | Android launcher, manifest, and Android-native adapters |
| `app/desktop` | JVM desktop launcher, windowing, and desktop adapters |
| `app/web` | Wasm launcher and browser adapters |
| `app/webServer` | Optional Ktor static asset host |
| `shared/domain` | Serializable papers, graphs, library, assistant, and settings models |
| `shared/storage` | Local persistence and optional provider contracts |
| `shared/secrets` | Secure credential storage contract |
| `shared/knowledge` | Paper chunking, indexing, retrieval, and citations |
| `shared/mcp` | MCP server core and research tools |
| `plugin/native-api` | Shared native plugin contract |
| `plugin/native-plugins/common` | Plugin-only shared behavior |
| `plugin/native-plugins/idea` | IntelliJ adapter implementation |
| `plugin/native-plugins/vscode` | VS Code adapter implementation |
| `plugin/idea` | Installable IntelliJ Platform plugin |
| `plugin/vscode` | Installable VS Code extension |

For dependency direction and persistence guarantees, use
[Architecture](architecture.md) as the source of truth.

## Useful commands

Run commands from the repository root:

```bash
# Start a target
./gradlew :app:desktop:run
./gradlew :app:android:installDebug
./gradlew :plugin:idea:runIde

# Build the IntelliJ plugin ZIP
./gradlew :plugin:idea:buildPlugin

# Build the web distribution
./gradlew :app:web:wasmJsBrowserDistribution

# Build the web server distribution
./gradlew :app:webServer:installDist

# Package the VS Code extension
cd plugin/vscode && npm run package
```

On Windows, run the Gradle wrapper as `.\gradlew.bat` from the repository root.
The IntelliJ plugin sandbox is launched with
`.\gradlew.bat :plugin:idea:runIde`; the distributable plugin ZIP is generated
under `plugin\idea\build\distributions` with
`.\gradlew.bat :plugin:idea:buildPlugin`.

The web Docker image combines the Wasm distribution, PDFium runtime assets,
and Ktor host. See [Installation](installation.md) for the user-facing setup.

## IntelliJ native workspace

The native feature surfaces and remaining platform differences are documented
in [Native plugin modules](../plugin/native-plugins/README.md).
The IDEA plugin compiles selected common sources against the IDE's Compose ABI;
do not replace this with a dependency on the precompiled application UI.

When manually checking desktop/plugin interoperability, use a separate workspace
and run only one writer at a time:

1. Add a manual paper with a PDF, acquire an OpenAlex result, edit metadata,
   move papers into nested collections, and restart the IDE.
2. Switch between local and Zotero browsing, change group/collection/search,
   reopen Library, and check that local papers remain unchanged.
3. Open an available Zotero PDF, save an annotation, close/reopen it, and check
   the saved page and zoom. Repeat offline after the PDF has been cached.
4. Open the same workspace in desktop after closing the IDE. Check the saved
   local attachments, collections, browsing preferences, graph filters, and
   review decisions.
5. Check native dashboard charts against existing research-history data, and
   exercise global assistant history and graph review with optional provider
   keys. Provider failures must remain visible and must not apply partial reviews.

These are manual checks, not a claim that the current change has been built or
exercised. Run Gradle validation only when explicitly requested or authorized.

## Remote builds

GitHub Actions builds the project remotely for pull requests and pushes. Read
[DevOps and GitHub Actions](devops.md) for the workflow, downloadable
artifacts, and the planned release/deployment phases.

## Contribution conventions

- Keep changes focused and preserve unrelated working-tree changes.
- Put models and contracts in `shared/`; do not duplicate them in platform
  modules.
- Keep Android, desktop, web, IntelliJ, and VS Code entry points in their own
  modules.
- Preserve local-first behavior. Do not add a mandatory backend, sign-in flow,
  or Supabase dependency.
- Keep provider integrations optional and keep secrets out of ordinary
  preferences and workspace snapshots.
- Update the relevant documentation when architecture or user-facing behavior
  changes.
- Do not commit generated build output, local workspace data, credentials, or
  machine-specific configuration.

## Shared illustrations

Onboarding illustrations use vector XML in
`app/composeApp/src/commonMain/composeResources/drawable`, with the original
SVG artwork retained in `branding/illustrations`. Keep the resource names
unchanged when updating the exports. Do not load SVGs with `painterResource`
in shared UI: the Android Compose resource loader does not support SVG and
throws during composition. Use vector XML or supported raster images instead.

## Documentation workflow

The root [README](../README.md) is the short project overview. This directory
contains the deeper guides. When adding documentation:

1. Choose a focused topic and place it under `docs/`.
2. Add it to the [documentation hub](README.md).
3. Link it from the root README when it is useful to most contributors.
4. Prefer tables, short sections, and copy-pasteable commands.

## Working with local data

Desktop and Android writes are versioned and local. A malformed snapshot is
preserved for recovery rather than silently replaced. Do not edit
`workspace.json` while the application is running. When testing integrations,
use a separate data directory so production-like local data is not changed.

The IntelliJ and VS Code integrations can read the same workspace as the
desktop app. Avoid simultaneous writes from multiple applications; refresh
after an external change before editing.
