# 知序移动端 KMP + Compose Multiplatform 架构演进与版本管理

本文件记录知序客户端从纯原生 Android (`:app`) 向 **Kotlin Multiplatform + Compose Multiplatform**（Android / iOS / Desktop）演进的分支策略、里程碑标签、依赖版本基线与回退方法。

---

## 1. 分支与版本管理规范

| 分支 / 标签 | 定位 | 规则 |
|---|---|---|
| `main` (`v1.5.5`) | 生产稳定线 | 架构迁移期间**不直接改动 `main`**，保证随时可基于 `v1.5.5` 出紧急 Android OTA 热修。 |
| `feat/kmp-architecture` | KMP 演进主干 | 所有架构改造在此分支按阶段提交，每个阶段通过编译与全量单测后打里程碑标签。 |
| `kmp-phase0-decouple` | Phase 0 标签 | 清理核心逻辑内 JVM / Android 强耦合（`BigDecimal`、`URI`、`Character`、`String.format`、`System.currentTimeMillis`）。 |
| `kmp-phase1-shared-core` | Phase 1 标签 | 引入 `gradle/libs.versions.toml` 与 `:shared` KMP 模块（Android / Desktop JVM / iOS Arm64 & Simulator），迁移全部模型、状态机、解析器、SSE 与 Ktor 3 客户端。 |
| `kmp-phase2-compose-ui` | Phase 2 标签 | 在 `:shared` 启用 Compose Multiplatform，迁移主题、公共组件、Markdown 渲染与 A2UI v1–v4 全部原生卡片，`:app` 保持薄壳零回归。 |

### 一键回退生产稳定基线
```bash
git checkout v1.5.5
```

---

## 2. 模块架构

```text
zhixu_android/
├── gradle/libs.versions.toml     # 统一依赖版本管理（Kotlin / KMP / CMP / Ktor 3 / Lucide）
├── shared/                       # KMP + Compose Multiplatform 共享模块
│   ├── src/commonMain/           # 数据模型、Ktor 3 + SSE、状态机、Markdown、A2UI v1–v4、主题与基础组件
│   ├── src/commonTest/           # 跨平台纯 Kotlin 单元测试
│   ├── src/androidMain/          # Android actual（OkHttp 引擎、捆绑衬线字体、JLatexMath、Telephoto 全屏、分享导出）
│   ├── src/iosMain/              # iOS actual（Darwin 引擎、NSDate、NSURL 外链、Phase 3 SwiftMath/PDFKit/WKWebView 占位）
│   └── src/desktopMain/          # Desktop JVM actual（OkHttp 引擎、Desktop 浏览器打开）
└── app/                          # Android 宿主壳（PdfRenderer + PDFBox、WebView、FCM、APK OTA、MainActivity）
```

---

## 3. 平台 `expect / actual` 边界

| 能力 | `commonMain` 契约 | Android (`androidMain`) | iOS (`iosMain`) | Desktop (`desktopMain`) |
|---|---|---|---|---|
| 系统时钟 | `currentEpochMillis()` | `System.currentTimeMillis()` | `NSDate().timeIntervalSince1970 * 1000` | `System.currentTimeMillis()` |
| HTTP / SSE 引擎 | `createPlatformHttpClientEngine()` | Ktor `OkHttp` | Ktor `Darwin` | Ktor `OkHttp` |
| 品牌衬线字体 | `ZhixuSerif` | 捆绑 Noto Serif SC (`res/font`) | `FontFamily.Serif` (Phase 3 切 `composeResources`) | `FontFamily.Serif` |
| 外链打开 | `rememberPlatformUrlOpener()` | `Intent.ACTION_VIEW` (`http/https`) | `UIApplication.openURL` | `java.awt.Desktop.browse` |
| LaTeX 公式 | `PlatformLatexFormula` | `JLatexMathDrawable` + `LruCache` | 轻量排版回退（Phase 3 接 `SwiftMath`） | 轻量排版回退（Phase 4 接 JVM `jlatexmath`） |
| 卡片全屏与分享 | `VisualCardFullscreenDialog` / `rememberVisualCardShareAction()` | Telephoto 缩放 + `FileProvider` PNG 分享 | Compose 全屏弹窗 + 预留分享钩子 | Compose 全屏弹窗 + 预留导出钩子 |
| PDF / WebView / 推送 / OTA | 保留在各端宿主层 | `PdfRenderer` + `PDFBox` / `WebView` / FCM / `ApkInstaller` | Phase 3：`PDFKit` / `WKWebView` / APNs / TestFlight | Phase 4：Apache PDFBox / 系统浏览器 |

---

## 4. 里程碑验收记录

- [x] **Phase 0 (`kmp-phase0-decouple`)**：纯 Kotlin 工具解耦，`:app:testDebugUnitTest` 绿灯（76 passed, 0 failed, 1 skipped）。
- [x] **Phase 1 (`kmp-phase1-shared-core`)**：`:shared` KMP 模块建立 + `libs.versions.toml` + Ktor 3 + SSE 共享，`:shared:desktopTest`（3/3）+ `:app:testDebugUnitTest`（76 passed, 0 failed, 1 skipped）全绿；iOS 靶标配置就绪（待安装 Xcode 后验证真机/模拟器链接）。
- [ ] **Phase 2 (`kmp-phase2-compose-ui`)**：Compose Multiplatform 共享主题/组件/Markdown/A2UI v1–v4，多端编译 + Android Release 零回归。
- [ ] **Phase 3 (`iosApp`)**：安装 Xcode 后接入 `iosApp` 工程、`PDFKit`、`WKWebView`、`SwiftMath`、APNs 与 TestFlight。
