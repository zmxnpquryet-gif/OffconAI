<p align="center">
  <img src="docs/assets/offcon-banner.svg" alt="OffconAI - Local intelligence, without the leash" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/releases/latest"><img src="https://img.shields.io/github/v/release/zmxnpquryet-gif/OffconAI?label=latest%20release&color=687CFF" alt="최신 릴리스" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml"><img src="https://github.com/zmxnpquryet-gif/OffconAI/actions/workflows/android.yml/badge.svg" alt="Android CI" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/stargazers"><img src="https://img.shields.io/github/stars/zmxnpquryet-gif/OffconAI?style=flat&color=687CFF" alt="GitHub stars" /></a>
  <a href="https://github.com/zmxnpquryet-gif/OffconAI/forks"><img src="https://img.shields.io/github/forks/zmxnpquryet-gif/OffconAI?style=flat&color=94A3B8" alt="GitHub forks" /></a>
  <img src="https://img.shields.io/badge/Android-24%2B-0F172A" alt="Android 24+" />
  <img src="https://img.shields.io/badge/llama.cpp-GGUF-687CFF" alt="llama.cpp" />
  <img src="https://img.shields.io/badge/LiteRT-LM-94A3B8" alt="LiteRT-LM" />
  <img src="https://img.shields.io/badge/telemetry-0-10B981" alt="텔레메트리 없음" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-687CFF" alt="Apache-2.0" /></a>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="Patreon으로 후원" /></a>
</p>

<h1 align="center">OffconAI — 곁에 머무는 AI.</h1>

<p align="center">
  <strong>Android와 데스크톱을 위한 오프라인 LLM 앱.</strong><br/>
  llama.cpp와 LiteRT-LM으로 GGUF 언어·비전·네이티브 음성 모델을 실행하고, 온디바이스 문서 RAG와 MCP 도구, Ollama/OpenAI 호환 API까지 직접 보유한 하드웨어에서 사용하세요. 계정도, 텔레메트리도, 클라우드 왕복도 없습니다.
</p>

<p align="center">
  <a href="#install"><b>다운로드</b></a> ·
  <a href="#feature-tour">화면</a> ·
  <a href="#models">모델</a> ·
  <a href="https://zmxnpquryet-gif.github.io/OffconAI/"><b>웹사이트</b></a> ·
  <a href="README.md">English</a> ·
  <a href="README.zh-CN.md">中文</a>
</p>

<p align="center">
  <img src="docs/screenshots/ui-home.png" alt="OffconAI 홈" width="31%" />
  <img src="docs/screenshots/ui-chat.png" alt="OffconAI 대화" width="31%" />
  <img src="docs/screenshots/ui-models.png" alt="OffconAI 모델 관리자" width="31%" />
</p>

## 왜 OffconAI인가?

- **기본이 오프라인.** 모델, 프롬프트, 대화, RAG 인덱스, 음성이 모두 기기에 남습니다. 네트워크는 직접 선택할 때만 사용합니다.
- **내 모델을 그대로.** llama.cpp GGUF와 LiteRT-LM 번들, 비전 프로젝터와 네이티브 Omni 오디오까지 지원합니다.
- **클라우드 AI의 사적 대안.** 계정도, 분석도, 호스팅 모델도 없습니다.
- **채팅 그 이상.** OCR 문서 RAG, 호출별 승인 MCP 도구, 로컬 STT/TTS, 포트 11434의 Ollama/OpenAI 호환 API.

## 구조적으로 로컬

OffconAI는 프롬프트, 대화, 모델 파일과 생성을 기기에 유지합니다. 자동 업데이트 확인은 **기본적으로 비활성화(옵트인)** 되어 있으며, 네트워크는 모델을 직접 다운로드하거나, MCP 서버에 연결하거나, 업데이트 확인을 켜거나, 선택 사항인 로컬 API를 공개할 때만 사용됩니다.

| 영역 | OffconAI의 방식 |
| --- | --- |
| **텍스트 추론** | llama.cpp GGUF (`v1.0.0`) 및 LiteRT-LM (`0.17.0`), 명시적인 CPU 폴백 지원 |
| **네이티브 음성** | LFM3 Omni를 llama.cpp/libmtmd로 실행: 16kHz PCM 입력, 텍스트와 24kHz PCM 출력 |
| **파이프라인 음성** | 텍스트·비전 모델을 위한 기기 내 Whisper STT → LLM → TTS |
| **대화 저장** | Android Keystore 기반 AES-256-GCM 암호화 |
| **로컬 API** | 포트 11434의 Ollama 및 OpenAI 호환 서버 |
| **도구 호출** | 구조화된 파싱과 호출별 승인을 지원하는 MCP 클라이언트 |
| **문서 RAG** | PDF·DOCX·XLSX·PPTX·텍스트용 기기 내 암호화 RAG (모바일 경량 FNV-1a 해시 임베딩 `HashedTextEmbedder` + 키워드 하이브리드 재랭킹, 스캔 PDF OCR 지원) |
| **데스크톱** | 관리형 llama.cpp 런타임을 갖춘 데스크톱 워크스페이스 |

<a id="feature-tour"></a>
## 긴 대화를 위해 다듬은 차분한 인터페이스

| 홈 | 대화 | 네이티브 음성 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/ui-home.png" width="100%" /> | <img src="docs/screenshots/ui-chat.png" width="100%" /> | <img src="docs/screenshots/ui-voice.png" width="100%" /> |

- **하나의 입력창, 분명한 동작.** 대화에서 벗어나지 않고 이미지를 첨부하고, 받아쓰고, 음성 모드로 전환하거나 메시지를 보낼 수 있습니다.
- **추론 강도.** Android와 데스크톱에서 앱을 다시 열어도 선택한 추론 강도가 유지됩니다.
- **Android 엑셀 가져오기.** XLSX 파일에 빈칸이 있어도 뒤의 값이 원래 열에 남습니다. 빈 열이 길게 이어지면 셀 주소로 위치를 표시합니다. 이미 가져온 파일은 다시 가져오면 검색 색인이 갱신됩니다.
- **Android 초안.** 보내기 전 글과 이미지는 대화별로 메모리에만 보관합니다. 첫 메시지를 쓰다가 다른 대화로 이동했다면 새 대화를 눌러 이어 쓸 수 있습니다. 문서 색인 중에 대화를 바꿔도 해당 문서는 가져오기를 시작한 대화에서 선택됩니다.
- **테마 전체에 반영되는 색상.** 강조색을 바꾸면 로고, 말풍선, 포커스 링, 컨트롤과 상태 표시에 함께 적용됩니다.
- **스트리밍에 맞춘 렌더링.** Markdown, 구문 강조 코드, 표, 링크와 읽기 쉬운 수식을 원시 HTML을 실행하지 않고 표시합니다.
- **실제 런타임 정보.** TPS, 프롬프트 처리 속도, 컨텍스트 사용량, 모델 형식과 가속 상태는 현재 백엔드에서 가져옵니다.
- **반응형 레이아웃.** 콘텐츠 폭을 휴대폰, 태블릿, 폴더블과 Windows Subsystem for Android에서도 읽기 좋게 유지합니다.

<a id="models"></a>
## 막다른 길이 없는 모델 카탈로그

| 모델군 | 크기 | 강점 |
| --- | --- | --- |
| **LFM3 Omni** | 2B | 네이티브 오디오와 이미지 입력, 텍스트 및 음성 출력 |
| **LFM3 / LFM3-VL** | 1.7B · 2B | 소형 다국어 텍스트 및 비전 |
| **Qwen 3.5** | 0.8B · 2B · 4B | 추론, 비전, 도구 사용, 한국어 지원 |
| **Gemma 4 E2B / E4B** | 기기 친화적 | 메모리가 넉넉한 기기를 위한 공식 QAT GGUF 빌드 |

호환 모델은 직접 URL, HTTPS 미러, Hugging Face 저장소 또는 로컬 파일로 추가할 수 있습니다. 본체 가중치, 프로젝터, 드래프터와 프롬프트 템플릿은 각각 독립적으로 설정합니다. Hugging Face 자격 증명은 제3자 미러로 전달되지 않습니다. 정확한 파일, 크기와 라이선스는 [모델 카탈로그](docs/MODEL_CATALOG.md)에서 확인하세요.

## 중계 서버 없는 네이티브 음성

LFM3 Omni 2B는 앱의 네이티브 오디오 경로에 연결되어 있습니다.

- 16kHz 모노 PCM을 멀티모달 프로젝터로 인코딩합니다.
- 오디오를 언어 모델이 직접 평가합니다.
- 네이티브 오디오 헬퍼가 동기화된 텍스트와 24kHz PCM 음성을 출력합니다.
- 음성 화면에서 이 경로를 별도의 Whisper STT 파이프라인과 구분해 표시합니다.

현재 네이티브 모드는 한 번 눌러 녹음을 시작하고 다시 눌러 한 턴을 제출하는 방식입니다. 연속 양방향 입력과 실제 ARM 기기의 지연 시간은 아직 검증 대상이며, 앱은 이를 완성된 기능으로 표현하지 않고 한계를 명시합니다.

## 들여다볼 수 있는 런타임 위에서

| Android | 데스크톱 |
| --- | --- |
| llama.cpp (`v1.0.0`), LiteRT-LM (`0.17.0`), libmtmd | Compose Multiplatform 데스크톱 (`:desktop` + `:shared-ui` + `:shared-core`) |
| GGUF 및 LiteRT 모델 형식 | 관리형 `llama-server` (Vulkan / CUDA / 범용 CPU 폴백, 비전 `mmproj`) |
| CPU 폴백과 기능 감지 | 실시간 `WatchService` 폴더 RAG (FTS5 + 신경망 임베딩) 및 `stdio` MCP 인라인 Diff |
| 명시적인 상태 코드를 쓰는 JNI 브리지 | 5분 제로설정 마법사, 암호화 SQLite 대화, 옵트인 QR LAN P2P |

데스크톱 폴더 검색은 전체 색인에서 검색어와 일치하는 부분을 우선해 최대 500개 구간을 비교합니다. 검색어가 구간 뒷부분에 있으면 발췌 위치를 옮겨 해당 단어를 보여 줍니다.

<p align="center">
  <img src="docs/screenshots/desktop-chat.png" alt="OffconAI CMP 데스크톱" width="49%" />
  <img src="docs/screenshots/desktop-inspector.png" alt="OffconAI 데스크톱 인스펙터와 인라인 Diff" width="49%" />
</p>

아키텍처 자세히 보기: [Android 및 플랫폼 아키텍처](docs/ARCHITECTURE.md) · [데스크톱 백엔드](docs/desktop.md).

## 프라이버시 제어

- 대화와 자격 증명은 Android Keystore 기반 AES-256-GCM으로 암호화됩니다.
- 데스크톱 앱을 시작하려면 Windows 자격 증명 관리자, macOS 키체인 또는 호환되는 Linux 키링을 사용할 수 있어야 합니다. 업데이트 시 기존 키를 저장소로 옮겨 확인한 후 `desktop.key`를 삭제합니다. 설정 폴더만으로는 암호화된 데이터를 복원할 수 없으므로 키링도 별도로 백업하세요. 이전 백업에는 원본 키가 남아 있을 수 있습니다.
- HTTP API 서버는 루프백에서만 열리고 기본적으로 자동 생성한 베어러 토큰을 요구합니다.
- 텔레메트리나 분석 도구가 포함되어 있지 않습니다. 자동 업데이트 확인은 기본적으로 꺼져 있으며(설정에서 옵트인) 앱 시작 시 외부 통신을 하지 않습니다.
- 도구 호출은 승인 전까지 멈추며, 출력은 신뢰할 수 없는 외부 데이터로 취급합니다.
- OOM Guard는 모델을 불러오기 전에 가중치, KV 캐시와 연산 버퍼를 추정합니다.

<a id="install"></a>
## 시작하기

### 설치

[최신 릴리스](https://github.com/zmxnpquryet-gif/OffconAI/releases/latest)를 내려받고 브라우저 또는 파일 관리자에서 설치를 허용한 다음, 모델 관리자에서 모델을 선택하세요.

### 빌드

~~~bash
git clone --recurse-submodules https://github.com/zmxnpquryet-gif/OffconAI.git
cd OffconAI
./gradlew assembleDebug
./gradlew testDebugUnitTest
~~~

필요 환경: JDK 17/21, Android SDK 36, NDK 27, arm64-v8a 또는 x86_64 기기. 네이티브 llama.cpp 서브모듈은 업스트림 v1.0.0 (`b1b770d`)에 고정되어 있습니다.

### 오프라인 설치 패키지

~~~bash
./tools/package_offline.sh
~~~

`dist/OffconAI-<버전>-offline-<호스트>.zip`에 ABI별 Android 릴리스 APK, 현재 호스트용 데스크톱 배포본, 라이선스, 체크섬, 설치 안내를 생성합니다. Sea Glass 0.1.0(Apache-2.0)은 `:shared-ui`에 내장되어 있어 외부 Sea Glass 아티팩트를 해석하지 않으며 Play Services나 런타임 디자인 에셋 다운로드도 필요하지 않습니다.

### 로컬 API

~~~bash
curl http://<phone-ip>:11434/v1/models \
  -H "Authorization: Bearer <local-api-key>"
~~~

서버는 Ollama `/api/*`와 OpenAI 호환 `/v1/*` 엔드포인트를 제공합니다. HTTP는 이 기기(127.0.0.1)에서만 사용할 수 있습니다. 원격 접속에는 인증된 암호화 터널을 사용하세요. 기존 LAN 설정을 이전할 때 Android API 키가 교체됩니다. 클라이언트에도 새 키를 등록하세요.

## 프로젝트 구조

~~~text
shared-core/  공용 Kotlin/JVM 모델, 프롬프트·툴콜 코덱, AES-256-GCM SQLite 저장소, API 서버 코어
shared-ui/    Compose Multiplatform GlassTheme + 내장 Sea Glass 0.1.0, MarkdownText, 구문/Diff 하이라이터, 번들 폰트
app/          Android UI, llama.cpp/LiteRT 런타임, 음성, OCR, Keystore 저장소, QR LAN P2P 클라이언트
desktop/      Compose Multiplatform 데스크톱 워크스페이스, 관리형 llama-server, 폴더 RAG, stdio MCP, QR LAN P2P
docs/         아키텍처, 모델 카탈로그, UI 방향, GitHub Pages
~~~

## OffconAI에 별을

OffconAI가 구독료를 아껴주거나 사적인 대화를 지켜준다면 [저장소에 별을 눌러 주세요](https://github.com/zmxnpquryet-gif/OffconAI/stargazers). 별은 더 많은 사람이 로컬 AI를 찾는 데 도움이 됩니다.

## OffconAI 후원하기

OffconAI는 무료이며 Apache-2.0입니다. 구독료를 아껴 주었다면, 혹은 로컬 우선 개발을 계속 응원하고 싶다면 [Patreon](https://www.patreon.com/zmxnpquryet)에서 지원해 주세요.

<p>
  <a href="https://www.patreon.com/zmxnpquryet"><img src="https://img.shields.io/badge/Patreon-Support-F96854?style=flat&logo=patreon&logoColor=white" alt="Patreon으로 OffconAI 후원" /></a>
</p>

## 기여하기

아키텍처나 인터페이스 패턴을 바꾸기 전에 [CONTRIBUTING.md](CONTRIBUTING.md)와 [docs/UIUX.md](docs/UIUX.md)를 읽어 주세요. 변경 사항은 오프라인 동작을 유지하고, 수행한 검증을 밝히고, 런타임이 입증할 수 없는 기능을 주장하지 않아야 합니다.

## 라이선스

Apache License 2.0. 모델 파일은 별도로 다운로드하며 각 모델의 라이선스를 따릅니다.

`:shared-ui`에 내장된 Sea Glass 재질/컴포넌트 소스는 [mttmcknn/sea-glass](https://github.com/mttmcknn/sea-glass) 0.1.0(Apache-2.0)에서 가져왔습니다. [`third_party/sea-glass`](third_party/sea-glass/README.md)를 참고하세요.
