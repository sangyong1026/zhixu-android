package site.sangyong.zhixu.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Highlighter
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelTop
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.User
import site.sangyong.zhixu.BuildConfig
import site.sangyong.zhixu.core.push.ZhixuNotificationHelper
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.data.prefs.DeckPreviewMode
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.core.update.InstallLaunchResult
import site.sangyong.zhixu.core.update.launchApkInstall
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import site.sangyong.zhixu.data.prefs.PdfRenderQuality
import site.sangyong.zhixu.ui.paper.colorLabel
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val meta by viewModel.meta.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val pushStatus by viewModel.pushStatus.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var installHint by remember { mutableStateOf<String?>(null) }
    var notificationsPermitted by remember { mutableStateOf(ZhixuNotificationHelper.hasNotificationPermission(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshMeta()
                notificationsPermitted = ZhixuNotificationHelper.hasNotificationPermission(context)
                viewModel.refreshPushSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                .height(52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZhixuIconButton(
                icon = Lucide.ChevronLeft,
                contentDescription = "返回",
                onClick = onBack
            )
            Text("应用设置", style = MaterialTheme.typography.titleLarge)
        }

        ZhixuHairline()

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 外观与主题
            SectionLabel("外观与主题")
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Lucide.Sun, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                        Text("界面主题模式", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                border = BorderStroke(0.8.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setThemeMode(mode) }
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "切换即时生效，深色模式采用低眩光暖墨色板。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // 1. PDF 阅读设置
            SectionLabel("PDF 阅读")
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("PDF 翻页方式", style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PagingModeCard(
                                mode = PdfPagingMode.HORIZONTAL,
                                icon = Lucide.ArrowLeftRight,
                                selected = settings.pdfPagingMode == PdfPagingMode.HORIZONTAL,
                                onClick = { viewModel.setPdfPagingMode(PdfPagingMode.HORIZONTAL) },
                                modifier = Modifier.weight(1f)
                            )
                            PagingModeCard(
                                mode = PdfPagingMode.VERTICAL_CONTINUOUS,
                                icon = Lucide.ArrowUpDown,
                                selected = settings.pdfPagingMode == PdfPagingMode.VERTICAL_CONTINUOUS,
                                onClick = { viewModel.setPdfPagingMode(PdfPagingMode.VERTICAL_CONTINUOUS) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = settings.pdfPagingMode.description + "，设置立即应用于论文阅读与演示预览。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    ZhixuHairline()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.Sparkles, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                            Text("PDF 渲染清晰度", style = MaterialTheme.typography.titleSmall)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PdfRenderQuality.entries.forEach { q ->
                                val selected = settings.pdfRenderQuality == q
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                    border = BorderStroke(0.8.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.setPdfRenderQuality(q) }
                                ) {
                                    Text(
                                        text = q.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }

                    ZhixuHairline()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.Eye, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                            Text("PDF 护眼滤镜", style = MaterialTheme.typography.titleSmall)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PdfColorFilterMode.entries.forEach { mode ->
                                val selected = settings.pdfColorFilterMode == mode
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                    border = BorderStroke(0.8.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.setPdfColorFilterMode(mode) }
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = settings.pdfColorFilterMode.description,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    ZhixuHairline()

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.Highlighter, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                            Text("默认划词高亮颜色", style = MaterialTheme.typography.titleSmall)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "yellow" to Color(0xFFF6DC73),
                                "blue" to Color(0xFFA8CCF5),
                                "rose" to Color(0xFFF2B4BC)
                            ).forEach { (id, hex) ->
                                val selected = settings.defaultHighlightColor == id
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                    border = BorderStroke(0.8.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { viewModel.setDefaultHighlightColor(id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(hex))
                                        Text(
                                            text = colorLabel(id),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. 演讲讲稿与屏幕
            SectionLabel("演讲讲稿与屏幕")
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.Presentation, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                            Text("演示文稿默认预览方式", style = MaterialTheme.typography.titleSmall)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DeckPreviewMode.entries.forEach { m ->
                                val selected = settings.deckPreviewMode == m
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                    border = BorderStroke(0.8.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.setDeckPreviewMode(m) }
                                ) {
                                    Text(
                                        text = m.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = settings.deckPreviewMode.description,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    ZhixuHairline()

                    SettingsSwitchRow(
                        icon = Lucide.Sun,
                        title = "阅读与讲稿时保持屏幕常亮",
                        subtitle = "站在台上或连续读论文时不自动息屏，关闭即恢复系统息屏策略",
                        checked = settings.keepScreenOn,
                        onCheckedChange = viewModel::setKeepScreenOn
                    )

                    ZhixuHairline()

                    SettingsSwitchRow(
                        icon = Lucide.PanelTop,
                        title = "讲稿上滑自动收起辅助栏",
                        subtitle = "讲稿页向上滚动时自动收起顶部状态与来源栏，扩大正文区域",
                        checked = settings.speakerAutoCollapse,
                        onCheckedChange = viewModel::setSpeakerAutoCollapse
                    )

                    ZhixuHairline()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("内置讲稿默认字号", style = MaterialTheme.typography.titleSmall)
                            Text("同步讲稿切换至内置讲稿时应用", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ZhixuLightButton(
                                onClick = { viewModel.adjustBuiltinFont(-1f) },
                                enabled = settings.builtinFontSp > 15f,
                                chromeHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Text("A-", fontSize = 12.sp)
                            }
                            Text(
                                text = "${settings.builtinFontSp.roundToInt()} sp",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZhixuColors.InkPrimary
                            )
                            ZhixuLightButton(
                                onClick = { viewModel.adjustBuiltinFont(+1f) },
                                enabled = settings.builtinFontSp < 26f,
                                chromeHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Text("A+", fontSize = 12.sp)
                            }
                        }
                    }

                    ZhixuHairline()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("「未关联页码」提示状态", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (meta.dismissedUnmappedCount > 0) {
                                    "当前已有 ${meta.dismissedUnmappedCount} 份讲稿关闭了该提示"
                                } else {
                                    "当前未关闭任何讲稿提示"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        ZhixuLightButton(
                            onClick = viewModel::resetDismissedUnmappedNotices,
                            enabled = meta.dismissedUnmappedCount > 0,
                            chromeHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Lucide.RotateCcw, contentDescription = null, modifier = Modifier.size(13.dp))
                            Text("恢复显示", fontSize = 12.sp)
                        }
                    }
                }
            }

            // 3. 通知与推送
            SectionLabel("通知与推送")
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!notificationsPermitted) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ZhixuColors.PausedAmberWash,
                            border = BorderStroke(0.8.dp, ZhixuColors.PausedAmberBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "系统通知权限未开启，后台将无法弹出提醒",
                                    fontSize = 12.sp,
                                    color = ZhixuColors.PausedAmber,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                ZhixuLightButton(
                                    onClick = { ZhixuNotificationHelper.openAppNotificationSettings(context) },
                                    chromeHeight = 30.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text("去开启", fontSize = 11.5.sp)
                                }
                            }
                        }
                    }

                    SettingsSwitchRow(
                        icon = Lucide.Sparkles,
                        title = "AI 助手任务完成提醒",
                        subtitle = "切出应用后回答或稿件生成完毕时弹出通知，点击直达对应对话",
                        checked = settings.notifyAgentResult,
                        onCheckedChange = viewModel::setNotifyAgentResult
                    )

                    ZhixuHairline()

                    SettingsSwitchRow(
                        icon = Lucide.Bell,
                        title = "电脑开始放映讲稿提醒",
                        subtitle = "电脑端开始演示且存在可用讲稿时推送提醒，点击直达随身讲稿页",
                        checked = settings.notifySpeakerLive,
                        onCheckedChange = viewModel::setNotifySpeakerLive
                    )

                    ZhixuHairline()

                    val pushCaption = when {
                        pushStatus.synced -> "FCM 推送通道已连接 · 服务端支持离线/锁屏推送"
                        pushStatus.hasToken && pushStatus.serverSupported == false ->
                            "FCM 设备令牌已就绪 · 等待服务端开启推送下发，AI 任务在应用内后台运行完毕时仍可本地通知"
                        !pushStatus.lastError.isNullOrBlank() ->
                            "推送登记失败：${pushStatus.lastError}（可在下方重新触发或检查网络）"
                        pushStatus.hasToken ->
                            "FCM 设备令牌已获取 · 正在同步推送注册"
                        else ->
                            "正在初始化推送通道（若未安装 Google 服务则仅支持应用存活期间提醒）"
                    }
                    Text(
                        text = pushCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZhixuColors.InkMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ZhixuLightButton(
                            onClick = viewModel::sendTestNotification,
                            chromeHeight = 34.dp,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("发送测试通知", fontSize = 12.sp)
                        }
                        ZhixuLightButton(
                            onClick = { ZhixuNotificationHelper.openAppNotificationSettings(context) },
                            chromeHeight = 34.dp,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("系统通知设置", fontSize = 12.sp)
                        }
                    }

                    Text(
                        text = "提示：如通知不弹横幅，请在「系统通知设置」中开启悬浮通知与锁屏通知",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZhixuColors.InkSubtle
                    )
                }
            }

            // 4. 导入与存储
            SectionLabel("导入与存储")
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsSwitchRow(
                        icon = Lucide.Download,
                        title = "分享导入 PDF 默认缓存离线",
                        subtitle = "从微信或文件分享导入后自动勾选中「立即缓存离线」",
                        checked = settings.defaultCacheOfflineOnImport,
                        onCheckedChange = viewModel::setDefaultCacheOfflineOnImport
                    )

                    ZhixuHairline()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenStorage)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Lucide.ListChecks, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(16.dp))
                            Column {
                                Text("存储与缓存管理", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "本机已占用 ${OfflineCacheManager.formatBytes(meta.stats.totalBytes)} · 支持按分类或单文件清理",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Icon(Lucide.ChevronRight, contentDescription = "进入", tint = ZhixuColors.InkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (meta.feedbackMessage != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ZhixuColors.LiveGreenWash,
                    border = BorderStroke(1.dp, ZhixuColors.LiveGreenBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = meta.feedbackMessage!!,
                        fontSize = 12.5.sp,
                        color = ZhixuColors.LiveGreen,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 4. 账号与关于
            SectionLabel("账号与关于")
            ZhixuCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenAccount)
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Lucide.User, contentDescription = null, tint = ZhixuColors.InkPrimary, modifier = Modifier.size(16.dp))
                        Column {
                            Text("账号", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${meta.username.ifBlank { "当前账号" }} · ${meta.serverOrigin.ifBlank { "https://zhixu.sangyong.site" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Icon(Lucide.ChevronRight, contentDescription = "进入", tint = ZhixuColors.InkMuted, modifier = Modifier.size(18.dp))
                }
            }

            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.Info, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                            Text(
                                text = "知序 Android v${BuildConfig.VERSION_NAME} (构建号 ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        ZhixuLightButton(
                            onClick = {
                                installHint = null
                                viewModel.checkForUpdate()
                            },
                            enabled = updateState !is AppUpdateState.Checking && updateState !is AppUpdateState.Downloading,
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("检查更新", fontSize = 12.sp)
                        }
                    }

                    val originText = meta.serverOrigin.ifBlank { "https://zhixu.sangyong.site" }
                    Text("当前服务器：$originText", style = MaterialTheme.typography.bodySmall)
                    Text("网页安装入口：$originText/app", style = MaterialTheme.typography.bodySmall)
                    Text("渲染引擎：原生 PdfRenderer + PDFBox（演示实时预览支持轻量内嵌视图）", style = MaterialTheme.typography.bodySmall)

                    when (val u = updateState) {
                        AppUpdateState.Idle -> Unit
                        AppUpdateState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ZhixuColors.CinnabarRed)
                                Text("正在检查线上最新版本…", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                            }
                        }
                        AppUpdateState.UpToDate -> {
                            Text(
                                text = "当前已是最新版本",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.LiveGreen,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        is AppUpdateState.UpdateAvailable -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(0.8.dp, ZhixuColors.RedWashBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "发现新版本 v${u.release.versionName} (构建号 ${u.release.versionCode}) · ${OfflineCacheManager.formatBytes(u.release.sizeBytes)}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZhixuColors.CinnabarRed
                                    )
                                    if (u.release.notes.isNotBlank()) {
                                        Text(u.release.notes, fontSize = 12.sp, color = ZhixuColors.InkPrimary)
                                    }
                                    ZhixuPrimaryButton(
                                        onClick = {
                                            installHint = null
                                            viewModel.downloadUpdate(u.release) { apkFile ->
                                                val res = launchApkInstall(context, apkFile)
                                                if (res == InstallLaunchResult.PermissionRequired) {
                                                    installHint = "请在系统设置允许「安装未知应用」，返回后点击「立即安装」。"
                                                }
                                            }
                                        },
                                        fillWidth = true,
                                        chromeHeight = 38.dp
                                    ) {
                                        Icon(Lucide.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Text("下载并安装", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        is AppUpdateState.Downloading -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                val total = u.totalBytes
                                val pctText = if (total > 0L) {
                                    "${((u.downloadedBytes * 100L) / total).coerceIn(0L, 100L)}% (${OfflineCacheManager.formatBytes(u.downloadedBytes)} / ${OfflineCacheManager.formatBytes(total)})"
                                } else {
                                    OfflineCacheManager.formatBytes(u.downloadedBytes)
                                }
                                Text("正在下载 v${u.release.versionName}：$pctText", fontSize = 12.sp, color = ZhixuColors.InkPrimary)
                                if (total > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (u.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = ZhixuColors.CinnabarRed,
                                        trackColor = ZhixuColors.PanelBg
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = ZhixuColors.CinnabarRed,
                                        trackColor = ZhixuColors.PanelBg
                                    )
                                }
                            }
                        }
                        is AppUpdateState.ReadyToInstall -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZhixuColors.LiveGreenWash,
                                border = BorderStroke(0.8.dp, ZhixuColors.LiveGreenBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "新版本 v${u.release.versionName} 已下载并校验通过",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZhixuColors.LiveGreen
                                    )
                                    ZhixuPrimaryButton(
                                        onClick = {
                                            val res = launchApkInstall(context, File(u.apkPath))
                                            installHint = if (res == InstallLaunchResult.PermissionRequired) {
                                                "请在系统设置允许「安装未知应用」，返回后再次点击「立即安装」。"
                                            } else null
                                        },
                                        fillWidth = true,
                                        chromeHeight = 38.dp
                                    ) {
                                        Text("立即安装", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        is AppUpdateState.Error -> {
                            Text(text = u.message, fontSize = 12.sp, color = ZhixuColors.CinnabarRed)
                        }
                    }

                    if (installHint != null) {
                        Text(text = installHint!!, fontSize = 12.sp, color = ZhixuColors.PausedAmber)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = ZhixuColors.InkMuted,
        modifier = Modifier.padding(horizontal = 2.dp)
    )
}

@Composable
private fun PagingModeCard(
    mode: PdfPagingMode,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
        border = BorderStroke(
            width = if (selected) 1.2.dp else 0.8.dp,
            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.Hairline
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = mode.label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ZhixuColors.InkMuted,
                modifier = Modifier.padding(top = 2.dp).size(16.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ZhixuColors.CinnabarRed
            )
        )
    }
}
