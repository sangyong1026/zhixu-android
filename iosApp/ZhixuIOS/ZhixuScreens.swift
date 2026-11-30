import PDFKit
import SwiftUI
import UIKit
import UniformTypeIdentifiers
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

// MARK: - Home Tab

struct ZhixuHomeView: View {
    @ObservedObject var store: ZhixuStore
    @Binding var activeSpeaker: SpeakerRoute?

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 14) {
                    if store.homeState.isLoading {
                        HStack {
                            Spacer()
                            ProgressView()
                                .tint(Color.zhixuCinnabar)
                                .padding(.vertical, 36)
                            Spacer()
                        }
                    }

                    if let err = store.homeState.error, !err.isEmpty {
                        Text(err)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuCinnabar)
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 14))
                    }

                    if !store.homeState.activeSessions.isEmpty {
                        ZhixuSectionLabel(title: "正在进行的同步讲稿")
                        ForEach(store.homeState.activeSessions, id: \.id) { session in
                            Button {
                                activeSpeaker = SpeakerRoute(
                                    sid: session.id,
                                    title: session.title.isEmpty ? "同步讲稿" : session.title
                                )
                            } label: {
                                ZhixuEditorialCard(highlightBorder: true) {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 4) {
                                            Text(session.title.isEmpty ? "同步讲稿" : session.title)
                                                .font(.zhixuSerif(17, weight: .bold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .lineLimit(1)
                                            Text("第 \(session.page) / \(session.total) 页 · 点击进入同步模式")
                                                .font(.system(size: 12.5))
                                                .foregroundStyle(Color.zhixuInkMuted)
                                        }
                                        Spacer()
                                        ZhixuPillBadge(
                                            label: "同步中",
                                            background: .zhixuLiveGreenWash,
                                            foreground: .zhixuLiveGreen,
                                            dotColor: .zhixuLiveGreen
                                        )
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    if let hero = store.homeState.continueReadingPaper {
                        ZhixuSectionLabel(title: "继续阅读")
                        NavigationLink(value: PaperRoute(paperId: hero.paper.id, title: hero.paper.title, fileUrl: hero.paper.fileUrl)) {
                            ZhixuEditorialCard(highlightBorder: true) {
                                VStack(alignment: .leading, spacing: 10) {
                                    Text(hero.paper.title)
                                        .font(.zhixuSerif(18, weight: .bold))
                                        .foregroundStyle(Color.zhixuInkPrimary)
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)
                                    HStack(spacing: 8) {
                                        ZhixuPillBadge(label: hero.categoryName)
                                        if hero.isOffline {
                                            ZhixuPillBadge(
                                                label: "已离线",
                                                background: .zhixuLiveGreenWash,
                                                foreground: .zhixuLiveGreen
                                            )
                                        }
                                        Spacer()
                                        Label("PDFKit 阅读", systemImage: "doc.text.magnifyingglass")
                                            .font(.system(size: 12, weight: .medium))
                                            .foregroundStyle(Color.zhixuCinnabar)
                                    }
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }

                    if !store.homeState.recentPapers.isEmpty {
                        ZhixuSectionLabel(title: "最近文献")
                        ForEach(store.homeState.recentPapers, id: \.paper.id) { item in
                            NavigationLink(value: PaperRoute(paperId: item.paper.id, title: item.paper.title, fileUrl: item.paper.fileUrl)) {
                                ZhixuEditorialCard {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 5) {
                                            Text(item.paper.title)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .lineLimit(2)
                                                .multilineTextAlignment(.leading)
                                            HStack(spacing: 6) {
                                                Text(item.categoryName)
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(Color.zhixuInkMuted)
                                                if item.isOffline {
                                                    Text("· 已离线")
                                                        .font(.system(size: 12, weight: .medium))
                                                        .foregroundStyle(Color.zhixuLiveGreen)
                                                }
                                            }
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right")
                                            .font(.system(size: 12, weight: .semibold))
                                            .foregroundStyle(Color.zhixuInkSubtle)
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 20)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .refreshable {
                store.bridge.homeController.refresh(initial: false)
                try? await Task.sleep(nanoseconds: 450_000_000)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 8) {
                        ZhixuBrandBadge(width: 26)
                        Text(store.homeState.username.isEmpty ? "知序" : "知序 · \(store.homeState.username)")
                            .font(.zhixuSerif(17, weight: .bold))
                            .foregroundStyle(Color.zhixuInkPrimary)
                            .lineLimit(1)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        store.bridge.homeController.refresh(initial: false)
                    } label: {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
            .navigationDestination(for: PaperRoute.self) { route in
                ZhixuPdfReaderView(store: store, route: route)
            }
        }
    }
}

// MARK: - Presentations Tab

struct ZhixuPresentationsView: View {
    @ObservedObject var store: ZhixuStore
    @Binding var activeSpeaker: SpeakerRoute?
    @State private var activePreview: WebPreviewRoute? = nil

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    if let err = store.presentationsState.error, !err.isEmpty {
                        Text(err)
                            .font(.system(size: 13))
                            .foregroundStyle(Color.zhixuCinnabar)
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.zhixuRedWash, in: RoundedRectangle(cornerRadius: 14))
                    }

                    if store.presentationsState.isLoading {
                        HStack {
                            Spacer()
                            ProgressView().tint(Color.zhixuCinnabar).padding(.vertical, 36)
                            Spacer()
                        }
                    } else if store.presentationsState.items.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "play.rectangle.on.rectangle")
                                .font(.system(size: 28))
                                .foregroundStyle(Color.zhixuInkSubtle)
                            Text("暂无演示文稿")
                                .font(.system(size: 14))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                    } else {
                        ForEach(store.presentationsState.items, id: \.id) { item in
                            ZhixuEditorialCard(highlightBorder: item.liveSession != nil) {
                                VStack(alignment: .leading, spacing: 10) {
                                    HStack(alignment: .top, spacing: 10) {
                                        VStack(alignment: .leading, spacing: 4) {
                                            Text(item.title)
                                                .font(.zhixuSerif(16.5, weight: .bold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .lineLimit(2)
                                            if !item.topic.isEmpty || !item.date.isEmpty {
                                                Text([item.topic, item.date].filter { !$0.isEmpty }.joined(separator: " · "))
                                                    .font(.system(size: 12))
                                                    .foregroundStyle(Color.zhixuInkMuted)
                                            }
                                        }
                                        Spacer()
                                        ZhixuPillBadge(
                                            label: item.statusLabel,
                                            background: item.kind == "draft" ? .zhixuPausedAmberWash : .zhixuPanelBg,
                                            foreground: item.kind == "draft" ? .zhixuPausedAmber : .zhixuInkMuted
                                        )
                                    }

                                    HStack(spacing: 10) {
                                        Button {
                                            activePreview = WebPreviewRoute(title: item.title, url: item.previewUrl)
                                        } label: {
                                            Label("交互预览", systemImage: "play.fill")
                                                .font(.system(size: 12.5, weight: .semibold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .padding(.horizontal, 12)
                                                .padding(.vertical, 7)
                                                .background(Color.zhixuPanelBg, in: Capsule())
                                        }
                                        .buttonStyle(.plain)

                                        if let live = item.liveSession {
                                            Button {
                                                activeSpeaker = SpeakerRoute(
                                                    sid: live.id,
                                                    title: live.title.isEmpty ? item.title : live.title
                                                )
                                            } label: {
                                                Label("同步讲稿 \(live.page)/\(live.total)", systemImage: "dot.radiowaves.left.and.right")
                                                    .font(.system(size: 12.5, weight: .semibold))
                                                    .foregroundStyle(Color.zhixuLiveGreen)
                                                    .padding(.horizontal, 12)
                                                    .padding(.vertical, 7)
                                                    .background(Color.zhixuLiveGreenWash, in: Capsule())
                                            }
                                            .buttonStyle(.plain)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 20)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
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
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        store.bridge.refreshPresentations(initial: false)
                    } label: {
                        Image(systemName: "arrow.clockwise")
                    }
                }
            }
            .sheet(item: $activePreview) { preview in
                ZhixuWebPreviewView(route: preview)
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

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    // Horizontal Liquid Glass Category Chips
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
                        HStack {
                            Spacer()
                            ProgressView().tint(Color.zhixuCinnabar).padding(.vertical, 36)
                            Spacer()
                        }
                    } else if rows.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "books.vertical")
                                .font(.system(size: 28))
                                .foregroundStyle(Color.zhixuInkSubtle)
                            Text("暂无匹配的文献")
                                .font(.system(size: 14))
                                .foregroundStyle(Color.zhixuInkMuted)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                    } else {
                        ForEach(rows, id: \.paper.id) { row in
                            let isDownloading = store.libraryState.downloadingPaperIds.contains(row.paper.id)
                            NavigationLink(value: PaperRoute(paperId: row.paper.id, title: row.paper.title, fileUrl: row.paper.fileUrl)) {
                                ZhixuEditorialCard {
                                    HStack(spacing: 12) {
                                        VStack(alignment: .leading, spacing: 5) {
                                            Text(row.paper.title)
                                                .font(.system(size: 15, weight: .semibold))
                                                .foregroundStyle(Color.zhixuInkPrimary)
                                                .lineLimit(2)
                                                .multilineTextAlignment(.leading)
                                            Text(row.categoryName)
                                                .font(.system(size: 12))
                                                .foregroundStyle(Color.zhixuInkMuted)
                                        }
                                        Spacer()
                                        Button {
                                            store.bridge.libraryController.toggleOffline(row: row)
                                        } label: {
                                            if isDownloading {
                                                ProgressView()
                                                    .scaleEffect(0.8)
                                                    .frame(width: 58, height: 30)
                                            } else {
                                                Label(
                                                    row.isOffline ? "已离线" : "离线",
                                                    systemImage: row.isOffline ? "checkmark.circle.fill" : "arrow.down.circle"
                                                )
                                                .font(.system(size: 12, weight: .semibold))
                                                .foregroundStyle(row.isOffline ? Color.zhixuLiveGreen : Color.zhixuInkPrimary)
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 6)
                                                .background(
                                                    row.isOffline ? Color.zhixuLiveGreenWash : Color.zhixuPanelBg,
                                                    in: Capsule()
                                                )
                                            }
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                            .padding(.horizontal, 16)
                            .contextMenu {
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
                }
                .padding(.vertical, 8)
            }
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .refreshable {
                store.bridge.libraryController.refresh(initial: false)
                try? await Task.sleep(nanoseconds: 450_000_000)
            }
            .searchable(
                text: Binding(
                    get: { store.libraryState.searchQuery },
                    set: { store.bridge.libraryController.updateSearchQuery(query: $0) }
                ),
                placement: .navigationBarDrawer(displayMode: .automatic),
                prompt: "搜索论文标题或分类"
            )
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("资料库")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
                ToolbarItem(placement: .topBarTrailing) {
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
        }
    }

    @ViewBuilder
    private func categoryGlassChip(title: String, id: String?) -> some View {
        let selected = store.libraryState.selectedCategoryId == id
        Button {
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
    @State private var showFileImporter = false
    @State private var historySearch = ""
    @State private var activePreview: WebPreviewRoute? = nil
    @FocusState private var composerFocused: Bool

    private var isRunning: Bool {
        store.agentState.latestTask?.state == "running"
    }

    private var activeVisualModeLabel: String? {
        if store.agentState.visualIntent == "flowchart" { return "流程图" }
        switch store.agentState.researchLayout {
        case "table": return "对比表"
        case "timeline": return "时间轴"
        case "tabs": return "分项对比"
        case "accordion": return "分步推导"
        default: return nil
        }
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
                                Button("流程图 (Flowchart)") {
                                    store.bridge.agentCoordinator.clearResearchLayout()
                                    store.bridge.agentCoordinator.setFlowchartIntent(enabled: true)
                                }
                                Button("对比表 (DataTable)") {
                                    store.bridge.agentCoordinator.clearVisualIntent()
                                    store.bridge.agentCoordinator.setResearchLayout(layout: "table")
                                }
                                Button("时间轴 (Timeline)") {
                                    store.bridge.agentCoordinator.clearVisualIntent()
                                    store.bridge.agentCoordinator.setResearchLayout(layout: "timeline")
                                }
                                Button("分项对比 (Tabs)") {
                                    store.bridge.agentCoordinator.clearVisualIntent()
                                    store.bridge.agentCoordinator.setResearchLayout(layout: "tabs")
                                }
                                Button("分步推导 (Accordion)") {
                                    store.bridge.agentCoordinator.clearVisualIntent()
                                    store.bridge.agentCoordinator.setResearchLayout(layout: "accordion")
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

                            ForEach(store.agentState.attachedFiles, id: \.id) { file in
                                Button {
                                    store.bridge.agentCoordinator.removeAttachedFile(fileId: file.id)
                                } label: {
                                    Label(file.name, systemImage: "xmark.circle.fill")
                                        .font(.system(size: 11.5, weight: .medium))
                                        .foregroundStyle(Color.zhixuCinnabar)
                                        .lineLimit(1)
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
                            showFileImporter = true
                        } label: {
                            if store.agentState.isUploadingFile {
                                ProgressView()
                                    .scaleEffect(0.75)
                                    .frame(width: 32, height: 34)
                            } else {
                                Image(systemName: "paperclip")
                                    .font(.system(size: 16, weight: .medium))
                                    .foregroundStyle(Color.zhixuInkMuted)
                                    .frame(width: 32, height: 34)
                            }
                        }
                        .disabled(store.agentState.isUploadingFile)
                        .buttonStyle(.plain)

                        TextField(
                            "输入问题，支持图表/流程图/时间轴…",
                            text: Binding(
                                get: { store.agentState.composerText },
                                set: { store.bridge.agentCoordinator.updateComposerText(text: $0) }
                            ),
                            axis: .vertical
                        )
                        .lineLimit(1...4)
                        .font(.system(size: 15))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .focused($composerFocused)
                        .padding(.vertical, 6)

                        if isRunning {
                            Button {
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
                            let canSend = !store.agentState.isSending && !store.agentState.composerText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            Button {
                                composerFocused = false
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
                        store.bridge.agentCoordinator.startNewConversation(keepAttachments: false)
                    } label: {
                        Image(systemName: "square.and.pencil")
                    }
                }
            }
            .fileImporter(
                isPresented: $showFileImporter,
                allowedContentTypes: [.pdf, .plainText, .commaSeparatedText, .json, .image, .data],
                allowsMultipleSelection: false
            ) { result in
                guard case .success(let urls) = result, let srcUrl = urls.first else { return }
                let didAccess = srcUrl.startAccessingSecurityScopedResource()
                defer { if didAccess { srcUrl.stopAccessingSecurityScopedResource() } }
                let fileName = srcUrl.lastPathComponent
                let tempDest = FileManager.default.temporaryDirectory
                    .appendingPathComponent("zhixu_upload_\(Int(Date().timeIntervalSince1970))_\(fileName)")
                do {
                    if FileManager.default.fileExists(atPath: tempDest.path) {
                        try FileManager.default.removeItem(at: tempDest)
                    }
                    try FileManager.default.copyItem(at: srcUrl, to: tempDest)
                    let mime = UTType(filenameExtension: srcUrl.pathExtension)?.preferredMIMEType
                    store.bridge.uploadAgentAttachmentFromPath(
                        localPath: tempDest.path,
                        displayName: fileName,
                        mimeType: mime
                    )
                } catch {
                    // Handled gracefully
                }
            }
            .sheet(isPresented: $showHistorySheet) {
                NavigationStack {
                    List {
                        let filtered = store.agentState.conversations.filter { conv in
                            historySearch.trimmingCharacters(in: .whitespaces).isEmpty ||
                            conv.title.localizedCaseInsensitiveContains(historySearch)
                        }
                        ForEach(filtered, id: \.id) { conv in
                            Button {
                                showHistorySheet = false
                                store.bridge.agentCoordinator.openConversation(taskOrConversationId: conv.id)
                            } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(conv.title.isEmpty ? "未命名对话" : conv.title)
                                        .font(.system(size: 15, weight: .semibold))
                                        .foregroundStyle(Color.zhixuInkPrimary)
                                        .lineLimit(1)
                                    Text(conv.state)
                                        .font(.system(size: 12))
                                        .foregroundStyle(Color.zhixuInkMuted)
                                }
                                .padding(.vertical, 2)
                            }
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    store.bridge.agentCoordinator.deleteConversation(conversationId: conv.conversationId)
                                } label: {
                                    Label("删除", systemImage: "trash")
                                }
                            }
                        }
                    }
                    .searchable(text: $historySearch, prompt: "搜索历史对话")
                    .navigationTitle("历史对话")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("完成") { showHistorySheet = false }
                        }
                    }
                }
                .presentationDetents([.medium, .large])
            }
            .sheet(item: $activePreview) { preview in
                ZhixuWebPreviewView(route: preview)
            }
        }
    }
}

// MARK: - Account Tab

struct ZhixuAccountView: View {
    @ObservedObject var store: ZhixuStore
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

                Section("外观与阅读") {
                    Toggle(isOn: Binding(
                        get: { store.darkTheme },
                        set: { store.setDarkTheme($0) }
                    )) {
                        Label("深色宣纸主题", systemImage: "moon.stars")
                    }
                    .tint(Color.zhixuCinnabar)
                }

                Section("架构信息") {
                    LabeledContent("客户端内核", value: "KMP + Compose A2UI")
                    LabeledContent("界面材质", value: "iOS 27 Liquid Glass")
                    if !store.accountState.role.isEmpty {
                        LabeledContent("账号角色", value: store.accountState.role)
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
            .scrollContentBackground(.hidden)
            .background(Color.zhixuPaperBg.ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text("我的")
                        .font(.zhixuSerif(17, weight: .bold))
                        .foregroundStyle(Color.zhixuInkPrimary)
                }
            }
            .confirmationDialog("确认退出当前账号？", isPresented: $showLogoutConfirm, titleVisibility: .visible) {
                Button("退出登录", role: .destructive) {
                    store.logout()
                }
                Button("取消", role: .cancel) {}
            }
        }
    }
}

// MARK: - Native Apple PDFKit Reader

struct PDFKitRepresentable: UIViewRepresentable {
    let filePath: String
    @Binding var currentPage: Int
    @Binding var pageCount: Int

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> PDFView {
        let view = PDFView()
        view.autoScales = true
        view.displayMode = .singlePageContinuous
        view.displayDirection = .vertical
        view.backgroundColor = UIColor.systemBackground
        if let doc = PDFDocument(url: URL(fileURLWithPath: filePath)) {
            view.document = doc
            DispatchQueue.main.async {
                pageCount = doc.pageCount
                currentPage = 1
            }
        }
        NotificationCenter.default.addObserver(
            context.coordinator,
            selector: #selector(Coordinator.pageChanged(_:)),
            name: .PDFViewPageChanged,
            object: view
        )
        return view
    }

    func updateUIView(_ uiView: PDFView, context: Context) {
        if uiView.document == nil, let doc = PDFDocument(url: URL(fileURLWithPath: filePath)) {
            uiView.document = doc
            DispatchQueue.main.async {
                pageCount = doc.pageCount
            }
        }
    }

    final class Coordinator: NSObject {
        let parent: PDFKitRepresentable
        init(_ parent: PDFKitRepresentable) { self.parent = parent }

        @objc func pageChanged(_ notification: Notification) {
            guard let pdfView = notification.object as? PDFView,
                  let page = pdfView.currentPage,
                  let doc = pdfView.document else { return }
            let idx = doc.index(for: page) + 1
            DispatchQueue.main.async {
                self.parent.currentPage = idx
                self.parent.pageCount = doc.pageCount
            }
        }
    }
}

struct ZhixuPdfReaderView: View {
    @ObservedObject var store: ZhixuStore
    let route: PaperRoute

    @State private var localPath: String? = nil
    @State private var errorMsg: String? = nil
    @State private var currentPage: Int = 1
    @State private var pageCount: Int = 0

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
                PDFKitRepresentable(filePath: localPath, currentPage: $currentPage, pageCount: $pageCount)
                    .ignoresSafeArea(.container, edges: .bottom)

                if pageCount > 0 {
                    Text("\(currentPage) / \(pageCount)")
                        .font(.system(size: 12.5, weight: .semibold, design: .monospaced))
                        .foregroundStyle(Color.zhixuInkPrimary)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .zhixuLiquidGlass(in: Capsule())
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
        .toolbar {
            if let localPath {
                ToolbarItem(placement: .topBarTrailing) {
                    ShareLink(item: URL(fileURLWithPath: localPath)) {
                        Image(systemName: "square.and.arrow.up")
                    }
                }
            }
        }
        .onAppear {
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
    }
}

// MARK: - Native WKWebView Preview

struct WKWebViewRepresentable: UIViewRepresentable {
    let url: URL?
    let localFilePath: String?

    func makeUIView(context: Context) -> WKWebView {
        let webView = WKWebView()
        loadContent(into: webView)
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    private func loadContent(into webView: WKWebView) {
        if let localFilePath {
            let fileUrl = URL(fileURLWithPath: localFilePath)
            webView.loadFileURL(fileUrl, allowingReadAccessTo: fileUrl.deletingLastPathComponent())
        } else if let url {
            webView.load(URLRequest(url: url))
        }
    }
}

struct ZhixuWebPreviewView: View {
    let route: WebPreviewRoute
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            WKWebViewRepresentable(url: URL(string: route.url), localFilePath: nil)
                .navigationTitle(route.title)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("完成") { dismiss() }
                    }
                }
        }
    }
}

// MARK: - Live Speaker View (Shared SpeakerController + Liquid Glass)

struct ZhixuSpeakerView: View {
    let bridge: ZhixuIosBridge
    let route: SpeakerRoute
    @Environment(\.dismiss) private var dismiss

    @State private var sessionBridge: IosSpeakerSessionBridge? = nil
    @State private var stateStream: CancellableStream? = nil
    @State private var fontStream: CancellableStream? = nil
    @State private var speakerState: SpeakerState? = nil
    @State private var fontSp: Float = 19.0
    @State private var pdfPage: Int = 1
    @State private var pdfCount: Int = 0

    var body: some View {
        NavigationStack {
            ZStack {
                Color.zhixuPaperBg.ignoresSafeArea()

                if let src = speakerState?.selectedSource, src.isPdf, let path = speakerState?.localPdfPath, !path.isEmpty {
                    PDFKitRepresentable(filePath: path, currentPage: $pdfPage, pageCount: $pdfCount)
                } else if let src = speakerState?.selectedSource, src.isHtmlDocument, let path = speakerState?.localHtmlPath, !path.isEmpty {
                    WKWebViewRepresentable(url: nil, localFilePath: path)
                } else if let speakerState {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 14) {
                            if let title = speakerState.currentSlide?.title, !title.isEmpty {
                                Text(title)
                                    .font(.zhixuSerif(CGFloat(fontSp + 3), weight: .bold))
                                    .foregroundStyle(Color.zhixuInkPrimary)
                            }
                            let notes = speakerState.currentSlide?.notes.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                            Text(notes.isEmpty ? "本页暂无讲稿备注。" : notes)
                                .font(.system(size: CGFloat(fontSp)))
                                .lineSpacing(CGFloat(fontSp) * 0.45)
                                .foregroundStyle(notes.isEmpty ? Color.zhixuInkMuted : Color.zhixuInkPrimary)
                        }
                        .padding(20)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                } else {
                    ProgressView().tint(Color.zhixuCinnabar)
                }
            }
            .navigationTitle(speakerState?.notes?.title.isEmpty == false ? (speakerState?.notes?.title ?? route.title) : route.title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("关闭") { dismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    let live = speakerState?.live ?? false
                    let ended = speakerState?.ended ?? false
                    let pageNum = Int((speakerState?.localSlideIndex ?? 0) + 1)
                    let totalNum = Int(max(speakerState?.totalSlides ?? 1, 1))
                    ZhixuPillBadge(
                        label: ended ? "已结束" : (live ? "同步中 \(pageNum)/\(totalNum)" : "已暂停"),
                        background: live ? .zhixuLiveGreenWash : .zhixuPausedAmberWash,
                        foreground: live ? .zhixuLiveGreen : .zhixuPausedAmber
                    )
                }
            }
        }
        .onAppear {
            let sb = bridge.createSpeakerSessionBridge(sid: route.sid)
            sessionBridge = sb
            stateStream = sb.observeState { next in
                Task { @MainActor in self.speakerState = next }
            }
            fontStream = sb.observeFontSp { next in
                Task { @MainActor in self.fontSp = next.floatValue }
            }
            sb.controller.startPolling()
        }
        .onDisappear {
            stateStream?.cancel()
            fontStream?.cancel()
            sessionBridge?.clear()
        }
    }
}
