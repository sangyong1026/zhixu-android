package site.sangyong.zhixu.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import site.sangyong.zhixu.core.theme.ZhixuColors

val ZhixuTopScrimFeatherHeight: Dp = 14.dp

/**
 * Floating top header overlay with a soft paper-tinted vertical gradient scrim
 * (95% -> 88% -> 68% -> 0%) that covers the status bar + header controls and feathers
 * smoothly into transparent space so scrolling cards glide underneath with zero hard seam
 * and zero RenderEffect blur overhead.
 */
@Composable
fun ZhixuTopScrimHeader(
    onMeasuredHeightPx: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val paperBg = ZhixuColors.PaperBg
    val scrimBrush = remember(paperBg) {
        Brush.verticalGradient(
            0.0f to paperBg.copy(alpha = 0.95f),
            0.58f to paperBg.copy(alpha = 0.88f),
            0.82f to paperBg.copy(alpha = 0.68f),
            1.0f to paperBg.copy(alpha = 0.0f)
        )
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeightPx(it.height) }
            .background(scrimBrush)
            .statusBarsPadding()
    ) {
        content()
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(ZhixuTopScrimFeatherHeight)
        )
    }
}
