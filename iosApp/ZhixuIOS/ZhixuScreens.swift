import PDFKit
import SwiftUI
import UIKit
import UniformTypeIdentifiers
import UserNotifications
import WebKit
import ZhixuShared

// MARK: - Login

struct ZhixuLoginView: View {
    @ObservedObject var store: ZhixuStore

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                Spacer().frame(height: 28)

                HStack(spacing: 14) {
                    ZhixuBrandBadge(width: 44)
                    VStack(alignment: .leading, spacing: 3) {
                        Text("知序 · Zhixu")
                            .font(.zhixuSerif(26, weight: .bold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        Text("科研阅读、同步讲稿与 AI 研究助手")
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }

                ZhixuEditorialCard {
                    VStack(alignment: .leading, spacing: 14) {
                        fieldBlock(title: "服务器地址") {
                            TextField(
                                "https://zhixu.sangyong.site",
                                text: Binding(
                                    get: { store.loginState.serverUrl },
                                    set: { store.bridge.loginController.updateServerUrl(url: $0) }
                                )
                            )
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .keyboardType(.URL)
                        }

                        fieldBlock(title: "账号") {
                            TextField(
                                "用户名",
                                text: Binding(
                                    get: { store.loginState.username },
                                    set: { store.bridge.loginController.updateUsername(username: $0) }
                                )
                            )
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                        }

                        fieldBlock(title: "密码") {
                            SecureField(
                                "密码",
                                text: Binding(
                                    get: { store.loginState.password },
                                    set: { store.bridge.loginController.updatePassword(password: $0) }
                                )
                            )
                        }

                        if let err = store.loginState.error, !err.isEmpty {
                            Text(err)
                                .font(.system(size: 13))
                                .foregroundStyle(Color.zhixuCinnabar)
                                .padding(.top, 2)
                        }

                        Button {
                            store.bridge.loginController.submitLogin {
                                Task { @MainActor in
                                    store.onLoginSucceeded()
                                }
                            }
                        } label: {
                            HStack(spacing: 8) {
                                if store.loginState.isLoading {
                                    ProgressView()
                                        .tint(.white)
                                        .scaleEffect(0.85)
                                }
                                Text(store.loginState.isLoading ? "正在登录…" : "登录知序")
                                    .font(.system(size: 15, weight: .semibold))
                            }
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 46)
                            .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                        .disabled(store.loginState.isLoading)
                        .padding(.top, 4)
                    }
                }
            }
            .padding(.horizontal, 22)
        }
        .background(Color.zhixuPaperBg.ignoresSafeArea())
        .scrollDismissesKeyboard(.interactively)
    }

    @ViewBuilder
    private func fieldBlock<Field: View>(title: String, @ViewBuilder field: () -> Field) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(Color.zhixuInkMuted)
            field()
                .font(.system(size: 15))
                .foregroundStyle(Color.zhixuInkPrimary)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(Color.zhixuPaperBg, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .stroke(Color.zhixuHairline, lineWidth: 0.8)
                )
        }
    }
}

// MARK: - Navigation Targets

struct PaperRoute: Identifiable, Hashable {
    let paperId: String
    let title: String
    let fileUrl: String
    var id: String { paperId }
}

struct SpeakerRoute: Identifiable, Hashable {
    let sid: String
    let title: String
    var id: String { sid }
}

struct WebPreviewRoute: Identifiable, Hashable {
    let title: String
    let url: String
    var id: String { url }
}

// MARK: - Home Tab (Android-aligned layout + Settings/Account in header)

struct ZhixuHomeView: View {
    @ObservedObject var store: ZhixuStore
    @Binding var activeSpeaker: SpeakerRoute?
    let onOpenLibraryTab: () -> Void
    let onOpenAgentTask: (String) -> Void

    @State private var selectedSessionIdx: Int = 0
    @State private var showAccountSheet = false
    @State private var showSettingsSheet = false

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    if store.homeState.isLoading {
                        ZhixuHomeSkeletonView()
                    } else {
                        if let err = store.homeState.error, !err.isEmpty {
                            errorBanner(err)
                        }

                        if let banner = store.agentState.runningTaskSummary {
                            ZhixuHomeAgentBanner(
                                banner: banner,
                                onOpen: { onOpenAgentTask(banner.taskId) },
                                onDismiss: { store.bridge.agentCoordinator.dismissTaskBanner() }
                            )
                        }

                        let sessions = store.homeState.activeSessions
                        let hasLiveDemo = !sessions.isEmpty
                        if !sessions.isEmpty {
                            let safeIdx = min(max(selectedSessionIdx, 0), sessions.count - 1)
                            livePresentationCard(sessions: sessions, selectedIndex: safeIdx)
                        }

                        if let topPaper = store.homeState.continueReadingPaper {
                            continueReadingCard(item: topPaper, hasLiveDemo: hasLiveDemo)
                        }

                        let topId = store.homeState.continueReadingPaper?.paper.id
                        let otherRecent = store.homeState.recentPapers.filter { $0.paper.id != topId }
                        if !otherRecent.isEmpty {
                            recentPapersSection(items: otherRecent)
                        } else if store.homeState.continueReadingPaper == nil && store.homeState.error == nil {
                            ZhixuEditorialCard {
                                VStack(alignment: .leading, spacing: 6) {
                                    Text("资料库暂无已打开论文")
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(Color.zhixuInkPrimary)
                                    Text("在电脑开启演示后此处会置顶实时讲稿入口；平时也可在资料库中阅读与离线缓存 PDF。")
                                        .font(.system(size: 12.5))
                                        .foregroundStyle(Color.zhixuInkMuted)
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 10)
                .padding(.bottom, 24)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .refreshable {
                store.bridge.homeController.refresh(initial: false)
                try? await Task.sleep(nanoseconds: 450_000_000)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                homeLeadingBrandItem
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button {
                        showSettingsSheet = true
                    } label: {
                        Image(systemName: "gearshape")
                            .foregroundStyle(Color.zhixuInkPrimary)
                    }
                    .accessibilityLabel("应用设置")

                    Button {
                        showAccountSheet = true
                    } label: {
                        HStack(spacing: 5) {
                            Circle()
                                .fill(store.homeState.error == nil ? Color.zhixuLiveGreen : Color.zhixuPausedAmber)
                                .frame(width: 7, height: 7)
                            Text(store.homeState.username.isEmpty ? "我的账号" : store.homeState.username)
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .lineLimit(1)
                                .frame(maxWidth: 96, alignment: .leading)
                                .fixedSize(horizontal: true, vertical: false)
                        }
                    }
                    .accessibilityLabel("我的账号")
                }
            }
            .navigationDestination(for: PaperRoute.self) { route in
                ZhixuPdfReaderView(store: store, route: route)
            }
            .sheet(isPresented: $showAccountSheet) {
                ZhixuAccountSheetView(store: store)
            }
            .sheet(isPresented: $showSettingsSheet) {
                ZhixuSettingsSheetView(store: store)
            }
        }
    }

    private var homeBrandLabel: some View {
        HStack(spacing: 8) {
            ZhixuBrandBadge(width: 26)
            Text("知序")
                .font(.zhixuSerif(19, weight: .bold))
                .foregroundStyle(Color.zhixuInkPrimary)
        }
        .fixedSize()
    }

    @ToolbarContentBuilder
    private var homeLeadingBrandItem: some ToolbarContent {
        if #available(iOS 26.0, *) {
            ToolbarItem(placement: .topBarLeading) {
                homeBrandLabel
            }
            .sharedBackgroundVisibility(.hidden)
        } else {
            ToolbarItem(placement: .topBarLeading) {
                homeBrandLabel
            }
        }
    }

    private func errorBanner(_ message: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.circle")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(Color.zhixuCinnabar)
            Text(message)
                .font(.system(size: 12.5))
                .foregroundStyle(Color.zhixuCinnabar)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button {
                store.bridge.homeController.refresh(initial: false)
            } label: {
                Label("重试", systemImage: "arrow.clockwise")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(Color.zhixuSheetWhite, in: Capsule())
                    .overlay(Capsule().stroke(Color.zhixuHairline, lineWidth: 0.7))
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(Color.zhixuRedWashBorder, lineWidth: 0.8)
        )
    }

    private func livePresentationCard(sessions: [ActiveSpeakerSession], selectedIndex: Int) -> some View {
        let session = sessions[selectedIndex]
        return Button {
            activeSpeaker = SpeakerRoute(
                sid: session.id,
                title: session.title.isEmpty ? "同步讲稿" : session.title
            )
        } label: {
            ZhixuEditorialCard {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        ZhixuPillBadge(
                            label: "电脑正在演示",
                            background: .zhixuLiveGreenWash,
                            foreground: .zhixuLiveGreen,
                            dotColor: .zhixuLiveGreen,
                            pulseDot: session.live
                        )
                        Spacer()
                        Text("第 \(session.page + 1) / \(max(session.total, 1)) 页")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }

                    if sessions.count > 1 {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(sessions.enumerated()), id: \.element.id) { idx, item in
                                    let sel = idx == selectedIndex
                                    Button {
                                        ZhixuHaptics.selection()
                                        selectedSessionIdx = idx
                                    } label: {
                                        Text(item.title.isEmpty ? "演示 \(idx + 1)" : item.title)
                                            .font(.system(size: 12, weight: sel ? .bold : .medium))
                                            .foregroundStyle(sel ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                                            .lineLimit(1)
                                            .padding(.horizontal, 9)
                                            .padding(.vertical, 5)
                                            .background(sel ? Color.zhixuSheetWhite : Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 8))
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 8)
                                                    .stroke(sel ? Color.zhixuCinnabar : Color.zhixuHairline, lineWidth: 0.9)
                                            )
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }

                    Text(session.title.isEmpty ? "同步讲稿" : session.title)
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .multilineTextAlignment(.leading)

                    HStack {
                        Text(session.live ? "实时同步已连接" : "会话等待心跳")
                            .font(.system(size: 12))
                            .foregroundStyle(session.live ? Color.zhixuLiveGreen : Color.zhixuPausedAmber)
                        Spacer()
                        Label("查看讲稿", systemImage: "play.rectangle")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func continueReadingCard(item: HomePaperItem, hasLiveDemo: Bool) -> some View {
        let page = item.paper.reading?.page ?? 1
        let thumbUrl = item.paper.thumbnailUrl.isEmpty ? "" : (store.homeState.baseUrl + item.paper.thumbnailUrl)
        let metaText: String = {
            if item.paper.noteCount > 0 {
                return "\(item.categoryName) · \(item.paper.noteCount) 条批注"
            }
            return item.categoryName
        }()

        return NavigationLink(value: PaperRoute(paperId: item.paper.id, title: item.paper.title, fileUrl: item.paper.fileUrl)) {
            ZhixuEditorialCard {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text(hasLiveDemo ? "继续阅读" : "接着上次位置读")
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundStyle(Color.zhixuInkMuted)
                        Spacer()
                        Text(metaText)
                            .font(.system(size: 12))
                            .foregroundStyle(Color.zhixuInkMuted)
                            .lineLimit(1)
                    }

                    HStack(spacing: 12) {
                        ZhixuPaperThumbnail(
                            bridge: store.bridge,
                            thumbnailUrl: thumbUrl,
                            pages: item.paper.pages,
                            width: 62
                        )

                        VStack(alignment: .leading, spacing: 8) {
                            Text(item.paper.title)
                                .font(.zhixuSerif(16.5, weight: .bold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)

                            let safeTotal = max(Double(item.paper.pages), 1.0)
                            let readingProg = min(max(Double(page) / safeTotal, 0.0), 1.0)
                            let pct = Int((readingProg * 100.0).rounded())
                            HStack(spacing: 6) {
                                Text("第 \(page) / \(max(item.paper.pages, 1)) 页")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3.5)
                                    .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 7))

                                Text("\(pct)%")
                                    .font(.system(size: 12, weight: .semibold, design: .monospaced))
                                    .foregroundStyle(Color.zhixuCinnabar)

                                if item.isOffline {
                                    Label("已离线", systemImage: "doc.badge.checkmark")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(Color.zhixuLiveGreen)
                                        .padding(.horizontal, 7)
                                        .padding(.vertical, 3.5)
                                        .background(Color.zhixuLiveGreenWash, in: RoundedRectangle(cornerRadius: 7))
                                }
                            }
                            ZhixuReadingProgressBar(progress: readingProg, height: 3)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        Image(systemName: "chevron.right")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func recentPapersSection(items: [HomePaperItem]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("最近资料与离线论文")
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundStyle(Color.zhixuInkMuted)
                Spacer()
                Button {
                    onOpenLibraryTab()
                } label: {
                    Text("全部文献")
                        .font(.system(size: 12.5, weight: .semibold))
                        .foregroundStyle(Color.zhixuCinnabar)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 2)

            VStack(spacing: 0) {
                ForEach(Array(items.enumerated()), id: \.element.paper.id) { idx, row in
                    if idx > 0 {
                        Divider()
                            .overlay(Color.zhixuHairline)
                            .padding(.horizontal, 16)
                    }
                    NavigationLink(value: PaperRoute(paperId: row.paper.id, title: row.paper.title, fileUrl: row.paper.fileUrl)) {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(row.paper.title)
                                    .font(.system(size: 14.5, weight: .semibold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)
                                let p = row.paper.reading?.page ?? 1
                                Text("第 \(p) / \(max(row.paper.pages, 1)) 页 · \(row.isOffline ? "已离线" : "在线")")
                                    .font(.system(size: 12))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                if row.paper.pages > 1 && row.paper.reading != nil {
                                    ZhixuReadingProgressBar(
                                        progress: Double(p) / Double(row.paper.pages),
                                        height: 2.5
                                    )
                                    .padding(.top, 2)
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)

                            Image(systemName: "chevron.right")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 13)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(Color.zhixuHairline, lineWidth: 0.7)
            )
            .shadow(color: Color.black.opacity(0.04), radius: 6, x: 0, y: 2)
        }
    }
}

private struct ZhixuHomeAgentBanner: View {
    let banner: RunningAgentBanner
    let onOpen: () -> Void
    let onDismiss: () -> Void

    @State private var elapsedSec: Int = 0

    private var borderTint: Color? {
        switch banner.status {
        case .running: return .zhixuRedWashBorder
        case .completed: return .zhixuLiveGreenBorder
        case .failed: return .zhixuPausedAmberBorder
        default: return nil
        }
    }

    private var accentTint: Color {
        switch banner.status {
        case .running: return .zhixuCinnabar
        case .completed: return .zhixuLiveGreen
        case .failed: return .zhixuPausedAmber
        default: return .zhixuInkSubtle
        }
    }

    private var eyebrowText: String {
        switch banner.status {
        case .running:
            return "AI 助手进行中 · \(AgentBannerReducer.shared.formatElapsedText(seconds: Int32(elapsedSec)))"
        case .completed:
            if banner.serverElapsedSec > 0 {
                return "AI 助手已完成 · 耗时 \(AgentBannerReducer.shared.formatElapsedText(seconds: banner.serverElapsedSec))"
            }
            return "AI 助手已完成"
        case .failed:
            return "AI 助手已暂停"
        default:
            return "AI 助手已停止"
        }
    }

    var body: some View {
        Button(action: onOpen) {
            ZhixuEditorialCard(highlightBorder: banner.isRunning, borderColor: borderTint) {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 2)
                        .fill(accentTint)
                        .frame(width: 3)
                        .frame(minHeight: 42)

                    if banner.isRunning {
                        ProgressView()
                            .tint(Color.zhixuCinnabar)
                            .scaleEffect(0.8)
                            .frame(width: 22, height: 22)
                    } else if banner.isCompleted {
                        Image(systemName: "checkmark")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundStyle(Color.zhixuLiveGreen)
                            .frame(width: 22, height: 22)
                            .background(Color.zhixuLiveGreenWash, in: Circle())
                    } else {
                        Image(systemName: "exclamationmark.circle")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(banner.isFailed ? Color.zhixuPausedAmber : Color.zhixuInkMuted)
                            .frame(width: 22, height: 22)
                            .background(banner.isFailed ? Color.zhixuPausedAmberWash : Color.zhixuPanelBg, in: Circle())
                    }

                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 4) {
                            Image(systemName: "sparkles")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(accentTint)
                            Text(eyebrowText)
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundStyle(accentTint)
                        }
                        Text(banner.title)
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .lineLimit(1)
                        Text(banner.isRunning ? "\(banner.stageLabel) · 点击查看进度" : banner.stageLabel)
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    if !banner.isRunning {
                        Button(action: onDismiss) {
                            Image(systemName: "xmark")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkMuted)
                                .frame(width: 28, height: 28)
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                    }

                    Image(systemName: "chevron.right")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(banner.isCompleted ? Color.zhixuLiveGreen : Color.zhixuInkMuted)
                }
            }
        }
        .buttonStyle(.plain)
        .task(id: "\(banner.taskId)_\(banner.status)") {
            let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
            if banner.isRunning {
                let wall = Int(max(0, (nowMs - banner.startedAtMs) / 1000))
                elapsedSec = max(wall, Int(banner.serverElapsedSec))
                while !Task.isCancelled {
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    elapsedSec += 1
                }
            } else {
                elapsedSec = Int(banner.serverElapsedSec)
            }
        }
    }
}

// MARK: - Presentations Tab (Android-aligned 16:9 Slide Cover Previews + Import + HD Player + Mobile Speaker)

private let zhixuPresentationMaxBytes: Int64 = 200 * 1024 * 1024
private let zhixuSupportedPresentationExts: Set<String> = ["pdf", "ppt", "pptx"]

private struct DraftUploadResultPayload: Decodable {
    struct Meta: Decodable {
        let title: String?
        let topic: String?
        let date: String?
        let entry: String?
        let cover: String?
    }
    struct Imported: Decodable {
        let format: String?
        let pages: Int?
    }
    let task_id: String?
    let meta: Meta?
    let imported: Imported?
    let presentation_url: String?
}

private struct DraftUploadHttpError: LocalizedError {
    let statusCode: Int
    let message: String
    var errorDescription: String? { message }
}

private enum IosPresentationImportPhase {
    case creatingDraft
    case uploading
    case converting
    case success
    case error
}

private struct IosPresentationImportState {
    var phase: IosPresentationImportPhase
    var fileName: String
    var fileSizeBytes: Int64 = 0
    var bytesUploaded: Int64 = 0
    var totalBytes: Int64 = 0
    var draftId: String = ""
    var title: String = ""
    var format: String = ""
    var pages: Int = 0
    var presentationUrl: String = ""
    var errorMessage: String? = nil
    var cachedFileURL: URL? = nil
    var mimeType: String = "application/octet-stream"

    var isActive: Bool {
        phase == .creatingDraft || phase == .uploading || phase == .converting
    }
}

private struct StagedDraftUploadFile {
    let localURL: URL
    let displayName: String
    let fileSizeBytes: Int64
    let mimeType: String
}

private final class ZhixuStreamingMultipartUploader: NSObject, URLSessionTaskDelegate, URLSessionDataDelegate {
    private let bridge: ZhixuIosBridge
    private let multipartBodyURL: URL
    private let onProgress: (Int64, Int64) -> Void
    private var responseData = Data()
    private var continuation: CheckedContinuation<DraftUploadResultPayload, Error>?
    private var session: URLSession?

    private init(
        bridge: ZhixuIosBridge,
        multipartBodyURL: URL,
        onProgress: @escaping (Int64, Int64) -> Void
    ) {
        self.bridge = bridge
        self.multipartBodyURL = multipartBodyURL
        self.onProgress = onProgress
        super.init()
    }

    static func upload(
        bridge: ZhixuIosBridge,
        auth: IosUploadAuthSnapshot,
        draftId: String,
        fileURL: URL,
        displayName: String,
        mimeType: String,
        presentation: Bool,
        onProgress: @escaping (Int64, Int64) -> Void
    ) async throws -> DraftUploadResultPayload {
        let base = auth.baseUrl.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard let url = URL(string: "\(base)/api/drafts/\(draftId)/upload?presentation=\(presentation ? "true" : "false")") else {
            throw DraftUploadHttpError(statusCode: 0, message: "无效的上传地址。")
        }

        let boundary = "----ZhixuBoundary\(UUID().uuidString.replacingOccurrences(of: "-", with: ""))"
        let multipartURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("zhixu_mp_\(UUID().uuidString).tmp")
        do {
            try buildMultipartBodyFile(
                destinationURL: multipartURL,
                boundary: boundary,
                sourceFileURL: fileURL,
                displayName: displayName,
                mimeType: mimeType
            )
        } catch {
            try? FileManager.default.removeItem(at: multipartURL)
            throw error
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        request.setValue(auth.origin, forHTTPHeaderField: "Origin")
        if !auth.csrfToken.isEmpty {
            request.setValue(auth.csrfToken, forHTTPHeaderField: "X-CSRF-Token")
        }
        if !auth.cookieHeader.isEmpty {
            request.setValue(auth.cookieHeader, forHTTPHeaderField: "Cookie")
        }
        if let bodySize = (try? FileManager.default.attributesOfItem(atPath: multipartURL.path)[.size] as? NSNumber)?.int64Value, bodySize > 0 {
            request.setValue("\(bodySize)", forHTTPHeaderField: "Content-Length")
        }

        let uploader = ZhixuStreamingMultipartUploader(
            bridge: bridge,
            multipartBodyURL: multipartURL,
            onProgress: onProgress
        )
        return try await withCheckedThrowingContinuation { cont in
            uploader.continuation = cont
            let config = URLSessionConfiguration.ephemeral
            config.timeoutIntervalForRequest = 240
            config.timeoutIntervalForResource = 600
            config.httpShouldSetCookies = false
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            let sess = URLSession(configuration: config, delegate: uploader, delegateQueue: queue)
            uploader.session = sess
            let task = sess.uploadTask(with: request, fromFile: multipartURL)
            task.resume()
        }
    }

    private static func buildMultipartBodyFile(
        destinationURL: URL,
        boundary: String,
        sourceFileURL: URL,
        displayName: String,
        mimeType: String
    ) throws {
        FileManager.default.createFile(atPath: destinationURL.path, contents: nil, attributes: nil)
        let outHandle = try FileHandle(forWritingTo: destinationURL)
        defer { try? outHandle.close() }

        let safeName = displayName
            .replacingOccurrences(of: "\"", with: "_")
            .replacingOccurrences(of: "\r", with: "_")
            .replacingOccurrences(of: "\n", with: "_")
        let headerString =
            "--\(boundary)\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"\(safeName)\"\r\n" +
            "Content-Type: \(mimeType)\r\n\r\n"
        guard let headerData = headerString.data(using: .utf8),
              let footerData = "\r\n--\(boundary)--\r\n".data(using: .utf8) else {
            throw DraftUploadHttpError(statusCode: 0, message: "无法编码上传请求。")
        }
        try outHandle.write(contentsOf: headerData)

        let inHandle = try FileHandle(forReadingFrom: sourceFileURL)
        defer { try? inHandle.close() }
        while true {
            let chunk: Data? = try autoreleasepool {
                try inHandle.read(upToCount: 256 * 1024)
            }
            guard let chunk, !chunk.isEmpty else { break }
            try autoreleasepool {
                try outHandle.write(contentsOf: chunk)
            }
        }
        try outHandle.write(contentsOf: footerData)
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        didSendBodyData bytesSent: Int64,
        totalBytesSent: Int64,
        totalBytesExpectedToSend: Int64
    ) {
        let total = max(totalBytesExpectedToSend, 1)
        let sent = min(totalBytesSent, total)
        let progress = onProgress
        Task { @MainActor in
            progress(sent, total)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        responseData.append(data)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        defer {
            try? FileManager.default.removeItem(at: multipartBodyURL)
            session.finishTasksAndInvalidate()
            self.session = nil
        }
        guard let cont = continuation else { return }
        continuation = nil

        if let error {
            cont.resume(throwing: error)
            return
        }
        guard let http = task.response as? HTTPURLResponse else {
            cont.resume(throwing: DraftUploadHttpError(statusCode: 0, message: "服务器响应格式无效。"))
            return
        }
        if !(200..<300).contains(http.statusCode) {
            let rawText = String(data: responseData, encoding: .utf8) ?? ""
            let msg = bridge.formatUploadHttpError(statusCode: Int32(http.statusCode), rawBody: rawText)
            cont.resume(throwing: DraftUploadHttpError(statusCode: http.statusCode, message: msg))
            return
        }
        do {
            let payload = try JSONDecoder().decode(DraftUploadResultPayload.self, from: responseData)
            cont.resume(returning: payload)
        } catch {
            cont.resume(throwing: DraftUploadHttpError(statusCode: http.statusCode, message: "解析服务端上传响应失败。"))
        }
    }
}

private struct DeckNotesTarget: Identifiable {
    let item: IosPresentationItem
    var id: String { item.id }
}

private struct LocalPdfSheetTarget: Identifiable {
    let id = UUID()
    let title: String
    let path: String
}

private struct LocalHtmlSheetTarget: Identifiable {
    let id = UUID()
    let title: String
    let path: String
}

struct ZhixuPresentationsView: View {
    @ObservedObject var store: ZhixuStore
    @Binding var activeSpeaker: SpeakerRoute?
    @State private var activePreview: WebPreviewRoute? = nil
    @State private var busyItemId: String? = nil
    @State private var previewError: String? = nil
    @State private var noticeBanner: String? = nil
    @State private var notesTarget: DeckNotesTarget? = nil
    @State private var directPdfTarget: LocalPdfSheetTarget? = nil

    @State private var importState: IosPresentationImportState? = nil
    @State private var showPresentationImporter: Bool = false
    @State private var attachmentTargetDraft: IosPresentationItem? = nil
    @State private var showAttachmentImporter: Bool = false
    @State private var isUploadingAttachment: Bool = false
    @State private var attachmentBannerMessage: String? = nil
    @State private var kindFilter: String = "all" // "all" | "published" | "draft"
    @State private var searchQuery: String = ""
    @State private var showSearchBar: Bool = false
    @FocusState private var searchFocused: Bool

    private var hasDrafts: Bool { store.presentationsState.items.contains { $0.kind == "draft" } }
    private var hasPublished: Bool { store.presentationsState.items.contains { $0.kind == "published" } }

    private var filteredPresentationItems: [IosPresentationItem] {
        let byKind: [IosPresentationItem]
        if !(hasDrafts && hasPublished) || kindFilter == "all" {
            byKind = store.presentationsState.items
        } else {
            byKind = store.presentationsState.items.filter { $0.kind == kindFilter }
        }
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        if q.isEmpty { return byKind }
        return byKind.filter {
            $0.title.localizedCaseInsensitiveContains(q) ||
            $0.topic.localizedCaseInsensitiveContains(q) ||
            $0.statusLabel.localizedCaseInsensitiveContains(q)
        }
    }

    private static var presentationAllowedTypes: [UTType] {
        var list: [UTType] = [.pdf]
        if let pptx = UTType(filenameExtension: "pptx") { list.append(pptx) }
        if let ppt = UTType(filenameExtension: "ppt") { list.append(ppt) }
        return list
    }

    private var isUploadBusy: Bool {
        (importState?.isActive ?? false) || isUploadingAttachment
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if showSearchBar {
                    ZhixuInlineSearchBar(
                        text: $searchQuery,
                        placeholder: "搜索标题、主题或状态",
                        isFocused: $searchFocused,
                        onCancel: {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                showSearchBar = false
                            }
                        }
                    )
                    .padding(.horizontal, 16)
                    .padding(.top, 6)
                    .padding(.bottom, 6)
                    .background(Color.zhixuPaperBg)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }

                ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    if let currentImport = importState {
                        importStatusCard(currentImport)
                    }

                    if let attachmentBannerMessage, !attachmentBannerMessage.isEmpty {
                        HStack(spacing: 10) {
                            ProgressView()
                                .tint(Color.zhixuCinnabar)
                                .scaleEffect(0.85)
                            Text(attachmentBannerMessage)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .padding(12)
                        .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 14))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(Color.zhixuHairline, lineWidth: 0.7)
                        )
                    }

                    if let notice = noticeBanner, !notice.isEmpty {
                        HStack(spacing: 8) {
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(Color.zhixuLiveGreen)
                            Text(notice)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuLiveGreen)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            Button("关闭") { noticeBanner = nil }
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Color.zhixuLiveGreen)
                        }
                        .padding(12)
                        .background(Color.zhixuLiveGreenWash, in: RoundedRectangle(cornerRadius: 14))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(Color.zhixuLiveGreenBorder, lineWidth: 0.7)
                        )
                    }

                    if let err = previewError ?? store.presentationsState.error, !err.isEmpty {
                        HStack(spacing: 8) {
                            Image(systemName: "exclamationmark.circle")
                                .foregroundStyle(Color.zhixuCinnabar)
                            Text(err)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuCinnabar)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            if previewError != nil {
                                Button("关闭") { previewError = nil }
                                    .font(.system(size: 12, weight: .semibold))
                            }
                        }
                        .padding(12)
                        .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 14))
                    }

                    if store.presentationsState.isLoading {
                        ZhixuPresentationsSkeletonView()
                    } else if store.presentationsState.items.isEmpty {
                        VStack(spacing: 12) {
                            Image(systemName: "play.rectangle.on.rectangle")
                                .font(.system(size: 28))
                                .foregroundStyle(Color.zhixuInkSubtle)
                            Text("暂无演示文稿")
                                .font(.system(size: 14))
                                .foregroundStyle(Color.zhixuInkMuted)
                            if store.presentationsState.canImportPresentation {
                                Button {
                                    showPresentationImporter = true
                                } label: {
                                    Label("导入 PDF / PPT / PPTX", systemImage: "doc.badge.plus")
                                        .font(.system(size: 13.5, weight: .semibold))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 16)
                                        .padding(.vertical, 9)
                                        .background(Color.zhixuCinnabar, in: Capsule())
                                }
                                .buttonStyle(.plain)
                                .disabled(isUploadBusy)
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                    } else {
                        if hasDrafts && hasPublished {
                            HStack(spacing: 8) {
                                ForEach([("all", "全部"), ("published", "已发布"), ("draft", "草稿")], id: \.0) { key, label in
                                    let selected = kindFilter == key
                                    Button {
                                        ZhixuHaptics.selection()
                                        kindFilter = key
                                    } label: {
                                        Text(label)
                                            .font(.system(size: 12.5, weight: selected ? .semibold : .medium))
                                            .foregroundStyle(selected ? Color.zhixuPaperBg : Color.zhixuInkPrimary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 6)
                                            .background(selected ? Color.zhixuInkPrimary : Color.zhixuSheetWhite, in: Capsule())
                                            .overlay(Capsule().stroke(selected ? Color.zhixuInkPrimary : Color.zhixuHairline, lineWidth: 0.7))
                                    }
                                    .buttonStyle(.plain)
                                }
                                Spacer()
                            }
                        }
                        let shown = filteredPresentationItems
                        if shown.isEmpty {
                            ContentUnavailableView("未找到匹配的演示文稿", systemImage: "magnifyingglass")
                                .padding(.vertical, 32)
                        } else {
                            ForEach(shown, id: \.id) { item in
                                presentationCard(item)
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 22)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .scrollDismissesKeyboard(.interactively)
            .task(id: noticeBanner) {
                guard let current = noticeBanner, !current.isEmpty else { return }
                try? await Task.sleep(nanoseconds: 3_200_000_000)
                if noticeBanner == current {
                    withAnimation(.easeOut(duration: 0.2)) { noticeBanner = nil }
                }
            }
            .refreshable {
                store.bridge.refreshPresentations(initial: false)
                try? await Task.sleep(nanoseconds: 450_000_000)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("演示文稿")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    Button {
                        ZhixuHaptics.selection()
                        withAnimation(.easeInOut(duration: 0.2)) {
                            showSearchBar.toggle()
                        }
                        if showSearchBar {
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) {
                                searchFocused = true
                            }
                        } else {
                            searchFocused = false
                            searchQuery = ""
                        }
                    } label: {
                        Image(systemName: showSearchBar ? "magnifyingglass.circle.fill" : "magnifyingglass")
                            .foregroundStyle(showSearchBar ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                    }
                    .accessibilityLabel("搜索演示文稿")

                    if store.presentationsState.canImportPresentation {
                        Button {
                            showPresentationImporter = true
                        } label: {
                            Image(systemName: "doc.badge.plus")
                        }
                        .disabled(isUploadBusy)
                    }
                    Button {
                        store.bridge.refreshPresentations(initial: false)
                    } label: {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
            .background {
                Color.clear
                    .fileImporter(
                        isPresented: $showPresentationImporter,
                        allowedContentTypes: Self.presentationAllowedTypes,
                        allowsMultipleSelection: false
                    ) { result in
                        handlePickedPresentationFile(result)
                    }
                Color.clear
                    .fileImporter(
                        isPresented: $showAttachmentImporter,
                        allowedContentTypes: [.item],
                        allowsMultipleSelection: false
                    ) { result in
                        handlePickedDraftAttachment(result)
                    }
            }
            .fullScreenCover(item: $activePreview) { preview in
                ZhixuWebPreviewView(bridge: store.bridge, route: preview, keepScreenOn: true)
            }
            .sheet(item: $notesTarget) { target in
                ZhixuDeckNotesSheet(bridge: store.bridge, item: target.item)
            }
            .sheet(item: $directPdfTarget) { pdf in
                ZhixuLocalPdfSheetView(title: pdf.title, localPath: pdf.path)
            }
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
        }
    }

    @ViewBuilder
    private func importStatusCard(_ state: IosPresentationImportState) -> some View {
        let isError = state.phase == .error
        let isSuccess = state.phase == .success
        let borderColor: Color = isError
            ? .zhixuRedWashBorder
            : (isSuccess ? .zhixuLiveGreenBorder : .zhixuHairline)

        ZhixuEditorialCard(highlightBorder: state.isActive, borderColor: borderColor) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .center, spacing: 8) {
                    Image(systemName: isError ? "exclamationmark.triangle.fill" : (isSuccess ? "checkmark.circle.fill" : "doc.badge.arrow.up"))
                        .foregroundStyle(isError ? Color.zhixuCinnabar : (isSuccess ? Color.zhixuLiveGreen : Color.zhixuCinnabar))
                    Text(
                        isSuccess
                            ? (state.title.isEmpty ? state.fileName : state.title)
                            : state.fileName
                    )
                    .font(.zhixuSerif(15, weight: .bold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .lineLimit(1)
                    Spacer()
                    if !state.isActive {
                        Button("关闭") {
                            dismissImportState()
                        }
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Color.zhixuInkMuted)
                    }
                }

                switch state.phase {
                case .creatingDraft:
                    HStack(spacing: 8) {
                        ProgressView().tint(Color.zhixuCinnabar).scaleEffect(0.85)
                        Text("正在创建草稿…")
                            .font(.system(size: 12.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                case .uploading:
                    let total = max(state.totalBytes, 1)
                    let frac = min(max(Double(state.bytesUploaded) / Double(total), 0), 1)
                    let pct = Int(frac * 100)
                    VStack(alignment: .leading, spacing: 6) {
                        ProgressView(value: frac)
                            .tint(Color.zhixuCinnabar)
                        HStack {
                            Text("正在上传 \(pct)%")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                            Spacer()
                            Text("\(store.bridge.formatFileBytes(bytes: state.bytesUploaded)) / \(store.bridge.formatFileBytes(bytes: state.totalBytes))")
                                .font(.system(size: 11.5))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                    }
                case .converting:
                    HStack(spacing: 8) {
                        ProgressView().tint(Color.zhixuCinnabar).scaleEffect(0.85)
                        Text("正在转换演示…（最多支持 150 页，请稍候）")
                            .font(.system(size: 12.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                case .success:
                    let fmt = state.format.isEmpty ? "演示" : state.format.uppercased()
                    let pagesText = state.pages > 0 ? " · 共 \(state.pages) 页" : ""
                    Text("已导入（\(fmt)\(pagesText)），封面已由服务端生成。")
                        .font(.system(size: 12.5))
                        .foregroundStyle(Color.zhixuLiveGreen)

                    HStack(spacing: 10) {
                        Button {
                            let title = state.title.isEmpty ? state.fileName : state.title
                            activePreview = WebPreviewRoute(title: title, url: state.presentationUrl)
                        } label: {
                            Label("立即播放", systemImage: "play.fill")
                                .font(.system(size: 12.5, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        if !state.draftId.isEmpty {
                            Button {
                                let title = state.title.isEmpty ? state.fileName : state.title
                                startMobileSpeaker(
                                    kind: "draft",
                                    targetId: state.draftId,
                                    fallbackTitle: title,
                                    busyKey: "import_\(state.draftId)"
                                )
                            } label: {
                                Label("手机讲稿", systemImage: "iphone.radiowaves.left.and.right")
                                    .font(.system(size: 12.5, weight: .semibold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                            }
                            .buttonStyle(.plain)
                            .disabled(busyItemId != nil)
                        }
                        Spacer()
                    }
                case .error:
                    Text(state.errorMessage ?? "导入失败，请重试。")
                        .font(.system(size: 12.5))
                        .foregroundStyle(Color.zhixuCinnabar)
                    if state.cachedFileURL != nil {
                        Button {
                            retryPresentationImport()
                        } label: {
                            Label("重试导入", systemImage: "arrow.clockwise")
                                .font(.system(size: 12.5, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func stagePickedFile(from url: URL, subDir: String, requirePresentationExt: Bool) -> Result<StagedDraftUploadFile, DraftUploadHttpError> {
        let accessed = url.startAccessingSecurityScopedResource()
        defer {
            if accessed { url.stopAccessingSecurityScopedResource() }
        }

        let displayName = url.lastPathComponent.isEmpty
            ? (requirePresentationExt ? "presentation.pdf" : "attachment.bin")
            : url.lastPathComponent
        let ext = url.pathExtension.lowercased()
        if requirePresentationExt && !zhixuSupportedPresentationExts.contains(ext) {
            return .failure(DraftUploadHttpError(statusCode: 422, message: "仅支持导入 .pdf、.ppt 或 .pptx 文件。"))
        }

        let vals = try? url.resourceValues(forKeys: [.fileSizeKey])
        let attrSize = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?.int64Value ?? 0
        let rawSize = Int64(vals?.fileSize ?? 0)
        let resolvedSize = max(rawSize, attrSize)
        if resolvedSize > zhixuPresentationMaxBytes {
            return .failure(DraftUploadHttpError(statusCode: 413, message: "文件体积超过 200 MB 上限，无法上传。"))
        }

        let fm = FileManager.default
        let dir = fm.temporaryDirectory.appendingPathComponent(subDir, isDirectory: true)
        do {
            try fm.createDirectory(at: dir, withIntermediateDirectories: true)
            let dest = dir.appendingPathComponent("\(UUID().uuidString)_\(displayName)")
            if fm.fileExists(atPath: dest.path) {
                try fm.removeItem(at: dest)
            }
            try fm.copyItem(at: url, to: dest)
            let copiedSize = (try? fm.attributesOfItem(atPath: dest.path)[.size] as? NSNumber)?.int64Value ?? resolvedSize
            if copiedSize <= 0 {
                try? fm.removeItem(at: dest)
                return .failure(DraftUploadHttpError(statusCode: 400, message: "所选文件内容为空，无法上传。"))
            }
            if copiedSize > zhixuPresentationMaxBytes {
                try? fm.removeItem(at: dest)
                return .failure(DraftUploadHttpError(statusCode: 413, message: "文件体积超过 200 MB 上限，无法上传。"))
            }
            return .success(StagedDraftUploadFile(
                localURL: dest,
                displayName: displayName,
                fileSizeBytes: copiedSize,
                mimeType: mimeTypeForExtension(ext)
            ))
        } catch {
            return .failure(DraftUploadHttpError(statusCode: 0, message: "无法读取所选文件：\(error.localizedDescription)"))
        }
    }

    private func mimeTypeForExtension(_ ext: String) -> String {
        switch ext.lowercased() {
        case "pdf":
            return "application/pdf"
        case "ppt":
            return "application/vnd.ms-powerpoint"
        case "pptx":
            return "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        default:
            return UTType(filenameExtension: ext)?.preferredMIMEType ?? "application/octet-stream"
        }
    }

    private func handlePickedPresentationFile(_ result: Result<[URL], Error>) {
        guard !isUploadBusy else { return }
        switch result {
        case .failure(let err):
            previewError = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            if let old = importState?.cachedFileURL {
                try? FileManager.default.removeItem(at: old)
            }
            switch stagePickedFile(from: url, subDir: "zhixu_presentation_imports", requirePresentationExt: true) {
            case .failure(let err):
                importState = IosPresentationImportState(
                    phase: .error,
                    fileName: url.lastPathComponent.isEmpty ? "所选演示文件" : url.lastPathComponent,
                    errorMessage: err.message
                )
            case .success(let staged):
                Task { @MainActor in
                    await executePresentationImport(staged: staged, reuseDraftId: nil)
                }
            }
        }
    }

    private func retryPresentationImport() {
        guard let current = importState, !current.isActive, !isUploadingAttachment else { return }
        guard let cachedURL = current.cachedFileURL,
              FileManager.default.fileExists(atPath: cachedURL.path) else {
            importState?.errorMessage = "临时文件已失效，请重新选择文件上传。"
            return
        }
        let staged = StagedDraftUploadFile(
            localURL: cachedURL,
            displayName: current.fileName,
            fileSizeBytes: max(current.fileSizeBytes, 1),
            mimeType: current.mimeType
        )
        let reuse = current.draftId.isEmpty ? nil : current.draftId
        Task { @MainActor in
            await executePresentationImport(staged: staged, reuseDraftId: reuse)
        }
    }

    private func dismissImportState() {
        guard let current = importState, !current.isActive else { return }
        if let old = current.cachedFileURL {
            try? FileManager.default.removeItem(at: old)
        }
        importState = nil
    }

    @MainActor
    private func executePresentationImport(staged: StagedDraftUploadFile, reuseDraftId: String?) async {
        guard !(importState?.isActive ?? false) else { return }
        previewError = nil
        noticeBanner = nil
        var workingDraftId = reuseDraftId ?? ""
        importState = IosPresentationImportState(
            phase: workingDraftId.isEmpty ? .creatingDraft : .uploading,
            fileName: staged.displayName,
            fileSizeBytes: staged.fileSizeBytes,
            totalBytes: staged.fileSizeBytes,
            draftId: workingDraftId,
            cachedFileURL: staged.localURL,
            mimeType: staged.mimeType
        )

        do {
            if workingDraftId.isEmpty {
                workingDraftId = try await createEmptyDraftId()
            }
            importState?.draftId = workingDraftId
            importState?.phase = .uploading
            importState?.bytesUploaded = 0
            importState?.totalBytes = staged.fileSizeBytes

            let auth = try await loadUploadAuthSnapshot()
            let res = try await ZhixuStreamingMultipartUploader.upload(
                bridge: store.bridge,
                auth: auth,
                draftId: workingDraftId,
                fileURL: staged.localURL,
                displayName: staged.displayName,
                mimeType: staged.mimeType,
                presentation: true
            ) { sent, total in
                guard var current = self.importState, current.isActive else { return }
                current.bytesUploaded = sent
                current.totalBytes = total
                if sent >= total {
                    current.phase = .converting
                } else {
                    current.phase = .uploading
                }
                self.importState = current
            }

            try? FileManager.default.removeItem(at: staged.localURL)
            let rawUrl = (res.presentation_url?.isEmpty == false)
                ? res.presentation_url!
                : "/present/draft/\(workingDraftId)"
            let fullUrl = store.bridge.resolveUrl(pathOrUrl: rawUrl)
            let fallbackTitle = URL(fileURLWithPath: staged.displayName).deletingPathExtension().lastPathComponent
            let resolvedTitle = (res.meta?.title?.isEmpty == false)
                ? res.meta!.title!
                : (fallbackTitle.isEmpty ? "导入的演示" : fallbackTitle)

            importState = IosPresentationImportState(
                phase: .success,
                fileName: staged.displayName,
                fileSizeBytes: staged.fileSizeBytes,
                bytesUploaded: staged.fileSizeBytes,
                totalBytes: staged.fileSizeBytes,
                draftId: workingDraftId,
                title: resolvedTitle,
                format: res.imported?.format ?? "",
                pages: res.imported?.pages ?? 0,
                presentationUrl: fullUrl,
                cachedFileURL: nil,
                mimeType: staged.mimeType
            )
            store.bridge.refreshPresentations(initial: false)
        } catch {
            let discardDraftId: Bool = {
                if let http = error as? DraftUploadHttpError {
                    return http.statusCode == 404 || http.statusCode == 409
                }
                return false
            }()
            importState = IosPresentationImportState(
                phase: .error,
                fileName: staged.displayName,
                fileSizeBytes: staged.fileSizeBytes,
                draftId: discardDraftId ? "" : workingDraftId,
                errorMessage: error.localizedDescription,
                cachedFileURL: staged.localURL,
                mimeType: staged.mimeType
            )
        }
    }

    private func handlePickedDraftAttachment(_ result: Result<[URL], Error>) {
        let target = attachmentTargetDraft
        attachmentTargetDraft = nil
        guard let item = target, item.kind == "draft", !isUploadBusy else { return }

        switch result {
        case .failure(let err):
            previewError = err.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            switch stagePickedFile(from: url, subDir: "zhixu_draft_attachments", requirePresentationExt: false) {
            case .failure(let err):
                previewError = err.message
            case .success(let staged):
                Task { @MainActor in
                    await executeDraftAttachmentUpload(item: item, staged: staged)
                }
            }
        }
    }

    @MainActor
    private func executeDraftAttachmentUpload(item: IosPresentationItem, staged: StagedDraftUploadFile) async {
        guard !isUploadBusy else {
            try? FileManager.default.removeItem(at: staged.localURL)
            return
        }
        isUploadingAttachment = true
        previewError = nil
        noticeBanner = nil
        attachmentBannerMessage = "正在为「\(item.title)」上传附件「\(staged.displayName)」…"
        defer {
            try? FileManager.default.removeItem(at: staged.localURL)
            isUploadingAttachment = false
            attachmentBannerMessage = nil
        }

        do {
            let auth = try await loadUploadAuthSnapshot()
            _ = try await ZhixuStreamingMultipartUploader.upload(
                bridge: store.bridge,
                auth: auth,
                draftId: item.targetId,
                fileURL: staged.localURL,
                displayName: staged.displayName,
                mimeType: staged.mimeType,
                presentation: false
            ) { sent, total in
                let pct = Int((Double(sent) / Double(max(total, 1))) * 100)
                if sent >= total {
                    self.attachmentBannerMessage = "正在处理附件「\(staged.displayName)」…"
                } else {
                    self.attachmentBannerMessage = "正在上传附件「\(staged.displayName)」 \(pct)%"
                }
            }
            noticeBanner = "已为「\(item.title)」添加附件「\(staged.displayName)」"
            store.bridge.refreshPresentations(initial: false)
        } catch {
            previewError = error.localizedDescription
        }
    }

    private func createEmptyDraftId() async throws -> String {
        try await withCheckedThrowingContinuation { cont in
            store.bridge.createEmptyDraftAsync(
                onSuccess: { draftId in
                    cont.resume(returning: draftId)
                },
                onError: { msg in
                    cont.resume(throwing: DraftUploadHttpError(statusCode: 0, message: msg))
                }
            )
        }
    }

    private func loadUploadAuthSnapshot() async throws -> IosUploadAuthSnapshot {
        try await withCheckedThrowingContinuation { cont in
            store.bridge.loadUploadAuthSnapshotAsync(
                onSuccess: { snapshot in
                    cont.resume(returning: snapshot)
                },
                onError: { msg in
                    cont.resume(throwing: DraftUploadHttpError(statusCode: 0, message: msg))
                }
            )
        }
    }

    private func startMobileSpeaker(kind: String, targetId: String, fallbackTitle: String, busyKey: String) {
        guard busyItemId == nil else { return }
        busyItemId = busyKey
        previewError = nil
        store.bridge.startSpeakerSessionAsync(
            kind: kind,
            targetId: targetId,
            onSuccess: { res in
                Task { @MainActor in
                    busyItemId = nil
                    let resolvedTitle = res.title.isEmpty ? fallbackTitle : res.title
                    activeSpeaker = SpeakerRoute(sid: res.id, title: resolvedTitle)
                }
            },
            onError: { msg in
                Task { @MainActor in
                    busyItemId = nil
                    previewError = msg
                }
            }
        )
    }

    private func openInteractivePreview(_ item: IosPresentationItem) {
        guard busyItemId == nil else { return }
        busyItemId = item.id
        previewError = nil
        store.bridge.resolvePresentationPreviewAsync(
            item: item,
            onReady: { url in
                Task { @MainActor in
                    busyItemId = nil
                    activePreview = WebPreviewRoute(title: item.title, url: url)
                }
            },
            onError: { msg in
                Task { @MainActor in
                    busyItemId = nil
                    previewError = msg
                }
            }
        )
    }

    private func openStandalonePdfNotes(_ item: IosPresentationItem) {
        guard let url = item.notesPdfUrl, !url.isEmpty, busyItemId == nil else { return }
        busyItemId = item.id
        previewError = nil
        let pdfNote = IosDeckPdfNote(
            key: "standalone_\(item.targetId)",
            name: "\(item.title) · 讲稿 PDF",
            pages: nil,
            localPath: nil,
            directUrl: url
        )
        store.bridge.ensureDeckPdfNotePathAsync(
            pdfNote: pdfNote,
            onSuccess: { path in
                Task { @MainActor in
                    busyItemId = nil
                    directPdfTarget = LocalPdfSheetTarget(title: "\(item.title) · 讲稿 PDF", path: path)
                }
            },
            onError: { msg in
                Task { @MainActor in
                    busyItemId = nil
                    previewError = msg
                }
            }
        )
    }

    @ViewBuilder
    private func deckActionMenuItems(_ item: IosPresentationItem) -> some View {
        Button {
            openInteractivePreview(item)
        } label: {
            Label("实时交互预览", systemImage: "eye")
        }

        if let live = item.liveSession {
            Button {
                activeSpeaker = SpeakerRoute(
                    sid: live.id,
                    title: live.title.isEmpty ? item.title : live.title
                )
            } label: {
                Label("进入同步讲稿", systemImage: "dot.radiowaves.left.and.right")
            }
        } else {
            Button {
                startMobileSpeaker(
                    kind: item.kind,
                    targetId: item.targetId,
                    fallbackTitle: item.title,
                    busyKey: item.id
                )
            } label: {
                Label("开启手机讲稿", systemImage: "iphone.radiowaves.left.and.right")
            }
        }

        Button {
            notesTarget = DeckNotesTarget(item: item)
        } label: {
            Label("查看讲稿", systemImage: "book.pages")
        }

        if let notesPdf = item.notesPdfUrl, !notesPdf.isEmpty {
            Button {
                openStandalonePdfNotes(item)
            } label: {
                Label("查看讲稿 PDF", systemImage: "doc.text")
            }
        }

        if item.kind == "draft" {
            Divider()
            Button {
                attachmentTargetDraft = item
                showAttachmentImporter = true
            } label: {
                Label("添加附件", systemImage: "paperclip")
            }
            .disabled(isUploadBusy)
        }
    }

    private func presentationCard(_ item: IosPresentationItem) -> some View {
        let isBusy = busyItemId == item.id
        return ZhixuEditorialCard(highlightBorder: item.liveSession != nil) {
            VStack(alignment: .leading, spacing: 10) {
                // 16:9 Slide Cover Preview (authenticated via Ktor, strictly clipped)
                Color.zhixuPanelBg
                    .aspectRatio(16.0 / 9.0, contentMode: .fit)
                    .frame(maxWidth: .infinity)
                    .overlay {
                        if !item.coverUrl.isEmpty {
                            ZhixuAuthImage(bridge: store.bridge, url: item.coverUrl) {
                                VStack(spacing: 6) {
                                    Image(systemName: "play.rectangle.on.rectangle")
                                        .font(.system(size: 26))
                                        .foregroundStyle(Color.zhixuInkSubtle.opacity(0.65))
                                    Text(item.title)
                                        .font(.zhixuSerif(13, weight: .bold))
                                        .foregroundStyle(Color.zhixuInkMuted)
                                        .lineLimit(1)
                                        .padding(.horizontal, 16)
                                }
                                .frame(maxWidth: .infinity, maxHeight: .infinity)
                            }
                        } else {
                            VStack(spacing: 6) {
                                Image(systemName: "play.rectangle.on.rectangle")
                                    .font(.system(size: 26))
                                    .foregroundStyle(Color.zhixuInkSubtle.opacity(0.65))
                                Text(item.title)
                                    .font(.zhixuSerif(13, weight: .bold))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                    .lineLimit(1)
                                    .padding(.horizontal, 16)
                            }
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                        }
                    }
                    .overlay(alignment: .top) {
                        HStack(spacing: 8) {
                            if let live = item.liveSession {
                                ZhixuPillBadge(
                                    label: "电脑播放中 · 第 \(live.page + 1)/\(max(live.total, 1)) 页",
                                    background: .zhixuLiveGreenWash,
                                    foreground: .zhixuLiveGreen,
                                    dotColor: .zhixuLiveGreen,
                                    pulseDot: true
                                )
                            }
                            Spacer()
                            if !item.topic.isEmpty {
                                Text(item.topic)
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                                    .padding(.horizontal, 9)
                                    .padding(.vertical, 4)
                                    .background(Color.zhixuPaperBg.opacity(0.92), in: Capsule())
                            }
                        }
                        .padding(8)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(Color.zhixuHairline, lineWidth: 0.7)
                    )

                // Title + Metadata Row + Native More Menu
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(item.title)
                            .font(.zhixuSerif(16.5, weight: .bold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)

                        let sub = [item.date, item.statusLabel].filter { !$0.isEmpty }.joined(separator: " · ")
                        Text(sub)
                            .font(.system(size: 12))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    if isBusy {
                        ProgressView()
                            .tint(Color.zhixuCinnabar)
                            .scaleEffect(0.85)
                    } else {
                        Menu {
                            deckActionMenuItems(item)
                        } label: {
                            Image(systemName: "ellipsis.circle")
                                .font(.system(size: 18))
                                .foregroundStyle(Color.zhixuInkMuted)
                                .frame(width: 34, height: 34)
                                .contentShape(Circle())
                        }

                        if item.liveSession == nil {
                            Image(systemName: "chevron.right")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                    }
                }

                // Live deck quick actions
                if let live = item.liveSession {
                    HStack(spacing: 10) {
                        Button {
                            activeSpeaker = SpeakerRoute(
                                sid: live.id,
                                title: live.title.isEmpty ? item.title : live.title
                            )
                        } label: {
                            Label("同步讲稿", systemImage: "play.rectangle")
                                .font(.system(size: 12.5, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 13)
                                .padding(.vertical, 8)
                                .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        Spacer()

                        Button {
                            openInteractivePreview(item)
                        } label: {
                            Label("实时预览", systemImage: "eye")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 7)
                                .background(Color.zhixuPanelBg, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .contentShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        .onTapGesture {
            if let live = item.liveSession {
                activeSpeaker = SpeakerRoute(
                    sid: live.id,
                    title: live.title.isEmpty ? item.title : live.title
                )
            } else {
                openInteractivePreview(item)
            }
        }
        .contextMenu {
            deckActionMenuItems(item)
        }
    }
}

// MARK: - Native iOS Deck Notes Viewer Sheet (Built-in Slides + PDF Notes + HTML/Doc Notes)

private struct ZhixuDeckNotesSheet: View {
    let bridge: ZhixuIosBridge
    let item: IosPresentationItem
    @Environment(\.dismiss) private var dismiss

    @State private var isLoading = true
    @State private var bundle: IosDeckNotesBundle? = nil
    @State private var errorMsg: String? = nil
    @State private var fontSize: CGFloat = 16
    @State private var openingPdfKey: String? = nil
    @State private var activePdf: LocalPdfSheetTarget? = nil
    @State private var activeHtml: LocalHtmlSheetTarget? = nil
    @State private var shareItem: ZhixuShareItem? = nil

    private func docFormatTag(_ format: String) -> String {
        switch format.lowercased() {
        case "docx": return "Word"
        case "markdown": return "MD"
        case "text": return "TXT"
        default: return "HTML"
        }
    }

    var body: some View {
        NavigationStack {
            Group {
                if isLoading {
                    VStack(spacing: 12) {
                        ProgressView().tint(Color.zhixuCinnabar)
                        Text("正在读取逐页讲稿与关联文档…")
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color.zhixuPaperBg.ignoresSafeArea())
                } else if let errorMsg {
                    VStack(spacing: 14) {
                        Image(systemName: "exclamationmark.triangle")
                            .font(.system(size: 28))
                            .foregroundStyle(Color.zhixuCinnabar)
                        Text(errorMsg)
                            .font(.system(size: 13.5))
                            .foregroundStyle(Color.zhixuCinnabar)
                            .multilineTextAlignment(.center)
                        Button("重试加载") { loadNotes() }
                            .buttonStyle(.borderedProminent)
                            .tint(Color.zhixuCinnabar)
                    }
                    .padding(24)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color.zhixuPaperBg.ignoresSafeArea())
                } else if let bundle {
                    let hasSlides = !bundle.slides.isEmpty
                    let hasPdfs = !bundle.pdfNotes.isEmpty
                    let hasHtmls = !bundle.htmlNotes.isEmpty

                    if !hasSlides && !hasPdfs && !hasHtmls {
                        ContentUnavailableView(
                            "暂无关联讲稿",
                            systemImage: "book.pages",
                            description: Text("未发现该演示文稿关联的逐页讲稿、PDF 或文档讲稿。")
                        )
                        .background(Color.zhixuPaperBg.ignoresSafeArea())
                    } else {
                        List {
                            if hasPdfs {
                                Section("PDF 讲稿文件（\(bundle.pdfNotes.count)）") {
                                    ForEach(bundle.pdfNotes, id: \.key) { pdf in
                                        Button {
                                            openPdfNote(pdf)
                                        } label: {
                                            HStack(spacing: 12) {
                                                Group {
                                                    if openingPdfKey == pdf.key {
                                                        ProgressView().scaleEffect(0.8)
                                                    } else {
                                                        Image(systemName: "doc.richtext")
                                                            .foregroundStyle(Color.zhixuCinnabar)
                                                    }
                                                }
                                                .frame(width: 24)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(pdf.name)
                                                        .font(.system(size: 14.5, weight: .semibold))
                                                        .foregroundStyle(Color.zhixuInkPrimary)
                                                        .lineLimit(2)
                                                    if let pages = pdf.pages {
                                                        Text("共 \(pages.intValue) 页 · 点击原生阅读")
                                                            .font(.system(size: 12))
                                                            .foregroundStyle(Color.zhixuInkMuted)
                                                    } else {
                                                        Text("点击用 PDFKit 打开")
                                                            .font(.system(size: 12))
                                                            .foregroundStyle(Color.zhixuInkMuted)
                                                    }
                                                }
                                                Spacer()
                                                Image(systemName: "chevron.right")
                                                    .font(.system(size: 12, weight: .semibold))
                                                    .foregroundStyle(Color.zhixuInkSubtle)
                                            }
                                        }
                                        .disabled(openingPdfKey != nil)
                                    }
                                }
                            }

                            if hasHtmls {
                                Section("文档讲稿（\(bundle.htmlNotes.count)）") {
                                    ForEach(bundle.htmlNotes, id: \.key) { doc in
                                        Button {
                                            activeHtml = LocalHtmlSheetTarget(
                                                title: "\(item.title) · \(doc.name)",
                                                path: doc.localPath
                                            )
                                        } label: {
                                            HStack(spacing: 12) {
                                                Text(docFormatTag(doc.format))
                                                    .font(.system(size: 10.5, weight: .bold))
                                                    .foregroundStyle(Color.zhixuCinnabar)
                                                    .padding(.horizontal, 6)
                                                    .padding(.vertical, 3)
                                                    .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 6))
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(doc.name)
                                                        .font(.system(size: 14.5, weight: .semibold))
                                                        .foregroundStyle(Color.zhixuInkPrimary)
                                                        .lineLimit(2)
                                                    Text("点击阅读文档讲稿")
                                                        .font(.system(size: 12))
                                                        .foregroundStyle(Color.zhixuInkMuted)
                                                }
                                                Spacer()
                                                Image(systemName: "chevron.right")
                                                    .font(.system(size: 12, weight: .semibold))
                                                    .foregroundStyle(Color.zhixuInkSubtle)
                                            }
                                        }
                                    }
                                }
                            }

                            if hasSlides {
                                Section("逐页内置讲稿（\(bundle.slides.count) 页）") {
                                    ForEach(Array(bundle.slides.enumerated()), id: \.offset) { idx, slide in
                                        VStack(alignment: .leading, spacing: 6) {
                                            HStack(spacing: 6) {
                                                Text("P\(idx + 1)")
                                                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                                                    .foregroundStyle(Color.zhixuCinnabar)
                                                    .padding(.horizontal, 6)
                                                    .padding(.vertical, 2)
                                                    .background(Color.zhixuRedWash, in: Capsule())
                                                Text(slide.title.isEmpty ? "第 \(idx + 1) 页" : slide.title)
                                                    .font(.system(size: 14, weight: .semibold))
                                                    .foregroundStyle(Color.zhixuInkPrimary)
                                            }
                                            let bodyText = slide.notes.trimmingCharacters(in: .whitespacesAndNewlines)
                                            Text(bodyText.isEmpty ? "本页暂无讲稿。" : bodyText)
                                                .font(.system(size: fontSize))
                                                .lineSpacing(fontSize * 0.4)
                                                .foregroundStyle(bodyText.isEmpty ? Color.zhixuInkMuted : Color.zhixuInkPrimary)
                                                .textSelection(.enabled)
                                        }
                                        .padding(.vertical, 4)
                                    }
                                }
                            }
                        }
                        .listStyle(.insetGrouped)
                        .scrollContentBackground(.hidden)
                        .background(Color.zhixuPaperBg.ignoresSafeArea())
                    }
                }
            }
            .navigationTitle(item.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    if let bundle, !bundle.slides.isEmpty {
                        Menu {
                            Button {
                                fontSize = max(13, fontSize - 1.5)
                            } label: {
                                Label("字号缩小 (A−)", systemImage: "textformat.size.smaller")
                            }
                            Button {
                                fontSize = min(24, fontSize + 1.5)
                            } label: {
                                Label("字号放大 (A+)", systemImage: "textformat.size.larger")
                            }
                            if bundle.slides.contains(where: { !$0.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }) {
                                Divider()
                                Button {
                                    exportMarkdownNotes(bundle.slides)
                                } label: {
                                    Label("导出 Markdown 讲稿", systemImage: "square.and.arrow.up")
                                }
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                        }
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .fontWeight(.semibold)
                }
            }
            .sheet(item: $activePdf) { pdf in
                ZhixuLocalPdfSheetView(title: pdf.title, localPath: pdf.path)
            }
            .sheet(item: $activeHtml) { html in
                ZhixuLocalHtmlNoteView(bridge: bridge, title: html.title, localPath: html.path)
            }
            .sheet(item: $shareItem) { share in
                ZhixuActivityShareSheet(items: share.items)
            }
            .onAppear { loadNotes() }
        }
    }

    private func loadNotes() {
        isLoading = true
        errorMsg = nil
        bridge.loadDeckSpeakerNotesAsync(
            item: item,
            onSuccess: { loaded in
                Task { @MainActor in
                    self.bundle = loaded
                    self.isLoading = false
                    let hasText = loaded.slides.contains { !$0.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
                    if !hasText && loaded.pdfNotes.count == 1 && loaded.htmlNotes.isEmpty {
                        self.openPdfNote(loaded.pdfNotes[0])
                    } else if !hasText && loaded.pdfNotes.isEmpty && loaded.htmlNotes.count == 1 {
                        let only = loaded.htmlNotes[0]
                        self.activeHtml = LocalHtmlSheetTarget(title: "\(item.title) · \(only.name)", path: only.localPath)
                    }
                }
            },
            onError: { err in
                Task { @MainActor in
                    self.errorMsg = err
                    self.isLoading = false
                }
            }
        )
    }

    private func openPdfNote(_ pdf: IosDeckPdfNote) {
        openingPdfKey = pdf.key
        bridge.ensureDeckPdfNotePathAsync(
            pdfNote: pdf,
            onSuccess: { path in
                Task { @MainActor in
                    openingPdfKey = nil
                    activePdf = LocalPdfSheetTarget(title: "\(item.title) · \(pdf.name)", path: path)
                }
            },
            onError: { err in
                Task { @MainActor in
                    openingPdfKey = nil
                    errorMsg = err
                }
            }
        )
    }

    private func exportMarkdownNotes(_ slides: [SpeakerSlide]) {
        let md = bridge.buildDeckNotesMarkdown(title: item.title, slides: slides)
        let safe = item.title
            .replacingOccurrences(of: "[/\\\\:*?\"<>|\\n\\r]+", with: "_", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let base = safe.isEmpty ? "deck_notes" : String(safe.prefix(40))
        let dest = FileManager.default.temporaryDirectory.appendingPathComponent("\(base)_讲稿.md")
        if (try? md.write(to: dest, atomically: true, encoding: .utf8)) != nil {
            shareItem = ZhixuShareItem(items: [dest])
        }
    }
}

private struct ZhixuLocalPdfSheetView: View {
    let title: String
    let localPath: String
    @Environment(\.dismiss) private var dismiss
    @State private var currentPage: Int = 1
    @State private var pageCount: Int = 0
    @State private var jumpTargetPage: Int? = nil
    @State private var jumpNonce: Int = 0
    @State private var shareItem: ZhixuShareItem? = nil

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottom) {
                Color.zhixuPaperBg.ignoresSafeArea()
                PDFKitRepresentable(
                    filePath: localPath,
                    currentPage: $currentPage,
                    pageCount: $pageCount,
                    targetPage: jumpTargetPage,
                    jumpNonce: jumpNonce
                )
                    .ignoresSafeArea(.container, edges: .bottom)
                if pageCount > 0 {
                    HStack(spacing: 4) {
                        Button {
                            let target = max(1, currentPage - 1)
                            guard target != currentPage else { return }
                            ZhixuHaptics.selection()
                            jumpTargetPage = target
                            jumpNonce += 1
                        } label: {
                            Image(systemName: "chevron.left")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(currentPage > 1 ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                                .frame(width: 30, height: 30)
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .disabled(currentPage <= 1)
                        .accessibilityLabel("上一页")

                        Text("\(currentPage) / \(pageCount)")
                            .font(.system(size: 12.5, weight: .semibold, design: .monospaced))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .padding(.horizontal, 8)

                        Button {
                            let target = min(pageCount, currentPage + 1)
                            guard target != currentPage else { return }
                            ZhixuHaptics.selection()
                            jumpTargetPage = target
                            jumpNonce += 1
                        } label: {
                            Image(systemName: "chevron.right")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(currentPage < pageCount ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                                .frame(width: 30, height: 30)
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .disabled(currentPage >= pageCount)
                        .accessibilityLabel("下一页")
                    }
                    .padding(.horizontal, 6)
                    .padding(.vertical, 3)
                    .zhixuLiquidGlass(in: Capsule(), interactive: true)
                    .padding(.bottom, 16)
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        if let url = ZhixuShareHelper.prepareSharePdfUrl(sourcePath: localPath, title: title) {
                            shareItem = ZhixuShareItem(items: [url])
                        }
                    } label: {
                        Image(systemName: "square.and.arrow.up")
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                }
            }
            .sheet(item: $shareItem) { share in
                ZhixuActivityShareSheet(items: share.items)
            }
        }
    }
}

private struct ZhixuLocalHtmlNoteView: View {
    let bridge: ZhixuIosBridge
    let title: String
    let localPath: String
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @State private var fontSp: Float = 18.0
    @State private var scrollTopNonce: Int = 0

    var body: some View {
        NavigationStack {
            let raw = (try? String(contentsOfFile: localPath, encoding: .utf8)) ?? ""
            let isDark = colorScheme == .dark
            let prepared = bridge.prepareSpeakerHtml(rawHtml: raw, isDark: isDark)
            SpeakerHtmlWebViewRepresentable(
                bridge: bridge,
                preparedHtml: prepared,
                docKey: "\(localPath)_\(isDark)",
                isDark: isDark,
                fontSp: fontSp,
                activeAnchor: nil,
                jumpNonce: 0,
                scrollTopNonce: scrollTopNonce
            )
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Button { fontSp = max(14, fontSp - 1.5) } label: {
                            Label("字号缩小 (A−)", systemImage: "textformat.size.smaller")
                        }
                        Button { fontSp = min(26, fontSp + 1.5) } label: {
                            Label("字号放大 (A+)", systemImage: "textformat.size.larger")
                        }
                        Button { scrollTopNonce += 1 } label: {
                            Label("回到顶部", systemImage: "arrow.up.to.line")
                        }
                    } label: {
                        Image(systemName: "textformat.size")
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                }
            }
        }
    }
}

// MARK: - Library Tab

struct ZhixuLibraryView: View {
    @ObservedObject var store: ZhixuStore
    @State private var showNewCategoryAlert = false
    @State private var newCategoryName = ""
    @State private var renamingRow: LibraryPaperRow? = nil
    @State private var renameDraft = ""
    @State private var shareItem: ZhixuShareItem? = nil
    @FocusState private var searchFocused: Bool

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12, pinnedViews: [.sectionHeaders]) {
                    ZhixuInlineSearchBar(
                        text: Binding(
                            get: { store.libraryState.searchQuery },
                            set: { store.bridge.libraryController.updateSearchQuery(query: $0) }
                        ),
                        placeholder: "搜索论文标题或分类",
                        isFocused: $searchFocused
                    )
                    .padding(.horizontal, 16)
                    .padding(.top, 4)

                    Section {
                    // Active filter/sort chips (shown ONLY when non-default; 0pt height otherwise)
                    let hasActiveFilter = !store.libraryState.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                        store.libraryState.selectedCategoryId != nil ||
                        store.libraryState.onlyOffline ||
                        store.libraryState.onlyBookmarked
                    let hasMenuFilterOrSort = store.libraryState.onlyOffline ||
                        store.libraryState.onlyBookmarked ||
                        store.libraryState.sortMode != .recentRead
                    if hasMenuFilterOrSort {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                if store.libraryState.onlyOffline {
                                    Button {
                                        ZhixuHaptics.selection()
                                        store.bridge.libraryController.toggleOnlyOffline()
                                    } label: {
                                        HStack(spacing: 4) {
                                            Text("仅离线")
                                            Image(systemName: "xmark")
                                                .font(.system(size: 9.5, weight: .bold))
                                        }
                                        .font(.system(size: 11.5, weight: .semibold))
                                        .foregroundStyle(Color.zhixuCinnabar)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 4.5)
                                        .background(Color.zhixuRedWash, in: Capsule())
                                        .overlay(Capsule().stroke(Color.zhixuRedWashBorder, lineWidth: 0.6))
                                    }
                                    .buttonStyle(.plain)
                                }
                                if store.libraryState.onlyBookmarked {
                                    Button {
                                        ZhixuHaptics.selection()
                                        store.bridge.libraryController.toggleOnlyBookmarked()
                                    } label: {
                                        HStack(spacing: 4) {
                                            Text("仅收藏")
                                            Image(systemName: "xmark")
                                                .font(.system(size: 9.5, weight: .bold))
                                        }
                                        .font(.system(size: 11.5, weight: .semibold))
                                        .foregroundStyle(Color.zhixuCinnabar)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 4.5)
                                        .background(Color.zhixuRedWash, in: Capsule())
                                        .overlay(Capsule().stroke(Color.zhixuRedWashBorder, lineWidth: 0.6))
                                    }
                                    .buttonStyle(.plain)
                                }
                                if store.libraryState.sortMode != .recentRead {
                                    Button {
                                        ZhixuHaptics.selection()
                                        store.bridge.libraryController.setSortMode(mode: .recentRead)
                                    } label: {
                                        HStack(spacing: 4) {
                                            Text("排序：\(store.libraryState.sortMode.label)")
                                            Image(systemName: "xmark")
                                                .font(.system(size: 9.5, weight: .bold))
                                        }
                                        .font(.system(size: 11.5, weight: .semibold))
                                        .foregroundStyle(Color.zhixuInkPrimary)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 4.5)
                                        .background(Color.zhixuSheetWhite, in: Capsule())
                                        .overlay(Capsule().stroke(Color.zhixuHairline, lineWidth: 0.6))
                                    }
                                    .buttonStyle(.plain)
                                }
                                Text("\(store.libraryState.filteredPapers.count)/\(store.libraryState.allPapers.count)")
                                    .font(.system(size: 11, weight: .medium, design: .monospaced))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                    .padding(.leading, 2)
                            }
                            .padding(.horizontal, 16)
                        }
                    }

                    if let notice = store.libraryState.notice, !notice.isEmpty {
                        HStack {
                            Text(notice)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuLiveGreen)
                            Spacer()
                            Button("好") { store.bridge.libraryController.clearNotice() }
                                .font(.system(size: 12, weight: .semibold))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Color.zhixuLiveGreenWash, in: RoundedRectangle(cornerRadius: 12))
                        .padding(.horizontal, 16)
                    }

                    if let err = store.libraryState.error, !err.isEmpty {
                        HStack {
                            Text(err)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuCinnabar)
                            Spacer()
                            Button("关闭") { store.bridge.libraryController.clearError() }
                                .font(.system(size: 12, weight: .semibold))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 12))
                        .padding(.horizontal, 16)
                    }

                    let rows = store.libraryState.filteredPapers
                    if store.libraryState.isLoading {
                        ZhixuLibrarySkeletonView()
                    } else if rows.isEmpty {
                        VStack(spacing: 10) {
                            Image(systemName: "books.vertical")
                                .font(.system(size: 28))
                                .foregroundStyle(Color.zhixuInkSubtle)
                            Text("暂无匹配的文献")
                                .font(.system(size: 14))
                                .foregroundStyle(Color.zhixuInkMuted)
                            if hasActiveFilter {
                                Button("清除筛选") {
                                    ZhixuHaptics.selection()
                                    store.bridge.libraryController.clearAllFilters()
                                }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuCinnabar)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 7)
                                .background(Color.zhixuRedWash, in: Capsule())
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                    } else {
                        ForEach(rows, id: \.paper.id) { row in
                            let isDownloading = store.libraryState.downloadingPaperIds.contains(row.paper.id)
                            let thumbUrl = row.paper.thumbnailUrl.isEmpty ? "" : (store.homeState.baseUrl + row.paper.thumbnailUrl)
                            NavigationLink(value: PaperRoute(paperId: row.paper.id, title: row.paper.title, fileUrl: row.paper.fileUrl)) {
                                ZhixuEditorialCard {
                                    HStack(spacing: 12) {
                                        ZhixuPaperThumbnail(
                                            bridge: store.bridge,
                                            thumbnailUrl: thumbUrl,
                                            pages: row.paper.pages,
                                            width: 44
                                        )
                                        VStack(alignment: .leading, spacing: 5) {
                                            HStack(alignment: .top, spacing: 6) {
                                                Text(row.paper.title)
                                                    .font(.system(size: 15, weight: .semibold))
                                                    .foregroundStyle(Color.zhixuInkPrimary)
                                                    .lineLimit(2)
                                                    .multilineTextAlignment(.leading)
                                                    .frame(maxWidth: .infinity, alignment: .leading)
                                                if row.paper.bookmarked || row.paper.reading?.bookmarked == true {
                                                    Image(systemName: "bookmark.fill")
                                                        .font(.system(size: 12))
                                                        .foregroundStyle(Color.zhixuCinnabar)
                                                        .padding(.top, 2)
                                                }
                                            }
                                            let p = row.paper.reading?.page ?? 1
                                            let finished = row.paper.pages > 1 && row.paper.reading != nil && p >= row.paper.pages
                                            HStack(spacing: 4) {
                                                Text("\(row.categoryName) · 第 \(p)/\(max(row.paper.pages, 1)) 页")
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(Color.zhixuInkMuted)
                                                    .lineLimit(1)
                                                if finished {
                                                    Text("· 已读完")
                                                        .font(.system(size: 11.5, weight: .semibold))
                                                        .foregroundStyle(Color.zhixuLiveGreen)
                                                }
                                            }
                                            if row.paper.pages > 1 && row.paper.reading != nil {
                                                ZhixuReadingProgressBar(
                                                    progress: Double(p) / Double(row.paper.pages),
                                                    height: 2.5,
                                                    fillColor: finished ? .zhixuLiveGreen : .zhixuCinnabar
                                                )
                                            }
                                        }
                                        Spacer()
                                        Button {
                                            ZhixuHaptics.selection()
                                            store.bridge.libraryController.toggleOffline(row: row)
                                        } label: {
                                            if isDownloading {
                                                ProgressView()
                                                    .scaleEffect(0.75)
                                                    .frame(width: 34, height: 34)
                                            } else {
                                                Image(systemName: row.isOffline ? "checkmark.circle.fill" : "arrow.down.circle")
                                                    .font(.system(size: 16, weight: .semibold))
                                                    .foregroundStyle(row.isOffline ? Color.zhixuLiveGreen : Color.zhixuInkMuted)
                                                    .frame(width: 34, height: 34)
                                                    .background(
                                                        row.isOffline ? Color.zhixuLiveGreenWash : Color.zhixuPanelBg,
                                                        in: Circle()
                                                    )
                                            }
                                        }
                                        .buttonStyle(.plain)
                                        .accessibilityLabel(row.isOffline ? "已缓存到本地" : "下载到本地")
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                            .padding(.horizontal, 16)
                            .contextMenu {
                                Button {
                                    store.bridge.ensurePaperReadablePathAsync(
                                        paperId: row.paper.id,
                                        fileUrl: row.paper.fileUrl,
                                        onSuccess: { path in
                                            if let url = ZhixuShareHelper.prepareSharePdfUrl(sourcePath: path, title: row.paper.title) {
                                                Task { @MainActor in self.shareItem = ZhixuShareItem(items: [url]) }
                                            }
                                        },
                                        onError: { _ in }
                                    )
                                } label: {
                                    Label("分享 PDF", systemImage: "square.and.arrow.up")
                                }
                                Button {
                                    store.bridge.libraryController.toggleOffline(row: row)
                                } label: {
                                    Label(row.isOffline ? "移除离线缓存" : "缓存到本地", systemImage: row.isOffline ? "trash" : "arrow.down.circle")
                                }
                                Button {
                                    renamingRow = row
                                    renameDraft = row.paper.title
                                } label: {
                                    Label("重命名论文", systemImage: "pencil")
                                }
                                Menu("移动到分类") {
                                    Button("未分类") {
                                        store.bridge.libraryController.recategorizePaper(paperId: row.paper.id, categoryId: nil)
                                    }
                                    ForEach(store.libraryState.categories, id: \.id) { cat in
                                        Button(cat.name) {
                                            store.bridge.libraryController.recategorizePaper(paperId: row.paper.id, categoryId: cat.id)
                                        }
                                    }
                                }
                                Divider()
                                Button(role: .destructive) {
                                    store.bridge.libraryController.deletePaper(paperId: row.paper.id)
                                } label: {
                                    Label("删除论文", systemImage: "trash")
                                }
                            }
                        }
                    }
                    } header: {
                        // Horizontal Liquid Glass Category Chips (pinned below translucent nav bar)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                categoryGlassChip(title: "全部", id: nil)
                                ForEach(store.libraryState.categories, id: \.id) { cat in
                                    categoryGlassChip(title: cat.name, id: cat.id)
                                }
                                categoryGlassChip(title: "未分类", id: "__uncategorized__")
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 4)
                        }
                    }
                }
                .padding(.bottom, 20)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .scrollDismissesKeyboard(.interactively)
            .task(id: store.libraryState.notice) {
                guard let current = store.libraryState.notice, !current.isEmpty else { return }
                try? await Task.sleep(nanoseconds: 3_200_000_000)
                if store.libraryState.notice == current {
                    store.bridge.libraryController.clearNotice()
                }
            }
            .refreshable {
                store.bridge.libraryController.refresh(initial: false)
                try? await Task.sleep(nanoseconds: 450_000_000)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("资料库")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    let hasMenuFilterOrSort = store.libraryState.onlyOffline ||
                        store.libraryState.onlyBookmarked ||
                        store.libraryState.sortMode != .recentRead
                    Menu {
                        Section("筛选") {
                            Button {
                                ZhixuHaptics.selection()
                                store.bridge.libraryController.toggleOnlyOffline()
                            } label: {
                                if store.libraryState.onlyOffline {
                                    Label("仅离线", systemImage: "checkmark")
                                } else {
                                    Label("仅离线", systemImage: "doc.badge.checkmark")
                                }
                            }
                            Button {
                                ZhixuHaptics.selection()
                                store.bridge.libraryController.toggleOnlyBookmarked()
                            } label: {
                                if store.libraryState.onlyBookmarked {
                                    Label("仅收藏", systemImage: "checkmark")
                                } else {
                                    Label("仅收藏", systemImage: "bookmark")
                                }
                            }
                        }
                        Section("排序") {
                            ForEach([LibrarySortMode.recentRead, .newest, .title, .mostNotes], id: \.self) { mode in
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.libraryController.setSortMode(mode: mode)
                                } label: {
                                    if store.libraryState.sortMode == mode {
                                        Label(mode.label, systemImage: "checkmark")
                                    } else {
                                        Text(mode.label)
                                    }
                                }
                            }
                        }
                        if hasMenuFilterOrSort {
                            Divider()
                            Button("重置筛选与排序", role: .destructive) {
                                ZhixuHaptics.selection()
                                if store.libraryState.onlyOffline {
                                    store.bridge.libraryController.toggleOnlyOffline()
                                }
                                if store.libraryState.onlyBookmarked {
                                    store.bridge.libraryController.toggleOnlyBookmarked()
                                }
                                store.bridge.libraryController.setSortMode(mode: .recentRead)
                            }
                        }
                    } label: {
                        Image(systemName: hasMenuFilterOrSort ? "line.3.horizontal.decrease.circle.fill" : "line.3.horizontal.decrease.circle")
                            .foregroundStyle(hasMenuFilterOrSort ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                    }
                    .accessibilityLabel("筛选与排序")

                    Button {
                        newCategoryName = ""
                        showNewCategoryAlert = true
                    } label: {
                        Image(systemName: "folder.badge.plus")
                    }
                }
            }
            .alert("新建分类", isPresented: $showNewCategoryAlert) {
                TextField("分类名称", text: $newCategoryName)
                Button("取消", role: .cancel) {}
                Button("创建") {
                    store.bridge.libraryController.createCategory(name: newCategoryName) {}
                }
            }
            .alert("重命名论文", isPresented: Binding(
                get: { renamingRow != nil },
                set: { if !$0 { renamingRow = nil } }
            )) {
                TextField("新标题", text: $renameDraft)
                Button("取消", role: .cancel) { renamingRow = nil }
                Button("保存") {
                    if let target = renamingRow {
                        store.bridge.libraryController.renamePaper(
                            paperId: target.paper.id,
                            currentCategoryId: target.paper.categoryId,
                            newTitle: renameDraft
                        ) {}
                    }
                    renamingRow = nil
                }
            }
            .navigationDestination(for: PaperRoute.self) { route in
                ZhixuPdfReaderView(store: store, route: route)
            }
            .sheet(item: $shareItem) { item in
                ZhixuActivityShareSheet(items: item.items)
            }
        }
    }

    @ViewBuilder
    private func categoryGlassChip(title: String, id: String?) -> some View {
        let selected = store.libraryState.selectedCategoryId == id
        Button {
            ZhixuHaptics.selection()
            store.bridge.libraryController.selectCategory(categoryId: id)
        } label: {
            Text(title)
                .font(.system(size: 13, weight: selected ? .semibold : .medium))
                .foregroundStyle(selected ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .zhixuLiquidGlass(
                    in: Capsule(),
                    interactive: true,
                    tint: selected ? Color.zhixuCinnabar.opacity(0.18) : nil
                )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - AI Assistant Tab (Native Liquid Glass Chrome + Shared Compose Multiplatform A2UI Canvas)

struct AgentThreadRepresentable: UIViewControllerRepresentable {
    let bridge: ZhixuIosBridge
    let onOpenPreview: (String, String) -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        ZhixuIosRootKt.AgentThreadViewController(bridge: bridge) { title, url in
            Task { @MainActor in
                onOpenPreview(title, url)
            }
        }
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ZhixuAgentView: View {
    @ObservedObject var store: ZhixuStore
    @State private var showHistorySheet = false
    @State private var showAttachmentSheet = false
    @State private var historySearch = ""
    @State private var activePreview: WebPreviewRoute? = nil
    @State private var pendingDeleteConv: AgentDeleteTarget? = nil
    @State private var composerDraft: String = ""
    @FocusState private var composerFocused: Bool

    private struct AgentDeleteTarget: Identifiable {
        let conversationId: String
        let title: String
        var id: String { conversationId }
    }

    private func conversationStateLabel(_ raw: String) -> String {
        switch raw.lowercased() {
        case "running": return "进行中"
        case "answered", "ready", "outline_ready", "proposal_ready", "applied": return "已完成"
        case "failed": return "已暂停"
        case "cancelled": return "已停止"
        default: return raw
        }
    }

    private var isRunning: Bool {
        store.agentState.latestTask?.state == "running"
    }

    private var totalAttachmentCount: Int {
        store.agentState.attachedPapers.count +
        store.agentState.attachedAnnotations.count +
        store.agentState.attachedFiles.count
    }

    private var activeVisualModeLabel: String? {
        if store.agentState.visualIntent == "flowchart" { return "流程图" }
        if let layout = store.agentState.researchLayout, !layout.isEmpty {
            return store.bridge.layoutDisplayName(layout: layout)
        }
        return nil
    }

    var body: some View {
        NavigationStack {
            ZStack(alignment: .bottom) {
                // Shared Compose Multiplatform Canvas: Markdown + Live Skeletons + A2UI v1-v4 Cards
                AgentThreadRepresentable(bridge: store.bridge) { title, url in
                    activePreview = WebPreviewRoute(title: title, url: url)
                }
                .ignoresSafeArea(.container, edges: .bottom)
                .onTapGesture {
                    composerFocused = false
                }

                // Floating iOS 27 Liquid Glass Composer Bar
                VStack(alignment: .leading, spacing: 8) {
                    // Quick tool & attachment chips row
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            if store.agentState.webSearchAvailable {
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.agentCoordinator.setWebSearchEnabled(enabled: !store.agentState.webSearchEnabled)
                                } label: {
                                    Label(
                                        store.agentState.webSearchEnabled ? "联网已开" : "联网搜索",
                                        systemImage: "globe"
                                    )
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(store.agentState.webSearchEnabled ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                                    .padding(.horizontal, 11)
                                    .padding(.vertical, 6)
                                    .zhixuLiquidGlass(
                                        in: Capsule(),
                                        interactive: true,
                                        tint: store.agentState.webSearchEnabled ? Color.zhixuCinnabar.opacity(0.16) : nil
                                    )
                                }
                                .buttonStyle(.plain)
                            }

                            Menu {
                                Button("自动排版") {
                                    store.bridge.agentCoordinator.clearVisualIntent()
                                    store.bridge.agentCoordinator.clearResearchLayout()
                                }
                                Button("交互流程图") {
                                    store.bridge.agentCoordinator.clearResearchLayout()
                                    store.bridge.agentCoordinator.setFlowchartIntent(enabled: true)
                                }
                                ForEach(store.agentState.availableResearchLayouts, id: \.self) { layout in
                                    Button(store.bridge.layoutDisplayName(layout: layout)) {
                                        store.bridge.agentCoordinator.clearVisualIntent()
                                        store.bridge.agentCoordinator.setResearchLayout(layout: layout)
                                    }
                                }
                            } label: {
                                Label(
                                    activeVisualModeLabel ?? "可视化视图",
                                    systemImage: "chart.bar.doc.horizontal"
                                )
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(activeVisualModeLabel != nil ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 6)
                                .zhixuLiquidGlass(
                                    in: Capsule(),
                                    interactive: true,
                                    tint: activeVisualModeLabel != nil ? Color.zhixuCinnabar.opacity(0.16) : nil
                                )
                            }

                            if let ctx = store.agentState.liveContextWindow, ctx.isValid {
                                Text("上下文 \(ctx.formattedPercent)")
                                    .font(.system(size: 11.5, weight: .medium, design: .monospaced))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .zhixuLiquidGlass(in: Capsule())
                            }

                            ForEach(store.agentState.attachedPapers, id: \.paperId) { chip in
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.agentCoordinator.removePaper(paperId: chip.paperId)
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "doc.text")
                                            .font(.system(size: 11, weight: .semibold))
                                        Text(chip.label)
                                            .lineLimit(1)
                                            .frame(maxWidth: 180, alignment: .leading)
                                        Image(systemName: "xmark.circle.fill")
                                            .font(.system(size: 11))
                                    }
                                    .font(.system(size: 11.5, weight: .medium))
                                    .foregroundStyle(Color.zhixuCinnabar)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .zhixuLiquidGlass(in: Capsule(), interactive: true, tint: Color.zhixuCinnabar.opacity(0.14))
                                }
                                .buttonStyle(.plain)
                            }

                            ForEach(store.agentState.attachedAnnotations, id: \.annotationId) { ann in
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.agentCoordinator.removeAnnotation(annotationId: ann.annotationId)
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "highlighter")
                                            .font(.system(size: 11, weight: .semibold))
                                        Text(ann.label)
                                            .lineLimit(1)
                                            .frame(maxWidth: 160, alignment: .leading)
                                        Image(systemName: "xmark.circle.fill")
                                            .font(.system(size: 11))
                                    }
                                    .font(.system(size: 11.5, weight: .medium))
                                    .foregroundStyle(Color.zhixuCinnabar)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .zhixuLiquidGlass(in: Capsule(), interactive: true, tint: Color.zhixuCinnabar.opacity(0.14))
                                }
                                .buttonStyle(.plain)
                            }

                            ForEach(store.agentState.attachedFiles, id: \.id) { file in
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.agentCoordinator.removeAttachedFile(fileId: file.id)
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "paperclip")
                                            .font(.system(size: 11, weight: .semibold))
                                        Text(file.name)
                                            .lineLimit(1)
                                            .frame(maxWidth: 160, alignment: .leading)
                                        Image(systemName: "xmark.circle.fill")
                                            .font(.system(size: 11))
                                    }
                                    .font(.system(size: 11.5, weight: .medium))
                                    .foregroundStyle(Color.zhixuCinnabar)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .zhixuLiquidGlass(in: Capsule(), interactive: true, tint: Color.zhixuCinnabar.opacity(0.14))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    HStack(alignment: .bottom, spacing: 8) {
                        Button {
                            composerFocused = false
                            showAttachmentSheet = true
                        } label: {
                            ZStack(alignment: .topTrailing) {
                                if store.agentState.isUploadingFile {
                                    ProgressView()
                                        .scaleEffect(0.75)
                                        .frame(width: 34, height: 34)
                                } else {
                                    Image(systemName: "paperclip")
                                        .font(.system(size: 16, weight: .medium))
                                        .foregroundStyle(totalAttachmentCount > 0 ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                                        .frame(width: 34, height: 34)
                                }
                                if totalAttachmentCount > 0 && !store.agentState.isUploadingFile {
                                    Text("\(totalAttachmentCount)")
                                        .font(.system(size: 9.5, weight: .bold))
                                        .foregroundStyle(.white)
                                        .padding(.horizontal, 4.5)
                                        .padding(.vertical, 1)
                                        .background(Color.zhixuCinnabar, in: Capsule())
                                        .offset(x: 2, y: -1)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("添加论文、批注与私有附件")

                        TextField(
                            "输入问题，支持论文/附件与图表…",
                            text: $composerDraft,
                            axis: .vertical
                        )
                        .lineLimit(1...4)
                        .font(.system(size: 15))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .focused($composerFocused)
                        .padding(.vertical, 6)

                        if isRunning {
                            Button {
                                ZhixuHaptics.selection()
                                store.bridge.agentCoordinator.cancelCurrentTask()
                            } label: {
                                Image(systemName: "stop.fill")
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundStyle(Color.zhixuCinnabar)
                                    .frame(width: 34, height: 34)
                                    .background(Color.zhixuRedWash, in: Circle())
                            }
                            .buttonStyle(.plain)
                        } else {
                            let trimmed = composerDraft.trimmingCharacters(in: .whitespacesAndNewlines)
                            let canSend = !store.agentState.isSending && !trimmed.isEmpty
                            Button {
                                ZhixuHaptics.light()
                                composerFocused = false
                                let textToSend = composerDraft
                                composerDraft = ""
                                store.bridge.agentCoordinator.updateComposerText(text: textToSend)
                                store.bridge.agentCoordinator.sendMessage()
                            } label: {
                                Image(systemName: "arrow.up")
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundStyle(.white)
                                    .frame(width: 34, height: 34)
                                    .background(canSend ? Color.zhixuCinnabar : Color.zhixuInkSubtle, in: Circle())
                            }
                            .disabled(!canSend)
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .zhixuLiquidGlass(in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                    .shadow(color: Color.black.opacity(0.08), radius: 12, x: 0, y: 4)
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 10)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        showHistorySheet = true
                    } label: {
                        Image(systemName: "clock.arrow.circlepath")
                    }
                }
                ToolbarItem(placement: .principal) {
                    Text(store.agentState.thread?.title?.isEmpty == false ? (store.agentState.thread?.title ?? "AI 助手") : "AI 助手")
                        .font(.zhixuSerif(16.5, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .lineLimit(1)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        ZhixuHaptics.selection()
                        composerDraft = ""
                        store.bridge.agentCoordinator.startNewConversation(keepAttachments: false)
                    } label: {
                        Image(systemName: "square.and.pencil")
                    }
                    .accessibilityLabel("新建对话")
                }
            }
            .sheet(isPresented: $showAttachmentSheet) {
                ZhixuAgentAttachmentSheet(store: store)
                    .presentationDetents([.large])
            }
            .sheet(isPresented: $showHistorySheet) {
                NavigationStack {
                    List {
                        if let err = store.agentState.errorMessage, !err.isEmpty {
                            Section {
                                Text(err)
                                    .font(.system(size: 13))
                                    .foregroundStyle(Color.zhixuCinnabar)
                            }
                        }

                        let filtered = store.agentState.conversations.filter { conv in
                            historySearch.trimmingCharacters(in: .whitespaces).isEmpty ||
                            conv.title.localizedCaseInsensitiveContains(historySearch)
                        }

                        if filtered.isEmpty {
                            ContentUnavailableView(
                                historySearch.isEmpty ? "暂无历史对话" : "未找到匹配对话",
                                systemImage: "bubble.left.and.bubble.right"
                            )
                        } else {
                            ForEach(filtered, id: \.id) { conv in
                                let targetConvId = conv.conversationId.isEmpty ? conv.id : conv.conversationId
                                let isDeleting = store.agentState.deletingConversationId == targetConvId
                                let isCurrent = store.agentState.activeConversationId == targetConvId || store.agentState.activeConversationId == conv.id
                                let displayTitle = conv.title.isEmpty ? "未命名对话" : conv.title

                                HStack(spacing: 10) {
                                    Button {
                                        showHistorySheet = false
                                        store.bridge.agentCoordinator.openConversation(taskOrConversationId: conv.id)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 4) {
                                            HStack(spacing: 6) {
                                                Text(displayTitle)
                                                    .font(.system(size: 15, weight: isCurrent ? .bold : .semibold))
                                                    .foregroundStyle(isCurrent ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                                    .lineLimit(1)
                                                if isCurrent {
                                                    Image(systemName: "checkmark")
                                                        .font(.system(size: 11, weight: .bold))
                                                        .foregroundStyle(Color.zhixuCinnabar)
                                                }
                                            }
                                            Text(conversationStateLabel(conv.state))
                                                .font(.system(size: 12))
                                                .foregroundStyle(conv.state == "running" ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                                        }
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(.vertical, 2)
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)

                                    if isDeleting {
                                        ProgressView().scaleEffect(0.8)
                                    }
                                }
                                .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                                    Button(role: .destructive) {
                                        pendingDeleteConv = AgentDeleteTarget(
                                            conversationId: targetConvId,
                                            title: displayTitle
                                        )
                                    } label: {
                                        Label("删除", systemImage: "trash")
                                    }
                                }
                                .contextMenu {
                                    Button {
                                        showHistorySheet = false
                                        store.bridge.agentCoordinator.openConversation(taskOrConversationId: conv.id)
                                    } label: {
                                        Label("打开对话", systemImage: "bubble.left")
                                    }
                                    Divider()
                                    Button(role: .destructive) {
                                        pendingDeleteConv = AgentDeleteTarget(
                                            conversationId: targetConvId,
                                            title: displayTitle
                                        )
                                    } label: {
                                        Label("删除对话", systemImage: "trash")
                                    }
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                    .searchable(text: $historySearch, prompt: "搜索历史对话")
                    .navigationTitle("历史对话")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("完成") { showHistorySheet = false }
                                .fontWeight(.semibold)
                        }
                    }
                    .confirmationDialog(
                        "删除这次对话？",
                        isPresented: Binding(
                            get: { pendingDeleteConv != nil },
                            set: { if !$0 { pendingDeleteConv = nil } }
                        ),
                        titleVisibility: .visible
                    ) {
                        if let target = pendingDeleteConv {
                            Button("删除对话", role: .destructive) {
                                store.bridge.agentCoordinator.deleteConversation(conversationId: target.conversationId)
                                pendingDeleteConv = nil
                            }
                        }
                        Button("取消", role: .cancel) { pendingDeleteConv = nil }
                    } message: {
                        if let target = pendingDeleteConv {
                            Text("「\(target.title)」的全部消息和任务记录将永久删除。已生成的演示稿件会继续保留在「演示」里。")
                        }
                    }
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(item: $activePreview) { preview in
                ZhixuWebPreviewView(bridge: store.bridge, route: preview)
            }
        }
    }
}

// MARK: - Full AI Attachment Picker Sheet (Library PDFs + Annotations + My Uploaded Files + Local Upload)

struct ZhixuAgentAttachmentSheet: View {
    @ObservedObject var store: ZhixuStore
    @Environment(\.dismiss) private var dismiss

    @State private var selectedTab: Int = 0 // 0: 论文, 1: 批注, 2: 私有附件
    @State private var overview: ReadingOverviewResponse? = nil
    @State private var overviewLoading: Bool = true
    @State private var overviewError: String? = nil
    @State private var paperQuery: String = ""
    @State private var noteFilterPaperId: String? = nil

    @State private var editingPagesForPaper: PaperDto? = nil
    @State private var pageRangeInput: String = ""
    @State private var pageRangeError: String? = nil

    @State private var showFileImporter: Bool = false

    private var allPapers: [PaperDto] {
        if let ov = overview { return ov.papers }
        return store.libraryState.allPapers.map { $0.paper }
    }

    private var categoryMap: [String: String] {
        if let ov = overview {
            return Dictionary(uniqueKeysWithValues: ov.categories.map { ($0.id, $0.name) })
        }
        return Dictionary(uniqueKeysWithValues: store.libraryState.categories.map { ($0.id, $0.name) })
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                outputModeBar
                attachmentTabStrip

                if let err = store.agentState.errorMessage, !err.isEmpty {
                    HStack(spacing: 8) {
                        Image(systemName: "exclamationmark.circle")
                            .foregroundStyle(Color.zhixuCinnabar)
                        Text(err)
                            .font(.system(size: 12))
                            .foregroundStyle(Color.zhixuCinnabar)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Button("关闭") { store.bridge.agentCoordinator.clearError() }
                            .font(.system(size: 11.5, weight: .semibold))
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 10))
                }

                Group {
                    switch selectedTab {
                    case 0: papersTabContent
                    case 1: annotationsTabContent
                    default: privateFilesTabContent
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
            .padding(.bottom, 12)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("添加上下文与附件")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Color.zhixuCinnabar)
                }
            }
            .onAppear {
                store.bridge.agentCoordinator.loadMyFiles()
                overviewLoading = overview == nil
                overviewError = nil
                store.bridge.loadAttachmentOverviewAsync(
                    onSuccess: { res in
                        Task { @MainActor in
                            self.overview = res
                            self.overviewLoading = false
                        }
                    },
                    onError: { err in
                        Task { @MainActor in
                            self.overviewError = err
                            self.overviewLoading = false
                        }
                    }
                )
            }
            .fileImporter(
                isPresented: $showFileImporter,
                allowedContentTypes: [.pdf, .plainText, .commaSeparatedText, .json, .image, .zip, .data, .item],
                allowsMultipleSelection: true
            ) { result in
                guard case .success(let urls) = result, !urls.isEmpty else { return }
                var prepared: [IosLocalUploadItem] = []
                let ts = Int(Date().timeIntervalSince1970)
                for (idx, srcUrl) in urls.enumerated() {
                    let didAccess = srcUrl.startAccessingSecurityScopedResource()
                    defer { if didAccess { srcUrl.stopAccessingSecurityScopedResource() } }
                    let fileName = srcUrl.lastPathComponent
                    let tempDest = FileManager.default.temporaryDirectory
                        .appendingPathComponent("zhixu_upload_\(ts)_\(idx)_\(fileName)")
                    do {
                        if FileManager.default.fileExists(atPath: tempDest.path) {
                            try FileManager.default.removeItem(at: tempDest)
                        }
                        try FileManager.default.copyItem(at: srcUrl, to: tempDest)
                        let mime = UTType(filenameExtension: srcUrl.pathExtension)?.preferredMIMEType
                        prepared.append(
                            IosLocalUploadItem(localPath: tempDest.path, displayName: fileName, mimeType: mime)
                        )
                    } catch {
                        // Skip unreadable file
                    }
                }
                if !prepared.isEmpty {
                    store.bridge.uploadAgentAttachmentsFromPaths(items: prepared)
                }
            }
            .sheet(item: Binding(
                get: { editingPagesForPaper.map { PaperPageEditTarget(paper: $0) } },
                set: { if $0 == nil { editingPagesForPaper = nil } }
            )) { target in
                pageRangeSheet(for: target.paper)
                    .presentationDetents([.height(270)])
            }
        }
    }

    private struct PaperPageEditTarget: Identifiable {
        let paper: PaperDto
        var id: String { paper.id }
    }

    private var outputModeBar: some View {
        let flowchartOn = store.agentState.visualIntent == "flowchart"
        let activeLayout = flowchartOn ? nil : store.agentState.researchLayout
        let selectedKey: String = {
            if flowchartOn { return "flowchart" }
            if let l = activeLayout, !l.isEmpty { return "research:\(l)" }
            return "auto"
        }()

        var choices: [(String, String)] = [
            ("auto", "自动"),
            ("flowchart", "交互流程图")
        ]
        for layout in store.agentState.availableResearchLayouts {
            choices.append(("research:\(layout)", store.bridge.layoutDisplayName(layout: layout)))
        }

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("输出卡片方式")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                Spacer()
                Text(selectedKey == "auto" ? "由助手按任务自动选择" : (flowchartOn ? "流程图展示步骤与分支" : "优先返回所选结构化卡片"))
                    .font(.system(size: 11))
                    .foregroundStyle(Color.zhixuInkMuted)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(choices, id: \.0) { key, label in
                        let sel = key == selectedKey
                        Button {
                            if key == "auto" {
                                store.bridge.agentCoordinator.setFlowchartIntent(enabled: false)
                                store.bridge.agentCoordinator.clearResearchLayout()
                            } else if key == "flowchart" {
                                store.bridge.agentCoordinator.setFlowchartIntent(enabled: true)
                            } else if key.hasPrefix("research:") {
                                let layout = String(key.dropFirst("research:".count))
                                store.bridge.agentCoordinator.setResearchLayout(layout: layout)
                            }
                        } label: {
                            Text(label)
                                .font(.system(size: 12, weight: sel ? .bold : .medium))
                                .foregroundStyle(sel ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 5)
                                .background(sel ? Color.zhixuRedWash : Color.zhixuSheetWhite, in: Capsule())
                                .overlay(Capsule().stroke(sel ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(
            (selectedKey != "auto" ? Color.zhixuRedWash.opacity(0.65) : Color.zhixuPanelBg.opacity(0.75)),
            in: RoundedRectangle(cornerRadius: 12, style: .continuous)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(selectedKey != "auto" ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7)
        )
    }

    private var attachmentTabStrip: some View {
        let tabs: [(Int, String, String)] = [
            (0, "资料库论文 (\(store.agentState.attachedPapers.count)/3)", "book.closed"),
            (1, "批注 (\(store.agentState.attachedAnnotations.count)/20)", "highlighter"),
            (2, "私有附件 (\(store.agentState.attachedFiles.count)/8)", "paperclip")
        ]
        return HStack(spacing: 8) {
            ForEach(tabs, id: \.0) { idx, label, icon in
                let sel = selectedTab == idx
                Button {
                    selectedTab = idx
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: icon)
                            .font(.system(size: 14, weight: .semibold))
                        Text(label)
                            .font(.system(size: 11, weight: sel ? .bold : .medium))
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                    }
                    .foregroundStyle(sel ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    .padding(.horizontal, 4)
                    .background(sel ? Color.zhixuRedWash : Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .stroke(sel ? Color.zhixuRedWashBorder : Color.clear, lineWidth: 0.8)
                    )
                }
                .buttonStyle(.plain)
            }
        }
    }

    // MARK: Tab 0 - Library PDFs

    private var papersTabContent: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14))
                    .foregroundStyle(Color.zhixuInkMuted)
                TextField("搜索已上传的资料库 PDF 标题…", text: $paperQuery)
                    .font(.system(size: 14))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .textInputAutocapitalization(.never)
                if !paperQuery.isEmpty {
                    Button { paperQuery = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(Color.zhixuInkSubtle)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(Color.zhixuHairline, lineWidth: 0.8))

            if overviewLoading && allPapers.isEmpty {
                Spacer()
                ProgressView().tint(Color.zhixuCinnabar)
                Spacer()
            } else if let err = overviewError, allPapers.isEmpty {
                Spacer()
                Text(err).font(.system(size: 12.5)).foregroundStyle(Color.zhixuCinnabar)
                Spacer()
            } else {
                let q = paperQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                let filtered = allPapers.filter { q.isEmpty || $0.title.lowercased().contains(q) }
                let attachedMap = Dictionary(uniqueKeysWithValues: store.agentState.attachedPapers.map { ($0.paperId, $0) })

                if filtered.isEmpty {
                    Spacer()
                    Text("资料库里没有匹配的 PDF 论文。")
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuInkMuted)
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(spacing: 8) {
                            ForEach(filtered, id: \.id) { paper in
                                let picked = attachedMap[paper.id]
                                let isPicked = picked != nullValue
                                paperRow(paper: paper, picked: picked, isPicked: isPicked)
                            }
                        }
                        .padding(.bottom, 10)
                    }
                }
            }
        }
    }

    private var nullValue: SelectedPaperChip? { nil }

    private func paperRow(paper: PaperDto, picked: SelectedPaperChip?, isPicked: Bool) -> some View {
        let catName = paper.categoryId.flatMap { categoryMap[$0] } ?? "未分类"
        let pageScopeSuffix: String = {
            guard let picked else { return "" }
            if picked.selectedPages.isEmpty { return " · 整篇" }
            let formatted = store.bridge.formatPaperPages(pages: picked.selectedPages)
            return " · 第 \(formatted) 页"
        }()

        return HStack(spacing: 10) {
            Button {
                if isPicked {
                    store.bridge.agentCoordinator.removePaper(paperId: paper.id)
                } else {
                    store.bridge.attachPaperWhole(paper: paper)
                }
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: isPicked ? "checkmark.square.fill" : "square")
                        .font(.system(size: 19))
                        .foregroundStyle(isPicked ? Color.zhixuCinnabar : Color.zhixuInkSubtle)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(paper.title)
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                        Text("\(catName) · \(paper.pages) 页\(pageScopeSuffix)")
                            .font(.system(size: 12))
                            .foregroundStyle(Color.zhixuInkMuted)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button {
                editingPagesForPaper = paper
                if let picked, !picked.selectedPages.isEmpty {
                    pageRangeInput = store.bridge.formatPaperPages(pages: picked.selectedPages)
                } else {
                    pageRangeInput = ""
                }
                pageRangeError = nil
            } label: {
                Text((picked?.selectedPages.isEmpty == false) ? "改页码" : "挑页码")
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 8))
                    .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color.zhixuHairline, lineWidth: 0.7))
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(
            (isPicked ? Color.zhixuRedWash.opacity(0.55) : Color.zhixuSheetWhite),
            in: RoundedRectangle(cornerRadius: 12, style: .continuous)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(isPicked ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.9)
        )
    }

    private func pageRangeSheet(for paper: PaperDto) -> some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("\(paper.title)（共 \(paper.pages) 页）")
                    .font(.system(size: 13))
                    .foregroundStyle(Color.zhixuInkMuted)
                    .lineLimit(2)

                TextField("页码范围，例如 1-3, 5, 8-10（留空表示整篇）", text: $pageRangeInput)
                    .font(.system(size: 15))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10))
                    .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.zhixuHairline, lineWidth: 0.9))
                    .onChange(of: pageRangeInput) { _, _ in pageRangeError = nil }

                if let err = pageRangeError, !err.isEmpty {
                    Label(err, systemImage: "exclamationmark.circle")
                        .font(.system(size: 12))
                        .foregroundStyle(Color.zhixuCinnabar)
                }

                HStack(spacing: 10) {
                    Button {
                        pageRangeInput = ""
                        if let err = store.bridge.applyPaperPageRange(paper: paper, rangeText: "") {
                            pageRangeError = err
                        } else {
                            editingPagesForPaper = nil
                        }
                    } label: {
                        Text("选整篇")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .buttonStyle(.plain)

                    Button {
                        if let err = store.bridge.applyPaperPageRange(paper: paper, rangeText: pageRangeInput) {
                            pageRangeError = err
                        } else {
                            editingPagesForPaper = nil
                        }
                    } label: {
                        Text("确定")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .buttonStyle(.plain)
                }

                Spacer()
            }
            .padding(16)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationTitle("指定阅读页码")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("取消") { editingPagesForPaper = nil }
                }
            }
        }
    }

    // MARK: Tab 1 - Annotations

    private var annotationsTabContent: some View {
        let notes = overview?.notes ?? []
        let paperTitleMap = Dictionary(uniqueKeysWithValues: allPapers.map { ($0.id, $0.title) })
        let attachedAnnMap = Dictionary(uniqueKeysWithValues: store.agentState.attachedAnnotations.map { ($0.annotationId, $0) })

        return Group {
            if overviewLoading && overview == nil {
                VStack { Spacer(); ProgressView().tint(Color.zhixuCinnabar); Spacer() }
            } else if notes.isEmpty {
                VStack {
                    Spacer()
                    Text("资料库里暂无个人批注，可先在阅读 PDF 时划词批注。")
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuInkMuted)
                        .multilineTextAlignment(.center)
                    Spacer()
                }
            } else {
                VStack(spacing: 8) {
                    let notePaperIds = Set(notes.map { $0.document })
                    let notePapers = allPapers.filter { notePaperIds.contains($0.id) }
                    if notePapers.count > 1 {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                filterChip(title: "全部论文", selected: noteFilterPaperId == nil) {
                                    noteFilterPaperId = nil
                                }
                                ForEach(notePapers, id: \.id) { p in
                                    filterChip(title: String(p.title.prefix(14)), selected: noteFilterPaperId == p.id) {
                                        noteFilterPaperId = p.id
                                    }
                                }
                            }
                        }
                    }

                    let visibleNotes = notes.filter { noteFilterPaperId == nullString || $0.document == noteFilterPaperId }
                    ScrollView {
                        LazyVStack(spacing: 8) {
                            ForEach(visibleNotes, id: \.id) { note in
                                let picked = attachedAnnMap[note.id]
                                let isPicked = picked != nil
                                let pTitle = paperTitleMap[note.document] ?? "论文"
                                let chipModel = SelectedAnnotationChip(
                                    annotationId: note.id,
                                    paperId: note.document,
                                    paperTitle: pTitle,
                                    page: note.page,
                                    quote: note.quote,
                                    noteText: note.text,
                                    includeUnderstanding: !note.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                                )
                                VStack(alignment: .leading, spacing: 6) {
                                    Button {
                                        store.bridge.agentCoordinator.toggleAnnotation(chip: chipModel)
                                    } label: {
                                        VStack(alignment: .leading, spacing: 5) {
                                            HStack(spacing: 8) {
                                                Image(systemName: isPicked ? "checkmark.square.fill" : "square")
                                                    .font(.system(size: 18))
                                                    .foregroundStyle(isPicked ? Color.zhixuCinnabar : Color.zhixuInkSubtle)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(pTitle)
                                                        .font(.system(size: 13.5, weight: .semibold))
                                                        .foregroundStyle(Color.zhixuInkPrimary)
                                                        .lineLimit(1)
                                                    Text("第 \(note.page) 页")
                                                        .font(.system(size: 11.5))
                                                        .foregroundStyle(Color.zhixuInkMuted)
                                                }
                                                .frame(maxWidth: .infinity, alignment: .leading)
                                            }
                                            if !note.quote.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                                Text("“\(note.quote)”")
                                                    .font(.system(size: 12))
                                                    .italic()
                                                    .foregroundStyle(Color.zhixuInkMuted)
                                                    .lineLimit(2)
                                            }
                                            if !note.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                                Text(note.text)
                                                    .font(.system(size: 13))
                                                    .foregroundStyle(Color.zhixuInkPrimary)
                                                    .lineLimit(3)
                                            }
                                        }
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)

                                    if let picked, !note.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                        Toggle(isOn: Binding(
                                            get: { picked.includeUnderstanding },
                                            set: { store.bridge.agentCoordinator.updateAnnotationUnderstanding(annotationId: note.id, include: $0) }
                                        )) {
                                            Text("发给 AI 时附带个人理解")
                                                .font(.system(size: 12))
                                                .foregroundStyle(Color.zhixuInkMuted)
                                        }
                                        .tint(Color.zhixuCinnabar)
                                    }
                                }
                                .padding(12)
                                .background(
                                    (isPicked ? Color.zhixuRedWash.opacity(0.55) : Color.zhixuSheetWhite),
                                    in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                                )
                                .overlay(
                                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                                        .stroke(isPicked ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.9)
                                )
                            }
                        }
                        .padding(.bottom, 10)
                    }
                }
            }
        }
    }

    private var nullString: String? { nil }

    private func filterChip(title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 11.5, weight: .semibold))
                .foregroundStyle(selected ? Color.zhixuCinnabar : Color.zhixuInkMuted)
                .padding(.horizontal, 9)
                .padding(.vertical, 5)
                .background(selected ? Color.zhixuRedWash : Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 8))
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(selected ? Color.zhixuRedWashBorder : Color.clear, lineWidth: 0.8))
        }
        .buttonStyle(.plain)
    }

    // MARK: Tab 2 - Uploaded Private Files & New Local Upload

    private var privateFilesTabContent: some View {
        VStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("我的私有附件")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        let used = store.bridge.formatFileBytes(bytes: store.agentState.myFilesTotalBytes)
                        Text("仅当前账号可见 · 已用 \(used) / 250 MB")
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    Button {
                        showFileImporter = true
                    } label: {
                        HStack(spacing: 5) {
                            if store.agentState.isUploadingFile {
                                ProgressView().tint(.white).scaleEffect(0.75)
                                Text("上传中…")
                            } else {
                                Image(systemName: "plus")
                                Text("上传本地文件")
                            }
                        }
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(Color.zhixuCinnabar, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                    .disabled(store.agentState.isUploadingFile)
                    .buttonStyle(.plain)
                }

                Text("支持 PDF、Word(.docx)、Excel(.xlsx)、CSV/TSV、TXT、MD、JSON、ZIP、Python 与图片，单文件最大 10 MB，单次对话最多 8 个。")
                    .font(.system(size: 11))
                    .foregroundStyle(Color.zhixuInkMuted)
            }
            .padding(12)
            .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color.zhixuHairline, lineWidth: 0.8))

            if store.agentState.isLoadingMyFiles && store.agentState.myFiles.isEmpty {
                Spacer()
                ProgressView().tint(Color.zhixuCinnabar)
                Spacer()
            } else if store.agentState.myFiles.isEmpty {
                Spacer()
                VStack(spacing: 6) {
                    Image(systemName: "folder")
                        .font(.system(size: 28))
                        .foregroundStyle(Color.zhixuInkSubtle)
                    Text("还没有私有附件，点上方按钮从“文件”上传。")
                        .font(.system(size: 12.5))
                        .foregroundStyle(Color.zhixuInkMuted)
                }
                Spacer()
            } else {
                let attachedIds = Set(store.agentState.attachedFiles.map { $0.id })
                ScrollView {
                    LazyVStack(spacing: 8) {
                        ForEach(store.agentState.myFiles, id: \.id) { file in
                            let isPicked = attachedIds.contains(file.id)
                            HStack(spacing: 10) {
                                Button {
                                    store.bridge.agentCoordinator.toggleAttachedFile(file: file)
                                } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: isPicked ? "checkmark.square.fill" : "square")
                                            .font(.system(size: 19))
                                            .foregroundStyle(isPicked ? Color.zhixuCinnabar : Color.zhixuInkSubtle)
                                        Image(systemName: "doc.text")
                                            .font(.system(size: 15))
                                            .foregroundStyle(Color.zhixuInkMuted)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(file.name)
                                                .font(.system(size: 14, weight: .semibold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .lineLimit(1)
                                            Text(store.bridge.formatFileBytes(bytes: file.size))
                                                .font(.system(size: 11.5))
                                                .foregroundStyle(Color.zhixuInkMuted)
                                        }
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                    }
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)

                                Button {
                                    store.bridge.agentCoordinator.deleteMyFile(fileId: file.id)
                                } label: {
                                    Image(systemName: "trash")
                                        .font(.system(size: 14))
                                        .foregroundStyle(Color.zhixuInkMuted)
                                        .frame(width: 32, height: 32)
                                        .contentShape(Circle())
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("删除附件")
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(
                                (isPicked ? Color.zhixuRedWash.opacity(0.55) : Color.zhixuSheetWhite),
                                in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(isPicked ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.9)
                            )
                        }
                    }
                    .padding(.bottom, 10)
                }
            }
        }
    }
}

// MARK: - Account Sheet & Full Native Settings / Storage Screens

struct ZhixuAccountSheetView: View {
    @ObservedObject var store: ZhixuStore
    @Environment(\.dismiss) private var dismiss
    @State private var showLogoutConfirm = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    HStack(spacing: 14) {
                        ZhixuBrandBadge(width: 42)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(store.accountState.username.isEmpty ? "已登录账号" : store.accountState.username)
                                .font(.zhixuSerif(19, weight: .bold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                            Text(store.accountState.serverOrigin.isEmpty ? "https://zhixu.sangyong.site" : store.accountState.serverOrigin)
                                .font(.system(size: 12.5))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                    }
                    .padding(.vertical, 4)
                }

                Section("账号详情") {
                    if !store.accountState.username.isEmpty {
                        LabeledContent("当前账号", value: store.accountState.username)
                    }
                    if !store.accountState.role.isEmpty {
                        LabeledContent("账号角色", value: store.accountState.role)
                    }
                    LabeledContent("服务器", value: store.accountState.serverOrigin.isEmpty ? "https://zhixu.sangyong.site" : store.accountState.serverOrigin)
                }

                Section {
                    NavigationLink {
                        ZhixuSettingsFormContent(store: store, isPushedFromAccount: true)
                    } label: {
                        Label("应用设置与缓存管理", systemImage: "gearshape")
                    }
                }

                Section {
                    Button(role: .destructive) {
                        showLogoutConfirm = true
                    } label: {
                        HStack {
                            Spacer()
                            Label("退出登录", systemImage: "rectangle.portrait.and.arrow.right")
                                .font(.system(size: 15, weight: .semibold))
                            Spacer()
                        }
                    }
                }
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("我的账号")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Color.zhixuCinnabar)
                }
            }
            .confirmationDialog("确认退出当前账号？", isPresented: $showLogoutConfirm, titleVisibility: .visible) {
                Button("退出登录", role: .destructive) {
                    dismiss()
                    store.logout()
                }
                Button("取消", role: .cancel) {}
            }
        }
    }
}

struct ZhixuSettingsSheetView: View {
    @ObservedObject var store: ZhixuStore
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ZhixuSettingsFormContent(store: store, isPushedFromAccount: false)
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("完成") { dismiss() }
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuCinnabar)
                    }
                }
        }
    }
}

private struct ZhixuSettingsFormContent: View {
    @ObservedObject var store: ZhixuStore
    let isPushedFromAccount: Bool

    @State private var storageStats: IosStorageStats? = nil
    @State private var dismissedCount: Int = 0
    @State private var notificationAuthStatus: UNAuthorizationStatus = .notDetermined
    @State private var feedbackNotice: String? = nil

    private var settings: AppSettings { store.appSettings }

    private var appVersionText: String {
        let ver = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "v\(ver) (构建号 \(build))"
    }

    private func highlightColorLabel(_ key: String) -> String {
        switch key {
        case "blue": return "浅蓝"
        case "rose": return "浅粉"
        default: return "浅黄"
        }
    }

    var body: some View {
        List {
            if let feedbackNotice, !feedbackNotice.isEmpty {
                Section {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(Color.zhixuLiveGreen)
                        Text(feedbackNotice)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        Spacer()
                        Button("关闭") { self.feedbackNotice = nil }
                            .font(.system(size: 12, weight: .semibold))
                    }
                }
            }

            // 1. 外观与主题
            Section {
                Picker("主题模式", selection: Binding(
                    get: { settings.themeMode },
                    set: { store.bridge.setThemeMode(mode: $0) }
                )) {
                    Text("跟随系统").tag(AppThemeMode.system)
                    Text("浅色").tag(AppThemeMode.light)
                    Text("深色").tag(AppThemeMode.dark)
                }
                .pickerStyle(.segmented)
            } header: {
                Text("外观与主题")
            } footer: {
                Text("切换即时生效，深色模式采用低眩光暖墨宣纸色板。")
            }

            // 2. PDF 阅读
            Section {
                Picker(selection: Binding(
                    get: { settings.pdfPagingMode },
                    set: { store.bridge.setPdfPagingMode(mode: $0) }
                )) {
                    Text("左右翻页").tag(PdfPagingMode.horizontal)
                    Text("上下连贯").tag(PdfPagingMode.verticalContinuous)
                } label: {
                    Label("PDF 翻页方式", systemImage: "book.pages")
                }

                Picker(selection: Binding(
                    get: { settings.pdfColorFilterMode },
                    set: { store.bridge.setPdfColorFilterMode(mode: $0) }
                )) {
                    Text("原色").tag(PdfColorFilterMode.original)
                    Text("暖黄护眼").tag(PdfColorFilterMode.sepia)
                    Text("夜间反色").tag(PdfColorFilterMode.night)
                    Text("随主题").tag(PdfColorFilterMode.followTheme)
                } label: {
                    Label("PDF 护眼滤镜", systemImage: "eye")
                }

                Picker(selection: Binding(
                    get: { settings.defaultHighlightColor },
                    set: { store.bridge.setDefaultHighlightColor(color: $0) }
                )) {
                    Text("浅黄").tag("yellow")
                    Text("浅蓝").tag("blue")
                    Text("浅粉").tag("rose")
                } label: {
                    Label("默认高亮颜色", systemImage: "highlighter")
                }
            } header: {
                Text("PDF 阅读")
            } footer: {
                Text("\(settings.pdfPagingMode.description)；\(settings.pdfColorFilterMode.description)（默认高亮：\(highlightColorLabel(settings.defaultHighlightColor))）。")
            }

            // 3. 演讲讲稿与屏幕
            Section("演讲讲稿与屏幕") {
                Toggle(isOn: Binding(
                    get: { settings.keepScreenOn },
                    set: { store.bridge.setKeepScreenOn(enabled: $0) }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("阅读与讲稿时保持屏幕常亮")
                        Text("站在台上或连续读论文时不自动息屏")
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
                .tint(Color.zhixuCinnabar)

                Toggle(isOn: Binding(
                    get: { settings.speakerAutoCollapse },
                    set: { store.bridge.setSpeakerAutoCollapse(enabled: $0) }
                )) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("讲稿上滑自动收起辅助栏")
                        Text("滚动时扩大讲稿正文视野")
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
                .tint(Color.zhixuCinnabar)

                Stepper(
                    value: Binding(
                        get: { Int(settings.builtinFontSp.rounded()) },
                        set: { next in
                            let delta = Float(next) - settings.builtinFontSp
                            if abs(delta) >= 0.5 {
                                store.bridge.adjustBuiltinFont(deltaSp: delta)
                            }
                        }
                    ),
                    in: 15...26
                ) {
                    HStack {
                        Text("内置讲稿默认字号")
                        Spacer()
                        Text("\(Int(settings.builtinFontSp.rounded())) pt")
                            .font(.system(size: 13.5, weight: .semibold, design: .monospaced))
                            .foregroundStyle(Color.zhixuCinnabar)
                    }
                }

                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("「未关联页码」提示")
                        Text(dismissedCount > 0 ? "已有 \(dismissedCount) 份讲稿关闭该提示" : "当前未关闭任何讲稿提示")
                            .font(.system(size: 11.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                    Spacer()
                    Button("恢复显示") {
                        store.bridge.clearDismissedUnmappedNoticesAsync {
                            Task { @MainActor in
                                dismissedCount = 0
                                feedbackNotice = "已恢复所有讲稿的「未关联页码」提示"
                            }
                        }
                    }
                    .font(.system(size: 13, weight: .semibold))
                    .disabled(dismissedCount == 0)
                }
            }

            // 4. 通知与提醒
            Section {
                if notificationAuthStatus == .denied {
                    HStack(spacing: 10) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("系统通知权限未开启")
                                .font(.system(size: 13.5, weight: .semibold))
                                .foregroundStyle(Color.zhixuPausedAmber)
                            Text("开启后可接收 AI 完成与演示提醒")
                                .font(.system(size: 11.5))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                        Spacer()
                        Button("去设置") { openSystemSettings() }
                            .font(.system(size: 12.5, weight: .semibold))
                    }
                } else if notificationAuthStatus == .notDetermined {
                    HStack(spacing: 10) {
                        Text("尚未授权系统通知")
                            .font(.system(size: 13.5))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        Spacer()
                        Button("开启通知") { requestNotificationPermission() }
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(Color.zhixuCinnabar)
                    }
                }

                Toggle(isOn: Binding(
                    get: { settings.notifyAgentResult },
                    set: { store.bridge.setNotifyAgentResult(enabled: $0) }
                )) {
                    Text("AI 助手任务完成提醒")
                }
                .tint(Color.zhixuCinnabar)

                Toggle(isOn: Binding(
                    get: { settings.notifySpeakerLive },
                    set: { store.bridge.setNotifySpeakerLive(enabled: $0) }
                )) {
                    Text("电脑开始放映讲稿提醒")
                }
                .tint(Color.zhixuCinnabar)

                Button {
                    sendTestNotification()
                } label: {
                    Label("发送测试通知", systemImage: "bell.badge")
                }

                Button {
                    openSystemSettings()
                } label: {
                    Label("系统通知设置", systemImage: "gear")
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
            } header: {
                Text("通知与提醒")
            }

            // 5. 存储与缓存
            Section("存储与缓存") {
                NavigationLink {
                    ZhixuStorageManagementView(store: store)
                } label: {
                    HStack {
                        Label("存储与缓存管理", systemImage: "internaldrive")
                        Spacer()
                        Text(store.bridge.formatFileBytes(bytes: storageStats?.totalBytes ?? 0))
                            .font(.system(size: 13, design: .monospaced))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
            }

            // 6. 账号与关于
            Section("账号与关于") {
                if !isPushedFromAccount {
                    NavigationLink {
                        ZhixuAccountInlineDetailView(store: store)
                    } label: {
                        HStack {
                            Label("账号管理", systemImage: "person.crop.circle")
                            Spacer()
                            Text(store.accountState.username.isEmpty ? "当前账号" : store.accountState.username)
                                .font(.system(size: 13))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                    }
                }
                LabeledContent("知序 iOS", value: appVersionText)
                LabeledContent("当前服务器", value: store.accountState.serverOrigin.isEmpty ? "https://zhixu.sangyong.site" : store.accountState.serverOrigin)
                LabeledContent("客户端内核", value: "KMP + Compose A2UI")
                LabeledContent("界面材质", value: "iOS 27 Liquid Glass")
            }
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(Color.zhixuPaperBg.ignoresSafeArea())
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text("应用设置")
                    .font(.zhixuSerif(17, weight: .bold))
                    .foregroundStyle(Color.zhixuInkPrimary)
            }
        }
        .onAppear {
            refreshMeta()
        }
    }

    private func refreshMeta() {
        store.bridge.loadStorageStatsAsync { stats in
            Task { @MainActor in self.storageStats = stats }
        }
        store.bridge.loadDismissedUnmappedCountAsync { cnt in
            Task { @MainActor in self.dismissedCount = Int(cnt) }
        }
        UNUserNotificationCenter.current().getNotificationSettings { n in
            Task { @MainActor in self.notificationAuthStatus = n.authorizationStatus }
        }
    }

    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            UNUserNotificationCenter.current().getNotificationSettings { n in
                Task { @MainActor in
                    self.notificationAuthStatus = n.authorizationStatus
                    self.feedbackNotice = granted ? "已开启系统通知权限" : "未获得系统通知权限，可前往系统设置开启"
                }
            }
        }
    }

    private func sendTestNotification() {
        let center = UNUserNotificationCenter.current()
        center.requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            guard granted else {
                Task { @MainActor in
                    self.notificationAuthStatus = .denied
                    self.feedbackNotice = "通知权限未开启，请点「系统通知设置」开启权限"
                }
                return
            }
            let content = UNMutableNotificationContent()
            content.title = "知序 · 测试通知"
            content.body = "通知通道正常，AI 助手任务完成与演示提醒将及时送达。"
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1.0, repeats: false)
            let req = UNNotificationRequest(identifier: "zhixu_test_\(Int(Date().timeIntervalSince1970))", content: content, trigger: trigger)
            center.add(req) { err in
                Task { @MainActor in
                    self.notificationAuthStatus = .authorized
                    self.feedbackNotice = err == nil ? "测试通知已发出，请留意顶部横幅" : "发送失败：\(err!.localizedDescription)"
                }
            }
        }
    }

    private func openSystemSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}

private struct ZhixuAccountInlineDetailView: View {
    @ObservedObject var store: ZhixuStore
    @Environment(\.dismiss) private var dismiss
    @State private var showLogoutConfirm = false

    var body: some View {
        List {
            Section {
                HStack(spacing: 14) {
                    ZhixuBrandBadge(width: 40)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(store.accountState.username.isEmpty ? "已登录账号" : store.accountState.username)
                            .font(.zhixuSerif(18, weight: .bold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        Text(store.accountState.serverOrigin.isEmpty ? "https://zhixu.sangyong.site" : store.accountState.serverOrigin)
                            .font(.system(size: 12.5))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
                .padding(.vertical, 4)
            }

            Section("账号详情") {
                if !store.accountState.username.isEmpty {
                    LabeledContent("当前账号", value: store.accountState.username)
                }
                if !store.accountState.role.isEmpty {
                    LabeledContent("账号角色", value: store.accountState.role)
                }
                LabeledContent("服务器", value: store.accountState.serverOrigin.isEmpty ? "https://zhixu.sangyong.site" : store.accountState.serverOrigin)
            }

            Section {
                Button(role: .destructive) {
                    showLogoutConfirm = true
                } label: {
                    HStack {
                        Spacer()
                        Label("退出登录", systemImage: "rectangle.portrait.and.arrow.right")
                            .font(.system(size: 15, weight: .semibold))
                        Spacer()
                    }
                }
            }
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(Color.zhixuPaperBg.ignoresSafeArea())
        .navigationTitle("我的账号")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("确认退出当前账号？", isPresented: $showLogoutConfirm, titleVisibility: .visible) {
            Button("退出登录", role: .destructive) {
                dismiss()
                store.logout()
            }
            Button("取消", role: .cancel) {}
        }
    }
}

struct ZhixuStorageManagementView: View {
    @ObservedObject var store: ZhixuStore

    @State private var stats: IosStorageStats? = nil
    @State private var isLoading = true
    @State private var isDeleting = false
    @State private var confirmClearGroup: String? = nil
    @State private var feedbackMsg: String? = nil

    private func groupTitle(_ group: String) -> String {
        switch group {
        case "offline": return "离线论文"
        case "speaker": return "讲稿与演示缓存"
        case "other": return "封面与临时缓存"
        default: return "全部本地缓存"
        }
    }

    var body: some View {
        List {
            if let feedbackMsg, !feedbackMsg.isEmpty {
                Section {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(Color.zhixuLiveGreen)
                        Text(feedbackMsg)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuInkPrimary)
                    }
                }
            }

            if isLoading && stats == nil {
                Section {
                    HStack {
                        Spacer()
                        ProgressView().tint(Color.zhixuCinnabar)
                        Spacer()
                    }
                    .padding(.vertical, 20)
                }
            } else if let stats {
                Section("空间占用概览") {
                    LabeledContent("本机总占用") {
                        Text(store.bridge.formatFileBytes(bytes: stats.totalBytes))
                            .font(.system(size: 15, weight: .bold, design: .monospaced))
                            .foregroundStyle(Color.zhixuCinnabar)
                    }

                    storageGroupRow(
                        title: "离线论文",
                        count: Int(stats.offlineCount),
                        bytes: stats.offlineBytes,
                        group: "offline"
                    )
                    storageGroupRow(
                        title: "讲稿与演示缓存",
                        count: Int(stats.speakerCount),
                        bytes: stats.speakerBytes,
                        group: "speaker"
                    )
                    storageGroupRow(
                        title: "封面与临时缓存",
                        count: Int(stats.otherCount),
                        bytes: stats.otherBytes,
                        group: "other"
                    )

                    if stats.totalBytes > 0 {
                        Button(role: .destructive) {
                            confirmClearGroup = "all"
                        } label: {
                            HStack {
                                Spacer()
                                Text("清空全部本地缓存")
                                    .font(.system(size: 14.5, weight: .semibold))
                                Spacer()
                            }
                        }
                        .disabled(isDeleting)
                    }
                }

                Section {
                    if stats.files.isEmpty {
                        Text("本机暂无缓存文件")
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuInkMuted)
                    } else {
                        ForEach(stats.files, id: \.path) { file in
                            HStack(spacing: 10) {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(file.name)
                                        .font(.system(size: 14, weight: .medium))
                                        .foregroundStyle(Color.zhixuInkPrimary)
                                        .lineLimit(1)
                                    Text(file.categoryLabel)
                                        .font(.system(size: 11.5))
                                        .foregroundStyle(Color.zhixuInkMuted)
                                }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                Text(store.bridge.formatFileBytes(bytes: file.sizeBytes))
                                    .font(.system(size: 12.5, design: .monospaced))
                                    .foregroundStyle(Color.zhixuInkMuted)
                            }
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    deletePaths([file.path], sizeBytes: file.sizeBytes)
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                    }
                } header: {
                    Text("已缓存文件（\(stats.files.count) 项 · 左滑单项清理）")
                }
            }
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(Color.zhixuPaperBg.ignoresSafeArea())
        .navigationTitle("存储与缓存管理")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable {
            loadStats()
        }
        .onAppear {
            loadStats()
        }
        .confirmationDialog(
            "确认清理「\(groupTitle(confirmClearGroup ?? ""))」？",
            isPresented: Binding(
                get: { confirmClearGroup != nil },
                set: { if !$0 { confirmClearGroup = nil } }
            ),
            titleVisibility: .visible
        ) {
            if let g = confirmClearGroup {
                Button("确认清理", role: .destructive) {
                    clearGroup(g)
                    confirmClearGroup = nil
                }
            }
            Button("取消", role: .cancel) { confirmClearGroup = nil }
        } message: {
            Text("仅清理本机离线缓存文件，云端资料库和账号数据不受影响。")
        }
    }

    private func storageGroupRow(title: String, count: Int, bytes: Int64, group: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 14.5, weight: .medium))
                    .foregroundStyle(Color.zhixuInkPrimary)
                Text("\(count) 个文件 · \(store.bridge.formatFileBytes(bytes: bytes))")
                    .font(.system(size: 12))
                    .foregroundStyle(Color.zhixuInkMuted)
            }
            Spacer()
            if count > 0 {
                Button("清理") {
                    confirmClearGroup = group
                }
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(Color.zhixuCinnabar)
                .disabled(isDeleting)
            }
        }
    }

    private func loadStats() {
        isLoading = stats == nil
        store.bridge.loadStorageStatsAsync { next in
            Task { @MainActor in
                self.stats = next
                self.isLoading = false
            }
        }
    }

    private func deletePaths(_ paths: [String], sizeBytes: Int64) {
        guard !paths.isEmpty, !isDeleting else { return }
        isDeleting = true
        store.bridge.deleteCachedPathsAsync(paths: paths) { next in
            Task { @MainActor in
                self.stats = next
                self.isDeleting = false
                self.feedbackMsg = "已清理 1 项缓存，释放 \(store.bridge.formatFileBytes(bytes: sizeBytes))"
            }
        }
    }

    private func clearGroup(_ group: String) {
        guard !isDeleting else { return }
        isDeleting = true
        store.bridge.clearCacheGroupAsync(group: group) { next in
            Task { @MainActor in
                self.stats = next
                self.isDeleting = false
                self.feedbackMsg = "已清理「\(groupTitle(group))」"
            }
        }
    }
}

// MARK: - Native UIActivityViewController Share Sheet

struct ZhixuShareItem: Identifiable {
    let id = UUID()
    let items: [Any]
}

enum ZhixuShareHelper {
    static func prepareSharePdfUrl(sourcePath: String, title: String) -> URL? {
        let srcUrl = URL(fileURLWithPath: sourcePath)
        guard FileManager.default.fileExists(atPath: srcUrl.path) else { return nil }
        let cleaned = title
            .replacingOccurrences(of: "[/\\\\:*?\"<>|\\n\\r]+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let baseName = cleaned.isEmpty ? "zhixu_paper" : String(cleaned.prefix(64))
        let fileName = baseName.lowercased().hasSuffix(".pdf") ? baseName : "\(baseName).pdf"
        let destDir = FileManager.default.temporaryDirectory.appendingPathComponent("zhixu_share", isDirectory: true)
        do {
            try FileManager.default.createDirectory(at: destDir, withIntermediateDirectories: true)
            let destUrl = destDir.appendingPathComponent(fileName)
            if FileManager.default.fileExists(atPath: destUrl.path) {
                try FileManager.default.removeItem(at: destUrl)
            }
            try FileManager.default.copyItem(at: srcUrl, to: destUrl)
            return destUrl
        } catch {
            return srcUrl
        }
    }
}

struct ZhixuActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - Native Apple PDFKit Reader (Live Sync + Selection Annotation Menu + Cloud Highlights)

struct ZhixuPdfTextSelectionPayload: Identifiable {
    let id = UUID()
    let page: Int
    let quote: String
    let rects: [IosNormRect]
}

private final class ZhixuHighlightTapDelegate: NSObject, UIGestureRecognizerDelegate {
    func gestureRecognizer(
        _ gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
    ) -> Bool {
        true
    }
}

final class ZhixuSyncPDFView: PDFView {
    var onReadyForInitialJump: (() -> Void)?
    var onAnnotateSelection: ((ZhixuPdfTextSelectionPayload, Bool) -> Void)?
    var onTapAnnotationId: ((String) -> Void)?
    private var didLayoutWithNonZeroBounds = false
    private var lastLaidOutBoundsSize: CGSize = .zero
    private let highlightTapDelegate = ZhixuHighlightTapDelegate()
    private var tapRecognizerInstalled = false

    private static let annotateMenuId = UIAction.Identifier("site.sangyong.zhixu.pdf.annotate")
    private static let highlightMenuId = UIAction.Identifier("site.sangyong.zhixu.pdf.highlight")

    func installHighlightTapIfNeeded() {
        guard !tapRecognizerInstalled else { return }
        tapRecognizerInstalled = true
        let tap = UITapGestureRecognizer(target: self, action: #selector(handleAnnotationTap(_:)))
        tap.cancelsTouchesInView = false
        tap.delegate = highlightTapDelegate
        addGestureRecognizer(tap)
    }

    func syncScaleToFit(resetToFit: Bool) {
        guard document != nil, bounds.width > 1, bounds.height > 1 else { return }
        autoScales = true
        let fit = scaleFactorForSizeToFit
        guard fit.isFinite && fit > 0 else { return }
        minScaleFactor = fit * 0.9
        maxScaleFactor = max(fit * 5.0, 4.0)
        if resetToFit || scaleFactor < minScaleFactor || scaleFactor > maxScaleFactor {
            scaleFactor = fit
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        if bounds.width > 1 && bounds.height > 1 {
            if bounds.size != lastLaidOutBoundsSize {
                let firstValid = !didLayoutWithNonZeroBounds
                lastLaidOutBoundsSize = bounds.size
                syncScaleToFit(resetToFit: firstValid)
            }
            if !didLayoutWithNonZeroBounds {
                didLayoutWithNonZeroBounds = true
                DispatchQueue.main.async { [weak self] in
                    self?.onReadyForInitialJump?()
                }
            }
        }
    }

    func resetInitialLayoutFlag() {
        didLayoutWithNonZeroBounds = bounds.width > 1 && bounds.height > 1
        lastLaidOutBoundsSize = didLayoutWithNonZeroBounds ? bounds.size : .zero
    }

    override func buildMenu(with builder: any UIMenuBuilder) {
        super.buildMenu(with: builder)
        guard onAnnotateSelection != nil,
              builder.action(for: Self.annotateMenuId) == nil,
              let raw = currentSelection?.string?.trimmingCharacters(in: .whitespacesAndNewlines),
              !raw.isEmpty else {
            return
        }
        let annotateAction = UIAction(
            title: "批注",
            image: UIImage(systemName: "highlighter"),
            identifier: Self.annotateMenuId
        ) { [weak self] _ in
            self?.emitSelectionPayload(quickHighlight: false)
        }
        let highlightAction = UIAction(
            title: "高亮",
            image: UIImage(systemName: "pencil.tip"),
            identifier: Self.highlightMenuId
        ) { [weak self] _ in
            self?.emitSelectionPayload(quickHighlight: true)
        }
        let zhixuMenu = UIMenu(
            title: "",
            options: .displayInline,
            children: [annotateAction, highlightAction]
        )
        if builder.menu(for: .standardEdit) != nil {
            builder.insertSibling(zhixuMenu, beforeMenu: .standardEdit)
        } else {
            builder.insertChild(zhixuMenu, atStartOfMenu: .root)
        }
    }

    private func emitSelectionPayload(quickHighlight: Bool) {
        guard let onAnnotateSelection,
              let selection = currentSelection,
              let doc = document else { return }
        let quote = (selection.string ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        guard !quote.isEmpty else { return }

        guard let primaryPage = selection.pages.first else { return }
        let pageIdx = doc.index(for: primaryPage) + 1
        let crop = primaryPage.bounds(for: .cropBox)
        var normRects: [IosNormRect] = []
        if crop.width > 1 && crop.height > 1 {
            for lineSel in selection.selectionsByLine() {
                guard lineSel.pages.contains(primaryPage) else { continue }
                let b = lineSel.bounds(for: primaryPage)
                guard !b.isNull, !b.isEmpty, b.width > 0.5, b.height > 0.5 else { continue }
                let nx = max(0, min(1, Float((b.minX - crop.minX) / crop.width)))
                let ny = max(0, min(1, Float((crop.maxY - b.maxY) / crop.height)))
                let nw = max(0.002, min(1 - nx, Float(b.width / crop.width)))
                let nh = max(0.002, min(1 - ny, Float(b.height / crop.height)))
                normRects.append(IosNormRect(x: nx, y: ny, w: nw, h: nh))
            }
            if normRects.isEmpty {
                let b = selection.bounds(for: primaryPage)
                if !b.isNull, !b.isEmpty, b.width > 0.5, b.height > 0.5 {
                    let nx = max(0, min(1, Float((b.minX - crop.minX) / crop.width)))
                    let ny = max(0, min(1, Float((crop.maxY - b.maxY) / crop.height)))
                    let nw = max(0.002, min(1 - nx, Float(b.width / crop.width)))
                    let nh = max(0.002, min(1 - ny, Float(b.height / crop.height)))
                    normRects.append(IosNormRect(x: nx, y: ny, w: nw, h: nh))
                }
            }
        }
        clearSelection()
        onAnnotateSelection(
            ZhixuPdfTextSelectionPayload(page: pageIdx, quote: quote, rects: normRects),
            quickHighlight
        )
    }

    @objc private func handleAnnotationTap(_ gesture: UITapGestureRecognizer) {
        guard gesture.state == .ended,
              let onTapAnnotationId,
              currentSelection == nil else { return }
        let pt = gesture.location(in: self)
        guard let page = page(for: pt, nearest: false) else { return }
        let pagePt = convert(pt, to: page)
        if let hit = page.annotation(at: pagePt),
           let uname = hit.userName,
           uname.hasPrefix("zhixu:") {
            onTapAnnotationId(String(uname.dropFirst("zhixu:".count)))
            return
        }
        for ann in page.annotations.reversed() {
            guard let uname = ann.userName, uname.hasPrefix("zhixu:") else { continue }
            if ann.bounds.insetBy(dx: -5, dy: -5).contains(pagePt) {
                onTapAnnotationId(String(uname.dropFirst("zhixu:".count)))
                return
            }
        }
    }

    var innerScrollView: UIScrollView? {
        func search(_ view: UIView) -> UIScrollView? {
            if let sv = view as? UIScrollView { return sv }
            for sub in view.subviews {
                if let found = search(sub) { return found }
            }
            return nil
        }
        return search(self)
    }

    var isUserScrolling: Bool {
        guard let sv = innerScrollView else { return false }
        return sv.isTracking || sv.isDragging || sv.isDecelerating
    }

    func jumpToTopOfPage(_ page1Based: Int) {
        guard let doc = document, doc.pageCount > 0 else { return }
        let clamped = max(1, min(page1Based, doc.pageCount))
        guard let target = doc.page(at: clamped - 1) else { return }
        if let sv = innerScrollView {
            sv.setContentOffset(sv.contentOffset, animated: false)
        }
        if displayDirection == .horizontal {
            go(to: target)
        } else {
            let crop = target.bounds(for: .cropBox)
            let dest = PDFDestination(page: target, at: CGPoint(x: 0, y: crop.maxY))
            go(to: dest)
            if currentPage != target {
                go(to: target)
            }
        }
        syncScaleToFit(resetToFit: false)
    }
}

struct PDFKitRepresentable: UIViewRepresentable {
    let filePath: String
    @Binding var currentPage: Int
    @Binding var pageCount: Int
    var targetPage: Int? = nil
    var jumpNonce: Int = 0
    var isHorizontalPaging: Bool = false
    var annotations: [PaperAnnotationDto] = []
    var onUserPageChanged: ((Int, Int) -> Void)? = nil
    var onAnnotateSelection: ((ZhixuPdfTextSelectionPayload, Bool) -> Void)? = nil
    var onTapAnnotationId: ((String) -> Void)? = nil

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> ZhixuSyncPDFView {
        let view = ZhixuSyncPDFView()
        view.autoScales = true
        view.installHighlightTapIfNeeded()
        view.backgroundColor = UIColor.systemBackground
        view.onAnnotateSelection = onAnnotateSelection
        view.onTapAnnotationId = onTapAnnotationId
        context.coordinator.pdfView = view
        view.onReadyForInitialJump = { [weak coordinator = context.coordinator, weak view] in
            guard let coordinator, let view else { return }
            coordinator.performPendingInitialJump(in: view)
        }
        let reloaded = context.coordinator.loadDocumentIfNeeded(in: view, filePath: filePath, initialPage: targetPage)
        context.coordinator.applyPagingModeIfNeeded(in: view, isHorizontal: isHorizontalPaging)
        context.coordinator.syncAnnotationsIfNeeded(in: view, annotations: annotations, force: reloaded)
        context.coordinator.lastJumpNonce = jumpNonce
        NotificationCenter.default.addObserver(
            context.coordinator,
            selector: #selector(Coordinator.pageChanged(_:)),
            name: .PDFViewPageChanged,
            object: view
        )
        return view
    }

    func updateUIView(_ uiView: ZhixuSyncPDFView, context: Context) {
        context.coordinator.parent = self
        context.coordinator.pdfView = uiView
        uiView.onAnnotateSelection = onAnnotateSelection
        uiView.onTapAnnotationId = onTapAnnotationId
        let reloaded = context.coordinator.loadDocumentIfNeeded(in: uiView, filePath: filePath, initialPage: targetPage)
        context.coordinator.applyPagingModeIfNeeded(in: uiView, isHorizontal: isHorizontalPaging)
        context.coordinator.syncAnnotationsIfNeeded(in: uiView, annotations: annotations, force: reloaded)
        if !reloaded, let syncPage = targetPage {
            let nonceChanged = context.coordinator.lastJumpNonce != jumpNonce
            let targetChanged = context.coordinator.lastRequestedTargetPage != syncPage
            if nonceChanged || targetChanged {
                context.coordinator.lastJumpNonce = jumpNonce
                context.coordinator.lastRequestedTargetPage = syncPage
                context.coordinator.jumpToPage(in: uiView, page1Based: syncPage, forceScroll: nonceChanged)
            }
        }
    }

    final class Coordinator: NSObject {
        var parent: PDFKitRepresentable
        weak var pdfView: ZhixuSyncPDFView?
        var loadedPath: String = ""
        var lastJumpNonce: Int = -1
        var lastRequestedTargetPage: Int? = nil
        var pendingInitialPage: Int? = nil
        var programmaticSuppressUntil: TimeInterval = 0
        var lastIsHorizontal: Bool? = nil
        var lastAnnotationsSignature: String = ""

        init(_ parent: PDFKitRepresentable) {
            self.parent = parent
        }

        private func highlightFillColor(for rawColor: String) -> UIColor {
            switch rawColor {
            case "blue":
                return UIColor(red: 0xA8 / 255.0, green: 0xCC / 255.0, blue: 0xF5 / 255.0, alpha: 0.44)
            case "rose":
                return UIColor(red: 0xF2 / 255.0, green: 0xB4 / 255.0, blue: 0xBC / 255.0, alpha: 0.44)
            default:
                return UIColor(red: 0xF6 / 255.0, green: 0xDC / 255.0, blue: 0x73 / 255.0, alpha: 0.44)
            }
        }

        private func highlightStrokeColor(for rawColor: String) -> UIColor {
            switch rawColor {
            case "blue":
                return UIColor(red: 0x2F / 255.0, green: 0x6F / 255.0, blue: 0xB3 / 255.0, alpha: 0.9)
            case "rose":
                return UIColor(red: 0xB8 / 255.0, green: 0x43 / 255.0, blue: 0x52 / 255.0, alpha: 0.9)
            default:
                return UIColor(red: 0xC4 / 255.0, green: 0x90 / 255.0, blue: 0x10 / 255.0, alpha: 0.9)
            }
        }

        func syncAnnotationsIfNeeded(in pdfView: ZhixuSyncPDFView, annotations: [PaperAnnotationDto], force: Bool) {
            guard let doc = pdfView.document, doc.pageCount > 0 else { return }
            let sig = annotations.map { ann in
                "\(ann.id)|\(ann.page)|\(ann.color)|\(ann.rects.count)|\(ann.rect?.count ?? 0)|\(ann.updated)"
            }.joined(separator: ";")
            guard force || sig != lastAnnotationsSignature else { return }
            lastAnnotationsSignature = sig

            var touchedPages: Set<Int> = []
            for pIdx in 0..<doc.pageCount {
                guard let page = doc.page(at: pIdx) else { continue }
                let existing = page.annotations.filter { $0.userName?.hasPrefix("zhixu:") == true }
                if !existing.isEmpty {
                    existing.forEach { page.removeAnnotation($0) }
                    touchedPages.insert(pIdx)
                }
            }

            for ann in annotations {
                let pIdx = Int(ann.page) - 1
                guard pIdx >= 0 && pIdx < doc.pageCount, let page = doc.page(at: pIdx) else { continue }
                let crop = page.bounds(for: .cropBox)
                guard crop.width > 1 && crop.height > 1 else { continue }

                for r in ann.rects where r.count == 4 {
                    let nx = CGFloat(r[0].floatValue)
                    let ny = CGFloat(r[1].floatValue)
                    let nw = CGFloat(r[2].floatValue)
                    let nh = CGFloat(r[3].floatValue)
                    let bounds = CGRect(
                        x: crop.minX + nx * crop.width,
                        y: crop.maxY - (ny + nh) * crop.height,
                        width: max(2, nw * crop.width),
                        height: max(2, nh * crop.height)
                    )
                    let pdfAnn = PDFAnnotation(bounds: bounds, forType: .highlight, withProperties: nil)
                    pdfAnn.color = highlightFillColor(for: ann.color)
                    pdfAnn.userName = "zhixu:\(ann.id)"
                    page.addAnnotation(pdfAnn)
                    touchedPages.insert(pIdx)
                }

                if let box = ann.rect, box.count == 4 {
                    let nx = CGFloat(box[0].floatValue)
                    let ny = CGFloat(box[1].floatValue)
                    let nw = CGFloat(box[2].floatValue)
                    let nh = CGFloat(box[3].floatValue)
                    let bounds = CGRect(
                        x: crop.minX + nx * crop.width,
                        y: crop.maxY - (ny + nh) * crop.height,
                        width: max(4, nw * crop.width),
                        height: max(4, nh * crop.height)
                    )
                    let pdfAnn = PDFAnnotation(bounds: bounds, forType: .square, withProperties: nil)
                    pdfAnn.color = highlightStrokeColor(for: ann.color)
                    pdfAnn.interiorColor = highlightFillColor(for: ann.color).withAlphaComponent(0.22)
                    let border = PDFBorder()
                    border.lineWidth = 1.6
                    border.style = .dashed
                    pdfAnn.border = border
                    pdfAnn.userName = "zhixu:\(ann.id)"
                    page.addAnnotation(pdfAnn)
                    touchedPages.insert(pIdx)
                }
            }

            for pIdx in touchedPages {
                if let page = doc.page(at: pIdx) {
                    pdfView.annotationsChanged(on: page)
                }
            }
            pdfView.setNeedsDisplay()
        }

        func applyPagingModeIfNeeded(in pdfView: ZhixuSyncPDFView, isHorizontal: Bool) {
            guard lastIsHorizontal != isHorizontal else { return }
            lastIsHorizontal = isHorizontal
            let preservePage = pdfView.currentPage
            pdfView.usePageViewController(false, withViewOptions: nil)
            pdfView.displayMode = .singlePageContinuous
            pdfView.displayDirection = isHorizontal ? .horizontal : .vertical
            pdfView.displaysPageBreaks = true
            pdfView.pageBreakMargins = isHorizontal
                ? UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
                : UIEdgeInsets(top: 6, left: 0, bottom: 6, right: 0)
            pdfView.syncScaleToFit(resetToFit: true)
            if let preservePage {
                pdfView.go(to: preservePage)
            }
        }

        private var isProgrammaticJumpActive: Bool {
            CFAbsoluteTimeGetCurrent() < programmaticSuppressUntil
        }

        private func suppressProgrammatic(for seconds: TimeInterval = 0.45) {
            programmaticSuppressUntil = max(programmaticSuppressUntil, CFAbsoluteTimeGetCurrent() + seconds)
        }

        @discardableResult
        func loadDocumentIfNeeded(in pdfView: ZhixuSyncPDFView, filePath: String, initialPage: Int?) -> Bool {
            guard loadedPath != filePath || pdfView.document == nil else { return false }
            loadedPath = filePath
            lastAnnotationsSignature = ""
            guard let doc = PDFDocument(url: URL(fileURLWithPath: filePath)) else { return false }
            suppressProgrammatic(for: 0.6)
            pdfView.document = doc
            pdfView.syncScaleToFit(resetToFit: true)
            lastRequestedTargetPage = initialPage
            let initialClamped = initialPage.map { max(1, min($0, max(doc.pageCount, 1))) } ?? 1
            if let requested = initialPage, requested > 1 {
                pendingInitialPage = initialClamped
                if pdfView.bounds.width > 1 && pdfView.bounds.height > 1 {
                    DispatchQueue.main.async { [weak self, weak pdfView] in
                        guard let self, let pdfView else { return }
                        self.performPendingInitialJump(in: pdfView)
                    }
                }
            } else {
                pendingInitialPage = nil
            }
            DispatchQueue.main.async { [weak pdfView] in
                pdfView?.syncScaleToFit(resetToFit: true)
                self.parent.pageCount = doc.pageCount
                self.parent.currentPage = initialClamped
            }
            return true
        }

        func performPendingInitialJump(in pdfView: ZhixuSyncPDFView) {
            guard let page = pendingInitialPage else { return }
            pendingInitialPage = nil
            suppressProgrammatic(for: 0.5)
            pdfView.syncScaleToFit(resetToFit: true)
            pdfView.jumpToTopOfPage(page)
            // Second pass after PDFKit finishes laying out continuous scroll content
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.12) { [weak self, weak pdfView] in
                guard let self, let pdfView else { return }
                self.suppressProgrammatic(for: 0.35)
                pdfView.syncScaleToFit(resetToFit: false)
                pdfView.jumpToTopOfPage(page)
            }
        }

        func jumpToPage(in pdfView: ZhixuSyncPDFView, page1Based: Int, forceScroll: Bool) {
            guard let doc = pdfView.document, doc.pageCount > 0 else { return }
            let clamped = max(1, min(page1Based, doc.pageCount))
            lastRequestedTargetPage = page1Based
            if pdfView.bounds.width <= 1 || pdfView.bounds.height <= 1 {
                pendingInitialPage = clamped
                return
            }
            if !forceScroll, let cur = pdfView.currentPage, doc.index(for: cur) + 1 == clamped {
                return
            }
            suppressProgrammatic(for: 0.45)
            pdfView.jumpToTopOfPage(clamped)
            DispatchQueue.main.async {
                self.parent.currentPage = clamped
            }
        }

        @objc func pageChanged(_ notification: Notification) {
            guard let pdfView = notification.object as? ZhixuSyncPDFView,
                  let page = pdfView.currentPage,
                  let doc = pdfView.document else { return }
            let idx = doc.index(for: page) + 1
            let total = doc.pageCount
            let isUserDriven = !isProgrammaticJumpActive && pdfView.isUserScrolling
            DispatchQueue.main.async {
                self.parent.currentPage = idx
                self.parent.pageCount = total
                if isUserDriven {
                    self.parent.onUserPageChanged?(idx, total)
                }
            }
        }
    }
}

private enum ZhixuAnnotationEditorTarget: Identifiable {
    case create(page: Int, quote: String, rects: [IosNormRect])
    case edit(PaperAnnotationDto)

    var id: String {
        switch self {
        case .create(let page, let quote, _):
            return "create_\(page)_\(quote.prefix(16))"
        case .edit(let ann):
            return "edit_\(ann.id)"
        }
    }
}

struct ZhixuPdfReaderView: View {
    @ObservedObject var store: ZhixuStore
    let route: PaperRoute
    @Environment(\.colorScheme) private var colorScheme

    @State private var localPath: String? = nil
    @State private var errorMsg: String? = nil
    @State private var currentPage: Int = 1
    @State private var pageCount: Int = 0
    @State private var annotations: [PaperAnnotationDto] = []
    @State private var showAnnotationsSheet = false
    @State private var editorTarget: ZhixuAnnotationEditorTarget? = nil
    @State private var jumpTargetPage: Int? = nil
    @State private var jumpNonce: Int = 0
    @State private var toastMsg: String? = nil
    @State private var shareItem: ZhixuShareItem? = nil
    @State private var immersiveMode: Bool = false
    @State private var showQuickToolsSheet: Bool = false
    @State private var scrubPageValue: Double = 1.0
    @State private var hasUserNavigated: Bool = false
    @State private var readingObservedSec: Double = 0
    @State private var saveProgressTask: Task<Void, Never>? = nil
    @State private var lastSavedPage: Int = 0

    private var useNightInvert: Bool {
        switch store.appSettings.pdfColorFilterMode {
        case .night: return true
        case .followTheme: return colorScheme == .dark
        default: return false
        }
    }

    private var useSepiaTint: Bool {
        store.appSettings.pdfColorFilterMode == .sepia
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            Color.zhixuPaperBg.ignoresSafeArea()

            if let errorMsg {
                VStack(spacing: 12) {
                    Image(systemName: "exclamationmark.triangle")
                        .font(.system(size: 28))
                        .foregroundStyle(Color.zhixuCinnabar)
                    Text(errorMsg)
                        .font(.system(size: 14))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .multilineTextAlignment(.center)
                }
                .padding(24)
            } else if let localPath {
                ZStack {
                    PDFKitRepresentable(
                        filePath: localPath,
                        currentPage: $currentPage,
                        pageCount: $pageCount,
                        targetPage: jumpTargetPage,
                        jumpNonce: jumpNonce,
                        isHorizontalPaging: store.appSettings.pdfPagingMode == .horizontal,
                        annotations: annotations,
                        onUserPageChanged: { page, _ in
                            hasUserNavigated = true
                            scheduleSaveReadingPage(page)
                        },
                        onAnnotateSelection: { payload, quickHighlight in
                            if quickHighlight {
                                quickSaveHighlight(payload)
                            } else {
                                editorTarget = .create(
                                    page: payload.page,
                                    quote: payload.quote,
                                    rects: payload.rects
                                )
                            }
                        },
                        onTapAnnotationId: { annId in
                            if let found = annotations.first(where: { $0.id == annId }) {
                                editorTarget = .edit(found)
                            }
                        }
                    )
                    .colorInvert(enabled: useNightInvert)
                    .ignoresSafeArea(.container, edges: .bottom)

                    if useSepiaTint {
                        Color(hex: 0xF3E6C8)
                            .opacity(0.28)
                            .blendMode(.multiply)
                            .ignoresSafeArea()
                            .allowsHitTesting(false)
                    }

                    if !immersiveMode && pageCount > 1 {
                        VStack {
                            ZhixuReadingProgressBar(
                                progress: Double(currentPage) / Double(pageCount),
                                height: 2.5,
                                trackColor: Color.zhixuPanelBg.opacity(0.6)
                            )
                            Spacer()
                        }
                        .allowsHitTesting(false)
                    }
                }

                if immersiveMode {
                    HStack {
                        Spacer()
                        Button {
                            ZhixuHaptics.selection()
                            withAnimation(.easeInOut(duration: 0.2)) { immersiveMode = false }
                        } label: {
                            Label("\(currentPage)/\(max(pageCount, 1)) · 退出沉浸", systemImage: "eye")
                                .font(.system(size: 12, weight: .semibold, design: .monospaced))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .zhixuLiquidGlass(in: Capsule(), interactive: true)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.trailing, 14)
                    .padding(.bottom, 16)
                } else {
                    VStack(spacing: 8) {
                        if let toastMsg {
                            Text(toastMsg)
                                .font(.system(size: 12.5, weight: .semibold))
                                .foregroundStyle(Color.zhixuLiveGreen)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 7)
                                .background(Color.zhixuLiveGreenWash, in: Capsule())
                                .overlay(Capsule().stroke(Color.zhixuLiveGreenBorder, lineWidth: 0.7))
                                .transition(.opacity.combined(with: .move(edge: .bottom)))
                        }

                        if pageCount > 0 {
                            HStack(spacing: 4) {
                                Button {
                                    let target = max(1, currentPage - 1)
                                    guard target != currentPage else { return }
                                    ZhixuHaptics.selection()
                                    hasUserNavigated = true
                                    jumpTargetPage = target
                                    jumpNonce += 1
                                    scheduleSaveReadingPage(target)
                                } label: {
                                    Image(systemName: "chevron.left")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(currentPage > 1 ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                                        .frame(width: 30, height: 30)
                                        .contentShape(Circle())
                                }
                                .buttonStyle(.plain)
                                .disabled(currentPage <= 1)
                                .accessibilityLabel("上一页")

                                Button {
                                    ZhixuHaptics.selection()
                                    scrubPageValue = Double(currentPage)
                                    showQuickToolsSheet = true
                                } label: {
                                    HStack(spacing: 5) {
                                        Image(systemName: "slider.horizontal.3")
                                            .font(.system(size: 11, weight: .semibold))
                                            .foregroundStyle(Color.zhixuInkMuted)
                                        Text("\(currentPage) / \(pageCount)")
                                            .font(.system(size: 12.5, weight: .semibold, design: .monospaced))
                                            .foregroundStyle(Color.zhixuInkPrimary)
                                    }
                                    .padding(.horizontal, 10)
                                    .frame(height: 30)
                                    .contentShape(Capsule())
                                }
                                .buttonStyle(.plain)

                                Button {
                                    let target = min(pageCount, currentPage + 1)
                                    guard target != currentPage else { return }
                                    ZhixuHaptics.selection()
                                    hasUserNavigated = true
                                    jumpTargetPage = target
                                    jumpNonce += 1
                                    scheduleSaveReadingPage(target)
                                } label: {
                                    Image(systemName: "chevron.right")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(currentPage < pageCount ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                                        .frame(width: 30, height: 30)
                                        .contentShape(Circle())
                                }
                                .buttonStyle(.plain)
                                .disabled(currentPage >= pageCount)
                                .accessibilityLabel("下一页")
                            }
                            .padding(.horizontal, 6)
                            .padding(.vertical, 3)
                            .zhixuLiquidGlass(in: Capsule(), interactive: true)
                        }
                    }
                    .padding(.bottom, 16)
                }
            } else {
                VStack(spacing: 12) {
                    ProgressView().tint(Color.zhixuCinnabar)
                    Text("正在加载 PDF…")
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuInkMuted)
                }
            }
        }
        .navigationTitle(route.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(.hidden, for: .tabBar)
        .toolbar(immersiveMode ? .hidden : .visible, for: .navigationBar)
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button {
                    ZhixuHaptics.selection()
                    withAnimation(.easeInOut(duration: 0.2)) { immersiveMode = true }
                } label: {
                    Image(systemName: "eye.slash")
                }
                .accessibilityLabel("沉浸阅读")

                Button {
                    showAnnotationsSheet = true
                } label: {
                    HStack(spacing: 3) {
                        Image(systemName: "highlighter")
                        if !annotations.isEmpty {
                            Text("\(annotations.count)")
                                .font(.system(size: 11.5, weight: .bold, design: .monospaced))
                        }
                    }
                }
                .accessibilityLabel("批注与笔记")

                if let localPath {
                    Button {
                        if let url = ZhixuShareHelper.prepareSharePdfUrl(sourcePath: localPath, title: route.title) {
                            shareItem = ZhixuShareItem(items: [url])
                        }
                    } label: {
                        Image(systemName: "square.and.arrow.up")
                    }
                    .accessibilityLabel("分享 PDF")
                }
            }
        }
        .sheet(item: $editorTarget) { target in
            ZhixuAnnotationEditorSheet(
                store: store,
                paperId: route.paperId,
                target: target,
                onSaved: { saved in
                    Task { @MainActor in
                        if let idx = annotations.firstIndex(where: { $0.id == saved.id }) {
                            annotations[idx] = saved
                            showToast("批注已更新并同步")
                        } else {
                            annotations.append(saved)
                            showToast("批注已同步到知序")
                        }
                    }
                },
                onDeleted: { deletedId in
                    Task { @MainActor in
                        annotations.removeAll { $0.id == deletedId }
                        showToast("已删除批注")
                    }
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showAnnotationsSheet) {
            ZhixuPaperAnnotationsListSheet(
                store: store,
                paperId: route.paperId,
                paperTitle: route.title,
                totalPages: max(pageCount, 1),
                currentPage: currentPage,
                annotations: $annotations,
                onJumpToPage: { page in
                    showAnnotationsSheet = false
                    jumpTargetPage = page
                    jumpNonce += 1
                },
                onEditAnnotation: { ann in
                    showAnnotationsSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                        editorTarget = .edit(ann)
                    }
                },
                onAddPageNote: {
                    showAnnotationsSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                        editorTarget = .create(page: max(currentPage, 1), quote: "", rects: [])
                    }
                }
            )
            .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showQuickToolsSheet) {
            NavigationStack {
                VStack(alignment: .leading, spacing: 16) {
                    if pageCount > 1 {
                        let previewPage = Int(scrubPageValue.rounded())
                        let pct = Int((Double(previewPage) / Double(pageCount) * 100.0).rounded())
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
                                Text("快速拖动跳页")
                                    .font(.system(size: 13.5, weight: .semibold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                                Spacer()
                                Text("第 \(previewPage) / \(pageCount) 页（\(pct)%）")
                                    .font(.system(size: 12.5, weight: .semibold, design: .monospaced))
                                    .foregroundStyle(Color.zhixuCinnabar)
                            }
                            Slider(
                                value: $scrubPageValue,
                                in: 1...Double(pageCount),
                                step: 1
                            ) { editing in
                                if !editing {
                                    let target = Int(scrubPageValue.rounded())
                                    hasUserNavigated = true
                                    jumpTargetPage = target
                                    jumpNonce += 1
                                    scheduleSaveReadingPage(target)
                                }
                            }
                            .tint(Color.zhixuCinnabar)
                            .onChange(of: Int(scrubPageValue.rounded())) { _, _ in
                                ZhixuHaptics.selection()
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("翻页方向")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        Picker("翻页方向", selection: Binding(
                            get: { store.appSettings.pdfPagingMode },
                            set: {
                                ZhixuHaptics.selection()
                                store.bridge.setPdfPagingMode(mode: $0)
                            }
                        )) {
                            Text("左右翻页").tag(PdfPagingMode.horizontal)
                            Text("上下连贯").tag(PdfPagingMode.verticalContinuous)
                        }
                        .pickerStyle(.segmented)
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("阅读护眼滤镜")
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                        HStack(spacing: 8) {
                            ForEach([PdfColorFilterMode.original, .sepia, .night, .followTheme], id: \.self) { mode in
                                let selected = store.appSettings.pdfColorFilterMode == mode
                                Button {
                                    ZhixuHaptics.selection()
                                    store.bridge.setPdfColorFilterMode(mode: mode)
                                } label: {
                                    Text(mode.label)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundStyle(selected ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 8)
                                        .background(selected ? Color.zhixuRedWash : Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 9))
                                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(selected ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    Toggle(isOn: Binding(
                        get: { store.appSettings.keepScreenOn },
                        set: { store.bridge.setKeepScreenOn(enabled: $0) }
                    )) {
                        Label("阅读时保持屏幕常亮", systemImage: "sun.max")
                            .font(.system(size: 14, weight: .medium))
                            .foregroundStyle(Color.zhixuInkPrimary)
                    }
                    .tint(Color.zhixuCinnabar)

                    Spacer()
                }
                .padding(16)
                .background(Color.zhixuPaperBg.ignoresSafeArea())
                .navigationTitle("阅读工具")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("完成") { showQuickToolsSheet = false }
                    }
                }
            }
            .presentationDetents([.height(355)])
        }
        .sheet(item: $shareItem) { item in
            ZhixuActivityShareSheet(items: item.items)
        }
        .onChange(of: store.appSettings.keepScreenOn) { _, next in
            UIApplication.shared.isIdleTimerDisabled = next
        }
        .onAppear {
            UIApplication.shared.isIdleTimerDisabled = store.appSettings.keepScreenOn
            store.bridge.loadPaperReadingStateAsync(
                paperId: route.paperId,
                onSuccess: { rs in
                    Task { @MainActor in
                        self.readingObservedSec = rs.serverTime?.doubleValue ?? rs.observed
                        let remotePage = Int(rs.page)
                        if remotePage > 1 && !self.hasUserNavigated {
                            self.lastSavedPage = remotePage
                            self.jumpTargetPage = remotePage
                            self.jumpNonce += 1
                        }
                    }
                },
                onError: { _ in }
            )
            store.bridge.loadPaperAnnotationsAsync(
                paperId: route.paperId,
                onSuccess: { list in
                    Task { @MainActor in self.annotations = list }
                },
                onError: { _ in }
            )
            guard localPath == nil else { return }
            store.bridge.ensurePaperReadablePathAsync(
                paperId: route.paperId,
                fileUrl: route.fileUrl,
                onSuccess: { path in
                    Task { @MainActor in self.localPath = path }
                },
                onError: { err in
                    Task { @MainActor in self.errorMsg = err }
                }
            )
        }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
            saveProgressTask?.cancel()
            if currentPage >= 1 && currentPage != lastSavedPage && hasUserNavigated {
                scheduleSaveReadingPage(currentPage, immediate: true)
            }
        }
    }

    private func scheduleSaveReadingPage(_ page: Int, immediate: Bool = false) {
        let clamped = max(1, page)
        saveProgressTask?.cancel()
        if immediate {
            lastSavedPage = clamped
            store.bridge.savePaperReadingPageAsync(
                paperId: route.paperId,
                page: Int32(clamped),
                observed: readingObservedSec,
                onSuccess: { rs in
                    Task { @MainActor in
                        self.readingObservedSec = rs.serverTime?.doubleValue ?? rs.observed
                    }
                },
                onError: { _ in }
            )
            return
        }
        saveProgressTask = Task {
            try? await Task.sleep(nanoseconds: 700_000_000)
            guard !Task.isCancelled else { return }
            await MainActor.run {
                guard clamped != self.lastSavedPage else { return }
                self.lastSavedPage = clamped
                self.store.bridge.savePaperReadingPageAsync(
                    paperId: self.route.paperId,
                    page: Int32(clamped),
                    observed: self.readingObservedSec,
                    onSuccess: { rs in
                        Task { @MainActor in
                            self.readingObservedSec = rs.serverTime?.doubleValue ?? rs.observed
                        }
                    },
                    onError: { _ in }
                )
            }
        }
    }

    private func quickSaveHighlight(_ payload: ZhixuPdfTextSelectionPayload) {
        let color = store.appSettings.defaultHighlightColor
        store.bridge.addPaperAnnotationAsync(
            paperId: route.paperId,
            page: Int32(payload.page),
            color: color,
            quote: payload.quote,
            noteText: "",
            rects: payload.rects,
            onSuccess: { created in
                Task { @MainActor in
                    ZhixuHaptics.success()
                    self.annotations.append(created)
                    self.showToast("已高亮并同步")
                }
            },
            onError: { err in
                Task { @MainActor in
                    self.showToast("保存失败：\(err)")
                }
            }
        )
    }

    private func showToast(_ text: String) {
        withAnimation(.easeInOut(duration: 0.2)) {
            toastMsg = text
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) {
            if toastMsg == text {
                withAnimation(.easeInOut(duration: 0.2)) {
                    toastMsg = nil
                }
            }
        }
    }
}

// MARK: - Native Annotation Editor & Annotations List Sheets

private struct ZhixuAnnotationEditorSheet: View {
    @ObservedObject var store: ZhixuStore
    let paperId: String
    let target: ZhixuAnnotationEditorTarget
    let onSaved: (PaperAnnotationDto) -> Void
    let onDeleted: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var selectedColor: String = "yellow"
    @State private var noteText: String = ""
    @State private var isSaving: Bool = false
    @State private var errorMsg: String? = nil
    @State private var showDeleteConfirm: Bool = false

    private let colorChoices: [(id: String, name: String, hex: UInt32)] = [
        ("yellow", "浅黄", 0xF6DC73),
        ("blue", "浅蓝", 0xA8CCF5),
        ("rose", "浅粉", 0xF2B4BC)
    ]

    private var pageNum: Int32 {
        switch target {
        case .create(let page, _, _): return Int32(page)
        case .edit(let ann): return ann.page
        }
    }

    private var quoteText: String {
        switch target {
        case .create(_, let quote, _): return quote.trimmingCharacters(in: .whitespacesAndNewlines)
        case .edit(let ann): return ann.quote.trimmingCharacters(in: .whitespacesAndNewlines)
        }
    }

    private var editingAnnotation: PaperAnnotationDto? {
        if case .edit(let ann) = target { return ann }
        return nil
    }

    var body: some View {
        NavigationStack {
            Form {
                if !quoteText.isEmpty {
                    Section("选中原文 · 第 \(pageNum) 页") {
                        Text("“\(quoteText)”")
                            .font(.system(size: 13.5))
                            .italic()
                            .foregroundStyle(Color.zhixuInkMuted)
                            .textSelection(.enabled)
                    }
                } else {
                    Section("位置") {
                        LabeledContent("所在页码", value: "第 \(pageNum) 页")
                    }
                }

                Section("高亮颜色") {
                    HStack(spacing: 12) {
                        ForEach(colorChoices, id: \.id) { choice in
                            let selected = selectedColor == choice.id
                            Button {
                                selectedColor = choice.id
                            } label: {
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(Color(hex: choice.hex))
                                        .frame(width: 14, height: 14)
                                    Text(choice.name)
                                        .font(.system(size: 13, weight: selected ? .bold : .medium))
                                        .foregroundStyle(selected ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(selected ? Color.zhixuRedWash : Color.zhixuPanelBg, in: Capsule())
                                .overlay(
                                    Capsule()
                                        .stroke(selected ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.8)
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 2)
                }

                Section("个人理解与笔记") {
                    TextEditor(text: $noteText)
                        .frame(minHeight: 110)
                        .font(.system(size: 15))
                }

                if let errorMsg, !errorMsg.isEmpty {
                    Section {
                        Text(errorMsg)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuCinnabar)
                    }
                }

                if editingAnnotation != nil {
                    Section {
                        Button(role: .destructive) {
                            showDeleteConfirm = true
                        } label: {
                            HStack {
                                Spacer()
                                Text("删除这条批注")
                                    .font(.system(size: 15, weight: .semibold))
                                Spacer()
                            }
                        }
                        .disabled(isSaving)
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationTitle(editingAnnotation != nil ? "编辑批注" : (quoteText.isEmpty ? "添加本页笔记" : "添加划词批注"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("取消") { dismiss() }
                        .disabled(isSaving)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        save()
                    } label: {
                        if isSaving {
                            ProgressView().scaleEffect(0.8)
                        } else {
                            Text("保存")
                                .fontWeight(.semibold)
                                .foregroundStyle(Color.zhixuCinnabar)
                        }
                    }
                    .disabled(isSaving || (quoteText.isEmpty && noteText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty))
                }
            }
            .onAppear {
                switch target {
                case .create:
                    selectedColor = store.appSettings.defaultHighlightColor
                    noteText = ""
                case .edit(let ann):
                    selectedColor = ann.color.isEmpty ? "yellow" : ann.color
                    noteText = ann.text
                }
            }
            .confirmationDialog("确认删除这条批注？", isPresented: $showDeleteConfirm, titleVisibility: .visible) {
                if let ann = editingAnnotation {
                    Button("删除批注", role: .destructive) {
                        deleteAnnotation(ann.id)
                    }
                }
                Button("取消", role: .cancel) {}
            }
        }
    }

    private func save() {
        isSaving = true
        errorMsg = nil
        switch target {
        case .create(let page, let quote, let rects):
            store.bridge.addPaperAnnotationAsync(
                paperId: paperId,
                page: Int32(page),
                color: selectedColor,
                quote: quote,
                noteText: noteText,
                rects: rects,
                onSuccess: { created in
                    Task { @MainActor in
                        isSaving = false
                        onSaved(created)
                        dismiss()
                    }
                },
                onError: { err in
                    Task { @MainActor in
                        isSaving = false
                        errorMsg = err
                    }
                }
            )
        case .edit(let ann):
            let normRects: [IosNormRect] = ann.rects.compactMap { r in
                guard r.count == 4 else { return nil }
                return IosNormRect(x: r[0].floatValue, y: r[1].floatValue, w: r[2].floatValue, h: r[3].floatValue)
            }
            let boxRect: IosNormRect? = {
                guard let b = ann.rect, b.count == 4 else { return nil }
                return IosNormRect(x: b[0].floatValue, y: b[1].floatValue, w: b[2].floatValue, h: b[3].floatValue)
            }()
            store.bridge.updatePaperAnnotationAsync(
                paperId: paperId,
                annotationId: ann.id,
                page: ann.page,
                color: selectedColor,
                quote: ann.quote,
                noteText: noteText,
                rects: normRects,
                boxRect: boxRect,
                onSuccess: { updated in
                    Task { @MainActor in
                        isSaving = false
                        onSaved(updated)
                        dismiss()
                    }
                },
                onError: { err in
                    Task { @MainActor in
                        isSaving = false
                        errorMsg = err
                    }
                }
            )
        }
    }

    private func deleteAnnotation(_ annId: String) {
        isSaving = true
        store.bridge.deletePaperAnnotationAsync(
            paperId: paperId,
            annotationId: annId,
            onSuccess: {
                Task { @MainActor in
                    isSaving = false
                    onDeleted(annId)
                    dismiss()
                }
            },
            onError: { err in
                Task { @MainActor in
                    isSaving = false
                    errorMsg = err
                }
            }
        )
    }
}

private struct ZhixuPaperAnnotationsListSheet: View {
    @ObservedObject var store: ZhixuStore
    let paperId: String
    let paperTitle: String
    let totalPages: Int
    let currentPage: Int
    @Binding var annotations: [PaperAnnotationDto]
    let onJumpToPage: (Int) -> Void
    let onEditAnnotation: (PaperAnnotationDto) -> Void
    let onAddPageNote: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var shareItem: ZhixuShareItem? = nil

    private func colorDotHex(_ raw: String) -> UInt32 {
        switch raw {
        case "blue": return 0xA8CCF5
        case "rose": return 0xF2B4BC
        default: return 0xF6DC73
        }
    }

    var body: some View {
        NavigationStack {
            Group {
                if annotations.isEmpty {
                    ContentUnavailableView(
                        "暂无批注与笔记",
                        systemImage: "highlighter",
                        description: Text("在 PDF 上长按选中文字，点菜单「批注」或「高亮」；也可以点击右上角 + 添加本页笔记。")
                    )
                    .background(Color.zhixuPaperBg.ignoresSafeArea())
                } else {
                    let sorted = annotations.sorted {
                        if $0.page != $1.page { return $0.page < $1.page }
                        return $0.created < $1.created
                    }
                    List {
                        ForEach(sorted, id: \.id) { ann in
                            Button {
                                onJumpToPage(Int(ann.page))
                            } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    HStack(spacing: 6) {
                                        Circle()
                                            .fill(Color(hex: colorDotHex(ann.color)))
                                            .frame(width: 9, height: 9)
                                        Text("第 \(ann.page) 页")
                                            .font(.system(size: 12, weight: .bold))
                                            .foregroundStyle(Color.zhixuCinnabar)
                                        Spacer()
                                        Button("编辑") {
                                            onEditAnnotation(ann)
                                        }
                                        .font(.system(size: 12, weight: .semibold))
                                        .buttonStyle(.borderless)
                                    }
                                    let q = ann.quote.trimmingCharacters(in: .whitespacesAndNewlines)
                                    if !q.isEmpty {
                                        Text("“\(q)”")
                                            .font(.system(size: 12.5))
                                            .italic()
                                            .foregroundStyle(Color.zhixuInkMuted)
                                            .lineLimit(3)
                                    }
                                    let t = ann.text.trimmingCharacters(in: .whitespacesAndNewlines)
                                    if !t.isEmpty {
                                        Text(t)
                                            .font(.system(size: 14))
                                            .foregroundStyle(Color.zhixuInkPrimary)
                                            .lineLimit(4)
                                    }
                                }
                                .padding(.vertical, 4)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    store.bridge.deletePaperAnnotationAsync(
                                        paperId: paperId,
                                        annotationId: ann.id,
                                        onSuccess: {
                                            Task { @MainActor in
                                                annotations.removeAll { $0.id == ann.id }
                                            }
                                        },
                                        onError: { _ in }
                                    )
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                    }
                    .listStyle(.insetGrouped)
                    .scrollContentBackground(.hidden)
                    .background(Color.zhixuPaperBg.ignoresSafeArea())
                }
            }
            .navigationTitle("批注与笔记（\(annotations.count)）")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItemGroup(placement: .topBarLeading) {
                    Button {
                        onAddPageNote()
                    } label: {
                        Image(systemName: "plus")
                    }
                    .accessibilityLabel("添加第 \(currentPage) 页笔记")

                    if !annotations.isEmpty {
                        Button {
                            exportMarkdown()
                        } label: {
                            Image(systemName: "square.and.arrow.up")
                        }
                        .accessibilityLabel("导出批注 Markdown")
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .fontWeight(.semibold)
                }
            }
            .sheet(item: $shareItem) { share in
                ZhixuActivityShareSheet(items: share.items)
            }
        }
    }

    private func exportMarkdown() {
        let md = store.bridge.buildAnnotationsMarkdown(
            paperTitle: paperTitle,
            totalPages: Int32(totalPages),
            annotations: annotations
        )
        let safe = paperTitle
            .replacingOccurrences(of: "[/\\\\:*?\"<>|\\n\\r]+", with: "_", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let base = safe.isEmpty ? "paper_notes" : String(safe.prefix(40))
        let dest = FileManager.default.temporaryDirectory.appendingPathComponent("\(base)_批注.md")
        if (try? md.write(to: dest, atomically: true, encoding: .utf8)) != nil {
            shareItem = ZhixuShareItem(items: [dest])
        }
    }
}

private extension View {
    @ViewBuilder
    func colorInvert(enabled: Bool) -> some View {
        if enabled {
            self.colorInvert().brightness(-0.04)
        } else {
            self
        }
    }
}

// MARK: - Native WKWebView Preview (with Ktor session cookie injection)

struct WKWebViewRepresentable: UIViewRepresentable {
    let bridge: ZhixuIosBridge?
    let url: URL?
    let localFilePath: String?
    var estimatedProgress: Binding<Double>? = nil
    var allowsBackForwardGestures: Bool = true
    var disableBounce: Bool = false

    func makeCoordinator() -> Coordinator {
        Coordinator(estimatedProgress: estimatedProgress)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        if #available(iOS 15.4, *) {
            config.preferences.isElementFullscreenEnabled = true
        }
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.allowsBackForwardNavigationGestures = allowsBackForwardGestures
        if disableBounce {
            webView.scrollView.bounces = false
        }
        context.coordinator.observe(webView)
        loadContent(into: webView)
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        context.coordinator.estimatedProgress = estimatedProgress
    }

    final class Coordinator: NSObject {
        var estimatedProgress: Binding<Double>?
        private var progressObservation: NSKeyValueObservation?

        init(estimatedProgress: Binding<Double>?) {
            self.estimatedProgress = estimatedProgress
        }

        func observe(_ webView: WKWebView) {
            progressObservation?.invalidate()
            progressObservation = webView.observe(\.estimatedProgress, options: [.new]) { [weak self] view, _ in
                let value = view.estimatedProgress
                Task { @MainActor in
                    self?.estimatedProgress?.wrappedValue = value
                }
            }
        }

        deinit {
            progressObservation?.invalidate()
        }
    }

    private func loadContent(into webView: WKWebView) {
        if let localFilePath {
            let fileUrl = URL(fileURLWithPath: localFilePath)
            webView.loadFileURL(fileUrl, allowingReadAccessTo: fileUrl.deletingLastPathComponent())
            return
        }
        guard let url else { return }
        guard let bridge else {
            webView.load(URLRequest(url: url))
            return
        }
        bridge.loadSessionCookiesAsync { snapshots in
            DispatchQueue.main.async {
                let cookieStore = webView.configuration.websiteDataStore.httpCookieStore
                let group = DispatchGroup()
                for snap in snapshots {
                    let domain = snap.domain.isEmpty ? (url.host ?? "zhixu.sangyong.site") : snap.domain
                    let props: [HTTPCookiePropertyKey: Any] = [
                        .domain: domain,
                        .path: snap.path.isEmpty ? "/" : snap.path,
                        .name: snap.name,
                        .value: snap.value,
                        .secure: url.scheme == "https" ? "TRUE" : "FALSE"
                    ]
                    if let cookie = HTTPCookie(properties: props) {
                        group.enter()
                        cookieStore.setCookie(cookie) { group.leave() }
                    }
                }
                group.notify(queue: .main) {
                    webView.load(URLRequest(url: url))
                }
            }
        }
    }
}

struct ZhixuWebPreviewView: View {
    let bridge: ZhixuIosBridge
    let route: WebPreviewRoute
    var keepScreenOn: Bool = false
    @Environment(\.dismiss) private var dismiss
    @State private var shareItem: ZhixuShareItem? = nil
    @State private var loadProgress: Double = 0.0

    var body: some View {
        NavigationStack {
            ZStack(alignment: .top) {
                WKWebViewRepresentable(
                    bridge: bridge,
                    url: URL(string: route.url),
                    localFilePath: nil,
                    estimatedProgress: $loadProgress,
                    allowsBackForwardGestures: false,
                    disableBounce: true
                )
                if loadProgress > 0.0 && loadProgress < 1.0 {
                    ZhixuReadingProgressBar(
                        progress: loadProgress,
                        height: 2.5,
                        trackColor: .clear
                    )
                    .allowsHitTesting(false)
                }
            }
                .navigationTitle(route.title)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        if let shareUrl = URL(string: route.url) {
                            Button {
                                shareItem = ZhixuShareItem(items: [route.title, shareUrl])
                            } label: {
                                Image(systemName: "square.and.arrow.up")
                            }
                        }
                    }
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("完成") { dismiss() }
                    }
                }
                .onAppear {
                    if keepScreenOn {
                        UIApplication.shared.isIdleTimerDisabled = bridge.currentAppSettings().keepScreenOn
                    }
                }
                .onDisappear {
                    if keepScreenOn {
                        UIApplication.shared.isIdleTimerDisabled = false
                    }
                }
                .sheet(item: $shareItem) { item in
                    ZhixuActivityShareSheet(items: item.items)
                }
        }
    }
}

// MARK: - Speaker HTML WebView (Sanitized + Live Anchor Sync + Font Scaling)

struct SpeakerHtmlWebViewRepresentable: UIViewRepresentable {
    let bridge: ZhixuIosBridge
    let preparedHtml: String
    let docKey: String
    let isDark: Bool
    let fontSp: Float
    let activeAnchor: String?
    let jumpNonce: Int
    let scrollTopNonce: Int

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let webView = WKWebView()
        webView.navigationDelegate = context.coordinator
        webView.isOpaque = false
        webView.backgroundColor = isDark ? UIColor(red: 0x1E / 255.0, green: 0x1C / 255.0, blue: 0x1A / 255.0, alpha: 1) : UIColor(red: 0xFA / 255.0, green: 0xF8 / 255.0, blue: 0xF4 / 255.0, alpha: 1)
        context.coordinator.loadIfNeeded(in: webView, html: preparedHtml, key: docKey)
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        context.coordinator.parent = self
        uiView.backgroundColor = isDark ? UIColor(red: 0x1E / 255.0, green: 0x1C / 255.0, blue: 0x1A / 255.0, alpha: 1) : UIColor(red: 0xFA / 255.0, green: 0xF8 / 255.0, blue: 0xF4 / 255.0, alpha: 1)
        let reloaded = context.coordinator.loadIfNeeded(in: uiView, html: preparedHtml, key: docKey)
        if !reloaded && context.coordinator.pageReady {
            context.coordinator.applyFontIfNeeded(in: uiView, fontSp: fontSp)
            context.coordinator.jumpAnchorIfNeeded(in: uiView, anchor: activeAnchor, jumpNonce: jumpNonce)
            context.coordinator.scrollTopIfNeeded(in: uiView, scrollTopNonce: scrollTopNonce)
        }
    }

    final class Coordinator: NSObject, WKNavigationDelegate {
        var parent: SpeakerHtmlWebViewRepresentable
        var loadedKey: String = ""
        var pageReady: Bool = false
        var lastFontSp: Float = -1
        var lastAnchorKey: String = ""
        var lastScrollTopNonce: Int = 0

        init(_ parent: SpeakerHtmlWebViewRepresentable) {
            self.parent = parent
        }

        @discardableResult
        func loadIfNeeded(in webView: WKWebView, html: String, key: String) -> Bool {
            guard loadedKey != key else { return false }
            loadedKey = key
            pageReady = false
            lastAnchorKey = ""
            webView.loadHTMLString(html, baseURL: URL(string: "https://zhixu.local/speaker/"))
            return true
        }

        func applyFontIfNeeded(in webView: WKWebView, fontSp: Float) {
            guard abs(lastFontSp - fontSp) > 0.1 else { return }
            lastFontSp = fontSp
            let pct = Int(max(75, min(165, ((fontSp / 18.0) * 100.0).rounded())))
            let js = "document.documentElement.style.fontSize='\(pct)%';document.body.style.webkitTextSizeAdjust='\(pct)%';"
            webView.evaluateJavaScript(js, completionHandler: nil)
        }

        func jumpAnchorIfNeeded(in webView: WKWebView, anchor: String?, jumpNonce: Int) {
            guard let anchor, !anchor.isEmpty else { return }
            let key = "\(anchor)#\(jumpNonce)"
            guard lastAnchorKey != key else { return }
            lastAnchorKey = key
            let js = parent.bridge.buildSpeakerAnchorScrollJs(anchorId: anchor)
            webView.evaluateJavaScript(js, completionHandler: nil)
        }

        func scrollTopIfNeeded(in webView: WKWebView, scrollTopNonce: Int) {
            guard scrollTopNonce > 0, lastScrollTopNonce != scrollTopNonce else { return }
            lastScrollTopNonce = scrollTopNonce
            webView.evaluateJavaScript(parent.bridge.buildSpeakerScrollTopJs(), completionHandler: nil)
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            pageReady = true
            lastFontSp = -1
            applyFontIfNeeded(in: webView, fontSp: parent.fontSp)
            jumpAnchorIfNeeded(in: webView, anchor: parent.activeAnchor, jumpNonce: parent.jumpNonce)
        }
    }
}

// MARK: - Live Speaker View (Full Android-parity Source Switcher + Live Sync)

struct ZhixuSpeakerView: View {
    let bridge: ZhixuIosBridge
    let route: SpeakerRoute
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase

    @State private var sessionBridge: IosSpeakerSessionBridge? = nil
    @State private var stateStream: CancellableStream? = nil
    @State private var fontStream: CancellableStream? = nil
    @State private var speakerState: SpeakerState? = nil
    @State private var fontSp: Float = 19.0
    @State private var pdfPage: Int = 1
    @State private var pdfCount: Int = 0
    @State private var auxExpanded: Bool = true
    @State private var showSourceSheet: Bool = false
    @State private var showSettingsSheet: Bool = false
    @State private var htmlScrollTopNonce: Int = 0
    @State private var cachedHtmlPath: String = ""
    @State private var cachedPreparedHtml: String = ""
    @State private var cachedPreparedKey: String = ""

    private func formatShortTag(_ format: String?) -> String {
        switch format?.lowercased() {
        case "pdf": return "PDF"
        case "html": return "HTML"
        case "docx": return "Word"
        case "markdown": return "MD"
        case "text": return "TXT"
        default: return "内置"
        }
    }

    private func syncBadgeInfo(_ state: SpeakerState) -> (String, Color) {
        switch state.syncBadgeMode {
        case .live: return ("跟随电脑", .zhixuLiveGreen)
        case .paused: return ("同步已暂停", .zhixuPausedAmber)
        case .freeBrowse: return ("自由浏览", .zhixuPausedAmber)
        case .independent: return ("独立阅读", .zhixuInkMuted)
        case .ended: return ("演示已结束", .zhixuInkMuted)
        default: return ("同步中", .zhixuLiveGreen)
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            // 1. Compact Top Bar
            HStack(spacing: 8) {
                Button {
                    dismiss()
                } label: {
                    HStack(spacing: 4) {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 15, weight: .semibold))
                        Text("返回")
                            .font(.system(size: 14, weight: .medium))
                    }
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 8)
                }
                .buttonStyle(.plain)

                Spacer()

                Text("演讲讲稿")
                    .font(.zhixuSerif(17, weight: .bold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .lineLimit(1)

                Spacer()

                HStack(spacing: 4) {
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) { auxExpanded.toggle() }
                    } label: {
                        Image(systemName: auxExpanded ? "chevron.up" : "chevron.down")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkMuted)
                            .frame(width: 34, height: 34)
                    }
                    .buttonStyle(.plain)

                    Button {
                        showSettingsSheet = true
                    } label: {
                        Image(systemName: "slider.horizontal.3")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .frame(width: 34, height: 34)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 10)
            .frame(height: 48)
            .background(Color.zhixuPaperBg)

            Divider().overlay(Color.zhixuHairline)

            // 2. Collapsible Auxiliary Header (Sync Status + Source Switcher Bar)
            if auxExpanded, let state = speakerState {
                VStack(spacing: 0) {
                    // Row A: Sync status + Independent/Follow toggle
                    HStack(spacing: 10) {
                        let (statusText, statusColor) = syncBadgeInfo(state)
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                if state.syncBadgeMode == .live {
                                    ZhixuLivePulseDot(color: statusColor, size: 7)
                                } else {
                                    Circle()
                                        .fill(statusColor)
                                        .frame(width: 7, height: 7)
                                }
                                Text(statusText)
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(statusColor)
                            }
                            Text(state.notes?.title.isEmpty == false ? (state.notes?.title ?? route.title) : route.title)
                                .font(.system(size: 12))
                                .foregroundStyle(Color.zhixuInkMuted)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        if state.selectedSource != nil && state.hasAnyMapping && !state.ended {
                            Button {
                                sessionBridge?.controller.toggleIndependentReading()
                            } label: {
                                Text(state.independentReading ? "恢复按页跟随" : "独立阅读")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(state.independentReading ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(
                                        state.independentReading ? Color.zhixuRedWash : Color.zhixuPanelBg,
                                        in: RoundedRectangle(cornerRadius: 8)
                                    )
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(state.independentReading ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7)
                                    )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(Color.zhixuPaperBg)

                    Divider().overlay(Color.zhixuHairline)

                    // Row B: Source Switcher Bar (Built-in / HTML / PDF / Word / MD)
                    Button {
                        if !state.ended && state.notes != nullNotes {
                            showSourceSheet = true
                        }
                    } label: {
                        HStack(spacing: 8) {
                            let src = state.selectedSource
                            let isPdf = src?.isPdf == true
                            Text(formatShortTag(src?.format))
                                .font(.system(size: 10.5, weight: .bold))
                                .foregroundStyle(isPdf ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(isPdf ? Color.zhixuRedWash : Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 6))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 6)
                                        .stroke(isPdf ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7)
                                )

                            Text(src?.name ?? "稿件内置讲稿")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity, alignment: .leading)

                            HStack(spacing: 3) {
                                Text("切换来源")
                                    .font(.system(size: 12))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                Image(systemName: "chevron.down")
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(Color.zhixuInkMuted)
                            }
                        }
                        .padding(.horizontal, 14)
                        .frame(minHeight: 44)
                        .background(Color.zhixuPanelBg)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)

                    Divider().overlay(Color.zhixuHairline)
                }
            }

            // 3. Notice Banner (Ended / OfflinePaused / UnmappedSource / UnmappedSlide)
            if let notice = speakerState?.activeNotice {
                let isAmber = notice is SpeakerNotice.OfflinePaused
                let isQuiet = notice is SpeakerNotice.Ended
                let bg: Color = isAmber ? .zhixuPausedAmberWash : (isQuiet ? .zhixuPanelBg : .zhixuRedWash)
                let fg: Color = isAmber ? .zhixuPausedAmber : (isQuiet ? .zhixuInkMuted : .zhixuCinnabar)
                HStack(spacing: 8) {
                    Image(systemName: isAmber ? "wifi.slash" : "exclamationmark.circle")
                        .font(.system(size: 13))
                        .foregroundStyle(fg)
                    Text(notice.text)
                        .font(.system(size: 12))
                        .foregroundStyle(fg)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    if notice.dismissible {
                        Button {
                            sessionBridge?.controller.dismissUnmappedNotice()
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundStyle(fg)
                                .frame(width: 28, height: 28)
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(bg)
                Divider().overlay(Color.zhixuHairline)
            }

            // 4. Main Reading Viewport + Floating Return-to-Desktop Capsule
            ZStack(alignment: .bottomTrailing) {
                Color.zhixuPaperBg

                if let state = speakerState {
                    speakerViewport(state: state)

                    if state.showReturnFab {
                        Button {
                            ZhixuHaptics.selection()
                            sessionBridge?.controller.resumeFollowingDesktop()
                        } label: {
                            Label("回到电脑第 \(state.desktopSlideIndex + 1) 页", systemImage: "arrow.uturn.backward")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 15)
                                .padding(.vertical, 10)
                                .background(Color.zhixuCinnabar, in: Capsule())
                                .shadow(color: Color.black.opacity(0.18), radius: 8, x: 0, y: 3)
                        }
                        .buttonStyle(.plain)
                        .padding(.trailing, 14)
                        .padding(.bottom, 14)
                    }
                } else {
                    VStack {
                        Spacer()
                        ProgressView().tint(Color.zhixuCinnabar)
                        Spacer()
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            // 5. Bottom Prev / Dual Page Counter / Next Bar
            if let state = speakerState, !(state.isHtmlMode && state.isEffectivelyIndependent) {
                let isIndepPdf = state.isPdfMode && state.isEffectivelyIndependent
                let curIdx = isIndepPdf ? Int(state.documentPage) - 1 : Int(state.localSlideIndex)
                let totCnt = isIndepPdf ? max(Int(state.selectedSource?.pages?.intValue ?? 1), 1) : max(Int(state.totalSlides), 1)
                ZhixuReadingProgressBar(
                    progress: Double(curIdx + 1) / Double(totCnt),
                    height: 2
                )
                speakerBottomBar(state: state)
            }
        }
        .background(Color.zhixuPaperBg.ignoresSafeArea())
        .sheet(isPresented: $showSourceSheet) {
            if let state = speakerState {
                sourcePickerSheet(state: state)
                    .presentationDetents([.medium, .large])
            }
        }
        .sheet(isPresented: $showSettingsSheet) {
            if let state = speakerState {
                readingSettingsSheet(state: state)
                    .presentationDetents([.height(230)])
            }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                sessionBridge?.controller.startPolling()
                sessionBridge?.controller.forcePollNow()
            } else if phase == .background {
                sessionBridge?.controller.stopPolling()
            }
        }
        .onAppear {
            UIApplication.shared.isIdleTimerDisabled = bridge.currentAppSettings().keepScreenOn
            let sb = bridge.createSpeakerSessionBridge(sid: route.sid)
            sessionBridge = sb
            stateStream = sb.observeState { next in
                Task { @MainActor in
                    self.speakerState = next
                    if let path = next.localHtmlPath, !path.isEmpty {
                        let isDarkNow = self.colorScheme == .dark
                        let key = "\(path)_\(isDarkNow)"
                        if key != self.cachedPreparedKey {
                            self.cachedHtmlPath = path
                            self.cachedPreparedKey = key
                            let bridgeRef = self.bridge
                            Task.detached(priority: .userInitiated) {
                                let raw = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
                                let prepared = raw.isEmpty ? "" : bridgeRef.prepareSpeakerHtml(rawHtml: raw, isDark: isDarkNow)
                                await MainActor.run {
                                    if self.cachedPreparedKey == key {
                                        self.cachedPreparedHtml = prepared
                                    }
                                }
                            }
                        }
                    }
                }
            }
            fontStream = sb.observeFontSp { next in
                Task { @MainActor in self.fontSp = next.floatValue }
            }
            sb.controller.startPolling()
            sb.controller.forcePollNow()
        }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
            stateStream?.cancel()
            fontStream?.cancel()
            sessionBridge?.clear()
        }
    }

    private var nullNotes: SpeakerNotesResponse? { nil }

    @ViewBuilder
    private func speakerViewport(state: SpeakerState) -> some View {
        if state.isLoadingNotes && state.notes == nil {
            VStack {
                Spacer()
                ProgressView().tint(Color.zhixuCinnabar)
                Spacer()
            }
            .frame(maxWidth: .infinity)
        } else if state.isUnsupportedFormatMode {
            VStack(spacing: 12) {
                Text("当前格式暂不支持直接阅读")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                Text("当前来源「\(state.selectedSource?.name ?? "")」请切换为 PDF、HTML 或内置讲稿。")
                    .font(.system(size: 13))
                    .foregroundStyle(Color.zhixuInkMuted)
                    .multilineTextAlignment(.center)
                Button("切换讲稿来源") { showSourceSheet = true }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color.zhixuCinnabar)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(Color.zhixuRedWash, in: Capsule())
            }
            .padding(24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if state.isHtmlMode {
            if let err = state.htmlLoadError, state.localHtmlPath == nil {
                VStack(spacing: 12) {
                    Text(err)
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuCinnabar)
                        .multilineTextAlignment(.center)
                    Button("重试读取") { sessionBridge?.controller.retryLoadSource() }
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Color.zhixuCinnabar)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Color.zhixuRedWash, in: Capsule())
                }
                .padding(24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if state.localHtmlPath == nil || cachedPreparedHtml.isEmpty {
                VStack {
                    Spacer()
                    ProgressView().tint(Color.zhixuCinnabar)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
            } else {
                let isDark = colorScheme == .dark
                let docKey = "\(cachedHtmlPath)_\(isDark)"
                SpeakerHtmlWebViewRepresentable(
                    bridge: bridge,
                    preparedHtml: cachedPreparedHtml,
                    docKey: docKey,
                    isDark: isDark,
                    fontSp: fontSp,
                    activeAnchor: state.isEffectivelyIndependent ? nil : state.activeHtmlAnchor,
                    jumpNonce: Int(state.htmlJumpNonce),
                    scrollTopNonce: htmlScrollTopNonce
                )
                .task(id: docKey) {
                    guard cachedPreparedKey != docKey, !cachedHtmlPath.isEmpty else { return }
                    cachedPreparedKey = docKey
                    let path = cachedHtmlPath
                    let bridgeRef = bridge
                    let prepared = await Task.detached(priority: .userInitiated) {
                        let raw = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
                        return raw.isEmpty ? "" : bridgeRef.prepareSpeakerHtml(rawHtml: raw, isDark: isDark)
                    }.value
                    if cachedPreparedKey == docKey {
                        cachedPreparedHtml = prepared
                    }
                }
            }
        } else if state.isPdfMode {
            if let err = state.pdfLoadError, state.localPdfPath == nil {
                VStack(spacing: 12) {
                    Text(err)
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuCinnabar)
                        .multilineTextAlignment(.center)
                    Button("重试读取") { sessionBridge?.controller.retryLoadSource() }
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(Color.zhixuCinnabar)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Color.zhixuRedWash, in: Capsule())
                }
                .padding(24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let path = state.localPdfPath, !path.isEmpty {
                PDFKitRepresentable(
                    filePath: path,
                    currentPage: $pdfPage,
                    pageCount: $pdfCount,
                    targetPage: Int(state.documentPage),
                    jumpNonce: Int(state.scrollResetNonce),
                    onUserPageChanged: { page1, total in
                        sessionBridge?.controller.onPdfPageScrolled(
                            page1Based: Int32(page1),
                            totalPdfPages: KotlinInt(int: Int32(total))
                        )
                    }
                )
            } else {
                VStack {
                    Spacer()
                    ProgressView().tint(Color.zhixuCinnabar)
                    Spacer()
                }
                .frame(maxWidth: .infinity)
            }
        } else {
            // Built-in speaker notes
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    ZhixuEditorialCard {
                        VStack(alignment: .leading, spacing: 12) {
                            let slideTitle = state.currentSlide?.title.trimmingCharacters(in: .whitespacesAndNewlines)
                            Text((slideTitle?.isEmpty == false ? slideTitle! : "第 \(state.localSlideIndex + 1) 页"))
                                .font(.zhixuSerif(CGFloat(fontSp + 1), weight: .bold))
                                .foregroundStyle(Color.zhixuInkPrimary)

                            let notes = state.currentSlide?.notes.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                            Text(notes.isEmpty ? "这一页暂无讲稿。" : notes)
                                .font(.system(size: CGFloat(fontSp)))
                                .lineSpacing(CGFloat(fontSp) * 0.5)
                                .foregroundStyle(notes.isEmpty ? Color.zhixuInkMuted : Color.zhixuInkPrimary)

                            if let next = state.nextSlide {
                                Divider().overlay(Color.zhixuHairline).padding(.top, 4)
                                Text("下一页")
                                    .font(.system(size: 12))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                Text(next.title.isEmpty ? "第 \(state.localSlideIndex + 2) 页" : next.title)
                                    .font(.system(size: 13.5, weight: .medium))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                            }
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.top, 12)
                .padding(.bottom, 84)
            }
        }
    }

    private func speakerBottomBar(state: SpeakerState) -> some View {
        let isIndependentPdf = state.isPdfMode && state.isEffectivelyIndependent
        let currentIdx = isIndependentPdf ? Int(state.documentPage) - 1 : Int(state.localSlideIndex)
        let totalCnt = isIndependentPdf ? max(Int(state.selectedSource?.pages?.intValue ?? 1), 1) : max(Int(state.totalSlides), 1)

        return HStack {
            Button {
                ZhixuHaptics.selection()
                sessionBridge?.controller.movePage(delta: -1)
            } label: {
                HStack(spacing: 4) {
                    Image(systemName: "chevron.left")
                    Text("上一页")
                }
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(currentIdx > 0 ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.zhixuHairline, lineWidth: 0.7))
            }
            .disabled(currentIdx <= 0)
            .buttonStyle(.plain)

            Spacer()

            VStack(spacing: 2) {
                if isIndependentPdf {
                    Text("PDF \(state.documentPage) / \(totalCnt)")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                } else {
                    Text("演示 \(state.localSlideIndex + 1) / \(max(state.totalSlides, 1))")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                    if state.isPdfMode {
                        Text("PDF \(state.documentPage) / \(max(state.selectedSource?.pages?.intValue ?? 1, 1))")
                            .font(.system(size: 11.5, weight: .medium))
                            .foregroundStyle(Color.zhixuInkMuted)
                    }
                }
            }

            Spacer()

            Button {
                ZhixuHaptics.selection()
                sessionBridge?.controller.movePage(delta: 1)
            } label: {
                HStack(spacing: 4) {
                    Text("下一页")
                    Image(systemName: "chevron.right")
                }
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundStyle(currentIdx < totalCnt - 1 ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.zhixuHairline, lineWidth: 0.7))
            }
            .disabled(currentIdx >= totalCnt - 1)
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color.zhixuPanelBg)
    }

    private func sourcePickerSheet(state: SpeakerState) -> some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text("点选即切换讲稿来源，支持内置提纲、PDF 与 HTML/Word/MD 文档")
                        .font(.system(size: 12))
                        .foregroundStyle(Color.zhixuInkMuted)
                        .padding(.horizontal, 4)

                    // Built-in option
                    sourceChoiceRow(
                        tag: "内置",
                        isPdf: false,
                        title: "稿件内置讲稿",
                        subtitle: "\(max(state.totalSlides, 1)) 页逐页提纲 · 可跟随电脑",
                        isCurrent: state.selectedSourceId.isEmpty,
                        enabled: true
                    ) {
                        sessionBridge?.controller.selectSource(sourceId: "")
                        showSourceSheet = false
                    }

                    // Attached sources (PDF, HTML, Word, MD, TXT)
                    ForEach(state.notes?.sources ?? [], id: \.id) { src in
                        let isCurrent = src.id == state.selectedSourceId
                        let supported = src.isSupportedFormat
                        let sub: String = {
                            if !supported { return "暂不支持此格式，请在电脑端切换为其他讲稿" }
                            var parts: [String] = []
                            if let p = src.pages { parts.append("\(p.intValue) 页") }
                            parts.append(src.hasAnyMapping ? "可跟随电脑" : "独立阅读")
                            return parts.joined(separator: " · ")
                        }()
                        sourceChoiceRow(
                            tag: formatShortTag(src.format),
                            isPdf: src.isPdf,
                            title: src.name,
                            subtitle: sub,
                            isCurrent: isCurrent,
                            enabled: supported
                        ) {
                            sessionBridge?.controller.selectSource(sourceId: src.id)
                            showSourceSheet = false
                        }
                    }
                }
                .padding(16)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationTitle("选择讲稿来源")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { showSourceSheet = false }
                }
            }
        }
    }

    private func sourceChoiceRow(
        tag: String,
        isPdf: Bool,
        title: String,
        subtitle: String,
        isCurrent: Bool,
        enabled: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(alignment: .top, spacing: 10) {
                Text(tag)
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundStyle(isPdf && enabled ? Color.zhixuCinnabar : Color.zhixuInkPrimary)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(isPdf && enabled ? Color.zhixuRedWash : Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 6))
                    .overlay(RoundedRectangle(cornerRadius: 6).stroke(isPdf && enabled ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.7))
                    .padding(.top, 2)

                VStack(alignment: .leading, spacing: 3) {
                    Text(title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(enabled ? Color.zhixuInkPrimary : Color.zhixuInkSubtle)
                        .multilineTextAlignment(.leading)
                    Text(subtitle)
                        .font(.system(size: 11.5))
                        .foregroundStyle(enabled ? Color.zhixuInkMuted : Color.zhixuInkSubtle)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                if isCurrent {
                    HStack(spacing: 3) {
                        Image(systemName: "checkmark")
                        Text("当前")
                    }
                    .font(.system(size: 11.5, weight: .bold))
                    .foregroundStyle(Color.zhixuCinnabar)
                    .padding(.top, 2)
                }
            }
            .padding(12)
            .background(
                (isCurrent ? Color.zhixuRedWash : (enabled ? Color.zhixuPanelBg : Color.zhixuPaperBg)),
                in: RoundedRectangle(cornerRadius: 12, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(isCurrent ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: 0.9)
            )
        }
        .disabled(!enabled)
        .buttonStyle(.plain)
    }

    private func readingSettingsSheet(state: SpeakerState) -> some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                if !state.isPdfMode {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text(state.isHtmlMode ? "文档讲稿正文字号" : "内置讲稿正文字号")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(Color.zhixuInkPrimary)
                            Spacer()
                            Text("\(Int(fontSp.rounded()))pt")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(Color.zhixuCinnabar)
                        }
                        HStack(spacing: 10) {
                            Button("A− 缩小") {
                                sessionBridge?.controller.adjustBuiltinFont(deltaSp: -1.0)
                            }
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.zhixuHairline, lineWidth: 0.7))

                            Button("A+ 放大") {
                                sessionBridge?.controller.adjustBuiltinFont(deltaSp: 1.0)
                            }
                            .font(.system(size: 13.5, weight: .semibold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 10))
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.zhixuHairline, lineWidth: 0.7))

                            if state.isHtmlMode {
                                Button("回到顶部") {
                                    htmlScrollTopNonce += 1
                                    showSettingsSheet = false
                                }
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Color.zhixuCinnabar)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 10))
                            }
                        }
                    }
                    .padding(14)
                    .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 12))
                } else {
                    Text("PDF 讲稿支持双指缩放与上下连续滚动；电脑翻页时将自动定位到对应讲稿页。")
                        .font(.system(size: 13))
                        .foregroundStyle(Color.zhixuInkMuted)
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.zhixuPanelBg, in: RoundedRectangle(cornerRadius: 12))
                }
                Spacer()
            }
            .padding(16)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationTitle("阅读设置")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { showSettingsSheet = false }
                }
            }
        }
    }
}
