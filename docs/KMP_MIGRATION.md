# 知序移动端 KMP + Compose Multiplatform 架构演进与版本管理

本文件记录知序客户端从纯原生 Android (`:app`) 向 **Kotlin Multiplatform + Compose Multiplatform**（Android / iOS / Desktop）演进的分支策略、里程碑标签、依赖版本基线、验收记录与回退方法。

---

## 1. 分支与版本管理规范

| 分支 / 标签 | 定位 | 规则 |
|---|---|---|
| `main` (`v1.6.0` / `vc38`) | 生产稳定线 | 已合入真机验收通过的 Phase 0–2.5A 架构并发布 Android OTA `v1.6.0 (vc38)`（原始纯原生回退点保留在 `v1.5.5` / `3f64a58`）。 |
| `feat/kmp-architecture` | Phase 0–2 演进分支 | 已合入 `main`。 |
| `feat/kmp-phase2.5-domain` | Phase 2.5A 领域共享分支 | 抽离 `ZhixuGateway` 跨平台接口，将 `AgentSessionCoordinator` 与核心业务 Controller 迁入 `:shared`，等待真机回归后合入 `main`。 |
| `kmp-phase0-decouple` (`b59c274`) | Phase 0 标签 | 清理核心逻辑内 JVM / Android 强耦合（`BigDecimal`、`URI`、`Character`、`String.format`、`System.currentTimeMillis`）。 |
| `kmp-phase1-shared-core` (`398acb6`) | Phase 1 标签 | 引入 `gradle/libs.versions.toml` 与 `:shared` KMP 模块（Android / Desktop JVM / iOS Arm64 & Simulator），迁移全部模型、状态机、解析器、SSE 与 Ktor 3 客户端。 |
| `kmp-phase2-compose-ui` (`65ff976`) | Phase 2 标签 | 在 `:shared` 启用 Compose Multiplatform `1.7.3`，迁移主题、公共组件、Markdown 渲染与 A2UI v1–v4 全部原生卡片（图表/流程图改为跨平台 `TextMeasurer` 绘制），真机实测零回归。 |
| `kmp-phase2.5-domain` (`7bc9a54`) | Phase 2.5A 标签 | 建立 `ZhixuGateway` 跨平台领域契约，迁移 `AgentSessionCoordinator`（1,570+ 行流式/SSE/A2UI/后台恢复）及 Login / Account / Home / Library / Speaker 五大核心 Controller 至 `shared/src/commonMain`。 |
| `feat/kmp-phase3-ios` / `kmp-phase3-ios-mvp` | Phase 3 iOS MVP | 实现 iOS Ktor 3 `ZhixuIosGateway`（Cookie/CSRF 持久化 + SSE + 本地缓存）、Compose Multiplatform 四栏主界面与 Apple 原生 `PDFKit` / `WKWebView`，建立 `iosApp/ZhixuIOS.xcodeproj` 并通过 `xcodebuild` 真机 `arm64` 构建验证。 |

### 一键回退命令
```bash
# 回到纯原生生产基线（v1.5.5）
git checkout v1.5.5

# 回到任意 KMP 阶段检查点
git checkout kmp-phase0-decouple
git checkout kmp-phase1-shared-core
git checkout kmp-phase2-compose-ui
git checkout kmp-phase2.5-domain
```

---

## 2. 依赖版本基线 (`gradle/libs.versions.toml`)

| 组件 | 锁定版本 | 说明 |
|---|---|---|
| AGP | `8.7.3` | Android Gradle Plugin |
| Kotlin / KMP / Compose Compiler | `2.0.21` | Kotlin 2.0 统一工具链 |
| Compose Multiplatform | `1.7.3` | Android / iOS / Desktop 共享 UI 引擎 |
| Coroutines | `1.9.0` | 跨平台协程与流 |
| Kotlinx Serialization JSON | `1.7.3` | 统一模型与 A2UI JSON 校验 |
| Ktor Client | `3.0.3` | `OkHttp` (Android/Desktop) + `Darwin` (iOS) + 流式 SSE |
| Lucide Icons | `1.1.0` | 通过 `:shared` `api(libs.icons.lucide)` 统一导出，零重复类 |

---

## 3. 模块架构

```text
zhixu_android/
├── gradle/libs.versions.toml     # 统一依赖版本管理（Kotlin / KMP / CMP / Ktor 3 / Lucide）
├── shared/                       # KMP + Compose Multiplatform 共享模块
│   ├── src/commonMain/           # 数据模型、Ktor 3 + SSE、状态机、Markdown、A2UI v1–v4、主题与基础组件
│   ├── src/commonTest/           # 跨平台纯 Kotlin 单元测试（含 A2UI v2/v3/v4 与 SSE 解析校验）
│   ├── src/androidMain/          # Android actual（OkHttp、捆绑衬线字体、JLatexMath、Telephoto 全屏、PNG 分享）
│   ├── src/iosMain/              # iOS actual（Darwin、NSDate、NSURL 外链、Compose 全屏弹窗，预留 Phase 3 钩子）
│   └── src/desktopMain/          # Desktop JVM actual（OkHttp、Desktop 浏览器打开、Compose 全屏弹窗）
└── app/                          # Android 宿主壳（PdfRenderer + PDFBox、WebView、FCM、APK OTA、MainActivity）
```

---

## 4. 平台 `expect / actual` 边界

| 能力 | `commonMain` 契约 | Android (`androidMain`) | iOS (`iosMain`) | Desktop (`desktopMain`) |
|---|---|---|---|---|
| 系统时钟 | `platformCurrentEpochMillis()` | `System.currentTimeMillis()` | `NSDate().timeIntervalSince1970 * 1000` | `System.currentTimeMillis()` |
| HTTP / SSE 引擎 | `createPlatformHttpClientEngine()` | Ktor `OkHttp` | Ktor `Darwin` | Ktor `OkHttp` |
| 品牌衬线字体 | `ZhixuSerif` (`ZhixuFont.kt`) | 捆绑 Noto Serif SC (`shared/res/font`) | `FontFamily.Serif` (Phase 3 切 `composeResources`) | `FontFamily.Serif` |
| 外链打开 | `rememberPlatformUrlOpener()` | `Intent.ACTION_VIEW` | `UIApplication.openURL` | `java.awt.Desktop.browse` |
| LaTeX 公式 | `renderPlatformLatexImage()` | `JLatexMathDrawable` + `LruCache` | 等宽公式回退（Phase 3 接 `SwiftMath`） | 等宽公式回退（Phase 4 接 JVM `jlatexmath`） |
| 卡片全屏与分享 | `VisualCardFullscreenDialog` / `rememberVisualPngSharer()` | Telephoto 缩放 + `FileProvider` PNG 分享 | Compose 全屏弹窗 + Phase 3 接 `UIActivityViewController` | Compose 全屏弹窗 + Phase 4 接文件导出 |
| Canvas 文本渲染 | `rememberTextMeasurer()` + `drawText()` | 跨平台一致（已彻底移除 `nativeCanvas`） | 跨平台一致（Skia） | 跨平台一致（Skia） |
| PDF / WebView / 推送 / OTA | 保留在各端宿主层 | `PdfRenderer` + `PDFBox` / `WebView` / FCM / `ApkInstaller` | Phase 3：`PDFKit` / `WKWebView` / APNs / TestFlight | Phase 4：Apache PDFBox / 系统浏览器 |

---

## 5. 里程碑验收记录

- [x] **Phase 0 (`kmp-phase0-decouple`)**：纯 Kotlin 工具解耦，`:app:testDebugUnitTest` 绿灯（76 passed, 0 failed, 1 skipped）。
- [x] **Phase 1 (`kmp-phase1-shared-core`)**：`:shared` KMP 模块建立 + `libs.versions.toml` + Ktor 3 + SSE 共享，`:shared:desktopTest`（3/3）+ `:app:testDebugUnitTest`（76 passed, 0 failed, 1 skipped）全绿；`.gitignore` 排除 `shared/build/`。
- [x] **Phase 2 (`kmp-phase2-compose-ui`)**：已通过真机实测并合入 `main`（`273d1b5`）。
- [x] **Phase 2.5A (`kmp-phase2.5-domain`)**：抽出 `ZhixuGateway` 跨平台接口与 `CancellableStream` / `platformRandomUuid()`，将 `AgentSessionCoordinator` 与 Login / Account / Home / Library / Speaker 五大核心 Controller 全部迁入 `shared/src/commonMain`（Android `ViewModel` 退化为 10–25 行薄壳）；验证通过：
  - `:shared:desktopTest`：6 passed, 0 failed, 0 skipped（含 `AgentSessionCoordinator` 实时 SSE `delta` 去重 + `surface_status` + `createSurface` 替换测试、`LoginController`、`LibraryController`）
  - `:app:testDebugUnitTest`：76 passed, 0 failed, 1 skipped (`LiveBackendContractTest`)
  - `:app:assembleRelease`（含 `checkReleaseDuplicateClasses` 与 `lintVitalRelease`）：成功生成签名 Release APK（23 MB）
- [x] **Phase 3 MVP (`kmp-phase3-ios-mvp`)**：Xcode 27.2（`iOS 27.2 SDK`）下完成 `:shared:embedAndSignAppleFrameworkForXcode` 链接与 `iosApp/ZhixuIOS.xcodeproj` 真机 `arm64` 端到端编译（`** BUILD SUCCEEDED **`），内置 `ZhixuIosGateway`（Ktor Darwin + `NSUserDefaults` Cookie/CSRF + SSE + `NSFileManager` 离线缓存）、共享 Compose Multiplatform 四栏界面（登录/首页/资料库/AI 助手含 A2UI v1–v4/我的）以及 Apple 原生 `PDFKit` / `WKWebView` 桥接。

---

## 6. 日常验证命令

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew :shared:desktopTest :app:testDebugUnitTest :app:assembleRelease --console=plain
```
