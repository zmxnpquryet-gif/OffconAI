# OffconAI Architecture

OffconAI is an offline-first, local-first AI workspace for Android and Desktop built on four cohesive Gradle modules with a shared Kotlin core and shared Compose Multiplatform design system.

## Module Map

- **`:shared-core`** (Kotlin/JVM):
  - Shared domain models (`GenerationSettings`, `Conversation`, `ChatMessage`, `LlmModel`, `KvCacheQuantization`, `ReasoningEffortTier`, `ToolCallTemplates`).
  - Prompt & tool-call codecs (`PromptFormatter`, `JinjaTemplateEvaluator`, `ReasoningStreamParser`, `Gemma4ToolCodec`, `ToolTextSpans`, and decomposed `McpToolProtocol` across 5 files <= 320 lines each).
  - Pure-JVM `SharedLlmEngine`, resumable SHA-256 `SharedModelDownloader`, `SharedModelFileValidator`, `AesGcmCipher`, `BundledSQLiteDriver`-backed `EncryptedConversationStore`, trilingual `SharedI18n`, and `SharedOllamaApiServer` (`HttpWireWriter`, `OpenAiSseStream`, `VisibleTextStream`, `ApiPayloadMapper`).
- **`:shared-ui`** (Compose Multiplatform — `android` + `desktop`):
  - First-party `GlassTheme` (`Color.kt`, `GlassTheme.kt`, `GButtons`, `GControls`, `GFields`, `GIcons`, `GOverlays`, `GPrimitives`, `OffconMark`) with desktop hover styling and `PointerIcon.Hand`.
  - Default Sea Glass 2.5 theme: the material, palettes, and component wrappers from `dev.mttmcknn:sea-glass:0.1.0` (Apache-2.0) are vendored under `shared-ui/src/{commonMain,androidMain,desktopMain}/kotlin/dev/mttmcknn/seaglass`. The optional Material 3 adapters were removed, so the Android APK and desktop image embed the complete design system with no extra external design dependency.
  - Offline `MarkdownText` (zero raw HTML execution, zero remote image fetching, language badge + one-click Copy), `CodeSyntaxHighlighter` (reusable lexical + unified diff highlighting), `ReasoningCard`, `PerformanceMetricsChip`, `ChatArtifacts`, `ChatScrollPolicy`, and locally bundled `Pretendard` + `JetBrains Mono` fonts.
- **`:app`** (Android — `com.localllm.android`):
  - Native `llama.cpp` (`v1.0.0`) JNI + `LiteRT-LM` (`0.17.0`) runtimes, Android Keystore AES-256-GCM storage, on-device lightweight FNV-1a hash-embedding RAG + ML Kit OCR, Whisper STT / TTS & native Omni voice, opt-in update checks (default OFF), `network_security_config.xml` (default cleartext OFF, loopback allowlist), and `AndroidLanP2pClient`.
- **`:desktop`** (Compose Multiplatform Desktop):
  - 3-pane `DesktopWorkspaceScaffold` (`248dp` collapsible sidebar, centered `760dp` chat column, `344dp` collapsible right inspector), `Ctrl+K` Command Palette, `Ctrl+,` Settings Modal, and 5-minute First-Run Hardware Wizard (auto-scans Ollama / LM Studio / local GGUF folders).
  - Managed `DesktopLlamaServerEngine` (Vulkan / CUDA / universal CPU fallback, epoch gating, vision `mmproj`, SSE multi-chunk tool-call assembly, clean subprocess teardown).
  - Live `WatchService` Folder RAG (`PDF`, `DOCX`, `XLSX`, `PPTX`, `HWPX`, code/markdown) with `llama-server --embedding` neural vectors + SQLite FTS5 hybrid search.
  - Local `stdio` MCP server host (`ProcessBuilder`) with `CodeSyntaxHighlighter` inline Diff approval (`Allow once` / `Allow this chat` / `Reject`).
  - Opt-in local API server (`127.0.0.1:11434`), OS System Tray, and opt-in QR + 6-digit PIN AES-256-GCM LAN P2P bridge (`LanP2pBridge`).

## Verification Commands

```bash
./gradlew :shared-core:test :desktop:desktopTest :app:testDebugUnitTest
./gradlew :desktop:createDistributable
```

## Compatibility Policy

The Android package and application ID remain `com.localllm.android` so existing installations upgrade in place without losing Keystore-encrypted conversations or downloaded models.
