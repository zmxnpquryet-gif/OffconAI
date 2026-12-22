<p align="center">
  <img src="docs/assets/offcon-banner.svg" alt="OffconAI - Local intelligence, without the leash" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/releases/latest"><img src="https://img.shields.io/github/v/release/zmxnpquryet-gif/OffconAI?label=latest%20release&color=687CFF" alt="最新版本" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml"><img src="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/stargazers"><img src="https://img.shields.io/github/stars/zmxnpquryet-gif/OffconAI?style=flat&color=687CFF" alt="GitHub stars" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/forks"><img src="https://img.shields.io/github/forks/zmxnpquryet-gif/OffconAI?style=flat&color=94A3B8" alt="GitHub forks" /></a>
  <img src="https://img.shields.io/badge/Android-24%2B-0F172A" alt="Android 24+" />
  <img src="https://img.shields.io/badge/llama.cpp-GGUF-687CFF" alt="llama.cpp" />
  <img src="https://img.shields.io/badge/LiteRT-LM-94A3B8" alt="LiteRT-LM" />
  <img src="https://img.shields.io/badge/telemetry-0-10B981" alt="零遥测" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-687CFF" alt="Apache-2.0" /></a>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="在 Patreon 上支持" /></a>
</p>

<h1 align="center">OffconAI — 始终陪伴你的 AI。</h1>

<p align="center">
  <strong>面向 Android 和桌面的离线 LLM 应用。</strong><br/>
  使用 llama.cpp 与 LiteRT-LM 运行 GGUF 语言、视觉和原生语音模型，加入设备端文档 RAG、MCP 工具以及 Ollama/OpenAI 兼容 API。无需账户、无遥测、无云端往返。
</p>

<p align="center">
  <a href="#install"><b>下载</b></a> ·
  <a href="#feature-tour">界面</a> ·
  <a href="#models">模型</a> ·
  <a href="https://zmxnpquryet-gif.github.io/OffconAI/"><b>网站</b></a> ·
  <a href="README.md">English</a> ·
  <a href="README.ko.md">한국어</a>
</p>

<p align="center">
  <img src="docs/screenshots/ui-home.png" alt="OffconAI 首页" width="31%" />
  <img src="docs/screenshots/ui-chat.png" alt="OffconAI 对话" width="31%" />
  <img src="docs/screenshots/ui-models.png" alt="OffconAI 模型管理" width="31%" />
</p>

## 为什么选择 OffconAI？

- **默认离线。** 模型、提示词、对话、RAG 索引和语音都留在设备上，只有你主动选择时才联网。
- **带上你自己的模型。** 支持 llama.cpp GGUF 与 LiteRT-LM 包，包括视觉投影器和原生 Omni 音频。
- **云 AI 的私密替代。** 无账户、无分析、无托管模型。
- **不止是聊天框。** OCR 文档 RAG、逐次批准的 MCP 工具、本地 STT/TTS，以及端口 11434 的 Ollama/OpenAI 兼容 API。

## 从架构开始，就留在本地

OffconAI 让提示词、对话、模型文件和生成过程都留在设备上。自动检查更新**默认关闭（可选开启）**；只有当你主动下载模型、连接 MCP 服务器、开启更新检查或开放可选的本地 API 时，才会使用网络。

| 边界 | OffconAI 的实现 |
| --- | --- |
| **文本推理** | llama.cpp GGUF (`v1.0.0`) 与 LiteRT-LM (`0.17.0`)，并提供明确的 CPU 回退 |
| **原生语音** | LFM3 Omni 通过 llama.cpp/libmtmd 运行：16 kHz PCM 输入，文本与 24 kHz PCM 输出 |
| **流水线语音** | 文本和视觉模型可使用设备端 Whisper STT → LLM → TTS |
| **对话存储** | 使用 Android Keystore 的 AES-256-GCM 加密 |
| **本地 API** | 端口 11434 上的 Ollama 与 OpenAI 兼容服务器 |
| **工具调用** | 支持结构化解析与逐次调用审批的 MCP 客户端 |
| **文档 RAG** | 支持 PDF、DOCX、XLSX、PPTX 与文本的设备端加密 RAG（移动端轻量 FNV-1a 哈希嵌入 `HashedTextEmbedder` + 关键词混合重排，支持扫描 PDF OCR） |
| **桌面端** | 集成托管 llama.cpp 运行时的桌面工作区 |

<a id="feature-tour"></a>
## 为长时间对话打造的从容界面

| 首页 | 对话 | 原生语音 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/ui-home.png" width="100%" /> | <img src="docs/screenshots/ui-chat.png" width="100%" /> | <img src="docs/screenshots/ui-voice.png" width="100%" /> |

- **一个输入区，清晰的操作。** 无需离开对话即可附加图片、听写、进入语音模式或发送消息。
- **推理强度。** Android 版和桌面版都会在重新打开应用时保留你选择的推理强度。
- **Android 版 Excel 导入。** 导入 XLSX 文件时，空单元格后面的值仍保留在原列。连续空列较多时，用单元格地址标明位置。重新导入已有文件即可更新搜索索引。
- **Android 草稿。** 每个对话中尚未发送的文字和图片仅保存在内存中。点按“新建对话”即可继续编辑尚未发送的第一条消息。即使在建立索引时切换对话，文档也只会在发起导入的对话中自动选中。
- **全主题同步的色彩。** 更改强调色后，Logo、消息气泡、焦点环、控件和状态显示会一起更新。
- **适合流式生成的渲染。** Markdown、代码高亮、表格、链接和易读的数学公式可逐步呈现，同时不执行原始 HTML。
- **真实的运行时数据。** TPS、提示词处理速度、上下文用量、模型格式与加速状态均来自当前后端。
- **自适应布局。** 内容栏在手机、平板、折叠屏和 Windows Subsystem for Android 上保持合适的阅读宽度。

<a id="models"></a>
## 没有死胡同的模型目录

| 系列 | 尺寸 | 优势 |
| --- | --- | --- |
| **LFM3 Omni** | 2B | 原生音频与图像输入，支持文本和语音输出 |
| **LFM3 / LFM3-VL** | 1.7B · 2B | 紧凑的多语言文本与视觉能力 |
| **Qwen 3.5** | 0.8B · 2B · 4B | 推理、视觉、工具调用与韩语支持 |
| **Gemma 4 E2B / E4B** | 适合设备运行 | 面向大内存设备的官方 QAT GGUF 构建 |

你也可以通过直链、HTTPS 镜像、Hugging Face 仓库或本地文件添加任何兼容模型。主权重、投影器、草稿模型和提示词模板分别配置。Hugging Face 凭据不会转发给第三方镜像。准确文件、大小和许可证见[模型目录](docs/MODEL_CATALOG.md)。

## 无需中转的原生语音

LFM3 Omni 2B 已接入应用的原生音频路径：

- 16 kHz 单声道 PCM 由多模态投影器编码。
- 音频由语言模型直接评估。
- 原生音频辅助模块输出同步文本与 24 kHz PCM 语音。
- 语音界面会将这条路径与独立的 Whisper STT 流水线明确区分。

当前原生模式会先点按开始录音，再次点按提交一个缓冲轮次。连续双向输入和真实 ARM 设备延迟仍属于待验证目标；应用会明确标注这一限制，不会将其呈现为已完成的功能。

## 建立在可检查的运行时之上

| Android | 桌面端 |
| --- | --- |
| llama.cpp (`v1.0.0`)、LiteRT-LM (`0.17.0`)、libmtmd | Compose Multiplatform 桌面端 (`:desktop` + `:shared-ui` + `:shared-core`) |
| GGUF 与 LiteRT 模型格式 | 托管 `llama-server`（Vulkan / CUDA / 通用 CPU 回退，视觉 `mmproj`） |
| CPU 回退与能力检测 | 实时文件夹监控 RAG（FTS5 + 神经嵌入）与本地 `stdio` MCP 内联 Diff 审批 |
| 带明确状态码的 JNI 桥接 | 5 分钟硬件向导、AES-256-GCM 加密 SQLite、可选 QR 局域网 P2P |

桌面端文件夹搜索会优先从整个索引中选取与搜索词匹配的段落，最多比较 500 个段落。如果搜索词出现在段落后部，摘录会调整起始位置以显示该词。

<p align="center">
  <img src="docs/screenshots/desktop-chat.png" alt="OffconAI CMP 桌面端" width="49%" />
  <img src="docs/screenshots/desktop-inspector.png" alt="OffconAI 桌面端检查器与内联 Diff" width="49%" />
</p>

架构详情：[Android 与平台架构](docs/ARCHITECTURE.md) · [桌面后端](docs/desktop.md)。

## 隐私控制

- 对话与凭据使用 Android Keystore 支持的 AES-256-GCM 加密。
- 桌面应用需要可用且已解锁的 Windows 凭据管理器、macOS 钥匙串或兼容的 Linux 密钥环。升级时会先将旧密钥移入系统凭据存储，验证成功后再删除 `desktop.key`。请单独备份密钥环，单靠设置目录无法恢复加密数据。旧备份中可能仍有原始密钥。
- HTTP API 服务仅绑定回环地址，默认要求使用自动生成的 bearer 令牌。
- 不包含遥测或分析功能。自动检查更新默认关闭（需在设置中手动开启），应用启动时零后台网络请求。
- 工具调用会等待审批，其输出被视为不可信的外部数据。
- OOM Guard 会在加载模型前估算权重、KV 缓存和计算缓冲区。

<a id="install"></a>
## 开始使用

### 安装

下载[最新版本](https://github.com/zmxnpquryet-gif/OffconAI/releases/latest)，允许浏览器或文件管理器安装，然后在模型管理中选择一个模型。

### 构建

~~~bash
git clone --recurse-submodules https://github.com/zmxnpquryet-gif/OffconAI.git
cd OffconAI
./gradlew assembleDebug
./gradlew testDebugUnitTest
~~~

环境要求：JDK 17/21、Android SDK 36、NDK 27，以及 arm64-v8a 或 x86_64 设备。原生 llama.cpp 子模块固定在上游 v1.0.0 (`b1b770d`)。

### 离线安装包

~~~bash
./tools/package_offline.sh
~~~

该命令生成 `dist/OffconAI-<版本>-offline-<主机>.zip`，包含按 ABI 拆分的 Android 发布 APK、当前主机的桌面发行版、许可证、校验和与安装说明。Sea Glass 0.1.0（Apache-2.0）已内置于 `:shared-ui`，不会解析外部 Sea Glass 制品，也不需要 Play Services 或运行时设计资源下载。

### 本地 API

~~~bash
curl http://<phone-ip>:11434/v1/models \
  -H "Authorization: Bearer <local-api-key>"
~~~

服务器提供 Ollama `/api/*` 与 OpenAI 兼容的 `/v1/*` 端点。HTTP 仅限本机 (127.0.0.1) 使用。远程访问请使用经过身份验证的加密隧道。 迁移原有局域网绑定时，Android 会更换 API 密钥。请同步更新客户端。

## 项目结构

~~~text
shared-core/  共享 Kotlin/JVM 模型、提示词与工具调用编解码、AES-256-GCM SQLite、API 服务器核心
shared-ui/    Compose Multiplatform GlassTheme + 内置 Sea Glass 0.1.0、MarkdownText、语法/Diff 高亮与本地字体
app/          Android 界面、llama.cpp/LiteRT 运行时、语音、OCR、Keystore 存储与 QR 局域网 P2P 客户端
desktop/      Compose Multiplatform 桌面工作区、托管 llama-server、文件夹 RAG、stdio MCP 与 QR 局域网 P2P
docs/         架构、模型目录、界面方向与 GitHub Pages
~~~

## 为 OffconAI 加星

如果 OffconAI 帮你省下订阅费或守住了私人对话，请[给仓库点个星](https://github.com/zmxnpquryet-gif/OffconAI/stargazers)。星标能帮助更多人发现本地 AI。

## 支持 OffconAI

OffconAI 免费且采用 Apache-2.0 许可。如果它帮你省下了订阅费，并希望支持本地优先的持续开发，可以在 [Patreon](https://www.patreon.com/zmxnpquryet) 上支持本项目。

<p>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="在 Patreon 上支持 OffconAI" /></a>
</p>

## 参与贡献

更改架构或界面模式前，请阅读 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [docs/UIUX.md](docs/UIUX.md)。变更应保持离线行为，说明已执行的验证，并避免运行时无法证明的能力声明。

## 许可证

Apache License 2.0。模型文件需单独下载，并遵循各自的许可证。

内置于 `:shared-ui` 的 Sea Glass 材质与组件源码来自 [mttmcknn/sea-glass](https://github.com/mttmcknn/sea-glass) 0.1.0（Apache-2.0）；详见 [`third_party/sea-glass`](third_party/sea-glass/README.md)。
