package site.sangyong.zhixu.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton

@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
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
            Text("账号", style = MaterialTheme.typography.titleLarge)
        }

        ZhixuHairline()

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("当前登录账号", style = MaterialTheme.typography.labelMedium, color = ZhixuColors.InkMuted)
                    Text(
                        text = state.username.ifBlank { "未知用户" },
                        style = MaterialTheme.typography.titleLarge
                    )
                    ZhixuHairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("账号角色", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = state.role.ifBlank { "reader" },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZhixuColors.InkPrimary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("当前服务器", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = state.serverOrigin.ifBlank { "https://zhixu.sangyong.site" },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = ZhixuColors.InkPrimary
                        )
                    }
                    ZhixuHairline()
                    Text(
                        text = "离线论文、讲稿缓存与个人批注均按账号独立隔离保存；如需清理本地缓存文件，可前往「应用设置 → 存储与缓存管理」。",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ZhixuLightButton(
                    onClick = { confirmLogout = true },
                    activeTint = true,
                    chromeHeight = 38.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Lucide.LogOut, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("退出登录", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("退出当前账号？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "退出登录将清除当前登录会话与凭证，已缓存在本机的离线文件仍按账号目录隔离保留。",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        viewModel.logout(onLoggedOut)
                    }
                ) {
                    Text("确认退出", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }
}
