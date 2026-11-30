@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class
)

package site.sangyong.zhixu.ios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.House
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquarePlus
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Send
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.User
import kotlinx.coroutines.launch
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.PDFKit.PDFDocument
import platform.PDFKit.PDFView
import platform.PDFKit.kPDFDisplaySinglePageContinuous
import platform.UIKit.UIViewController
import platform.WebKit.WKWebView
import site.sangyong.zhixu.core.platform.rememberPlatformUrlOpener
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.theme.ZhixuTheme
import site.sangyong.zhixu.core.ui.ZhixuBrandMark
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.core.ui.ZhixuSectionHeader
import site.sangyong.zhixu.core.ui.ZhixuStatusPill
import site.sangyong.zhixu.data.model.AgentHistoryDto
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.ui.account.AccountController
import site.sangyong.zhixu.ui.agent.AgentMarkdownContent
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.agent.AgentSurfaceAssembler
import site.sangyong.zhixu.ui.agent.AgentSurfaceBlock
import site.sangyong.zhixu.ui.agent.ZhixuDeclarativeSurfaceCard
import site.sangyong.zhixu.ui.agent.ZhixuSurfaceSkeletonCard
import site.sangyong.zhixu.ui.home.HomeController
import site.sangyong.zhixu.ui.library.LibraryController
import site.sangyong.zhixu.ui.library.LibraryPaperRow
import site.sangyong.zhixu.ui.login.LoginController
import site.sangyong.zhixu.ui.speaker.SpeakerController
import site.sangyong.zhixu.ui.speaker.SpeakerHtmlSanitizer

private enum class IosTab(val label: String, val icon: ImageVector) {
    HOME("首页", Lucide.House),
    LIBRARY("资料库", Lucide.BookOpen),
    AGENT("AI 助手", Lucide.Sparkles),
    ACCOUNT("我的", Lucide.User)
}

private sealed interface IosOverlay {
    data class PdfReader(val paper: PaperDto) : IosOverlay
    data class Speaker(val sid: String, val title: String) : IosOverlay
    data class WebPreview(val title: String, val url: String) : IosOverlay
}

fun MainViewController(): UIViewController = ComposeUIViewController {
    ZhixuIosApp()
}

@Composable
fun ZhixuIosApp() {
    val gateway = remember { ZhixuIosGateway() }
    val darkTheme by gateway.darkThemeFlow.collectAsState()
    var authState by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        authState = runCatching { gateway.checkSession().authenticated }.getOrDefault(false)
    }

    ZhixuTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ZhixuColors.PaperBg
        ) {
            when (authState) {
                null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ZhixuBrandMark(width = 52.dp)
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = ZhixuColors.CinnabarRed
                            )
                        }
                    }
                }
                false -> {
                    IosLoginScreen(
                        gateway = gateway,
                        onLoggedIn = { authState = true }
                    )
                }
                true -> {
                    IosMainShell(
                        gateway = gateway,
                        darkTheme = darkTheme,
                        onToggleDarkTheme = { gateway.setDarkTheme(it) },
                        onLoggedOut = { authState = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun IosLoginScreen(
    gateway: ZhixuIosGateway,
    onLoggedIn: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val controller = remember { LoginController(gateway, scope) }
    val state by controller.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ZhixuBrandMark(width = 40.dp)
            Column {
                Text(
                    text = "知序 · Zhixu",
                    fontFamily = ZhixuSerif,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary
                )
                Text(
                    text = "科研阅读、同步讲稿与 AI 助手（iOS）",
                    fontSize = 12.5.sp,
                    color = ZhixuColors.InkMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        ZhixuCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.serverUrl,
                    onValueChange = controller::updateServerUrl,
                    label = { Text("服务器地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.Hairline,
                        focusedLabelColor = ZhixuColors.CinnabarRed
                    )
                )
                OutlinedTextField(
                    value = state.username,
                    onValueChange = controller::updateUsername,
                    label = { Text("账号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.Hairline,
                        focusedLabelColor = ZhixuColors.CinnabarRed
                    )
                )
                OutlinedTextField(
                    value = state.password,
                    onValueChange = controller::updatePassword,
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.Hairline,
                        focusedLabelColor = ZhixuColors.CinnabarRed
                    )
                )

                state.error?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.5.sp,
                        color = ZhixuColors.CinnabarRed
                    )
                }

                ZhixuPrimaryButton(
                    onClick = { controller.submitLogin(onSuccess = onLoggedIn) },
                    enabled = !state.isLoading,
                    fillWidth = true
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Text("正在登录…")
                    } else {
                        Text("登录知序")
                    }
                }
            }
        }
    }
}

@Composable
private fun IosMainShell(
    gateway: ZhixuIosGateway,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onLoggedOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val homeController = remember { HomeController(gateway, scope) }
    val libraryController = remember { LibraryController(gateway, scope) }
    val accountController = remember { AccountController(gateway, scope) }
    val agentCoordinator = remember { AgentSessionCoordinator(repo = gateway, scope = scope) }

    var activeTab by remember { mutableStateOf(IosTab.HOME) }
    var overlay by remember { mutableStateOf<IosOverlay?>(null) }

    LaunchedEffect(activeTab) {
        val visible = activeTab == IosTab.AGENT && overlay == null
        agentCoordinator.setAgentScreenVisible(visible)
        if (visible) {
            agentCoordinator.bootstrapIfNeeded()
        }
    }

    LaunchedEffect(overlay) {
        agentCoordinator.setAgentScreenVisible(activeTab == IosTab.AGENT && overlay == null)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = ZhixuColors.PaperBg,
            bottomBar = {
                Surface(
                    color = ZhixuColors.SheetWhite,
                    shadowElevation = 4.dp
                ) {
                    Column {
                        ZhixuHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IosTab.entries.forEach { tab ->
                                val selected = tab == activeTab
                                val tint = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { activeTab = tab }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = tint
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                when (activeTab) {
                    IosTab.HOME -> IosHomeTab(
                        controller = homeController,
                        onOpenPaper = { overlay = IosOverlay.PdfReader(it) },
                        onOpenSpeaker = { sid, title -> overlay = IosOverlay.Speaker(sid, title) }
                    )
                    IosTab.LIBRARY -> IosLibraryTab(
                        controller = libraryController,
                        onOpenPaper = { overlay = IosOverlay.PdfReader(it) }
                    )
                    IosTab.AGENT -> IosAgentTab(
                        coordinator = agentCoordinator,
                        baseUrl = gateway.client.originOf(gateway.client.normalizeBaseUrl("")),
                        onOpenPreview = { title, url -> overlay = IosOverlay.WebPreview(title, url) }
                    )
                    IosTab.ACCOUNT -> IosAccountTab(
                        controller = accountController,
                        darkTheme = darkTheme,
                        onToggleDarkTheme = onToggleDarkTheme,
                        onLoggedOut = onLoggedOut
                    )
                }
            }
        }

        when (val activeOverlay = overlay) {
            is IosOverlay.PdfReader -> {
                IosNativePdfReaderOverlay(
                    gateway = gateway,
                    paper = activeOverlay.paper,
                    onBack = { overlay = null }
                )
            }
            is IosOverlay.Speaker -> {
                IosSpeakerOverlay(
                    gateway = gateway,
                    sid = activeOverlay.sid,
                    fallbackTitle = activeOverlay.title,
                    onBack = { overlay = null }
                )
            }
            is IosOverlay.WebPreview -> {
                IosNativeWebPreviewOverlay(
                    title = activeOverlay.title,
                    url = activeOverlay.url,
                    onBack = { overlay = null }
                )
            }
            null -> Unit
        }
    }
}

@Composable
private fun IosHomeTab(
    controller: HomeController,
    onOpenPaper: (PaperDto) -> Unit,
    onOpenSpeaker: (sid: String, title: String) -> Unit
) {
    val state by controller.uiState.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ZhixuBrandMark(width = 30.dp)
                    Column {
                        Text(
                            text = if (state.username.isNotBlank()) "你好，${state.username}" else "知序",
                            fontFamily = ZhixuSerif,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZhixuColors.InkPrimary
                        )
                        Text(
                            text = "KMP + Compose Multiplatform · iOS",
                            fontSize = 11.5.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }
                }
                ZhixuIconButton(
                    icon = Lucide.RefreshCw,
                    contentDescription = "刷新",
                    onClick = { controller.refresh(initial = false) }
                )
            }
        }

        if (state.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = ZhixuColors.CinnabarRed
                    )
                }
            }
        }

        state.error?.let { err ->
            item {
                ZhixuCard(backgroundColor = ZhixuColors.RedWash, borderColor = ZhixuColors.RedWashBorder) {
                    Text(err, fontSize = 12.5.sp, color = ZhixuColors.CinnabarRed)
                }
            }
        }

        if (state.activeSessions.isNotEmpty()) {
            item { ZhixuSectionHeader("正在进行的同步讲稿") }
            items(state.activeSessions, key = { it.id }) { session ->
                ZhixuCard(
                    highlightBorder = true,
                    onClick = { onOpenSpeaker(session.id, session.title) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = session.title.ifBlank { "同步讲稿" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "第 ${session.page} / ${session.total} 页",
                                fontSize = 12.sp,
                                color = ZhixuColors.InkMuted
                            )
                        }
                        ZhixuStatusPill(
                            label = "同步中",
                            containerColor = ZhixuColors.LiveGreenWash,
                            contentColor = ZhixuColors.LiveGreen,
                            dotColor = ZhixuColors.LiveGreen
                        )
                    }
                }
            }
        }

        state.continueReadingPaper?.let { item ->
            item { ZhixuSectionHeader("继续阅读") }
            item {
                ZhixuCard(
                    highlightBorder = true,
                    onClick = { onOpenPaper(item.paper) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = item.paper.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZhixuStatusPill(
                                label = item.categoryName,
                                containerColor = ZhixuColors.PanelBg,
                                contentColor = ZhixuColors.InkMuted
                            )
                            if (item.isOffline) {
                                ZhixuStatusPill(
                                    label = "已离线",
                                    containerColor = ZhixuColors.LiveGreenWash,
                                    contentColor = ZhixuColors.LiveGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.recentPapers.isNotEmpty()) {
            item { ZhixuSectionHeader("最近文献") }
            items(state.recentPapers, key = { it.paper.id }) { item ->
                ZhixuCard(onClick = { onOpenPaper(item.paper) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.paper.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.categoryName,
                            fontSize = 11.5.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosLibraryTab(
    controller: LibraryController,
    onOpenPaper: (PaperDto) -> Unit
) {
    val state by controller.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "资料库",
                fontFamily = ZhixuSerif,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = ZhixuColors.InkPrimary
            )
            ZhixuIconButton(
                icon = Lucide.RefreshCw,
                contentDescription = "刷新资料库",
                onClick = { controller.refresh(initial = false) }
            )
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = controller::updateSearchQuery,
            placeholder = { Text("搜索论文标题或分类…", fontSize = 13.5.sp) },
            leadingIcon = { Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ZhixuColors.CinnabarRed,
                unfocusedBorderColor = ZhixuColors.Hairline,
                focusedContainerColor = ZhixuColors.SheetWhite,
                unfocusedContainerColor = ZhixuColors.SheetWhite
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryChip(
                label = "全部",
                selected = state.selectedCategoryId == null,
                onClick = { controller.selectCategory(null) }
            )
            state.categories.forEach { cat ->
                CategoryChip(
                    label = cat.name,
                    selected = state.selectedCategoryId == cat.id,
                    onClick = { controller.selectCategory(cat.id) }
                )
            }
            CategoryChip(
                label = "未分类",
                selected = state.selectedCategoryId == "__uncategorized__",
                onClick = { controller.selectCategory("__uncategorized__") }
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.filteredPapers, key = { it.paper.id }) { row: LibraryPaperRow ->
                val isDownloading = row.paper.id in state.downloadingPaperIds
                ZhixuCard(onClick = { onOpenPaper(row.paper) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = row.paper.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = row.categoryName,
                                fontSize = 11.5.sp,
                                color = ZhixuColors.InkMuted
                            )
                        }
                        ZhixuLightButton(
                            onClick = { controller.toggleOffline(row) },
                            enabled = !isDownloading,
                            greenTint = row.isOffline,
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp)
                            } else {
                                Icon(
                                    imageVector = if (row.isOffline) Lucide.Check else Lucide.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(if (row.isOffline) "已离线" else "离线", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
        border = BorderStroke(0.7.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun IosAgentTab(
    coordinator: AgentSessionCoordinator,
    baseUrl: String,
    onOpenPreview: (title: String, url: String) -> Unit
) {
    val state by coordinator.uiState.collectAsState()
    val listState = rememberLazyListState()
    val openPlatformUrl = rememberPlatformUrlOpener()
    var showConversations by remember { mutableStateOf(false) }

    val activeTask = state.latestTask
    val isRunning = activeTask?.state == "running"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = state.thread?.title?.takeIf { it.isNotBlank() } ?: "AI 助手",
                    fontFamily = ZhixuSerif,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isRunning) "实时流式生成中…" else "共享 KMP + A2UI v1–v4",
                    fontSize = 11.sp,
                    color = if (isRunning) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ZhixuLightButton(
                    onClick = { showConversations = !showConversations },
                    chromeHeight = 32.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text(if (showConversations) "收起历史" else "历史 (${state.conversations.size})", fontSize = 11.5.sp)
                }
                ZhixuIconButton(
                    icon = Lucide.MessageSquarePlus,
                    contentDescription = "新对话",
                    onClick = {
                        showConversations = false
                        coordinator.startNewConversation(keepAttachments = false)
                    }
                )
            }
        }
        ZhixuHairline()

        if (showConversations) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(ZhixuColors.PanelBg),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.conversations, key = { it.id }) { conv ->
                    val selected = conv.conversationId == state.activeConversationId || conv.id == state.activeConversationId
                    ZhixuCard(
                        highlightBorder = selected,
                        onClick = {
                            showConversations = false
                            coordinator.openConversation(conv.id)
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = conv.title.ifBlank { "未命名对话" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = conv.state,
                                fontSize = 11.sp,
                                color = ZhixuColors.InkMuted
                            )
                        }
                    }
                }
            }
            ZhixuHairline()
        }

        state.errorMessage?.let { err ->
            Surface(
                color = ZhixuColors.RedWash,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    fontSize = 12.sp,
                    color = ZhixuColors.CinnabarRed,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val thread = state.thread
            if (thread == null && activeTask == null) {
                item {
                    ZhixuCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "知序 AI 助手（iOS 原生运行）",
                                fontFamily = ZhixuSerif,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZhixuColors.InkPrimary
                            )
                            Text(
                                text = "当前与 Android 共用同一套 KMP 流式状态机、Markdown 渲染引擎与 A2UI v1–v4 图表/流程图/对比表/时间轴原生卡片。",
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = ZhixuColors.InkMuted
                            )
                        }
                    }
                }
            } else {
                val turns = thread?.turns.orEmpty()
                val latestId = activeTask?.id
                turns.forEach { turn ->
                    if (turn.id == latestId) return@forEach
                    val turnInstruction = turn.instruction.orEmpty()
                    if (turnInstruction.isNotBlank()) {
                        item(key = "turn_user_${turn.id}") {
                            UserBubble(turnInstruction)
                        }
                    }
                    item(key = "turn_reply_${turn.id}") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val replyText = turn.summary.orEmpty()
                            if (replyText.isNotBlank()) {
                                AgentMarkdownContent(markdown = replyText)
                            }
                            val surfaces = AgentSurfaceAssembler.declarativeSurfaces(turn.a2uiSurfaces)
                            val sources = state.turnWebSourcesCache[turn.id].orEmpty()
                            surfaces.forEach { surface ->
                                ZhixuDeclarativeSurfaceCard(
                                    surface = surface,
                                    onSurfaceAction = null,
                                    webSources = sources,
                                    onOpenUrl = openPlatformUrl
                                )
                            }
                        }
                    }
                }

                if (activeTask != null) {
                    item(key = "latest_user_${activeTask.id}") {
                        UserBubble(activeTask.instruction)
                    }
                    val effectiveState = thread?.turns?.lastOrNull { it.id == activeTask.id }?.effectiveState
                    val blocks = AgentSurfaceAssembler.buildBlocks(
                        task = activeTask,
                        effectiveState = effectiveState,
                        streamingReply = state.streamingReply,
                        draft = thread?.draft,
                        outline = thread?.outline,
                        history = thread?.history ?: AgentHistoryDto(),
                        baseUrl = baseUrl,
                        liveSurfaces = state.liveSurfaces,
                        liveSurfaceStatuses = state.liveSurfaceStatuses
                    )
                    val webSources = AgentOutputParser.webSources(activeTask.output)
                    blocks.forEachIndexed { idx, block ->
                        item(key = "latest_block_${activeTask.id}_$idx") {
                            when (block) {
                                is AgentSurfaceBlock.MarkdownProse -> {
                                    AgentMarkdownContent(markdown = block.markdown)
                                }
                                is AgentSurfaceBlock.SurfaceSkeleton -> {
                                    ZhixuSurfaceSkeletonCard(skeleton = block)
                                }
                                is AgentSurfaceBlock.DeclarativeSurface -> {
                                    ZhixuDeclarativeSurfaceCard(
                                        surface = block,
                                        onSurfaceAction = { action -> coordinator.handleSurfaceAction(action) },
                                        isSubmitting = state.isSending,
                                        sourceTaskId = activeTask.id,
                                        canFollowUpUiContext = state.uiContextAvailable,
                                        onAttachUiContext = { chip -> coordinator.attachUiContext(chip) },
                                        webSources = webSources,
                                        onOpenUrl = openPlatformUrl
                                    )
                                }
                                is AgentSurfaceBlock.RecoveryNotice -> {
                                    ZhixuCard(
                                        backgroundColor = ZhixuColors.RedWash,
                                        borderColor = ZhixuColors.RedWashBorder
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(block.message, fontSize = 12.5.sp, color = ZhixuColors.CinnabarRed)
                                            if (block.canRetry) {
                                                ZhixuPrimaryButton(
                                                    onClick = { coordinator.retryCurrentTask() },
                                                    enabled = !state.isRetrying,
                                                    chromeHeight = 34.dp
                                                ) {
                                                    Text(block.retryLabel)
                                                }
                                            }
                                        }
                                    }
                                }
                                is AgentSurfaceBlock.ExecutionTrace -> {
                                    val activeStep = block.steps.lastOrNull()
                                    if (activeStep != null || activeTask.state == "running") {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = ZhixuColors.PanelBg,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (activeTask.state == "running") {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(12.dp),
                                                        strokeWidth = 1.6.dp,
                                                        color = ZhixuColors.CinnabarRed
                                                    )
                                                }
                                                Text(
                                                    text = activeStep?.label ?: "正在思考与执行…",
                                                    fontSize = 12.sp,
                                                    color = ZhixuColors.InkMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                is AgentSurfaceBlock.WebSourcesStrip -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("参考来源", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkMuted)
                                        block.sources.take(5).forEach { src ->
                                            val targetUrl = src.url.orEmpty()
                                            Text(
                                                text = "• ${src.title.ifBlank { targetUrl }}",
                                                fontSize = 12.sp,
                                                color = ZhixuColors.CinnabarRed,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.clickable(enabled = targetUrl.isNotBlank()) {
                                                    openPlatformUrl(targetUrl)
                                                }
                                            )
                                        }
                                    }
                                }
                                is AgentSurfaceBlock.PresentationDraftSurface -> {
                                    ZhixuCard(
                                        onClick = {
                                            val previewUrl = "$baseUrl/api/editor/decks/${block.draft.draftId}/preview"
                                            val deckTitle = block.draft.title?.takeIf { it.isNotBlank() } ?: "演示文稿预览"
                                            onOpenPreview(deckTitle, previewUrl)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = block.draft.title?.takeIf { it.isNotBlank() } ?: "演示文稿草稿",
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "${block.draft.slideCount} 页 · 点击预览",
                                                    fontSize = 12.sp,
                                                    color = ZhixuColors.InkMuted
                                                )
                                            }
                                            Icon(Lucide.Presentation, contentDescription = null, tint = ZhixuColors.CinnabarRed)
                                        }
                                    }
                                }
                                is AgentSurfaceBlock.ArtifactDeck -> Unit
                            }
                        }
                    }
                }
            }
        }

        ZhixuHairline()
        Surface(color = ZhixuColors.SheetWhite) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.webSearchAvailable) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ZhixuLightButton(
                            onClick = { coordinator.setWebSearchEnabled(!state.webSearchEnabled) },
                            activeTint = state.webSearchEnabled,
                            chromeHeight = 30.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Lucide.Globe, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text(if (state.webSearchEnabled) "联网搜索已开" else "联网搜索", fontSize = 11.5.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.composerText,
                        onValueChange = coordinator::updateComposerText,
                        placeholder = { Text("输入问题，支持图表/流程图/时间轴…", fontSize = 13.5.sp) },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZhixuColors.CinnabarRed,
                            unfocusedBorderColor = ZhixuColors.Hairline,
                            focusedContainerColor = ZhixuColors.PaperBg,
                            unfocusedContainerColor = ZhixuColors.PaperBg
                        )
                    )
                    if (isRunning) {
                        ZhixuLightButton(
                            onClick = { coordinator.cancelCurrentTask() },
                            activeTint = true,
                            chromeHeight = 40.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Lucide.Square, contentDescription = "停止", modifier = Modifier.size(14.dp))
                        }
                    } else {
                        ZhixuPrimaryButton(
                            onClick = { coordinator.sendMessage() },
                            enabled = !state.isSending && state.composerText.isNotBlank(),
                            chromeHeight = 40.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(Lucide.Send, contentDescription = "发送", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ZhixuColors.PanelBg,
            border = BorderStroke(0.6.dp, ZhixuColors.Hairline)
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = ZhixuColors.InkPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun IosAccountTab(
    controller: AccountController,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by controller.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "我的",
            fontFamily = ZhixuSerif,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = ZhixuColors.InkPrimary
        )

        ZhixuCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = state.username.ifBlank { "已登录账号" },
                    style = MaterialTheme.typography.titleMedium
                )
                if (state.role.isNotBlank()) {
                    Text(text = "角色：${state.role}", fontSize = 12.5.sp, color = ZhixuColors.InkMuted)
                }
                Text(text = "服务器：${state.serverOrigin}", fontSize = 12.5.sp, color = ZhixuColors.InkMuted)
            }
        }

        ZhixuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Lucide.Moon, contentDescription = null, tint = ZhixuColors.InkPrimary, modifier = Modifier.size(18.dp))
                    Text("深色纸感主题", style = MaterialTheme.typography.titleSmall)
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = onToggleDarkTheme,
                    colors = SwitchDefaults.colors(checkedTrackColor = ZhixuColors.CinnabarRed)
                )
            }
        }

        ZhixuLightButton(
            onClick = { controller.logout(onLoggedOut) },
            activeTint = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Lucide.LogOut, contentDescription = null, modifier = Modifier.size(15.dp))
            Text("退出登录")
        }
    }
}

@Composable
private fun IosNativePdfReaderOverlay(
    gateway: ZhixuIosGateway,
    paper: PaperDto,
    onBack: () -> Unit
) {
    var localPath by remember(paper.id) { mutableStateOf<String?>(null) }
    var errorMsg by remember(paper.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(paper.id) {
        localPath = null
        errorMsg = null
        runCatching {
            gateway.ensurePaperReadablePath(paper.id, paper.fileUrl)
        }.onSuccess {
            localPath = it
        }.onFailure {
            errorMsg = gateway.formatError(it)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZhixuIconButton(icon = Lucide.ArrowLeft, contentDescription = "返回", onClick = onBack)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = paper.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Apple 原生 PDFKit 阅读器",
                    fontSize = 11.sp,
                    color = ZhixuColors.InkMuted
                )
            }
        }
        ZhixuHairline()
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                errorMsg != null -> {
                    Text(errorMsg!!, color = ZhixuColors.CinnabarRed, modifier = Modifier.padding(16.dp))
                }
                localPath == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        Text("正在加载 PDF…", fontSize = 12.5.sp, color = ZhixuColors.InkMuted)
                    }
                }
                else -> {
                    val path = localPath!!
                    UIKitView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            PDFView().apply {
                                autoScales = true
                                displayMode = kPDFDisplaySinglePageContinuous
                                document = PDFDocument(uRL = NSURL.fileURLWithPath(path))
                            }
                        },
                        update = { view ->
                            if (view.document == null) {
                                view.document = PDFDocument(uRL = NSURL.fileURLWithPath(path))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IosSpeakerOverlay(
    gateway: ZhixuIosGateway,
    sid: String,
    fallbackTitle: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val controller = remember(sid) { SpeakerController(sid, gateway, scope) }
    val state by controller.state.collectAsState()
    val fontSp by controller.builtinFontSp.collectAsState()

    DisposableEffect(controller) {
        controller.startPolling()
        onDispose { controller.clear() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZhixuIconButton(icon = Lucide.ArrowLeft, contentDescription = "返回", onClick = onBack)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.notes?.title?.ifBlank { fallbackTitle } ?: fallbackTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "第 ${state.localSlideIndex + 1} / ${state.totalSlides} 页",
                    fontSize = 11.5.sp,
                    color = ZhixuColors.InkMuted
                )
            }
            ZhixuStatusPill(
                label = if (state.ended) "已结束" else if (state.live) "同步中" else "已暂停",
                containerColor = if (state.live) ZhixuColors.LiveGreenWash else ZhixuColors.PausedAmberWash,
                contentColor = if (state.live) ZhixuColors.LiveGreen else ZhixuColors.PausedAmber
            )
        }
        ZhixuHairline()

        val selected = state.selectedSource
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                selected?.isPdf == true && !state.localPdfPath.isNullOrBlank() -> {
                    val path = state.localPdfPath!!
                    UIKitView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            PDFView().apply {
                                autoScales = true
                                displayMode = kPDFDisplaySinglePageContinuous
                                document = PDFDocument(uRL = NSURL.fileURLWithPath(path))
                            }
                        }
                    )
                }
                selected?.isHtmlDocument == true && !state.localHtmlPath.isNullOrBlank() -> {
                    val path = state.localHtmlPath!!
                    UIKitView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            WKWebView().apply {
                                val fileUrl = NSURL.fileURLWithPath(path)
                                loadFileURL(fileUrl, allowingReadAccessToURL = fileUrl.URLByDeletingLastPathComponent ?: fileUrl)
                            }
                        }
                    )
                }
                else -> {
                    val slide = state.currentSlide
                    val notesText = slide?.notes?.trim().orEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!slide?.title.isNullOrBlank()) {
                            Text(
                                text = slide!!.title,
                                fontFamily = ZhixuSerif,
                                fontSize = (fontSp + 2f).sp,
                                fontWeight = FontWeight.Bold,
                                color = ZhixuColors.InkPrimary
                            )
                        }
                        if (notesText.isEmpty()) {
                            Text("本页暂无讲稿备注。", fontSize = 14.sp, color = ZhixuColors.InkMuted)
                        } else {
                            Text(
                                text = notesText,
                                fontSize = fontSp.sp,
                                lineHeight = (fontSp * 1.6f).sp,
                                color = ZhixuColors.InkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IosNativeWebPreviewOverlay(
    title: String,
    url: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZhixuIconButton(icon = Lucide.ArrowLeft, contentDescription = "返回", onClick = onBack)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        ZhixuHairline()
        UIKitView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = {
                WKWebView().apply {
                    NSURL.URLWithString(url)?.let { nsUrl ->
                        loadRequest(NSURLRequest(uRL = nsUrl))
                    }
                }
            }
        )
    }
}
