package site.sangyong.zhixu.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.sangyong.zhixu.core.theme.ZhixuColors

/**
 * Official Zhixu brand mark rendered natively from handoff/参考/static/reader-logo.svg.
 */
@Composable
fun ZhixuBrandMark(
    modifier: Modifier = Modifier,
    width: Dp = 32.dp
) {
    val height = width * (704f / 1092f)
    val paths = remember {
        val parser = PathParser()
        val p1 = parser.parsePathString(
            "M207 282H665Q678 282 688 294L811 419Q837 445 810 470L716 561L659 506Q648 494 632 494H206C146 494 98 450 98 393S146 282 207 282ZM671 302V419Q671 427 679 427H795Z"
        ).toPath().apply { fillType = PathFillType.EvenOdd }
        val p2 = parser.parsePathString(
            "M410 516H550Q562 516 572 526L616 570L374 773H730Q743 773 754 784L854 889C885 921 855 966 811 966H177C144 966 121 944 121 911V783Q121 757 142 739ZM738 793V902Q738 910 746 910H851Z"
        ).toPath().apply { fillType = PathFillType.EvenOdd }
        val r1 = parser.parsePathString(
            "M827 527L966 399Q976 390 990 390H1143C1168 390 1179 417 1159 435L940 632Z"
        ).toPath()
        val r2 = parser.parsePathString(
            "M706 604L794 523L1137 840C1155 856 1148 884 1127 884H997Q985 884 975 874Z"
        ).toPath()
        val r3 = parser.parsePathString(
            "M537 752L691 617L783 710L744 745Q737 752 727 752Z"
        ).toPath()
        listOf(p1, p2, r1, r2, r3)
    }

    val isDark = ZhixuColors.IsDark
    val brandInk = ZhixuColors.BrandInk
    val brandCinnabar = ZhixuColors.BrandCinnabar
    val darkCinnabarBrush = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFDA3C49), Color(0xFFD93845)),
            start = Offset(540f, 390f),
            end = Offset(1170f, 885f)
        )
    }

    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .semantics { contentDescription = "知序标志" }
    ) {
        val sx = size.width / 1092f
        val sy = size.height / 704f
        withTransform({
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero)
            translate(left = -88f, top = -272f)
        }) {
            drawPath(paths[0], color = brandInk)
            drawPath(paths[1], color = brandInk)
            if (isDark) {
                drawPath(paths[2], brush = darkCinnabarBrush)
                drawPath(paths[3], brush = darkCinnabarBrush)
                drawPath(paths[4], brush = darkCinnabarBrush)
            } else {
                drawPath(paths[2], color = brandCinnabar)
                drawPath(paths[3], color = brandCinnabar)
                drawPath(paths[4], color = brandCinnabar)
            }
        }
    }
}

@Composable
fun ZhixuHairline(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 0.6.dp, color = ZhixuColors.Hairline)
}

/**
 * Lightweight visual button (36dp chrome) centered inside a >=48dp touch hit area.
 */
@Composable
fun ZhixuLightButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    softBackground: Boolean = false,
    activeTint: Boolean = false,
    greenTint: Boolean = false,
    chromeHeight: Dp = 36.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val bg = when {
        !enabled -> ZhixuColors.PanelBg
        greenTint -> ZhixuColors.LiveGreenWash
        activeTint -> ZhixuColors.RedWash
        softBackground -> ZhixuColors.PanelBg
        else -> ZhixuColors.SheetWhite
    }
    val border = when {
        !enabled -> ZhixuColors.Hairline
        greenTint -> ZhixuColors.LiveGreenBorder
        activeTint -> ZhixuColors.RedWashBorder
        softBackground -> Color.Transparent
        else -> ZhixuColors.Hairline
    }
    val fg = when {
        !enabled -> ZhixuColors.InkSubtle
        greenTint -> ZhixuColors.LiveGreen
        activeTint -> ZhixuColors.CinnabarRed
        else -> ZhixuColors.InkPrimary
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bg,
            contentColor = fg,
            border = if (border == Color.Transparent) null else BorderStroke(0.7.dp, border),
            modifier = Modifier.height(chromeHeight)
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                ProvideTextStyle(
                    value = MaterialTheme.typography.labelLarge.copy(
                        color = fg,
                        fontSize = 12.5.sp
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(contentPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * Sole solid cinnabar primary CTA on a screen, centered inside >=48dp touch box.
 */
@Composable
fun ZhixuPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    chromeHeight: Dp = if (fillWidth) 42.dp else 36.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    val bg = if (enabled) ZhixuColors.CinnabarRed else ZhixuColors.PanelBg
    val fg = if (enabled) Color.White else ZhixuColors.InkSubtle
    val border = if (enabled) null else BorderStroke(0.6.dp, ZhixuColors.Hairline)
    val shape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "btnScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = bg,
            contentColor = fg,
            border = border,
            shadowElevation = 0.dp,
            modifier = Modifier
                .then(
                    if (enabled) {
                        Modifier.shadow(
                            elevation = 3.dp,
                            shape = shape,
                            ambientColor = ZhixuColors.CinnabarRed.copy(alpha = 0.22f),
                            spotColor = ZhixuColors.CinnabarRed.copy(alpha = 0.28f)
                        )
                    } else {
                        Modifier
                    }
                )
                .height(chromeHeight)
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                ProvideTextStyle(
                    value = MaterialTheme.typography.labelLarge.copy(
                        color = fg,
                        fontSize = 12.5.sp
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(contentPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * Linear icon button with 38dp visual hit indicator inside >=48dp touch area.
 */
@Composable
fun ZhixuIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = ZhixuColors.InkPrimary,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, radius = 22.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else ZhixuColors.InkSubtle,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun ZhixuFormatBadge(
    label: String,
    isRedAccent: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(ZhixuColors.SheetWhite, RoundedCornerShape(5.dp))
            .border(
                1.dp,
                if (isRedAccent) ZhixuColors.RedWashBorder else ZhixuColors.Hairline,
                RoundedCornerShape(5.dp)
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isRedAccent) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZhixuCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    borderColor: Color? = null,
    backgroundColor: Color = ZhixuColors.SheetWhite,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val resolvedBorderColor = borderColor
        ?: if (highlightBorder) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
    val hasAccentBorder = highlightBorder || borderColor != null
    val border = BorderStroke(
        width = if (hasAccentBorder) 0.8.dp else 0.6.dp,
        color = resolvedBorderColor
    )
    val shadowModifier = modifier
        .fillMaxWidth()
        .shadow(
            elevation = if (hasAccentBorder) 3.dp else 2.dp,
            shape = shape,
            ambientColor = ZhixuColors.ShadowAmbient,
            spotColor = ZhixuColors.ShadowSpot
        )
    if (onLongClick != null) {
        val haptic = LocalHapticFeedback.current
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed && enabled) 0.985f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "cardScale"
        )
        Surface(
            modifier = shadowModifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            shape = shape,
            color = backgroundColor,
            border = border,
            shadowElevation = 0.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .combinedClickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        onClick = { onClick?.invoke() },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        }
                    )
                    .padding(16.dp),
                content = content
            )
        }
    } else if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed && enabled) 0.985f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "cardScale"
        )
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            modifier = shadowModifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            shape = shape,
            color = backgroundColor,
            border = border,
            shadowElevation = 0.dp
        ) {
            Box(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = shadowModifier,
            shape = shape,
            color = backgroundColor,
            border = border,
            shadowElevation = 0.dp
        ) {
            Box(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun ZhixuSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = ZhixuColors.InkMuted
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun ZhixuStatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    dotColor: Color? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun rememberSkeletonPulseAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "zhixuSkeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    return alpha
}

@Composable
fun ZhixuSkeletonBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    alpha: Float = rememberSkeletonPulseAlpha()
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(ZhixuColors.PanelBg.copy(alpha = alpha))
    )
}

@Composable
fun ZhixuHomeSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonPulseAlpha()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ZhixuCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZhixuSkeletonBlock(
                    modifier = Modifier
                        .width(62.dp)
                        .aspectRatio(96f / 136f),
                    cornerRadius = 10.dp,
                    alpha = alpha
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ZhixuSkeletonBlock(modifier = Modifier.width(68.dp).height(14.dp), cornerRadius = 6.dp, alpha = alpha)
                    ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.95f).height(16.dp), alpha = alpha)
                    ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.7f).height(16.dp), alpha = alpha)
                    ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth().height(6.dp), cornerRadius = 3.dp, alpha = alpha)
                }
            }
        }
        ZhixuCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(3) { idx ->
                    if (idx > 0) ZhixuHairline()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.88f).height(15.dp), alpha = alpha)
                        ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp), alpha = alpha)
                    }
                }
            }
        }
    }
}

@Composable
fun ZhixuLibrarySkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonPulseAlpha()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(5) {
            ZhixuCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZhixuSkeletonBlock(
                        modifier = Modifier
                            .width(54.dp)
                            .aspectRatio(96f / 136f),
                        cornerRadius = 10.dp,
                        alpha = alpha
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.92f).height(15.dp), alpha = alpha)
                        ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.62f).height(15.dp), alpha = alpha)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ZhixuSkeletonBlock(modifier = Modifier.width(52.dp).height(12.dp), cornerRadius = 6.dp, alpha = alpha)
                            ZhixuSkeletonBlock(modifier = Modifier.width(68.dp).height(12.dp), cornerRadius = 6.dp, alpha = alpha)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ZhixuPresentationsSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonPulseAlpha()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        repeat(3) {
            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ZhixuSkeletonBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f),
                        cornerRadius = 14.dp,
                        alpha = alpha
                    )
                    ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.76f).height(16.dp), alpha = alpha)
                    ZhixuSkeletonBlock(modifier = Modifier.fillMaxWidth(0.42f).height(12.dp), alpha = alpha)
                }
            }
        }
    }
}

@Composable
fun ZhixuLivePulseDot(
    color: Color,
    size: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "livePulse")
    val alpha by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "livePulseAlpha"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun ZhixuReadingProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    trackColor: Color = ZhixuColors.PanelBg,
    fillColor: Color = ZhixuColors.CinnabarRed
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "readingProgress"
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height))
            .background(trackColor)
    ) {
        if (animatedProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(height))
                    .background(fillColor)
            )
        }
    }
}
