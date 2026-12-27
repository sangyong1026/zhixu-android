import Foundation
import SwiftUI
import UIKit
import ZhixuShared

@MainActor
final class ZhixuStore: ObservableObject {
    let bridge: ZhixuIosBridge

    @Published var authState: Bool? = nil
    @Published var darkTheme: Bool = false
    @Published var appSettings: AppSettings
    @Published var loginState: LoginUiState = LoginUiState(
        serverUrl: "https://zhixu.sangyong.site",
        username: "",
        password: "",
        isLoading: false,
        error: nil
    )
    @Published var homeState: HomeUiState = HomeUiState(
        isLoading: true,
        isRefreshing: false,
        activeSessions: [],
        continueReadingPaper: nil,
        recentPapers: [],
        username: "",
        baseUrl: "",
        error: nil
    )
    @Published var libraryState: LibraryUiState = LibraryUiState(
        isLoading: true,
        isRefreshing: false,
        isMutating: false,
        categories: [],
        allPapers: [],
        selectedCategoryId: nil,
        searchQuery: "",
        onlyOffline: false,
        onlyBookmarked: false,
        sortMode: .recentRead,
        downloadingPaperIds: [],
        notice: nil,
        error: nil
    )
    @Published var accountState: AccountUiState = AccountUiState(
        username: "",
        role: "",
        serverOrigin: ""
    )
    @Published var presentationsState: IosPresentationsState = IosPresentationsState(
        isLoading: true,
        isRefreshing: false,
        canImportPresentation: false,
        items: [],
        error: nil
    )
    @Published var agentState: AgentUiState = AgentUiState(
        aiEnabled: true,
        conversations: [],
        isLoadingConversations: false,
        historySearchQuery: "",
        activeConversationId: nil,
        isLoadingThread: false,
        thread: nil,
        latestTask: nil,
        streamingReply: "",
        liveContextWindow: nil,
        liveAuxContextWindow: nil,
        composerText: "",
        attachedPapers: [],
        attachedAnnotations: [],
        attachedFiles: [],
        visualIntent: nil,
        availableResearchLayouts: [],
        researchLayout: nil,
        webSearchAvailable: false,
        webSearchEnabled: false,
        uiContextAvailable: false,
        attachedUiContext: nil,
        myFiles: [],
        myFilesTotalBytes: 0,
        isLoadingMyFiles: false,
        isUploadingFile: false,
        isSending: false,
        isCancelling: false,
        isRetrying: false,
        isApplyingHistory: false,
        isPreparingPreview: false,
        deletingConversationId: nil,
        runningTaskSummary: nil,
        liveSurfaces: [:],
        liveSurfaceStatuses: [:],
        turnWebSourcesCache: [:],
        errorMessage: nil,
        noticeMessage: nil
    )

    private var streams: [CancellableStream] = []

    init() {
        let b = ZhixuIosBridge()
        self.bridge = b
        self.appSettings = b.currentAppSettings()

        streams.append(b.observeDarkTheme { [weak self] value in
            Task { @MainActor in self?.darkTheme = value.boolValue }
        })
        streams.append(b.observeAppSettings { [weak self] value in
            Task { @MainActor in
                self?.appSettings = value
                self?.applyWindowInterfaceStyle()
            }
        })
        applyWindowInterfaceStyle()
        streams.append(b.observeLoginState { [weak self] value in
            Task { @MainActor in self?.loginState = value }
        })
        streams.append(b.observeHomeState { [weak self] value in
            Task { @MainActor in self?.homeState = value }
        })
        streams.append(b.observeLibraryState { [weak self] value in
            Task { @MainActor in self?.libraryState = value }
        })
        streams.append(b.observeAccountState { [weak self] value in
            Task { @MainActor in self?.accountState = value }
        })
        streams.append(b.observeAgentChromeState { [weak self] value in
            Task { @MainActor in self?.agentState = value }
        })
        streams.append(b.observePresentationsState { [weak self] value in
            Task { @MainActor in self?.presentationsState = value }
        })

        let hasCached = b.hasCachedSession()
        if hasCached {
            self.authState = true
            b.hydrateCachedHomeAndLibrary()
        }
        b.verifySessionAsync { [weak self] result in
            Task { @MainActor in
                guard let self else { return }
                if let boolResult = result?.boolValue {
                    self.authState = boolResult
                } else if !hasCached {
                    self.authState = false
                }
            }
        }
    }

    deinit {
        streams.forEach { $0.cancel() }
    }

    func onLoginSucceeded() {
        authState = true
        bridge.onLoggedInRefreshAll()
    }

    func logout() {
        bridge.accountController.logout { [weak self] in
            Task { @MainActor in
                self?.authState = false
            }
        }
    }

    var resolvedColorScheme: ColorScheme? {
        switch appSettings.themeMode {
        case .light: return .light
        case .dark: return .dark
        default: return nil
        }
    }

    func applyWindowInterfaceStyle() {
        let style: UIUserInterfaceStyle
        switch appSettings.themeMode {
        case .light: style = .light
        case .dark: style = .dark
        default: style = .unspecified
        }
        for scene in UIApplication.shared.connectedScenes {
            guard let windowScene = scene as? UIWindowScene else { continue }
            for window in windowScene.windows {
                window.overrideUserInterfaceStyle = style
                var vc = window.rootViewController
                while let current = vc {
                    current.overrideUserInterfaceStyle = .unspecified
                    vc = current.presentedViewController
                }
            }
        }
    }

    func setDarkTheme(_ enabled: Bool) {
        bridge.setDarkTheme(enabled: enabled)
    }
}
