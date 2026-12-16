package com.zenspace.focus.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 轻量按钮按下回弹微交互：纯 Compose 弹簧动画，零额外耗电。
 */
fun Modifier.zenBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "zen_bounce_scale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/**
 * 与环境音倍速实时联动的克制呼吸波纹与漂浮微粒动效：
 * - 通过连续积分相位 `phase += dt * speed`，拖动倍速滑块（0.5x – 1.5x）时
 *   动效实时加速或放缓，绝不跳帧或重置。
 * - 当 `active == false` 时静止于低功耗极淡状态，不触发逐帧重绘。
 */
@Composable
fun SpeedMotionVisualizer(
    speed: Float,
    active: Boolean,
    accentColor: Color,
    accentStrongColor: Color,
    modifier: Modifier = Modifier,
    showParticles: Boolean = true,
) {
    var phase by remember { mutableFloatStateOf(0f) }
    val latestSpeed by rememberUpdatedState(speed.coerceIn(0.5f, 1.5f))

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val dtSec = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    // 放大倍速差异的视觉感知：0.5x 舒缓如潮汐，1.5x 轻盈灵动
                    val visualRate = 0.35f + (latestSpeed - 0.5f) * 1.35f
                    phase = (phase + dtSec * visualRate) % 1000f
                }
                lastFrameNs = frameNs
            }
        }
    }

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension * 0.46f
        val baseAlpha = if (active) 1f else 0.35f

        // 3 圈向外扩散的柔和水波纹
        for (i in 0 until 3) {
            val cycle = (phase * 0.42f + i / 3f) % 1f
            val radius = maxRadius * (0.24f + cycle * 0.76f)
            val fade = sin(cycle * PI).toFloat().coerceIn(0f, 1f)
            drawCircle(
                color = accentColor.copy(alpha = fade * 0.34f * baseAlpha),
                radius = radius,
                center = center,
                style = Stroke(width = (1.5f - cycle * 0.6f).dp.toPx()),
            )
        }

        // 中央柔和呼吸光核
        val breathe = 0.5f + 0.5f * sin(phase * 2.2f)
        drawCircle(
            color = accentStrongColor.copy(alpha = (0.14f + breathe * 0.14f) * baseAlpha),
            radius = maxRadius * (0.22f + breathe * 0.10f),
            center = center,
        )
        drawCircle(
            color = accentStrongColor.copy(alpha = (0.45f + breathe * 0.35f) * baseAlpha),
            radius = maxRadius * 0.09f,
            center = center,
        )

        // 围绕光核缓慢环绕的 6 颗微光粒子
        if (showParticles) {
            val particleCount = 6
            for (p in 0 until particleCount) {
                val baseAngle = (p * (2.0 * PI / particleCount)).toFloat()
                val orbitAngle = baseAngle + phase * (0.55f + (p % 2) * 0.25f)
                val orbitRadius = maxRadius * (0.42f + 0.26f * sin(phase * 1.1f + p * 1.3f))
                val px = center.x + cos(orbitAngle) * orbitRadius
                val py = center.y + sin(orbitAngle) * orbitRadius
                val twinkle = 0.45f + 0.55f * sin(phase * 2.6f + p * 1.7f)
                drawCircle(
                    color = accentStrongColor.copy(alpha = twinkle * 0.55f * baseAlpha),
                    radius = (1.8f + (p % 3) * 0.7f).dp.toPx(),
                    center = Offset(px, py),
                )
            }
        }
    }
}
