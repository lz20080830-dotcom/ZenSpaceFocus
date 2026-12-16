package com.zenspace.focus.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SpeedSliderStyle(
    val id: String,
    val displayName: String,
    val subtitle: String,
) {
    WAVY(
        id = "wavy",
        displayName = "波浪追光（默认）",
        subtitle = "倍速细波浪 + 追光圆点 + 惯性跟随胶囊",
    ),
    OPTICAL(
        id = "optical",
        displayName = "光学胶囊",
        subtitle = "圆角渐变粗轨道 + 指尖追光光斑 + 弹性拉伸",
    ),
    RULER(
        id = "ruler",
        displayName = "精密刻度尺",
        subtitle = "中央指针 + 横向惯性刻度尺 + 触感反馈",
    ),
    ;

    companion object {
        fun fromIdOrDefault(id: String?): SpeedSliderStyle {
            return entries.firstOrNull { it.id == id } ?: WAVY
        }
    }
}

@Composable
fun AdaptiveSpeedSlider(
    speed: Float,
    style: SpeedSliderStyle,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = style,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = modifier.fillMaxWidth(),
        label = "speed_slider_style",
    ) { activeStyle ->
        when (activeStyle) {
            SpeedSliderStyle.WAVY -> WavySpeedSlider(
                speed = speed,
                onSpeedChange = onSpeedChange,
            )
            SpeedSliderStyle.OPTICAL -> OpticalSpeedSlider(
                speed = speed,
                onSpeedChange = onSpeedChange,
            )
            SpeedSliderStyle.RULER -> RulerSpeedSlider(
                speed = speed,
                onSpeedChange = onSpeedChange,
            )
        }
    }
}

/**
 * 方案 A · 跟手追光 + 倍速细波浪轨道
 */
@Composable
private fun WavySpeedSlider(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val clamped = speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
    val fraction = ((clamped - UserPrefs.MIN_SPEED) / (UserPrefs.MAX_SPEED - UserPrefs.MIN_SPEED)).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onSpeedChange)
    val latestSpeed by rememberUpdatedState(clamped)

    var isDragging by remember { mutableStateOf(false) }
    var dragVelocityPx by remember { mutableFloatStateOf(0f) }
    var crossedDefault by remember { mutableStateOf(abs(clamped - 1.0f) < 0.015f) }

    // 连续波浪相位：流速实时随倍速（0.5x–1.5x）及拖动瞬时速度变化
    var wavePhase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speedFactor = latestSpeed * latestSpeed // 0.25 .. 2.25
                    val dragBoost = (abs(dragVelocityPx) / 900f).coerceIn(0f, 1.8f)
                    wavePhase = (wavePhase + dt * (2.6f * speedFactor + dragBoost * 3.5f)) % (2f * PI.toFloat())
                }
                lastNs = nowNs
            }
        }
    }

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.18f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "wavy_thumb_scale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.34f else 0.16f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "wavy_halo_alpha",
    )
    val badgeTilt by animateFloatAsState(
        targetValue = if (isDragging) (dragVelocityPx / 120f).coerceIn(-10f, 10f) else 0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "wavy_badge_tilt",
    )
    val badgeLiftDp by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "wavy_badge_lift",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val padPx = with(density) { 18.dp.toPx() }
            val usablePx = (widthPx - padPx * 2f).coerceAtLeast(1f)
            val thumbX = padPx + usablePx * fraction

            fun updateFromX(xPx: Float) {
                val f = ((xPx - padPx) / usablePx).coerceIn(0f, 1f)
                val next = UserPrefs.MIN_SPEED + f * (UserPrefs.MAX_SPEED - UserPrefs.MIN_SPEED)
                val nearOne = abs(next - 1.0f) < 0.015f
                if (nearOne && !crossedDefault) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                crossedDefault = nearOne
                latestOnChange(next)
            }

            // 跟随指尖的浮动倍速小胶囊（拖动时随滑动速度微微倾斜、上浮）
            val badgeWidthPx = with(density) { 54.dp.toPx() }
            val badgeOffsetX = (thumbX - badgeWidthPx / 2f)
                .coerceIn(0f, (widthPx - badgeWidthPx).coerceAtLeast(0f))

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = badgeOffsetX.roundToInt(),
                            y = with(density) { (4.dp - badgeLiftDp).roundToPx() },
                        )
                    }
                    .graphicsLayer {
                        rotationZ = badgeTilt
                        scaleX = if (isDragging) 1.06f else 1f
                        scaleY = if (isDragging) 1.06f else 1f
                    }
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format(Locale.US, "%.2fx", clamped),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent,
                    maxLines = 1,
                )
            }

            // 波浪轨道 + 追光圆点交互画布
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
                    .pointerInput(usablePx) {
                        detectTapGestures { offset ->
                            updateFromX(offset.x)
                        }
                    }
                    .pointerInput(usablePx) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                dragVelocityPx = 0f
                                updateFromX(offset.x)
                            },
                            onDragEnd = {
                                isDragging = false
                                dragVelocityPx = 0f
                            },
                            onDragCancel = {
                                isDragging = false
                                dragVelocityPx = 0f
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragVelocityPx = dragVelocityPx * 0.65f + (dragAmount * 18f) * 0.35f
                                updateFromX(change.position.x)
                            },
                        )
                    },
            ) {
                val centerY = size.height / 2f
                val startX = padPx
                val endX = size.width - padPx
                val activeEndX = (startX + (endX - startX) * fraction).coerceIn(startX, endX)

                // 右侧未激活细直轨
                drawLine(
                    color = colors.border,
                    start = Offset(activeEndX, centerY),
                    end = Offset(endX, centerY),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // 左侧动态正弦细波浪轨道
                val activeLen = activeEndX - startX
                if (activeLen > 2f) {
                    val wavelength = (46.dp.toPx() / (0.72f + clamped * 0.35f)).coerceIn(24.dp.toPx(), 60.dp.toPx())
                    val maxAmp = (3.4.dp.toPx() + if (isDragging) 1.2.dp.toPx() else 0f)
                    val path = Path()
                    val stepPx = 2.5f
                    var x = startX
                    var first = true
                    while (x <= activeEndX) {
                        val rel = x - startX
                        val distFromRight = activeEndX - x
                        // 两端平滑渐隐，避免波浪在圆点处突兀折断
                        val envLeft = (rel / 14.dp.toPx()).coerceIn(0f, 1f)
                        val envRight = (distFromRight / 14.dp.toPx()).coerceIn(0f, 1f)
                        val amp = maxAmp * envLeft * envRight
                        val angle = (rel / wavelength) * (2f * PI.toFloat()) - wavePhase
                        val y = centerY + sin(angle) * amp
                        if (first) {
                            path.moveTo(x, y)
                            first = false
                        } else {
                            path.lineTo(x, y)
                        }
                        x += stepPx
                    }
                    path.lineTo(activeEndX, centerY)
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            colors = listOf(colors.accent.copy(alpha = 0.78f), colors.accentStrong),
                            startX = startX,
                            endX = activeEndX,
                        ),
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // 1.0x 中心参考小点
                val midX = (startX + endX) / 2f
                drawCircle(
                    color = colors.textFaint.copy(alpha = 0.45f),
                    radius = 2.dp.toPx(),
                    center = Offset(midX, centerY + 13.dp.toPx()),
                )

                // 指尖追光光晕
                val haloRadius = 20.dp.toPx() * thumbScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = haloAlpha),
                            colors.accent.copy(alpha = 0f),
                        ),
                        center = Offset(activeEndX, centerY),
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                    center = Offset(activeEndX, centerY),
                )

                // 精致圆点滑块
                val thumbR = 9.dp.toPx() * thumbScale
                val thumbFill = if (isDark) colors.textBright else Color.White
                drawCircle(
                    color = thumbFill,
                    radius = thumbR,
                    center = Offset(activeEndX, centerY),
                )
                drawCircle(
                    color = colors.accent,
                    radius = thumbR,
                    center = Offset(activeEndX, centerY),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        SpeedScaleLabels()
    }
}

/**
 * 方案 B · 极简光学跟手（ColorOS / OriginOS 胶囊粗轨道 + 追光光斑 + 弹性拉伸）
 */
@Composable
private fun OpticalSpeedSlider(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val clamped = speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
    val fraction = ((clamped - UserPrefs.MIN_SPEED) / (UserPrefs.MAX_SPEED - UserPrefs.MIN_SPEED)).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onSpeedChange)

    var isDragging by remember { mutableStateOf(false) }
    var overscrollX by remember { mutableFloatStateOf(0f) }
    var crossedDefault by remember { mutableStateOf(abs(clamped - 1.0f) < 0.015f) }

    val thumbRadiusScale by animateFloatAsState(
        targetValue = if (isDragging) 1.22f else 1.0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "optical_thumb_scale",
    )
    val trackStretchX by animateFloatAsState(
        targetValue = 1f + (abs(overscrollX) / 600f).coerceIn(0f, 0.035f) + (if (isDragging) 0.012f else 0f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "optical_stretch_x",
    )
    val trackTranslateX by animateFloatAsState(
        targetValue = overscrollX.coerceIn(-12f, 12f),
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "optical_overscroll_x",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.42f else 0.18f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "optical_glow_alpha",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val trackHeightPx = with(density) { 26.dp.toPx() }
            val padPx = trackHeightPx / 2f
            val usablePx = (widthPx - padPx * 2f).coerceAtLeast(1f)

            fun updateFromX(xPx: Float) {
                val rawF = (xPx - padPx) / usablePx
                overscrollX = when {
                    rawF < 0f -> (rawF * 28f).coerceAtLeast(-12f)
                    rawF > 1f -> ((rawF - 1f) * 28f).coerceAtMost(12f)
                    else -> 0f
                }
                val f = rawF.coerceIn(0f, 1f)
                val next = UserPrefs.MIN_SPEED + f * (UserPrefs.MAX_SPEED - UserPrefs.MIN_SPEED)
                val nearOne = abs(next - 1.0f) < 0.015f
                if (nearOne && !crossedDefault) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                crossedDefault = nearOne
                latestOnChange(next)
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = trackStretchX
                        translationX = trackTranslateX
                    }
                    .pointerInput(usablePx) {
                        detectTapGestures { offset ->
                            updateFromX(offset.x)
                            overscrollX = 0f
                        }
                    }
                    .pointerInput(usablePx) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                updateFromX(offset.x)
                            },
                            onDragEnd = {
                                isDragging = false
                                overscrollX = 0f
                            },
                            onDragCancel = {
                                isDragging = false
                                overscrollX = 0f
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                updateFromX(change.position.x)
                            },
                        )
                    },
            ) {
                val centerY = size.height / 2f
                val trackTop = centerY - trackHeightPx / 2f
                val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
                val thumbX = (padPx + usablePx * fraction).coerceIn(padPx, size.width - padPx)

                // 底层柔和胶囊轨道
                drawRoundRect(
                    color = colors.accent.copy(alpha = if (isDark) 0.16f else 0.14f),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeightPx),
                    cornerRadius = corner,
                )

                // 左侧渐变填充轨道
                val fillW = (thumbX + padPx).coerceIn(trackHeightPx, size.width)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(colors.accentStrong, colors.accent),
                        startX = 0f,
                        endX = fillW,
                    ),
                    topLeft = Offset(0f, trackTop),
                    size = Size(fillW, trackHeightPx),
                    cornerRadius = corner,
                )

                // 细微刻度参考点 + 中央 1.0x 竖线
                val steps = 10
                for (i in 1 until steps) {
                    val dotX = padPx + usablePx * (i.toFloat() / steps)
                    val isCenter = i == 5
                    val onActive = dotX < thumbX - 10.dp.toPx()
                    val dotColor = if (onActive) {
                        colors.onAccent.copy(alpha = if (isCenter) 0.65f else 0.32f)
                    } else {
                        colors.textSecondary.copy(alpha = if (isCenter) 0.55f else 0.28f)
                    }
                    if (isCenter) {
                        drawLine(
                            color = dotColor,
                            start = Offset(dotX, centerY - 4.5.dp.toPx()),
                            end = Offset(dotX, centerY + 4.5.dp.toPx()),
                            strokeWidth = 1.6.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    } else {
                        drawCircle(
                            color = dotColor,
                            radius = 1.6.dp.toPx(),
                            center = Offset(dotX, centerY),
                        )
                    }
                }

                // 追光光斑（紧跟指尖在轨道上柔光扩散）
                val glowRadius = 24.dp.toPx() * thumbRadiusScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = glowAlpha),
                            colors.accent.copy(alpha = glowAlpha * 0.45f),
                            Color.Transparent,
                        ),
                        center = Offset(thumbX, centerY),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(thumbX, centerY),
                )

                // 发光白点滑块
                val dotRadius = 8.5.dp.toPx() * thumbRadiusScale
                drawCircle(
                    color = Color.White,
                    radius = dotRadius,
                    center = Offset(thumbX, centerY),
                )
            }
        }

        SpeedScaleLabels()
    }
}

/**
 * 方案 C · 精密刻度尺滑动（中央指针固定 + 横向惯性滚动 + 触感反馈）
 */
@Composable
private fun RulerSpeedSlider(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
) {
    val colors = ZenTheme.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val clamped = speed.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
    val latestOnChange by rememberUpdatedState(onSpeedChange)

    val animatedSpeed = remember { Animatable(clamped) }
    var lastHapticBucket by remember { mutableIntStateOf((clamped * 20f).roundToInt()) }

    LaunchedEffect(clamped) {
        if (!animatedSpeed.isRunning && abs(animatedSpeed.value - clamped) > 0.005f) {
            animatedSpeed.snapTo(clamped)
        }
    }

    fun emitSpeed(raw: Float) {
        val next = raw.coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
        val bucket = (next * 20f).roundToInt() // 每 0.05x 一次轻触感
        if (bucket != lastHapticBucket) {
            lastHapticBucket = bucket
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        latestOnChange(next)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        val pxPerUnitSpeed = 240.dp.toPx() // 每 1.0x 对应 240dp 刻度宽度
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                scope.launch { animatedSpeed.stop() }
                                velocityTracker.resetTracking()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val deltaSpeed = -dragAmount / pxPerUnitSpeed
                                val target = (animatedSpeed.value + deltaSpeed)
                                    .coerceIn(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
                                scope.launch {
                                    animatedSpeed.snapTo(target)
                                    emitSpeed(target)
                                }
                            },
                            onDragEnd = {
                                val velocityPxPerSec = velocityTracker.calculateVelocity().x
                                val velocitySpeedPerSec = -velocityPxPerSec / pxPerUnitSpeed
                                scope.launch {
                                    animatedSpeed.updateBounds(UserPrefs.MIN_SPEED, UserPrefs.MAX_SPEED)
                                    animatedSpeed.animateDecay(
                                        initialVelocity = velocitySpeedPerSec,
                                        animationSpec = exponentialDecay(frictionMultiplier = 2.4f),
                                    ) {
                                        emitSpeed(value)
                                    }
                                }
                            },
                        )
                    },
            ) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val pxPerUnitSpeed = 240.dp.toPx()
                val current = animatedSpeed.value

                // 绘制 0.50x .. 1.50x，每 0.02x 一根细刻度（共 51 根）
                for (tickIdx in 0..50) {
                    val tickSpeed = UserPrefs.MIN_SPEED + tickIdx * 0.02f
                    val x = centerX + (tickSpeed - current) * pxPerUnitSpeed
                    if (x < 0f || x > size.width) continue

                    val distNorm = (abs(x - centerX) / (size.width / 2f)).coerceIn(0f, 1f)
                    val edgeAlpha = (1f - distNorm * distNorm).coerceIn(0.08f, 1f)

                    val isMajor = tickIdx % 25 == 0 // 0.5x, 1.0x, 1.5x
                    val isMedium = tickIdx % 5 == 0 // 每 0.1x
                    val halfH = when {
                        isMajor -> 14.dp.toPx()
                        isMedium -> 9.5.dp.toPx()
                        else -> 5.5.dp.toPx()
                    }
                    val tickColor = if (isMajor) colors.accentStrong else colors.textSecondary
                    drawLine(
                        color = tickColor.copy(alpha = edgeAlpha * if (isMajor) 0.9f else 0.55f),
                        start = Offset(x, centerY - halfH),
                        end = Offset(x, centerY + halfH),
                        strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // 中央固定指针柔光
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(centerX, centerY),
                        radius = 22.dp.toPx(),
                    ),
                    radius = 22.dp.toPx(),
                    center = Offset(centerX, centerY),
                )

                // 中央固定主指针
                drawLine(
                    color = colors.accent,
                    start = Offset(centerX, centerY - 19.dp.toPx()),
                    end = Offset(centerX, centerY + 19.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "← 左右滑动刻度尺微调，支持惯性快滑 →",
            fontSize = 10.5.sp,
            color = colors.textFaint,
        )
    }
}

@Composable
private fun SpeedScaleLabels() {
    val colors = ZenTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("0.5x 舒缓", fontSize = 10.5.sp, color = colors.textFaint)
        Text("1.0x 原速", fontSize = 10.5.sp, color = colors.textFaint)
        Text("1.5x 轻快", fontSize = 10.5.sp, color = colors.textFaint)
    }
}
