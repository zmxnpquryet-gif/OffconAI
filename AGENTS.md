# OffconAI Engineering Rules (SSOT)

Read `agentswork.md` before starting work and record every completed change (reason, what changed, what was created, verification run). When modifying prior work, note in parentheses why and how it was changed.

## 1. Non-Negotiable Offline-First & Security Invariants
- **Zero unsolicited network traffic**: On app startup or in the background, make **0 external network calls** unless the user explicitly opts in (`autoCheckUpdates` defaults to `false`; API server defaults to OFF and loopback `127.0.0.1`).
- **Markdown safety**: `MarkdownText` must NEVER execute raw HTML and must NEVER auto-fetch remote images.
- **Local assets only**: Never load external CDN fonts, scripts, or web resources. Bundle fonts locally (`Pretendard`, `JetBrains Mono`).
- **Secrets hygiene**: Never log, print, or store tokens/API keys in plaintext; mask all token/key fields in UI with an explicit visibility toggle.
- **Transport security**: Use `network_security_config.xml` with `base-config cleartextTrafficPermitted="false"` and loopback-only cleartext allowlist (`localhost`, `127.0.0.1`, `::1`, `10.0.2.2`).

## 2. Module Boundaries
- `:shared-core` — Pure Kotlin/JVM shared domain models, prompt/reasoning/tool-call codecs, GGUF metadata parser, model downloader/validator, MCP client/protocol, local Ollama/OpenAI API server core, and Room 2.7 database/DAO abstractions. Zero Android UI imports.
- `:shared-ui` — Compose Multiplatform (`android` + `desktop`) design system (`Color.kt`, `GlassTheme`, `GButtons/GControls/GFields/GIcons/GOverlays/GPrimitives/OffconMark`), offline `MarkdownText` + `CodeSyntaxHighlighter`, chat presentation components (`ReasoningCard`, `PerformanceMetricsChip`, `ChatArtifacts`, `ChatScrollPolicy`), and trilingual (`en`/`ko`/`zh`) shared strings. Zero Android-only imports.
- `:app` — Android application (`com.localllm.android`), native JNI `llama.cpp` + LiteRT-LM runtimes, Android Keystore crypto, Foreground API/Download services, Voice/OCR, and mobile screens.
- `:desktop-cmp` (promoted to `:desktop` in Phase 6) — Compose Multiplatform Desktop workspace, managed `llama-server` engine, GPU/hardware detection, first-run wizard, local folder watch RAG, local `stdio` MCP + inline Diff approval, local API server & system tray, and opt-in QR LAN P2P.

## 3. Code Quality & Decomposition
- Keep all newly created or heavily refactored files **<= 400 lines**. Split large protocols or controllers by single responsibility (never recreate monolithic files like `McpToolProtocol.kt` or `controller.rs`).
- Keep changes strictly scoped; do not add unrequested dependencies or speculative abstractions.
- Split commits cleanly by logical unit/concern (fine-grained atomic commits) for maintainability and clear history.
- Never silently downgrade Gradle/AGP/Kotlin/CMP plugins to dodge compatibility errors; diagnose and verify exact matrices.

## 4. Design System Rules (`GlassTheme`)
- Reuse `GlassTheme` tokens and `G*` primitives across Android and Desktop.
- Do not mix stock Material3 widgets or OS-native `ComboBox` controls into `GlassTheme` surfaces.
- Every clickable/selectable component in `:shared-ui` must support desktop `hover` styling via `MutableInteractionSource` and `PointerIcon.Hand` without regressing mobile touch behavior.

## 5. Desktop UI Numeric Spec
- Minimum window size: `1180x760` (resizable).
- 3-pane `DesktopWorkspaceScaffold` (never stretch mobile `ChatScreen`):
  - Left sidebar: `248dp`, collapsible (`Ctrl+B`), conversation rows `36~40dp` with hover rename/delete + delete confirmation dialog, RAG workspace list, model/VRAM status pill, settings button (`Ctrl+,`). Never put engine/port/binary/GPU/MCP/sampling sliders in the left sidebar.
  - Center chat column: centered `widthIn(max = 760.dp)`, `14sp` body using bundled `Pretendard` + `JetBrains Mono`, centered Empty State with `OffconMark` + quick prompts, bounded user bubble, assistant `MarkdownText` + collapsible `ReasoningCard` + code block Copy button + hover action bar + `PerformanceMetricsChip`, auto-growing multiline input (`Enter` send / `Shift+Enter` newline / `Esc` stop).
  - Right inspector: `320~360dp`, collapsed by default; tabs for `Model & Sampling / System Prompt`, `RAG Evidence Chunks`, and `Tools / Artifacts / Diff`.
- Required shortcuts: `Ctrl+N`, `Ctrl+B`, `Ctrl+,`, `Ctrl+K` (Command Palette), `Esc`.
- Native file picker (`Browse`) on all file/folder inputs; real dropdown menus only (no fake toggle chips).

## 6. Mandatory Verification Gates
- Never claim tests or builds pass without executing them.
- Android gate: `./gradlew :app:testDebugUnitTest` (and `:app:assembleDebug` for integration changes).
- Shared/Desktop gate: `./gradlew :shared-core:test :desktop-cmp:test` (or `:desktop:test`) plus headless Skia PNG visual snapshot rendering and layout inspection for desktop UI milestones.
- Trilingual parity: Every user-visible string must exist in English, Korean, and Simplified Chinese (`StringCatalogParityTest` / `StringResourceParityTest`).
