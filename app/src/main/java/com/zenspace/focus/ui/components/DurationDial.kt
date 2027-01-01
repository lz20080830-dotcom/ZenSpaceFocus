package com.zenspace.focus.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val QUICK_PRESET_MINUTES = listOf(15, 25, 45, 60, 120)

private const val DIAL_TICK_COUNT = 120
private val DIAL_TICK_ANGLES_DEG = FloatArray(DIAL_TICK_COUNT) { i -> -90f + i * 3f }
private val DIAL_TICK_COS = FloatArray(DIAL_TICK_COUNT) { i -> cos(Math.toRadians(DIAL_TICK_ANGLES_DEG[i].toDouble())).toFloat() }
private val DIAL_TICK_SIN = FloatArray(DIAL_TICK_COUNT) { i -> sin(Math.toRadians(DIAL_TICK_ANGLES_DEG[i].toDouble())).toFloat() }

private val MILESTONE_MINUTES = setOf(
    5, 10, 15, 20, 25, 30, 45, 60,
    90, 120, 180, 240, 360, 480, 720, 1440, 2880, 4320,
)

private val MAGNETIC_SNAP_TICKS = listOf(
    DurationDialMapper.minutesToTick(15),
    DurationDialMapper.minutesToTick(25),
    DurationDialMapper.minutesToTick(30),
    DurationDialMapper.minutesToTick(45),
    DurationDialMapper.minutesToTick(60),
    DurationDialMapper.minutesToTick(90),
    DurationDialMapper.minutesToTick(120),
    DurationDialMapper.minutesToTick(180),
    DurationDialMapper.minutesToTick(240),
    DurationDialMapper.minutesToTick(360),
    DurationDialMapper.minutesToTick(720),
    DurationDialMapper.minutesToTick(1440),
)

private fun performDialTickHaptic(view: View, minutes: Int) {
    val constant = if (minutes in MILESTONE_MINUTES) {
        HapticFeedbackConstants.CONTEXT_CLICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(constant)
}

private fun performBoundaryHaptic(view: View) {
    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

private fun positionToProgress(pos: Offset, center: Offset): Float {
    var angle = atan2(pos.y - center.y, pos.x - center.x) + (PI / 2.0).toFloat()
    if (angle < 0f) angle += (2.0 * PI).toFloat()
    return (angle / (2.0 * PI).toFloat()).coerceIn(0f, 1f)
}

private fun snapToNearbyMilestone(rawTick: Float, tolerance: Float): Int {
    val nearest = MAGNETIC_SNAP_TICKS.minByOrNull { abs(it - rawTick) }
    return if (nearest != null && abs(nearest - rawTick) <= tolerance) {
        nearest
    } else {
        rawTick.roundToInt().coerceIn(DurationDialMapper.MIN_TICK, DurationDialMapper.MAX_TICK)
    }
}

private fun precisionZoneLabel(minutes: Int): String = when {
    minutes <= 60 -> "精细档 · 每格 1 分钟"
    minutes <= 24 * 60 -> "长时档 · 每格 15 分钟"
    else -> "跨日档 · 每格 1 小时"
}

private fun formatPresetChip(minutes: Int): String = when {
    minutes < 60 -> "${minutes}分"
    minutes % 60 == 0 -> "${minutes / 60}小时"
    else -> "${minutes / 60}h${minutes % 60}m"
}

/**
 * 禅静空间机械表冠质感时间盘（v2.3.0）：
 * - 1:1 零延迟跟手追踪 + 慢速微调游标阻尼（低速 0.65x 精调、常规 1:1 锁指）
 * - 独占圆环触控，彻底消除与外层 HorizontalPager / 竖向滚动的手势抢夺
 * - 轻点圆环弹簧跳转 + 甩动指数阻尼惯性滑行 + 常用节点磁吸停靠 + 端点弹性阻尼
 * - Android 12+ 分级线性马达触感（CLOCK_TICK / CONTEXT_CLICK / 边界阻尼震感）
 * - 120 根动态磁吸波纹刻度 + 等宽数字排版 + 底部常用时长快选胶囊
 */
@Composable
fun DurationDial(
    durationMinutes: Int,
    accentColor: Color,
    onDurationChange: (Int) -> Unit,
    onDragActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val latestDurationMinutes by rememberUpdatedState(durationMinutes)
    val latestOnChange by rememberUpdatedState(onDurationChange)
    val latestOnDragActiveChange by rememberUpdatedState(onDragActiveChange)

    val initialTick = remember { DurationDialMapper.minutesToTick(durationMinutes) }
    val liveTickAnim = remember {
        Animatable(initialTick.toFloat()).apply {
            updateBounds(
                lowerBound = DurationDialMapper.MIN_TICK.toFloat(),
                upperBound = DurationDialMapper.MAX_TICK.toFloat(),
            )
        }
    }
    var liveTick by remember { mutableFloatStateOf(initialTick.toFloat()) }
    var displayMinutes by remember { mutableIntStateOf(durationMinutes) }
    var lastEmittedTick by remember { mutableIntStateOf(initialTick) }
    var isDragging by remember { mutableStateOf(false) }
    var overstretchDeg by remember { mutableFloatStateOf(0f) }
    var motionJob by remember { mutableStateOf<Job?>(null) }
    var showInputDialog by remember { mutableStateOf(false) }

    // 外部状态变化（如从其他处同步或初始化）且当前未手动拖动/滑行时平滑同步
    LaunchedEffect(durationMinutes) {
        if (!isDragging && (motionJob == null || motionJob?.isActive != true)) {
            if (displayMinutes != durationMinutes) {
                displayMinutes = durationMinutes
                val targetTick = DurationDialMapper.minutesToTick(durationMinutes)
                lastEmittedTick = targetTick
                liveTickAnim.snapTo(liveTick)
                liveTickAnim.animateTo(
                    targetValue = targetTick.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) {
                    liveTick = value
                }
            }
        }
    }

    // 释放时若未落盘最新值，立即补提交并解除外层滚动锁定
    DisposableEffect(Unit) {
        onDispose {
            latestOnDragActiveChange(false)
            if (displayMinutes != latestDurationMinutes) {
                latestOnChange(displayMinutes)
            }
        }
    }

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 320),
        label = "dial_accent_color",
    )
    val dragFocusFraction by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "dial_drag_focus",
    )
    val animatedOverstretch by animateFloatAsState(
        targetValue = overstretchDeg,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "dial_overstretch",
    )
    val centerScale by animateFloatAsState(
        targetValue = if (isDragging) 1.045f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "dial_center_scale",
    )

    val liveProgress = (liveTick / DurationDialMapper.MAX_TICK.toFloat()).coerceIn(0f, 1f)

    fun animateToMinutes(targetMinutes: Int, withHaptic: Boolean = true) {
        val clamped = targetMinutes.coerceIn(1, 72 * 60)
        val targetTick = DurationDialMapper.minutesToTick(clamped)
        displayMinutes = clamped
        lastEmittedTick = targetTick
        if (withHaptic) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        latestOnChange(clamped)
        motionJob?.cancel()
        motionJob = scope.launch {
            liveTickAnim.snapTo(liveTick)
            liveTickAnim.animateTo(
                targetValue = targetTick.toFloat(),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) {
                liveTick = value
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(268.dp)
                .pointerInput(Unit) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerTickR = min(size.width, size.height) / 2f - 10.dp.toPx()
                    val arcR = outerTickR - 17.dp.toPx()
                    val centerTapRadius = (arcR - 26.dp.toPx()).coerceAtLeast(52.dp.toPx())
                    val deadZoneRadius = 26.dp.toPx()
                    val tapSlopPx = viewConfiguration.touchSlop

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downDist = hypot(down.position.x - center.x, down.position.y - center.y)

                        // 中央数字区留给点击输入弹窗，不拦截中心点按
                        if (downDist <= centerTapRadius) {
                            return@awaitEachGesture
                        }

                        // 触碰圆环即刻接管手势，杜绝 HorizontalPager / verticalScroll 抢滑
                        down.consume()
                        motionJob?.cancel()
                        isDragging = true
                        latestOnDragActiveChange(true)
                        overstretchDeg = 0f

                        var currentFloatTick = liveTick
                        var prevPos = down.position
                        var prevTimeMs = down.uptimeMillis
                        var totalMovedPx = 0f
                        var velocityTicksPerSec = 0f
                        var boundaryLock = 0 // -1: 下界, +1: 上界

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val curPos = change.position
                            val stepDist = (curPos - prevPos).getDistance()
                            totalMovedPx += stepDist

                            val curDist = hypot(curPos.x - center.x, curPos.y - center.y)
                            if (curDist >= deadZoneRadius && stepDist > 0.25f) {
                                val prevAngle = atan2(prevPos.y - center.y, prevPos.x - center.x)
                                val curAngle = atan2(curPos.y - center.y, curPos.x - center.x)
                                var deltaRad = curAngle - prevAngle
                                if (deltaRad > PI) deltaRad -= (2.0 * PI).toFloat()
                                if (deltaRad < -PI) deltaRad += (2.0 * PI).toFloat()

                                val dtSec = ((change.uptimeMillis - prevTimeMs) / 1000f).coerceIn(0.004f, 0.1f)
                                val angularSpeed = abs(deltaRad) / dtSec

                                // 游标微调阻尼：慢速精调自动平滑降至 0.65x，常规/快速严格保持 1:1 跟指
                                val speedFactor = ((angularSpeed - 0.12f) / 0.48f).coerceIn(0f, 1f)
                                val sensitivity = 0.65f + 0.35f * speedFactor

                                val deltaTicks = (deltaRad / (2.0 * PI).toFloat()) *
                                    DurationDialMapper.MAX_TICK.toFloat() * sensitivity

                                velocityTicksPerSec = velocityTicksPerSec * 0.62f + (deltaTicks / dtSec) * 0.38f

                                val candidate = currentFloatTick + deltaTicks
                                when {
                                    candidate < DurationDialMapper.MIN_TICK -> {
                                        currentFloatTick = DurationDialMapper.MIN_TICK.toFloat()
                                        overstretchDeg = (candidate * 1.4f).coerceIn(-4.5f, 0f)
                                        if (boundaryLock != -1) {
                                            boundaryLock = -1
                                            performBoundaryHaptic(view)
                                        }
                                    }
                                    candidate > DurationDialMapper.MAX_TICK -> {
                                        currentFloatTick = DurationDialMapper.MAX_TICK.toFloat()
                                        overstretchDeg = ((candidate - DurationDialMapper.MAX_TICK) * 1.4f).coerceIn(0f, 4.5f)
                                        if (boundaryLock != 1) {
                                            boundaryLock = 1
                                            performBoundaryHaptic(view)
                                        }
                                    }
                                    else -> {
                                        currentFloatTick = candidate
                                        overstretchDeg = 0f
                                        boundaryLock = 0
                                    }
                                }

                                // 零协程分配、同步 120Hz 更新指示球位置
                                liveTick = currentFloatTick

                                val rounded = currentFloatTick.roundToInt().coerceIn(
                                    DurationDialMapper.MIN_TICK,
                                    DurationDialMapper.MAX_TICK,
                                )
                                if (rounded != lastEmittedTick) {
                                    lastEmittedTick = rounded
                                    val mins = DurationDialMapper.tickToMinutes(rounded)
                                    displayMinutes = mins
                                    performDialTickHaptic(view, mins)
                                }
                            }

                            change.consume()
                            prevPos = curPos
                            prevTimeMs = change.uptimeMillis
                        }

                        isDragging = false
                        latestOnDragActiveChange(false)
                        overstretchDeg = 0f

                        if (totalMovedPx < tapSlopPx * 0.85f) {
                            // 轻点圆环轨道：平滑弹簧直达该角度（靠近常用节点自动磁吸）
                            val tapProgress = positionToProgress(down.position, center)
                            val rawTapTick = tapProgress * DurationDialMapper.MAX_TICK.toFloat()
                            val snappedTick = snapToNearbyMilestone(rawTapTick, tolerance = 2.4f)
                            val mins = DurationDialMapper.tickToMinutes(snappedTick)
                            animateToMinutes(mins, withHaptic = true)
                        } else if (abs(velocityTicksPerSec) > 20f) {
                            // 甩动惯性滑行 + 常用节点柔顺磁吸停靠
                            val startVelocity = velocityTicksPerSec.coerceIn(-240f, 240f)
                            motionJob?.cancel()
                            motionJob = scope.launch {
                                liveTickAnim.snapTo(currentFloatTick)
                                val decayResult = liveTickAnim.animateDecay(
                                    initialVelocity = startVelocity,
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.9f),
                                ) {
                                    val clamped = value.coerceIn(
                                        DurationDialMapper.MIN_TICK.toFloat(),
                                        DurationDialMapper.MAX_TICK.toFloat(),
                                    )
                                    liveTick = clamped
                                    val tick = clamped.roundToInt()
                                    if (tick != lastEmittedTick) {
                                        lastEmittedTick = tick
                                        val mins = DurationDialMapper.tickToMinutes(tick)
                                        displayMinutes = mins
                                        performDialTickHaptic(view, mins)
                                    }
                                }
                                if (decayResult.endReason == AnimationEndReason.BoundReached) {
                                    performBoundaryHaptic(view)
                                }
                                val restTick = liveTick.coerceIn(
                                    DurationDialMapper.MIN_TICK.toFloat(),
                                    DurationDialMapper.MAX_TICK.toFloat(),
                                )
                                val snappedTick = snapToNearbyMilestone(restTick, tolerance = 1.4f)
                                val finalMinutes = DurationDialMapper.tickToMinutes(snappedTick)
                                if (snappedTick != lastEmittedTick) {
                                    lastEmittedTick = snappedTick
                                    displayMinutes = finalMinutes
                                    performDialTickHaptic(view, finalMinutes)
                                }
                                liveTickAnim.snapTo(restTick)
                                liveTickAnim.animateTo(
                                    targetValue = snappedTick.toFloat(),
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                ) {
                                    liveTick = value
                                }
                                latestOnChange(finalMinutes)
                            }
                        } else {
                            // 精细慢调松手：干脆贴合到整数刻度并落盘
                            val settledTick = currentFloatTick.roundToInt().coerceIn(
                                DurationDialMapper.MIN_TICK,
                                DurationDialMapper.MAX_TICK,
                            )
                            val finalMinutes = DurationDialMapper.tickToMinutes(settledTick)
                            lastEmittedTick = settledTick
                            displayMinutes = finalMinutes
                            latestOnChange(finalMinutes)
                            motionJob?.cancel()
                            motionJob = scope.launch {
                                liveTickAnim.snapTo(currentFloatTick)
                                liveTickAnim.animateTo(
                                    targetValue = settledTick.toFloat(),
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessHigh,
                                    ),
                                ) {
                                    liveTick = value
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerTickRadius = size.minDimension / 2f - 10.dp.toPx()
                val arcRadius = outerTickRadius - 17.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

                val sweep = (liveProgress * 358f + animatedOverstretch).coerceIn(2.5f, 359.5f)
                val knobAngleDeg = -90f + sweep
                val knobAngleRad = Math.toRadians(knobAngleDeg.toDouble())

                // 0. 柔和环绕氛围背光（拖动时自然晕亮）
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            animatedAccent.copy(alpha = (if (isDark) 0.14f else 0.10f) + dragFocusFraction * 0.08f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension * 0.50f,
                    ),
                    radius = size.minDimension * 0.50f,
                    center = center,
                )

                // 1. 内部径向玉盘底面 + 细微双层内环
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.surfaceOpaque.copy(alpha = if (isDark) 0.88f else 0.92f),
                            colors.background.copy(alpha = if (isDark) 0.62f else 0.72f),
                        ),
                        center = center,
                        radius = arcRadius,
                    ),
                    radius = arcRadius - 1.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = animatedAccent.copy(alpha = 0.11f + dragFocusFraction * 0.09f),
                    radius = arcRadius - 11.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // 2. 120 根精密表盘刻度（查表复用三角函数，拖动时指示球附近产生柔和磁吸外扩波纹）
                val totalTicks = DIAL_TICK_COUNT
                for (i in 0 until totalTicks) {
                    val angleDeg = DIAL_TICK_ANGLES_DEG[i]
                    val cosA = DIAL_TICK_COS[i]
                    val sinA = DIAL_TICK_SIN[i]
                    val isCardinal = i % 15 == 0
                    val isMajor = i % 5 == 0

                    var angleDiff = abs(angleDeg - knobAngleDeg) % 360f
                    if (angleDiff > 180f) angleDiff = 360f - angleDiff
                    val proximity = ((1f - (angleDiff / 18f)).coerceIn(0f, 1f))
                    val waveExtend = if (dragFocusFraction > 0.01f && proximity > 0f) {
                        val smoothWave = (0.5f - 0.5f * cos(proximity * PI)).toFloat()
                        smoothWave * dragFocusFraction * 4.5.dp.toPx()
                    } else {
                        0f
                    }

                    val baseLen = when {
                        isCardinal -> 10.5.dp.toPx()
                        isMajor -> 8.dp.toPx()
                        else -> 4.2.dp.toPx()
                    }
                    val innerR = outerTickRadius - baseLen
                    val outerR = outerTickRadius + waveExtend
                    val start = Offset(
                        x = center.x + innerR * cosA,
                        y = center.y + innerR * sinA,
                    )
                    val end = Offset(
                        x = center.x + outerR * cosA,
                        y = center.y + outerR * sinA,
                    )
                    val isActive = (i.toFloat() / totalTicks) <= liveProgress + 0.002f
                    val tickColor = if (isActive) {
                        animatedAccent.copy(
                            alpha = when {
                                isCardinal -> 0.96f
                                isMajor -> 0.84f
                                else -> 0.48f + proximity * dragFocusFraction * 0.35f
                            }
                        )
                    } else {
                        colors.textSecondary.copy(
                            alpha = when {
                                isCardinal -> 0.52f
                                isMajor -> 0.36f
                                else -> 0.18f
                            }
                        )
                    }
                    drawLine(
                        color = tickColor,
                        start = start,
                        end = end,
                        strokeWidth = when {
                            isCardinal -> 1.6.dp.toPx()
                            isMajor -> 1.25.dp.toPx()
                            else -> 0.95.dp.toPx()
                        },
                        cap = StrokeCap.Round,
                    )
                }

                // 3. 轨道底环
                drawArc(
                    color = colors.border.copy(alpha = if (isDark) 0.72f else 0.55f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // 4. 进度弧柔光晕 + 主题渐层主弧
                drawArc(
                    color = animatedAccent.copy(alpha = 0.20f + dragFocusFraction * 0.14f),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = (7.5f + dragFocusFraction * 2.5f).dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(animatedAccent.copy(alpha = 0.85f), animatedAccent, colors.accentStrong),
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = (3.2f + dragFocusFraction * 0.8f).dp.toPx(), cap = StrokeCap.Round),
                )

                // 5. 精致触感发光指示球（按下拖动时自然放大与光晕绽放）
                val knobCenter = Offset(
                    x = center.x + (arcRadius * cos(knobAngleRad)).toFloat(),
                    y = center.y + (arcRadius * sin(knobAngleRad)).toFloat(),
                )
                val haloRadius = (13.dp.toPx()) * (1f + dragFocusFraction * 0.36f)
                val beadRadius = (7.2.dp.toPx()) * (1f + dragFocusFraction * 0.22f)
                drawCircle(
                    color = animatedAccent.copy(alpha = 0.24f + dragFocusFraction * 0.14f),
                    radius = haloRadius,
                    center = knobCenter,
                )
                drawCircle(
                    color = animatedAccent,
                    radius = beadRadius,
                    center = knobCenter,
                )
                drawCircle(
                    color = colors.onAccent.copy(alpha = if (isDark) 0.82f else 0.94f),
                    radius = beadRadius * 0.42f,
                    center = knobCenter,
                )
            }

            // 中央可点击时长区域：等宽数字防抖动 + 拖动时展示当前精度档位
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = centerScale
                        scaleY = centerScale
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { showInputDialog = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                AnimatedContent(
                    targetState = isDragging,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "dial_top_hint",
                ) { dragging ->
                    if (dragging) {
                        Text(
                            text = precisionZoneLabel(displayMinutes),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = animatedAccent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(animatedAccent.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "专注时长",
                                fontSize = 11.sp,
                                letterSpacing = 2.5.sp,
                                color = colors.textFaint,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "输入时长",
                                tint = animatedAccent.copy(alpha = 0.85f),
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                val formatted = DurationDialMapper.formatDuration(displayMinutes)
                val fontSize = when {
                    formatted.length >= 8 -> 23.sp
                    displayMinutes >= 60 -> 28.sp
                    else -> 36.sp
                }
                Text(
                    text = formatted,
                    style = TextStyle(
                        fontSize = fontSize,
                        fontWeight = FontWeight.ExtraLight,
                        color = colors.textBright,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = DurationDialMapper.formatEstimatedEndTime(displayMinutes),
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        color = colors.textSecondary,
                        fontFeatureSettings = "tnum",
                    ),
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isDragging) "松手自动贴合" else "拖动旋钮 · 轻点输入",
                    fontSize = 10.sp,
                    color = if (isDragging) animatedAccent else colors.textFaint,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isDragging) animatedAccent.copy(alpha = 0.12f) else colors.surfaceElevated.copy(alpha = 0.72f)
                        )
                        .border(1.dp, colors.borderSoft, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 2.5.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 常用时长快选胶囊：一键弹簧切换，兼顾极致效率与圆盘乐趣
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QUICK_PRESET_MINUTES.forEach { presetMin ->
                val selected = displayMinutes == presetMin
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                animatedAccent.copy(alpha = if (isDark) 0.24f else 0.18f)
                            } else {
                                colors.surfaceElevated.copy(alpha = if (isDark) 0.72f else 0.80f)
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) animatedAccent.copy(alpha = 0.65f) else colors.borderSoft,
                            shape = CircleShape,
                        )
                        .zenBounceClickable(pressedScale = 0.93f) {
                            animateToMinutes(presetMin, withHaptic = true)
                        }
                        .padding(horizontal = 11.dp, vertical = 5.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatPresetChip(presetMin),
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) {
                            if (isDark) colors.textBright else animatedAccent
                        } else {
                            colors.textSecondary
                        },
                    )
                }
            }
        }
    }

    if (showInputDialog) {
        DurationInputDialog(
            initialMinutes = displayMinutes,
            accentColor = animatedAccent,
            onDismiss = { showInputDialog = false },
            onConfirm = { newMinutes ->
                showInputDialog = false
                animateToMinutes(newMinutes, withHaptic = true)
            },
        )
    }
}

@Composable
private fun DurationInputDialog(
    initialMinutes: Int,
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val colors = ZenTheme.colors
    var hoursText by remember(initialMinutes) {
        mutableStateOf((initialMinutes / 60).toString())
    }
    var minutesText by remember(initialMinutes) {
        mutableStateOf((initialMinutes % 60).toString())
    }

    val parsedHours = hoursText.toIntOrNull() ?: 0
    val parsedMinutes = minutesText.toIntOrNull() ?: 0
    val totalMinutes = parsedHours * 60 + parsedMinutes
    val isValid = parsedHours in 0..72 &&
        parsedMinutes in 0..59 &&
        totalMinutes in 1..(72 * 60)

    val errorMessage = when {
        hoursText.isEmpty() && minutesText.isEmpty() -> "请输入专注时长"
        parsedHours > 72 -> "小时不能超过 72"
        parsedMinutes > 59 -> "分钟请输入 0–59"
        totalMinutes > 72 * 60 -> "最长支持 72 小时（72 小时 0 分钟）"
        totalMinutes < 1 -> "最短专注时长为 1 分钟"
        else -> null
    }

    fun applyDelta(addMin: Int) {
        val next = (totalMinutes.coerceAtLeast(0) + addMin).coerceIn(1, 72 * 60)
        hoursText = (next / 60).toString()
        minutesText = (next % 60).toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceSolid,
        title = {
            Text(
                text = "自定义专注时长",
                color = colors.textBright,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "支持 1 分钟至 72 小时任意时长",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            hoursText = digits
                            if ((digits.toIntOrNull() ?: 0) == 72) {
                                minutesText = "0"
                            }
                        },
                        label = { Text("小时 (0–72)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            minutesText = digits
                        },
                        label = { Text("分钟 (0–59)") },
                        singleLine = true,
                        enabled = parsedHours < 72,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15 to "+15分", 30 to "+30分", 60 to "+1小时").forEach { (delta, label) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSoft, CircleShape)
                                .clickable { applyDelta(delta) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                } else {
                    Text(
                        text = "共 ${DurationDialMapper.formatDuration(totalMinutes)} · ${DurationDialMapper.formatEstimatedEndTime(totalMinutes)}",
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = accentColor,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (isValid) onConfirm(totalMinutes) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.textPrimary)
            }
        },
    )
}
