# GoziWords Native (Open-Source Edition)

纯原生 **Kotlin + Jetpack Compose** 打造的高帧率离线优先英语学习应用架构模板（支持 120Hz 流畅渲染、SM-2 间隔重复、真题级交互阅读、听说写译训练、通用 OpenAI 兼容多模态 AI 批改与全局毛玻璃自定义壁纸引擎）。

> **开源精简与合规说明**  
> 本开源版本已移除所有可能涉及第三方版权或个人隐私的内容：
> - **已剔除**：原完整四六级真题与第三方词库数据，已替换为 100% 原创、无版权负担的最小演示样本（`words.json` / `reading.json` / `writing_translation.json`），克隆后即可直接编译并跑通所有页面。
> - **已剔除**：个人向彩蛋小游戏与真实人物相关内容。
> - **保留**：全部核心客户端源码、原创应用图标与字标（`mipmap-*`、`drawable-nodpi/logo_goziwords_*.png`）、Gradle/R8 配置，以及采用 **CC0 1.0 Public Domain** 协议的 Kenney UI 音效（见 `app/src/main/assets/KENNEY_INTERFACE_SOUNDS_CC0_LICENSE.txt`）。

---

## 核心技术亮点

1. **120Hz 低重组 Compose 架构 (`MainActivity.kt` / `Theme.kt`)**
   - **`GoziBottomDock` 零重组可拖拽液态药丸导航**：使用 `Animatable` 与 `Modifier.graphicsLayer` / `offset` 驱动跟手滑动与弹簧归位，结合 `@Stable DockOverrideState` 隔离高频动画状态，避免顶层 Root 整页重组。
   - **全局毛玻璃与自定义壁纸引擎 (`GoziBackdropLayer`)**：支持系统壁纸/预设渐变与相册壁纸选取（含 EXIF 方向自动修正与降采样压缩），可实时调节模糊度与暗化遮罩，提供 12 套精选强调色（含灰色调方案）。
2. **高性能交互阅读引擎 (`ReadingScreen.kt` / `PaperWordIndex.kt`)**
   - **零 Span 爆炸点词查词 (`TappableEnglishText`)**：直接通过 `TextLayoutResult.getOffsetForPosition(offset)` 按点击坐标反查单词并做词形还原（`-s/-es/-ed/-ing/-ies/-ly`），无需创建海量可点击文本节点。
   - **`InlineTextContent` 选词填空**：支持段落内嵌可点选词牌、已用词状态同步、自动跳转下一空及即时对错核验。
   - **词-篇倒排索引 (`PaperWordIndex`)**：构建词汇在阅读材料中的上下文定位索引，支持搜索或背词时直达对应篇章与段落并高亮显示。
3. **SM-2 间隔重复与听力训练 (`Models.kt` / `CardAndListenScreens.kt` / `TtsManager.kt`)**
   - **SM-2 记忆调度 (`Sm2Engine`)**：提供 4 档评分与复习间隔实时预览，状态本地持久化存储于 `SharedPreferences`。
   - **Android 原生 `TextToSpeech`**：封装句子与单词朗读调度。
4. **通用 OpenAI 兼容多模态 AI 写作与翻译批改 (`GroqGrader.kt` / `WriteTransScreen.kt`)**
   - **BYOK (自带 Key) 多服务商支持**：内置 NVIDIA / 智谱 / 硅基流动 / DeepSeek / Groq / OpenRouter 预设与自定义 Base URL，支持 `/models` 动态拉取模型、拍照或相册手写稿多模态识图批改，以及 JSON 结构化评分输出解析（带 `response_format` 不兼容自动降级重试）。
5. **精细震动与音频反馈引擎 (`Haptics.kt`)**
   - 优先调用 Android 11/12+ `VibrationEffect.Composition` 硬件原语，在系统支持 O-Haptics 线性马达时回退到 `View.performHapticFeedback`，配合 `SoundPool` 低延迟播放 CC0 界面音效。

---

## 目录结构

```text
GoziWords_OpenSource/
├── LICENSE                         # MIT 开源协议 + 第三方 CC0 声明
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── .github/workflows/build-apk.yml # GitHub Actions 自动构建 Release APK
└── app/
    ├── build.gradle.kts            # minSdk 24 / targetSdk 35 / R8 minify
    ├── proguard-rules.pro          # Gson 数据模型 keep 规则
    └── src/main/
        ├── AndroidManifest.xml
        ├── assets/
        │   ├── KENNEY_INTERFACE_SOUNDS_CC0_LICENSE.txt
        │   ├── words.json          # 示例词库（可替换为自有数据）
        │   ├── reading.json        # 示例阅读题库（可替换为自有数据）
        │   └── writing_translation.json # 示例写译题库
        ├── java/com/goziwords/nativeapp/
        │   ├── MainActivity.kt
        │   ├── Theme.kt
        │   ├── Models.kt
        │   ├── CardAndListenScreens.kt
        │   ├── ReadingScreen.kt
        │   ├── WriteTransScreen.kt
        │   ├── PaperWordIndex.kt
        │   ├── GroqGrader.kt
        │   ├── Haptics.kt
        │   ├── TtsManager.kt
        │   └── GoziIcons.kt
        └── res/
            ├── drawable-nodpi/logo_goziwords_*.png
            ├── mipmap-*/ic_launcher*
            ├── raw/sfx_*.wav       # Kenney CC0 界面音效
            ├── values/{colors,styles}.xml
            └── xml/file_paths.xml
```

---

## 自定义题库 JSON 格式说明

如需导入你自己的合法授权词库或阅读练习材料，只需按以下结构替换 `app/src/main/assets/` 下的同名文件即可：

### 1. `words.json`
```json
[
  {
    "w": "adapt",
    "p": "/əˈdæpt/",
    "m": "v. 适应；改编，改写",
    "lv": 4,
    "ex": "Students quickly adapt to the interactive reading layout.",
    "cn": "学生们很快就能适应交互式阅读排版。",
    "a": ""
  }
]
```

### 2. `reading.json`
每套试卷包含 `id`、`level`（4 或 6）、`year`、`session`、`set`、`source` 与 `sections`（支持 `cloze`、`matching`、`mcq` 三种题型）：
- `cloze`：`passage` 中使用 `{{26}}`、`{{27}}` 等占位符，`wordBank` 为 `{ "key": "A", "word": "..." }`，`answers` 为 `{ "26": "A" }`。
- `matching`：`passageTitle`、`paragraphs`（`key` + `text`）与 `questions`（`n` + `text` + `answer`）。
- `mcq`：`passages` 数组，每篇包含 `passage`（换行分段）及 `questions`（`n`、`text`、`options`、`answer`）。

### 3. `writing_translation.json`
```json
[
  {
    "id": "wt_demo_4_01",
    "level": 4,
    "year": 2026,
    "session": "06",
    "set": 1,
    "writingPrompt": "...",
    "writingSample": "...",
    "translationPrompt": "...",
    "translationSample": "..."
  }
]
```

---

## 本地与 CI 构建

- **环境要求**：JDK 17、Android SDK (`compileSdk = 35`, `minSdk = 24`)、Gradle 8.7
- **本地构建 Release APK**：
  ```bash
  gradle assembleRelease
  ```
- **GitHub Actions**：推送代码至 GitHub 后，`.github/workflows/build-apk.yml` 会自动执行 `gradle assembleRelease` 并上传 `app-release.apk`。

---

## 开源协议

- 代码部分采用 [MIT License](LICENSE) 开源。
- `app/src/main/res/raw/sfx_*.wav` 音效素材来自 Kenney Interface Sounds 1.0，采用 **CC0 1.0 Universal (Public Domain)**。
