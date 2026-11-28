package site.sangyong.zhixu.ui.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import site.sangyong.zhixu.BuildConfig
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuBrandMark
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    hasPendingImport: Boolean,
    onLoginSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    val presets = buildList {
        add("线上知序" to "https://zhixu.sangyong.site")
        if (BuildConfig.DEBUG) {
            add("模拟器本机" to "http://10.0.2.2:8000")
            add("本地回环" to "http://127.0.0.1:8000")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ZhixuBrandMark(width = 40.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("知序", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "研究阅读与随身讲稿 · 登录现有账号",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (hasPendingImport) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZhixuColors.RedWash,
                border = BorderStroke(1.dp, ZhixuColors.RedWashBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "已接收外部 PDF 分享，请先登录你的知序账号后即可导入并阅读。",
                    color = ZhixuColors.CinnabarRed,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        ZhixuCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("服务器地址", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = state.serverUrl,
                    onValueChange = viewModel::updateServerUrl,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://zhixu.sangyong.site") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { (label, url) ->
                        val selected = state.serverUrl.trimEnd('/') == url
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                            border = BorderStroke(1.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.updateServerUrl(url) }
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Text("账号", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = state.username,
                    onValueChange = viewModel::updateUsername,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("输入知序用户名") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                Text("密码", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::updatePassword,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("输入登录密码") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { viewModel.submitLogin(onLoginSuccess) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                if (state.error != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ZhixuColors.RedWash,
                        border = BorderStroke(1.dp, ZhixuColors.NoticeBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(16.dp))
                            Text(state.error!!, color = ZhixuColors.CinnabarRed, fontSize = 13.sp)
                        }
                    }
                }

                ZhixuPrimaryButton(
                    onClick = { viewModel.submitLogin(onLoginSuccess) },
                    enabled = !state.isLoading,
                    fillWidth = true
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Text("正在登录…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("登录知序", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Text(
            text = "与电脑网页端共用同一账号、阅读进度、个人批注与同步讲稿会话。",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(16.dp))
    }
}
