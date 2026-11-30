import SwiftUI
import ZhixuShared

private enum RootTab: Hashable {
    case home
    case library
    case presentations
    case agent
    case account
}

struct ContentView: View {
    @StateObject private var store = ZhixuStore()
    @State private var selectedTab: RootTab = .home
    @State private var activeSpeaker: SpeakerRoute? = nil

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
        .preferredColorScheme(store.darkTheme ? .dark : .light)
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
        if #available(iOS 26.0, *) {
            TabView(selection: $selectedTab) {
                Tab("首页", systemImage: "house", value: RootTab.home) {
                    ZhixuHomeView(store: store, activeSpeaker: $activeSpeaker)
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
                Tab("我的", systemImage: "person", value: RootTab.account) {
                    ZhixuAccountView(store: store)
                }
            }
            .zhixuMinimizeTabBarOnScroll()
        } else {
            TabView(selection: $selectedTab) {
                ZhixuHomeView(store: store, activeSpeaker: $activeSpeaker)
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
                ZhixuAccountView(store: store)
                    .tabItem { Label("我的", systemImage: "person") }
                    .tag(RootTab.account)
            }
        }
    }
}
