# 知序原生 Android 客户端 (`site.sangyong.zhixu`)

基于 **Kotlin + Jetpack Compose** 构建的「知序」研究工作台原生 Android 客户端，全原生渲染论文与讲稿（**零 WebView**），直接复用现有 FastAPI 账号、CSRF 会话与业务接口（零后端改动）。

---

## 核心能力（首版完整闭环）

1. **手机伴随讲稿（`SpeakerScreen`）**：
   - 自动发现电脑端活跃放映会话（`/api/speaker/active`），支持原生 PDF 讲稿与 `19sp` 稿件内置讲稿切换。
   - 严格通过 `slides[page].id -> map[slideId]` 映射 PDF 页码；同 PDF 页内多张幻灯片切换（如 1–3 页共用 PDF 第 1 页）只更新底部演示计数，**保留当前 PDF 缩放与阅读滚动位置**；切到下一映射页才翻页重置。
   - 上滑正文收起同步状态与来源两行辅助栏（双指缩放时不触发收栏）；脱离跟随进入「自由浏览」或「独立阅读」时，正文右下角悬浮红底胶囊「回到电脑第 N 页」，收栏状态下仍可单手直达。
   - 打开过的讲稿 PDF 按账号隔离自动落盘缓存，断网或锁屏重连显示「同步已暂停」并保留已加载内容；「未关联页码」提示可关闭，仍可独立翻看；底栏仅保留上一页、主次页码与下一页。
2. **微信 / 系统分享接收 PDF（`MainActivity` + `ShareImportBottomSheet`）**：
   - 注册系统 `ACTION_SEND` 与 `ACTION_VIEW`（`application/pdf`）意图，从微信等应用分享 PDF 直达知序导入面板。
   - 支持编辑显示标题（自动链式调用 `upload` + `classify`）、选择归档分类、SHA-256 重复文件自动提示直达、默认勾选「导入后立即缓存离线」。
3. **文献资料库与原生含批注论文阅读（`LibraryScreen` + `PaperReaderScreen`）**：
   - 分类筛选、中英文检索、96:136 认证缩略图、手动单篇离线缓存与清理。
   - 原生 `PdfRenderer` 渲染 + Apache PDFBox-Android 提取标准化文字坐标层，支持**划词高亮**（`yellow` / `blue` / `rose` 三色 + 必填批注）、**区域框选（`rect`）**与**页级笔记**，双向同步 `/api/materials/library/papers/{pid}/annotations` 与 `/api/reading/{pid}`。
4. **演示列表与原生 PDF 预览（`PresentationsScreen` + `DeckPreviewScreen`）**：
   - 置顶展示活跃汇报入口；非放映态支持调用后端 `export-pdf` 接口下载并用原生 `PdfRenderer` + `telephoto` 翻页缩放预览（零 WebView），有自带 PDF 讲稿附件（`notes_url`）的稿件也可直接离线阅读。

---

## 复用的成熟开源组件

| 组件 | 坐标与版本 | 用途 | 许可 |
| --- | --- | --- | --- |
| Saket Telephoto | `me.saket.telephoto:zoomable-android:0.14.0` | PDF 双指缩放、双击放大、惯性平移手势与边界约束 | Apache-2.0 |
| Lucide Icons Compose | `com.composables:icons-lucide-android:1.1.0` | 统一线性矢量图标（1.8dp 描边，无 emoji / 字符箭头） | ISC |
| Apache PDFBox-Android | `com.tom-roush:pdfbox-android:2.0.27.0` | 跨 Android 版本提取 PDF 文字坐标实现划词高亮 | Apache-2.0 |
| OkHttp & Retrofit | `okhttp:4.12.0` / `retrofit:2.11.0` | 持久化 CookieJar、动态 BaseURL、Origin & X-CSRF-Token 注入 | Apache-2.0 |
| Coil Compose | `io.coil-kt:coil-compose:2.7.0` | 共享认证会话加载论文缩略图与 16:9 演示封面 | Apache-2.0 |
| Jetpack Compose & Material 3 | `compose-bom:2024.10.01` / `navigation-compose:2.8.4` | 声明式原生界面、ModalBottomSheet 与单手 48dp 热区规范 | Apache-2.0 |

---

## 构建与安装

### 环境要求
- JDK 17（`/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`）
- Android SDK `platforms;android-35`、`build-tools;35.0.0`、`platform-tools`（配置在 `local.properties`）
- 本机调试 APK 已生成于：`app/build/outputs/apk/debug/app-debug.apk`

### 常用命令
```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"

# 运行单元测试并打包 Debug APK
./gradlew testDebugUnitTest assembleDebug

# 连接手机或模拟器后安装调试 APK
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 连接知序服务端配置

- **线上正式环境（HTTPS）**：登录页默认填 `https://zhixu.sangyong.site`（Release 构建通过 `network_security_config.xml` 强制 HTTPS）。
- **Android 模拟器连开发机**：登录页点「模拟器本机」预设（`http://10.0.2.2:8000`），仅 Debug 构建在 `src/debug/res/xml/network_security_config.xml` 允许本地 HTTP 明文。
- **真机连同一局域网开发机**：登录页输入开发机局域网地址（如 `http://192.168.x.x:8000`），并确保开发机启动 FastAPI 时配置匹配的 `LIBRARY_ORIGIN`。

---

## 目录索引

- [design/zhixu-android-design-prototype.html](file:///Users/sean/zhixu_android/design/zhixu-android-design-prototype.html)：第一轮可点击交互设计原型
- [design/设计说明与接口评估.md](file:///Users/sean/zhixu_android/design/%E8%AE%BE%E8%AE%A1%E8%AF%B4%E6%98%8E%E4%B8%8E%E6%8E%A5%E5%8F%A3%E8%AF%84%E4%BC%B0.md)：页面导航图与零改动契约评估
- [docs/联调配置与验收记录.md](file:///Users/sean/zhixu_android/docs/%E8%81%94%E8%B0%83%E9%85%8D%E7%BD%AE%E4%B8%8E%E9%AA%8C%E6%94%B6%E8%AE%B0%E5%BD%95.md)：本地 FastAPI 联调说明、自动化测试实测结果与真机验收清单
