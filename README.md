<p align="center">
  <img src="docs/assets/offcon-banner.svg" alt="OffconAI - Local intelligence, without the leash" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/releases/latest"><img src="https://img.shields.io/github/v/release/zmxnpquryet-gif/OffconAI?label=latest%20release&color=687CFF" alt="Latest release" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml"><img src="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/stargazers"><img src="https://img.shields.io/github/stars/zmxnpquryet-gif/OffconAI?style=flat&color=687CFF" alt="GitHub stars" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/forks"><img src="https://img.shields.io/github/forks/zmxnpquryet-gif/OffconAI?style=flat&color=94A3B8" alt="GitHub forks" /></a>
  <img src="https://img.shields.io/badge/Android-24%2B-0F172A" alt="Android 24+" />
  <img src="https://img.shields.io/badge/llama.cpp-GGUF-687CFF" alt="llama.cpp" />
  <img src="https://img.shields.io/badge/LiteRT-LM-94A3B8" alt="LiteRT-LM" />
  <img src="https://img.shields.io/badge/telemetry-0-10B981" alt="Zero telemetry" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-687CFF" alt="Apache-2.0" /></a>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="Support on Patreon" /></a>
</p>

<h1 align="center">OffconAI — AI that stays with you.</h1>

<p align="center">
  <strong>Offline LLM app for Android and desktop.</strong><br/>
  Run GGUF language, vision and native voice models with llama.cpp or LiteRT-LM, add on-device document RAG and MCP tools, and serve an Ollama/OpenAI-compatible API — on hardware you own. No account. No telemetry. No cloud round trips.
</p>

<p align="center">
  <a href="#install"><b>Download</b></a> ·
  <a href="#feature-tour">Screens</a> ·
  <a href="#models">Models</a> ·
  <a href="https://zmxnpquryet-gif.github.io/OffconAI/"><b>Website</b></a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a>
</p>

<p align="center">
  <img src="docs/screenshots/ui-home.png" alt="OffconAI home" width="31%" />
  <img src="docs/screenshots/ui-chat.png" alt="OffconAI chat" width="31%" />
  <img src="docs/screenshots/ui-models.png" alt="OffconAI model manager" width="31%" />
</p>

## Why OffconAI?

- **Offline by default.** Models, prompts, conversations, RAG indexes and voice stay on the device. Network access is a deliberate choice.
- **Bring your own models.** llama.cpp GGUF and LiteRT-LM bundles, including vision projectors and native Omni audio.
- **A private alternative to cloud AI.** No account, no analytics, and no hosted model in the loop.
- **More than a chat box.** On-device RAG with OCR, MCP tools with per-call approval, local STT/TTS, and an Ollama/OpenAI-compatible API on port 11434.

## Local by architecture

OffconAI keeps prompts, conversations, model files, and generation on the device. Automatic update checks are **disabled by default (opt-in)**; network access is used only when you deliberately download a model, connect an MCP server, enable update checks, or expose the optional local API.

| Boundary | What OffconAI does |
| --- | --- |
| **Text inference** | llama.cpp GGUF (`v1.0.0`) and LiteRT-LM (`0.17.0`), with explicit CPU fallback |
| **Native voice** | LFM3 Omni runs through llama.cpp/libmtmd: 16 kHz PCM in, text plus 24 kHz PCM out |
| **Pipeline voice** | Text and vision models can use on-device Whisper STT → LLM → TTS |
| **Conversation storage** | AES-256-GCM encryption with Android Keystore |
| **Local API** | Ollama and OpenAI-compatible server on port 11434 |
| **Tool calls** | MCP client with five tool-call dialects and per-call approval |
| **Documents** | Encrypted on-device RAG for PDF, DOCX, XLSX, PPTX and text using lightweight FNV-1a feature-hashing embeddings (`HashedTextEmbedder`) + keyword hybrid reranking, with OCR for scanned PDFs |
| **Memory control** | F16/Q8_0/Q4_0 KV cache and an optional OOM-guard bypass |
| **Desktop** | Desktop workspace with managed llama.cpp runtime |

<a id="feature-tour"></a>
## A calm interface, built for long sessions

| Home | Conversation | Native voice |
| :---: | :---: | :---: |
| <img src="docs/screenshots/ui-home.png" width="100%" /> | <img src="docs/screenshots/ui-chat.png" width="100%" /> | <img src="docs/screenshots/ui-voice.png" width="100%" /> |

- **One composer, clear actions.** Attach an image, dictate, enter voice mode, or send without leaving the conversation.
- **Reasoning effort.** Android and desktop remember your selected level when you reopen the app.
- **Excel on Android.** When you import an XLSX file, blank cells keep later values in their original columns. A cell address marks a wide gap. Reimport existing files to refresh their search index.
- **Android drafts.** Each chat keeps its unsent text and image in memory. Tap New Chat to return to an unsent first message. If you switch chats during document indexing, the document is selected in the chat where you imported it.
- **Theme-wide color changes.** Accent changes propagate to the logo, bubbles, focus rings, controls, and status states.
- **Streaming-friendly rendering.** Markdown, highlighted code, tables, links, and readable math render without executing raw HTML; trailing listings collapse into copyable artifact cards.
- **Documents stay searchable.** Imported files are chunked, indexed with lightweight on-device FNV-1a hash embeddings (`HashedTextEmbedder`), and encrypted on-device; only the files you enable for a chat are retrieved into its prompt.
- **Live runtime truth.** TPS, prompt speed, context usage, model format, and acceleration state come from the active backend.
- **Responsive layout.** The content column stays readable on phones, tablets, foldables, and Windows Subsystem for Android.

<a id="models"></a>
## Model catalog without dead ends

| Family | Size range | Strengths |
| --- | --- | --- |
| **LFM3 Omni** | 2B | Native audio and image input with text and speech output |
| **LFM3 / LFM3-VL** | 1.7B · 2B | Compact multilingual text and vision |
| **Qwen 3.5** | 0.8B · 2B · 4B | Reasoning, vision, tools, Korean support |
| **Gemma 4 E2B / E4B** | 2B · 4B (QAT) | Official QAT GGUF builds for higher-memory devices |

You can also add any compatible model through a direct URL, HTTPS mirror, Hugging Face repository, or local file. Main weights, projectors, drafters, and prompt templates are configured independently. Hugging Face credentials are never forwarded to third-party mirrors. See the [model catalog](docs/MODEL_CATALOG.md) for exact files, sizes, and licenses.

## Native voice, without a relay

LFM3 Omni 2B is connected to the app native audio path:

- 16 kHz mono PCM is encoded by the multimodal projector.
- Audio is evaluated directly by the language model.
- The native audio helper emits synchronized text and 24 kHz PCM speech.
- The voice screen distinguishes this route from the separate Whisper STT pipeline.

The current native mode records one buffered turn after a tap and submits it on the next tap. Continuous duplex input and real-device ARM latency remain verification targets; the app labels that limitation instead of presenting it as complete.

## Built on runtimes you can inspect

| Android | Desktop |
| --- | --- |
| llama.cpp (`v1.0.0`), LiteRT-LM (`0.17.0`), libmtmd | Compose Multiplatform Desktop (`:desktop` + `:shared-ui` + `:shared-core`) |
| GGUF and LiteRT model formats | Managed `llama-server` (Vulkan / CUDA / universal CPU fallback, vision `mmproj`) |
| CPU fallback and capability detection | Live `WatchService` Folder RAG (FTS5 + neural embeddings) & `stdio` MCP inline Diff |
| JNI bridge with explicit status codes | First-run hardware wizard, encrypted SQLite history, opt-in QR LAN P2P |

Desktop folder search prioritizes full-text matches across the entire index when choosing up to 500 passages. If a search term appears late in a passage, the excerpt shifts to show it.

<p align="center">
  <img src="docs/screenshots/desktop-chat.png" alt="OffconAI Compose Multiplatform Desktop" width="49%" />
  <img src="docs/screenshots/desktop-inspector.png" alt="OffconAI Desktop Inspector and Inline Diff" width="49%" />
</p>

Architecture details: [Android and platform architecture](docs/ARCHITECTURE.md) · [Desktop backends](docs/desktop.md).

## Privacy controls

- Conversations and credentials are encrypted using Android Keystore-backed AES-256-GCM.
- The desktop app needs an unlocked system credential store (Windows Credential Manager, macOS Keychain or a compatible Linux keyring). On upgrade it moves the old key into the vault and verifies it before removing `desktop.key`. Back up your keyring separately. The settings folder alone cannot restore encrypted data, and old backups may still contain the original key.
- The optional HTTP API binds only to loopback. A generated bearer token is required by default.
- No telemetry or analytics are included. Automatic release update checks are disabled by default (opt-in in Settings).
- Tool calls pause for approval and their output is treated as untrusted external data.
- OOM Guard estimates weights, KV cache, and compute buffers before loading a model.

<a id="install"></a>
## Get started

### Install

Download the [latest release](https://github.com/zmxnpquryet-gif/OffconAI/releases/latest), allow installation from the browser or file manager, then choose a model in Model Manager.

### Build

~~~bash
git clone --recurse-submodules https://github.com/zmxnpquryet-gif/OffconAI.git
cd OffconAI
./gradlew assembleDebug
./gradlew testDebugUnitTest
~~~

Requirements: JDK 17/21, Android SDK 36, NDK 27, and an arm64-v8a or x86_64 device. The native llama.cpp submodule is pinned to upstream v1.0.0 (`b1b770d`).

### Offline installer pack

~~~bash
./tools/package_offline.sh
~~~

This writes `dist/OffconAI-<version>-offline-<host>.zip` containing per-ABI Android release APKs, the current host's desktop distribution, licenses, checksums, and install notes. Sea Glass 0.1.0 (Apache-2.0) is embedded in `:shared-ui`; no external Sea Glass artifact is resolved and no Play Services or runtime design-asset download is required.

### Local API

~~~bash
curl http://<phone-ip>:11434/v1/models \
  -H "Authorization: Bearer <local-api-key>"
~~~

The server exposes Ollama /api/* and OpenAI-compatible /v1/* endpoints. HTTP is limited to this device (127.0.0.1). Use an authenticated, encrypted tunnel for remote access. Android rotates the API key when migrating a LAN binding. Update your clients with the new key.

## Project map

~~~text
shared-core/  Shared Kotlin/JVM models, prompt/tool-call codecs, AES-256-GCM SQLite store, API server core
shared-ui/    Compose Multiplatform GlassTheme + embedded Sea Glass 0.1.0, MarkdownText, syntax/diff highlighter, Pretendard + JetBrains Mono
app/          Android UI, llama.cpp/LiteRT runtimes, voice, OCR, Keystore storage, QR LAN P2P client
desktop/      Compose Multiplatform Desktop workspace, managed llama-server, folder RAG, stdio MCP, QR LAN P2P
docs/         Architecture, model catalog, UI direction, GitHub Pages
~~~

## FAQ

### Does OffconAI work offline?
Yes. After models are downloaded, inference, chat, RAG, voice and the local API run on-device. Automatic update checks are off by default (opt-in), so no background requests are made on startup. Network access is only used when you choose to download a model, connect an MCP server, check for updates, or pair a LAN device.

### Can I run my own GGUF models?
Yes. OffconAI runs GGUF models through llama.cpp and LiteRT-LM bundles, including vision projectors and native Omni audio where the model and runtime support them.

### Is OffconAI a private alternative to cloud AI?
It is a local-first alternative for offline work: no account, no telemetry, and no prompts sent to a hosted model. Answer quality depends on the model you run and the memory of your device.

### Does OffconAI collect telemetry?
No analytics or telemetry are built in. Conversations and credentials are stored locally, and the chat database is encrypted with Android Keystore AES-256-GCM.

### Is it free?
The app is Apache-2.0. Models are downloaded separately and keep their own licenses.

## Star OffconAI

If OffconAI saves you a subscription or keeps a private conversation private, [star the repository](https://github.com/zmxnpquryet-gif/OffconAI/stargazers). Stars help more people find a local alternative to cloud AI.

## Support OffconAI

OffconAI is free and Apache-2.0. If it saves you a subscription and you want to fund continued local-first development, you can support the project on [Patreon](https://www.patreon.com/zmxnpquryet).

<p>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="Support OffconAI on Patreon" /></a>
</p>

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/UIUX.md](docs/UIUX.md) before changing architecture or interface patterns. Changes should preserve offline behavior, state the verification performed, and avoid capability claims that the runtime cannot prove.

## License

Apache License 2.0. Model files retain their own licenses and are downloaded separately.

The Sea Glass material and component sources embedded in `:shared-ui` are vendored from [mttmcknn/sea-glass](https://github.com/mttmcknn/sea-glass) 0.1.0 under Apache-2.0; see [`third_party/sea-glass`](third_party/sea-glass/README.md).
