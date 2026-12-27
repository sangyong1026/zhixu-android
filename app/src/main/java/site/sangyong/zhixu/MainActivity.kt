package site.sangyong.zhixu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import android.view.HapticFeedbackConstants
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.sign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import site.sangyong.zhixu.core.push.NotificationRoute
import site.sangyong.zhixu.core.push.ZhixuNotificationHelper
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuTheme
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.update.UpdateCheckLogic
import site.sangyong.zhixu.ui.agent.uploadAndAttachUris
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.account.AccountScreen
import site.sangyong.zhixu.ui.account.AccountViewModel
import site.sangyong.zhixu.ui.agent.AgentBannerStatus
import site.sangyong.zhixu.ui.agent.AgentScreen
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.agent.AgentWebPreviewScreen
import site.sangyong.zhixu.ui.home.HomeScreen
import site.sangyong.zhixu.ui.home.HomeViewModel
import site.sangyong.zhixu.ui.importpdf.ShareImportBottomSheet
import site.sangyong.zhixu.ui.importpdf.ShareImportViewModel
import site.sangyong.zhixu.ui.library.LibraryScreen
import site.sangyong.zhixu.ui.library.LibraryViewModel
import site.sangyong.zhixu.ui.login.LoginScreen
import site.sangyong.zhixu.ui.login.LoginViewModel
import site.sangyong.zhixu.ui.paper.PaperReaderScreen
import site.sangyong.zhixu.ui.paper.PaperReaderViewModel
import site.sangyong.zhixu.ui.presentations.DeckPreviewScreen
import site.sangyong.zhixu.ui.presentations.PresentationsScreen
import site.sangyong.zhixu.ui.presentations.PresentationsViewModel
import site.sangyong.zhixu.ui.settings.SettingsScreen
import site.sangyong.zhixu.ui.settings.SettingsViewModel
import site.sangyong.zhixu.ui.settings.StorageScreen
import site.sangyong.zhixu.ui.settings.StorageViewModel
import site.sangyong.zhixu.ui.speaker.SpeakerScreen
import site.sangyong.zhixu.ui.speaker.SpeakerViewModel
import java.io.File

sealed interface IncomingShare {
    data class PdfUri(val uri: Uri) : IncomingShare
    data class AgentFileUri(val uri: Uri) : IncomingShare
    data class AgentSharedText(val text: String) : IncomingShare
}

class MainActivity : ComponentActivity() {

    private var pendingIncomingShare by mutableStateOf<IncomingShare?>(null)
    private var pendingNotificationRoute by mutableStateOf<NotificationRoute?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIncomingShare = extractIncomingShare(intent)
        pendingNotificationRoute = ZhixuNotificationHelper.extractRoute(intent)
        if (pendingNotificationRoute != null) {
            ZhixuNotificationHelper.clearRouteExtras(intent)
        }

        val app = application as ZhixuApp

        setContent {
            val appSettings by app.prefs.appSettingsFlow.collectAsState(initial = AppSettings())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (appSettings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            ZhixuTheme(darkTheme = darkTheme) {
                ZhixuRootApp(
                    app = app,
                    repo = app.repo,
                    agentCoordinator = app.agentCoordinator,
                    appSettings = appSettings,
                    incomingShare = pendingIncomingShare,
                    onConsumeIncomingShare = { pendingIncomingShare = null },
                    pendingNotificationRoute = pendingNotificationRoute,
                    onConsumeNotificationRoute = { pendingNotificationRoute = null },
                    onManualPickPdf = { uri -> pendingIncomingShare = IncomingShare.PdfUri(uri) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingShare(intent)?.let { pendingIncomingShare = it }
        ZhixuNotificationHelper.extractRoute(intent)?.let {
            pendingNotificationRoute = it
            ZhixuNotificationHelper.clearRouteExtras(intent)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractIncomingShare(intent: Intent?): IncomingShare? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { IncomingShare.PdfUri(it) }
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    if (isPdfShare(intent.type, streamUri)) {
                        IncomingShare.PdfUri(streamUri)
                    } else {
                        IncomingShare.AgentFileUri(streamUri)
                    }
                } else {
                    intent.getStringExtra(Intent.EXTRA_TEXT)
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { IncomingShare.AgentSharedText(it) }
                }
            }
            else -> null
        }
    }

    private fun isPdfShare(intentMime: String?, uri: Uri): Boolean {
        val resolvedMime = (contentResolver.getType(uri) ?: intentMime).orEmpty().lowercase()
        if (resolvedMime == "application/pdf") return true
        var name = ""
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx).orEmpty()
                }
            }
        }
        return name.lowercase().endsWith(".pdf") || uri.toString().lowercase().endsWith(".pdf")
    }
}

private object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val PRESENTATIONS = "presentations"
    const val ASSISTANT = "assistant"
    const val ASSISTANT_MODAL = "assistant_modal"
    const val ACCOUNT = "account"
    const val SETTINGS = "settings"
    const val STORAGE = "storage"
    const val SPEAKER = "speaker/{sid}"
    const val PAPER = "paper/{pid}?title={title}&pages={pages}&url={url}"
    const val DECK_PREVIEW = "deck_preview?title={title}&path={path}"
    const val WEB_PREVIEW = "web_preview?title={title}&url={url}&kind={kind}&targetId={targetId}&pdfExportable={pdfExportable}&htmlPath={htmlPath}"

    fun speaker(sid: String) = "speaker/${Uri.encode(sid)}"
    fun paper(pid: String, title: String, pages: Int, fileUrl: String) =
        "paper/${Uri.encode(pid)}?title=${Uri.encode(title)}&pages=$pages&url=${Uri.encode(fileUrl)}"
    fun deckPreview(title: String, filePath: String) =
        "deck_preview?title=${Uri.encode(title)}&path=${Uri.encode(filePath)}"
    fun webPreview(
        title: String,
        url: String = "",
        kind: String = "",
        targetId: String = "",
        pdfExportable: Boolean = false,
        htmlPath: String = ""
    ) = "web_preview?title=${Uri.encode(title)}&url=${Uri.encode(url)}&kind=${Uri.encode(kind)}&targetId=${Uri.encode(targetId)}&pdfExportable=$pdfExportable&htmlPath=${Uri.encode(htmlPath)}"
}

@Composable
private fun ZhixuRootApp(
    app: ZhixuApp,
    repo: ZhixuRepository,
    agentCoordinator: AgentSessionCoordinator,
    appSettings: AppSettings,
    incomingShare: IncomingShare?,
    onConsumeIncomingShare: () -> Unit,
    pendingNotificationRoute: NotificationRoute?,
    onConsumeNotificationRoute: () -> Unit,
    onManualPickPdf: (Uri) -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val hasCachedSession = remember { app.network.cookieJar.hasValidSessionCookie() }
    var isAuthenticated by remember { mutableStateOf(hasCachedSession) }
    var serverOrigin by remember { mutableStateOf(app.authStore.getBaseUrl()) }
    var availableUpdate by remember { mutableStateOf<AndroidReleaseDto?>(null) }
    var isAppInForeground by remember { mutableStateOf(true) }
    val runningAgentBanner by remember(agentCoordinator) {
        agentCoordinator.uiState.map { it.runningTaskSummary }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val agentTrackingIds by remember(agentCoordinator) {
        agentCoordinator.uiState.map { it.activeConversationId to it.latestTask?.id }.distinctUntilChanged()
    }.collectAsState(initial = null to null)

    val openDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onManualPickPdf(uri)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        app.pushSyncManager.syncRegistrationIfAuthenticated()
    }

    LaunchedEffect(isAuthenticated) {
        if (!isAuthenticated) {
            availableUpdate = null
            return@LaunchedEffect
        }
        app.pushSyncManager.syncRegistrationIfAuthenticated()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !app.prefs.hasAskedNotificationPermission()
        ) {
            app.prefs.markNotificationPermissionAsked()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val remote = runCatching { repo.checkAndroidUpdate() }.getOrNull()
        availableUpdate = if (remote != null && UpdateCheckLogic.isUpdateAvailable(BuildConfig.VERSION_CODE, remote)) {
            remote
        } else {
            null
        }
    }

    // Boot session verification (non-blocking: starts directly on HOME when valid cookie exists)
    LaunchedEffect(Unit) {
        val authed = runCatching { repo.checkSession().authenticated }.getOrNull()
        serverOrigin = repo.currentOrigin()
        when (authed) {
            true -> {
                isAuthenticated = true
                agentCoordinator.bootstrapIfNeeded(forceSessionRefresh = true)
                if (navController.currentDestination?.route == Routes.LOGIN ||
                    navController.currentDestination?.route == Routes.SPLASH
                ) {
                    navController.navigate(Routes.HOME) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            false -> {
                isAuthenticated = false
                if (navController.currentDestination?.route != Routes.LOGIN) {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
            null -> {
                // Offline/timeout on cold start: stay on HOME if cookie exists so cached papers work
                if (!hasCachedSession && navController.currentDestination?.route != Routes.LOGIN) {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }

    // Handle external non-PDF shares directly into AI Assistant once authenticated
    LaunchedEffect(isAuthenticated, incomingShare) {
        if (!isAuthenticated || incomingShare == null) return@LaunchedEffect
        when (incomingShare) {
            is IncomingShare.PdfUri -> Unit // Handled by ShareImportBottomSheet below
            is IncomingShare.AgentFileUri -> {
                onConsumeIncomingShare()
                navController.navigate(Routes.ASSISTANT) {
                    popUpTo(Routes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                agentCoordinator.uploadAndAttachUris(context, listOf(incomingShare.uri), startNewIfBusy = true)
            }
            is IncomingShare.AgentSharedText -> {
                onConsumeIncomingShare()
                navController.navigate(Routes.ASSISTANT) {
                    popUpTo(Routes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                agentCoordinator.prepareFromSharedText(incomingShare.text)
            }
        }
    }

    // Global 401 handler -> clear auth & return to Login
    LaunchedEffect(Unit) {
        app.unauthorizedSignal.collect {
            isAuthenticated = false
            app.pushSyncManager.onLogout()
            agentCoordinator.clearOnLogout()
            repo.network.cookieJar.clearAll()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
            snackbarHostState.showSnackbar("登录已过期，请重新登录")
        }
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route
    val activeSpeakerSid = if (currentRoute == Routes.SPEAKER) {
        navBackStack?.arguments?.getString("sid")
    } else {
        null
    }
    val isAgentVisible = currentRoute == Routes.ASSISTANT || currentRoute == Routes.ASSISTANT_MODAL
    val effectiveAgentVisible = isAgentVisible && isAppInForeground
    LaunchedEffect(isAuthenticated, isAppInForeground) {
        if (isAuthenticated && isAppInForeground) {
            app.pushSyncManager.startForegroundSpeakerWatcher()
        } else {
            app.pushSyncManager.stopForegroundSpeakerWatcher()
        }
    }
    val (activeAgentConvId, activeAgentTaskId) = agentTrackingIds
    LaunchedEffect(effectiveAgentVisible, activeAgentConvId, activeAgentTaskId, activeSpeakerSid) {
        agentCoordinator.setAgentScreenVisible(effectiveAgentVisible)
        app.pushSyncManager.isAgentScreenVisible = effectiveAgentVisible
        app.pushSyncManager.activeConversationId = activeAgentConvId
        app.pushSyncManager.activeTaskId = activeAgentTaskId
        app.pushSyncManager.activeSpeakerSid = activeSpeakerSid
        if (effectiveAgentVisible) {
            ZhixuNotificationHelper.cancelAgentNotification(
                context = context,
                taskId = activeAgentTaskId,
                conversationId = activeAgentConvId
            )
        }
        if (isAppInForeground && !activeSpeakerSid.isNullOrBlank()) {
            ZhixuNotificationHelper.cancelSpeakerNotification(context, activeSpeakerSid)
        }
    }
    val rootLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(rootLifecycleOwner, isAuthenticated, isAgentVisible) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isAppInForeground = true
                    app.pushSyncManager.isAppInForeground = true
                    app.pushSyncManager.isAgentScreenVisible = isAgentVisible
                    agentCoordinator.setAgentScreenVisible(isAgentVisible)
                    if (isAuthenticated) {
                        app.pushSyncManager.startForegroundSpeakerWatcher()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    isAppInForeground = false
                    app.pushSyncManager.isAppInForeground = false
                    app.pushSyncManager.isAgentScreenVisible = false
                    agentCoordinator.setAgentScreenVisible(false)
                    app.pushSyncManager.stopForegroundSpeakerWatcher()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isAuthenticated) {
                        if (!isAgentVisible) {
                            agentCoordinator.resyncRunningTaskOnResume()
                        }
                        if (!app.pushSyncManager.status.value.synced) {
                            app.pushSyncManager.syncRegistrationIfAuthenticated()
                        }
                    }
                }
                else -> Unit
            }
        }
        rootLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { rootLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val showBottomBar = currentRoute in setOf(
        Routes.HOME,
        Routes.LIBRARY,
        Routes.PRESENTATIONS,
        Routes.ASSISTANT
    )

    val navigateToPaper: (PaperDto) -> Unit = remember(navController) {
        { paper ->
            navController.navigate(Routes.paper(paper.id, paper.title, paper.pages, paper.fileUrl))
        }
    }

    var homeScrollTopNonce by remember { mutableIntStateOf(0) }
    var libraryScrollTopNonce by remember { mutableIntStateOf(0) }
    var presentationsScrollTopNonce by remember { mutableIntStateOf(0) }
    var agentScrollBottomNonce by remember { mutableIntStateOf(0) }
    val rootView = LocalView.current

    val navigateToBottomTab: (String) -> Unit = remember(navController, rootView) {
        { route ->
            rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (navController.currentDestination?.route == route) {
                when (route) {
                    Routes.HOME -> homeScrollTopNonce++
                    Routes.LIBRARY -> libraryScrollTopNonce++
                    Routes.PRESENTATIONS -> presentationsScrollTopNonce++
                    Routes.ASSISTANT -> agentScrollBottomNonce++
                }
            } else {
                navController.navigate(route) {
                    popUpTo(Routes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    LaunchedEffect(isAuthenticated, pendingNotificationRoute) {
        val route = pendingNotificationRoute ?: return@LaunchedEffect
        if (!isAuthenticated) return@LaunchedEffect
        onConsumeNotificationRoute()
        when (route) {
            is NotificationRoute.AgentTask -> {
                val targetId = route.taskId.ifBlank { route.conversationId }
                if (targetId.isNotBlank()) {
                    agentCoordinator.openBannerTask(targetId)
                    ZhixuNotificationHelper.cancelAgentNotification(context, route.taskId, route.conversationId)
                }
                navigateToBottomTab(Routes.ASSISTANT)
            }
            is NotificationRoute.SpeakerSession -> {
                if (route.sid.isNotBlank()) {
                    ZhixuNotificationHelper.cancelSpeakerNotification(context, route.sid)
                    navController.navigate(Routes.speaker(route.sid)) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    var bottomBarVisible by remember { mutableStateOf(true) }
    var measuredBottomBarHeightDp by remember { mutableStateOf(68.dp) }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 48.dp.toPx() }
    val expandThresholdPx = with(density) { 28.dp.toPx() }
    val bottomBarScrollConnection = remember(collapseThresholdPx, expandThresholdPx) {
        var accum = 0f
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = -available.y
                if (dy == 0f) return Offset.Zero
                accum = if (sign(dy) == sign(accum)) accum + dy else dy
                if (bottomBarVisible && accum >= collapseThresholdPx) {
                    bottomBarVisible = false
                    accum = 0f
                } else if (!bottomBarVisible && accum <= -expandThresholdPx) {
                    bottomBarVisible = true
                    accum = 0f
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(currentRoute, homeScrollTopNonce, libraryScrollTopNonce, presentationsScrollTopNonce) {
        bottomBarVisible = true
    }

    Scaffold(
        containerColor = ZhixuColors.PaperBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(
                    bottom = if (showBottomBar && (bottomBarVisible || currentRoute == Routes.ASSISTANT)) {
                        measuredBottomBarHeightDp
                    } else {
                        0.dp
                    }
                )
            )
        }
    ) { _ ->
        @Composable
        fun TabPageContainer(
            reserveBottomBarSpace: Boolean = false,
            edgeToEdgeTop: Boolean = false,
            content: @Composable () -> Unit
        ) {
            val bottomPad = if (reserveBottomBarSpace) PaddingValues(bottom = measuredBottomBarHeightDp) else PaddingValues(0.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (edgeToEdgeTop) Modifier else Modifier.statusBarsPadding())
                    .then(if (reserveBottomBarSpace) Modifier.padding(bottomPad).consumeWindowInsets(bottomPad) else Modifier.nestedScroll(bottomBarScrollConnection))
            ) {
                content()
            }
        }

        val tabRoutes = remember {
            setOf(Routes.HOME, Routes.LIBRARY, Routes.PRESENTATIONS, Routes.ASSISTANT)
        }

        Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = if (hasCachedSession) Routes.HOME else Routes.LOGIN,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                val from = initialState.destination.route
                val to = targetState.destination.route
                if (from in tabRoutes && to in tabRoutes) {
                    fadeIn(tween(150))
                } else {
                    slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(220))
                }
            },
            exitTransition = {
                val from = initialState.destination.route
                val to = targetState.destination.route
                if (from in tabRoutes && to in tabRoutes) {
                    fadeOut(tween(120))
                } else {
                    slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(180))
                }
            },
            popEnterTransition = {
                val from = initialState.destination.route
                val to = targetState.destination.route
                if (from in tabRoutes && to in tabRoutes) {
                    fadeIn(tween(150))
                } else {
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(200))
                }
            },
            popExitTransition = {
                val from = initialState.destination.route
                val to = targetState.destination.route
                if (from in tabRoutes && to in tabRoutes) {
                    fadeOut(tween(120))
                } else {
                    slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(180))
                }
            }
        ) {
            composable(Routes.SPLASH) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                }
            }

            composable(Routes.LOGIN) {
                val vm: LoginViewModel = viewModel(factory = LoginViewModel.Factory(repo))
                LoginScreen(
                    viewModel = vm,
                    hasPendingImport = incomingShare != null,
                    onLoginSuccess = {
                        scope.launch { serverOrigin = repo.currentOrigin() }
                        isAuthenticated = true
                        agentCoordinator.bootstrapIfNeeded(forceSessionRefresh = true)
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.HOME) {
                TabPageContainer(edgeToEdgeTop = true) {
                    val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(repo))
                    HomeScreen(
                        viewModel = vm,
                        runningAgentTask = runningAgentBanner,
                        hasUpdateAvailable = availableUpdate != null,
                        scrollToTopNonce = homeScrollTopNonce,
                        bottomContentPadding = measuredBottomBarHeightDp,
                        onExpandBottomBar = { bottomBarVisible = true },
                        onOpenRunningAgent = { taskId ->
                            agentCoordinator.openBannerTask(taskId)
                            navigateToBottomTab(Routes.ASSISTANT)
                        },
                        onDismissAgentBanner = agentCoordinator::dismissTaskBanner,
                        onOpenSpeaker = { sid -> navController.navigate(Routes.speaker(sid)) },
                        onOpenPaper = navigateToPaper,
                        onOpenLibraryTab = { navigateToBottomTab(Routes.LIBRARY) },
                        onOpenAccount = { navController.navigate(Routes.ACCOUNT) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                    )
                }
            }

            composable(Routes.LIBRARY) {
                TabPageContainer(edgeToEdgeTop = true) {
                    val vm: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory(repo))
                    LibraryScreen(
                        viewModel = vm,
                        baseUrl = serverOrigin,
                        scrollToTopNonce = libraryScrollTopNonce,
                        bottomContentPadding = measuredBottomBarHeightDp,
                        onExpandBottomBar = { bottomBarVisible = true },
                        onOpenPaper = navigateToPaper,
                        onPickLocalPdf = { openDocPicker.launch(arrayOf("application/pdf")) }
                    )
                }
            }

            composable(Routes.PRESENTATIONS) {
                TabPageContainer(edgeToEdgeTop = true) {
                    val vm: PresentationsViewModel = viewModel(factory = PresentationsViewModel.Factory(repo))
                    PresentationsScreen(
                        viewModel = vm,
                        baseUrl = serverOrigin,
                        previewMode = appSettings.deckPreviewMode,
                        scrollToTopNonce = presentationsScrollTopNonce,
                        bottomContentPadding = measuredBottomBarHeightDp,
                        onExpandBottomBar = { bottomBarVisible = true },
                        onOpenSpeaker = { sid -> navController.navigate(Routes.speaker(sid)) },
                        onOpenInstantPreview = { title, url, kind, targetId, pdfExportable ->
                            navController.navigate(
                                Routes.webPreview(
                                    title = title,
                                    url = url,
                                    kind = kind,
                                    targetId = targetId,
                                    pdfExportable = pdfExportable
                                )
                            )
                        },
                        onOpenNativePdfPreview = { title, file ->
                            navController.navigate(Routes.deckPreview(title, file.absolutePath))
                        },
                        onOpenLocalHtmlPreview = { title, file ->
                            navController.navigate(
                                Routes.webPreview(
                                    title = title,
                                    kind = "speaker_html",
                                    htmlPath = file.absolutePath
                                )
                            )
                        }
                    )
                }
            }

            composable(Routes.ASSISTANT) {
                TabPageContainer(reserveBottomBarSpace = true) {
                    AgentScreen(
                        coordinator = agentCoordinator,
                        repo = repo,
                        baseUrl = serverOrigin,
                        isStandaloneModal = false,
                        scrollToBottomNonce = agentScrollBottomNonce,
                        onOpenWebPreview = { title, url, draftId, htmlPath ->
                            val kind = if (draftId.isNotBlank()) "draft" else ""
                            navController.navigate(
                                Routes.webPreview(
                                    title = title,
                                    url = url,
                                    kind = kind,
                                    targetId = draftId,
                                    pdfExportable = draftId.isNotBlank(),
                                    htmlPath = htmlPath
                                )
                            )
                        },
                        onOpenNativePdfPreview = { title, file ->
                            navController.navigate(Routes.deckPreview(title, file.absolutePath))
                        }
                    )
                }
            }

            composable(Routes.ASSISTANT_MODAL) {
                AgentScreen(
                    coordinator = agentCoordinator,
                    repo = repo,
                    baseUrl = serverOrigin,
                    isStandaloneModal = true,
                    onBack = { navController.popBackStack() },
                    onOpenWebPreview = { title, url, draftId, htmlPath ->
                        val kind = if (draftId.isNotBlank()) "draft" else ""
                        navController.navigate(
                            Routes.webPreview(
                                title = title,
                                url = url,
                                kind = kind,
                                targetId = draftId,
                                pdfExportable = draftId.isNotBlank(),
                                htmlPath = htmlPath
                            )
                        )
                    },
                    onOpenNativePdfPreview = { title, file ->
                        navController.navigate(Routes.deckPreview(title, file.absolutePath))
                    }
                )
            }

            composable(Routes.ACCOUNT) {
                val vm: AccountViewModel = viewModel(factory = AccountViewModel.Factory(repo))
                AccountScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onLoggedOut = {
                        isAuthenticated = false
                        app.pushSyncManager.onLogout()
                        agentCoordinator.clearOnLogout()
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(repo, app.pushSyncManager)
                )
                LaunchedEffect(availableUpdate) {
                    availableUpdate?.let { vm.applyDiscoveredUpdate(it) }
                }
                SettingsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenStorage = { navController.navigate(Routes.STORAGE) },
                    onOpenAccount = { navController.navigate(Routes.ACCOUNT) }
                )
            }

            composable(Routes.STORAGE) {
                val vm: StorageViewModel = viewModel(factory = StorageViewModel.Factory(repo))
                StorageScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.SPEAKER,
                arguments = listOf(navArgument("sid") { type = NavType.StringType })
            ) { entry ->
                val sid = entry.arguments?.getString("sid").orEmpty()
                val vm: SpeakerViewModel = viewModel(
                    key = "speaker_$sid",
                    factory = SpeakerViewModel.Factory(sid, repo)
                )
                SpeakerScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.PAPER,
                arguments = listOf(
                    navArgument("pid") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType; defaultValue = "论文阅读" },
                    navArgument("pages") { type = NavType.IntType; defaultValue = 1 },
                    navArgument("url") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val pid = entry.arguments?.getString("pid").orEmpty()
                val title = entry.arguments?.getString("title").orEmpty()
                val pages = entry.arguments?.getInt("pages") ?: 1
                val fileUrl = entry.arguments?.getString("url").orEmpty()
                val vm: PaperReaderViewModel = viewModel(
                    key = "paper_$pid",
                    factory = PaperReaderViewModel.Factory(pid, title, pages, fileUrl, repo)
                )
                PaperReaderScreen(
                    viewModel = vm,
                    onAskAiWithPage = { pId, pTitle, totalPages, curPage ->
                        agentCoordinator.prepareFromPaper(pId, pTitle, totalPages, curPage)
                        navController.navigate(Routes.ASSISTANT_MODAL)
                    },
                    onAskAiWithQuote = { pId, pTitle, totalPages, curPage, quote ->
                        agentCoordinator.prepareFromPaperQuote(pId, pTitle, totalPages, curPage, quote)
                        navController.navigate(Routes.ASSISTANT_MODAL)
                    },
                    onAskAiWithAnnotation = { pId, pTitle, annotation ->
                        agentCoordinator.prepareFromAnnotation(pId, pTitle, annotation)
                        navController.navigate(Routes.ASSISTANT_MODAL)
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.DECK_PREVIEW,
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType; defaultValue = "演示预览" },
                    navArgument("path") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val title = entry.arguments?.getString("title").orEmpty()
                val path = entry.arguments?.getString("path").orEmpty()
                DeckPreviewScreen(
                    title = title,
                    pdfFilePath = path,
                    appSettings = appSettings,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.WEB_PREVIEW,
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType; defaultValue = "实时预览" },
                    navArgument("url") { type = NavType.StringType; defaultValue = "" },
                    navArgument("kind") { type = NavType.StringType; defaultValue = "" },
                    navArgument("targetId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("pdfExportable") { type = NavType.BoolType; defaultValue = false },
                    navArgument("htmlPath") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val title = entry.arguments?.getString("title").orEmpty()
                val url = entry.arguments?.getString("url").orEmpty()
                val kind = entry.arguments?.getString("kind").orEmpty()
                val targetId = entry.arguments?.getString("targetId").orEmpty()
                val pdfExportable = entry.arguments?.getBoolean("pdfExportable") ?: false
                val htmlPath = entry.arguments?.getString("htmlPath").orEmpty()
                AgentWebPreviewScreen(
                    title = title,
                    targetUrl = url,
                    exportKind = kind,
                    exportTargetId = targetId,
                    pdfExportable = pdfExportable,
                    localHtmlPath = htmlPath,
                    repo = repo,
                    onOpenPdfFile = { pdfTitle, pdfFile ->
                        navController.navigate(Routes.deckPreview(pdfTitle, pdfFile.absolutePath))
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        AnimatedVisibility(
            visible = showBottomBar && (bottomBarVisible || currentRoute == Routes.ASSISTANT),
            enter = slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    val h = with(density) { size.height.toDp() }
                    if (h > 0.dp) measuredBottomBarHeightDp = h
                }
        ) {
            val navBarBottom = with(density) {
                WindowInsets.navigationBars.getBottom(this).toDp()
            }
            val topPad = if (navBarBottom in 1.dp..32.dp) {
                (navBarBottom - 10.dp).coerceIn(10.dp, 16.dp)
            } else {
                10.dp
            }
            val bottomPad = if (navBarBottom in 1.dp..32.dp) {
                navBarBottom.coerceAtLeast(12.dp)
            } else {
                10.dp + navBarBottom
            }

            Surface(
                color = ZhixuColors.PaperBg.copy(alpha = 0.96f),
                shadowElevation = 0.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ZhixuHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = topPad, bottom = bottomPad),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val items = remember {
                            listOf(
                                Triple(Routes.HOME, "首页", Lucide.House),
                                Triple(Routes.LIBRARY, "资料库", Lucide.BookOpen),
                                Triple(Routes.PRESENTATIONS, "演示", Lucide.Presentation),
                                Triple(Routes.ASSISTANT, "助手", Lucide.Sparkles)
                            )
                        }
                        val bannerStatus = runningAgentBanner?.status
                        items.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            val showLiveDot = route == Routes.ASSISTANT &&
                                bannerStatus != null &&
                                currentRoute != Routes.ASSISTANT
                            val dotColor = when (bannerStatus) {
                                AgentBannerStatus.COMPLETED -> ZhixuColors.LiveGreen
                                AgentBannerStatus.FAILED -> ZhixuColors.PausedAmber
                                AgentBannerStatus.CANCELLED -> ZhixuColors.InkSubtle
                                AgentBannerStatus.RUNNING, null -> ZhixuColors.CinnabarRed
                            }
                            val tint by animateColorAsState(
                                targetValue = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                animationSpec = tween(durationMillis = 180),
                                label = "tabTint"
                            )
                            val pillColor by animateColorAsState(
                                targetValue = if (selected) ZhixuColors.RedWash else Color.Transparent,
                                animationSpec = tween(durationMillis = 180),
                                label = "tabPill"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.08f else 1f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "tabScale"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { navigateToBottomTab(route) }
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(44.dp)
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(pillColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(contentAlignment = Alignment.TopEnd) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = tint,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                        if (showLiveDot) {
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = 4.dp, y = (-2).dp)
                                                    .size(5.5.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = tint
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // System Share / PDF Import Bottom Sheet (fires once authenticated for PDFs)
    val pdfShare = incomingShare as? IncomingShare.PdfUri
    if (isAuthenticated && pdfShare != null) {
        val importVm: ShareImportViewModel = viewModel(
            key = "import_${pdfShare.uri}",
            factory = ShareImportViewModel.Factory(repo)
        )
        LaunchedEffect(pdfShare.uri) {
            importVm.prepareFromUri(context, pdfShare.uri)
        }
        ShareImportBottomSheet(
            viewModel = importVm,
            onDismiss = onConsumeIncomingShare,
            onSendToAi = {
                val uriToUpload = pdfShare.uri
                onConsumeIncomingShare()
                navigateToBottomTab(Routes.ASSISTANT)
                agentCoordinator.uploadAndAttachUris(context, listOf(uriToUpload), startNewIfBusy = true)
            },
            onImported = { paperId, title, pages, duplicate, openNow ->
                onConsumeIncomingShare()
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (duplicate) "资料库已有相同 PDF，已直接定位" else "已导入「$title」"
                    )
                }
                if (openNow) {
                    val fileUrl = "/api/materials/library/papers/$paperId/file"
                    navController.navigate(Routes.paper(paperId, title, pages, fileUrl))
                }
            }
        )
    }
}
