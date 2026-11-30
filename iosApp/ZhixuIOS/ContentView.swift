import SwiftUI
import ZhixuShared

private enum RootTab: Hashable {
    case home
    case library
    case presentations
    case agent
}

struct ContentView: View {
    @StateObject private var store = ZhixuStore()
    @State private var selectedTab: RootTab = .home
    @State private var activeSpeaker: SpeakerRoute? = nil

    private var resolvedColorScheme: ColorScheme? {
        switch store.appSettings.themeMode {
        case .light: return .light
        case .dark: return .dark
        default: return nil
        }
    }

    var body: some View {
        Group {
            switch store.authState {
            case nil:
                ZStack {
                    Color.zhixuPaperBg.ignoresSafeArea()
                    VStack(spacing: 16) {
                        ZhixuBrandBadge(width: 56)
                        ProgressView().tint(Color.zhixuCinnabar)
                    }
                }
            case false:
                ZhixuLoginView(store: store)
            case true:
                mainTabShell
            }
        }
        .tint(Color.zhixuCinnabar)
        .preferredColorScheme(resolvedColorScheme)
        .onChange(of: selectedTab) { _, next in
            let isAgentVisible = (next == .agent && activeSpeaker == nil)
            store.bridge.agentCoordinator.setAgentScreenVisible(visible: isAgentVisible)
            if isAgentVisible {
                store.bridge.agentCoordinator.bootstrapIfNeeded(forceSessionRefresh: false)
            }
            if next == .presentations && store.presentationsState.items.isEmpty {
                store.bridge.refreshPresentations(initial: true)
            }
        }
        .fullScreenCover(item: $activeSpeaker) { route in
            ZhixuSpeakerView(bridge: store.bridge, route: route)
        }
    }

    @ViewBuilder
    private var mainTabShell: some View {
        let homeView = ZhixuHomeView(
            store: store,
            activeSpeaker: $activeSpeaker,
            onOpenLibraryTab: { selectedTab = .library },
            onOpenAgentTask: { taskId in
                store.bridge.agentCoordinator.openBannerTask(taskId: taskId)
                selectedTab = .agent
            }
        )

        if #available(iOS 26.0, *) {
            TabView(selection: $selectedTab) {
                Tab("首页", systemImage: "house", value: RootTab.home) {
                    homeView
                }
                Tab("资料库", systemImage: "books.vertical", value: RootTab.library) {
                    ZhixuLibraryView(store: store)
                }
                Tab("演示", systemImage: "play.rectangle.on.rectangle", value: RootTab.presentations) {
                    ZhixuPresentationsView(store: store, activeSpeaker: $activeSpeaker)
                }
                Tab("AI 助手", systemImage: "sparkles", value: RootTab.agent) {
                    ZhixuAgentView(store: store)
                }
            }
            .zhixuMinimizeTabBarOnScroll()
        } else {
            TabView(selection: $selectedTab) {
                homeView
                    .tabItem { Label("首页", systemImage: "house") }
                    .tag(RootTab.home)
                ZhixuLibraryView(store: store)
                    .tabItem { Label("资料库", systemImage: "books.vertical") }
                    .tag(RootTab.library)
                ZhixuPresentationsView(store: store, activeSpeaker: $activeSpeaker)
                    .tabItem { Label("演示", systemImage: "play.rectangle.on.rectangle") }
                    .tag(RootTab.presentations)
                ZhixuAgentView(store: store)
                    .tabItem { Label("AI 助手", systemImage: "sparkles") }
                    .tag(RootTab.agent)
            }
        }
    }
}
