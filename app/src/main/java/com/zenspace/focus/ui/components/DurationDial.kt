package com.zenspace.focus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.ui.theme.ZenBorder
import com.zenspace.focus.ui.theme.ZenDanger
import com.zenspace.focus.ui.theme.ZenJade
import com.zenspace.focus.ui.theme.ZenMintStrong
import com.zenspace.focus.ui.theme.ZenOnAccent
import com.zenspace.focus.ui.theme.ZenSurfaceSolid
import com.zenspace.focus.ui.theme.ZenTextBright
import com.zenspace.focus.ui.theme.ZenTextFaint
import com.zenspace.focus.ui.theme.ZenTextPrimary
import com.zenspace.focus.ui.theme.ZenTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 禅静空间圆形滑动时间盘：
 * - 绝对水平居中，去除左右不对称按钮
 * - 120 刻度与青玉渐层圆环，支持拖动调节（1 分钟 – 72 小时）
 * - 点击圆盘中央时长可直接弹出数字输入框精确设定小时与分钟
 */
@Composable
fun DurationDial(
    durationMinutes: Int,
    accentColor: Color,
    onDurationChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentTick = DurationDialMapper.minutesToTick(durationMinutes)
    val latestTick by rememberUpdatedState(currentTick)
    val latestOnChange by rememberUpdatedState(onDurationChange)
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    var showInputDialog by remember { mutableStateOf(false) }

    val progress = currentTick.toFloat() / DurationDialMapper.MAX_TICK.toFloat()

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(258.dp)
                .pointerInput(Unit) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    detectDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val prevPos = change.position - dragAmount
                            val curPos = change.position
                            val prevAngle = atan2(prevPos.y - center.y, prevPos.x - center.x)
                            val curAngle = atan2(curPos.y - center.y, curPos.x - center.x)
                            var delta = curAngle - prevAngle
                            if (delta > PI) delta -= (2 * PI).toFloat()
                            if (delta < -PI) delta += (2 * PI).toFloat()

                            dragAccumulator += delta * (DurationDialMapper.MAX_TICK / (2.4f * 2f * PI.toFloat()))
                            val steps = dragAccumulator.roundToInt()
                            if (steps != 0) {
                                dragAccumulator -= steps
                                val nextTick = (latestTick + steps).coerceIn(
                                    DurationDialMapper.MIN_TICK,
                                    DurationDialMapper.MAX_TICK,
                                )
                                if (nextTick != latestTick) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnChange(DurationDialMapper.tickToMinutes(nextTick))
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val outerTickRadius = size.minDimension / 2f - 8.dp.toPx()
                val arcRadius = outerTickRadius - 15.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

                // 内部深青径向盘面
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xD10A2223), Color(0x85091F20)),
                        center = center,
                        radius = arcRadius,
                    ),
                    radius = arcRadius - 1.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = Color(0x18C4EDDF),
                    radius = arcRadius - 10.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // 120 根细密刻度线
                val totalTicks = 120
                for (i in 0 until totalTicks) {
                    val angleDeg = -90f + i * 3f
                    val angleRad = Math.toRadians(angleDeg.toDouble())
                    val isMajor = i % 5 == 0
                    val innerR = outerTickRadius - if (isMajor) 9.dp.toPx() else 4.5.dp.toPx()
                    val start = Offset(
                        x = center.x + (innerR * cos(angleRad)).toFloat(),
                        y = center.y + (innerR * sin(angleRad)).toFloat(),
                    )
                    val end = Offset(
                        x = center.x + (outerTickRadius * cos(angleRad)).toFloat(),
                        y = center.y + (outerTickRadius * sin(angleRad)).toFloat(),
                    )
                    val isActive = (i.toFloat() / totalTicks) <= progress
                    drawLine(
                        color = if (isActive) {
                            Color(0xFFB3E9D3).copy(alpha = if (isMajor) 0.9f else 0.58f)
                        } else {
                            Color(0xFFA6CECA).copy(alpha = if (isMajor) 0.50f else 0.24f)
                        },
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 1.3.dp.toPx() else 0.95.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // 轨道底环
                drawArc(
                    color = Color(0x2EA2CFBF),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 1.4.dp.toPx()),
                )

                // 荧光青玉进度弧
                val sweep = (progress * 356f).coerceAtLeast(3f)
                drawArc(
                    brush = Brush.linearGradient(colors = listOf(ZenMintStrong, accentColor, ZenJade)),
                    startAngle = -89f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )

                // 发光指示圆点
                val knobAngleRad = Math.toRadians((-89f + sweep).toDouble())
                val knobCenter = Offset(
                    x = center.x + (arcRadius * cos(knobAngleRad)).toFloat(),
                    y = center.y + (arcRadius * sin(knobAngleRad)).toFloat(),
                )
                drawCircle(
                    color = ZenMintStrong.copy(alpha = 0.24f),
                    radius = 13.dp.toPx(),
                    center = knobCenter,
                )
                drawCircle(
                    color = Color(0xFFC3F5DF),
                    radius = 7.dp.toPx(),
                    center = knobCenter,
                )
            }

            // 中央可点击时长区域：点击弹出精确输入弹窗
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { showInputDialog = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "专注时长",
                        fontSize = 11.sp,
                        letterSpacing = 3.sp,
                        color = ZenTextFaint,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "输入时长",
                        tint = ZenJade.copy(alpha = 0.8f),
                        modifier = Modifier.size(11.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = DurationDialMapper.formatDuration(durationMinutes),
                    fontSize = if (durationMinutes >= 60) 26.sp else 36.sp,
                    fontWeight = FontWeight.ExtraLight,
                    color = ZenTextBright,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = DurationDialMapper.formatEstimatedEndTime(durationMinutes),
                    fontSize = 11.5.sp,
                    color = ZenTextSecondary,
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "轻点输入",
                    fontSize = 10.sp,
                    color = ZenJade.copy(alpha = 0.85f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ZenJade.copy(alpha = 0.10f))
                        .border(1.dp, ZenBorder, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }

    if (showInputDialog) {
        DurationInputDialog(
            initialMinutes = durationMinutes,
            onDismiss = { showInputDialog = false },
            onConfirm = { newMinutes ->
                showInputDialog = false
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDurationChange(newMinutes)
            },
        )
    }
}

@Composable
private fun DurationInputDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZenSurfaceSolid,
        title = {
            Text(
                text = "自定义专注时长",
                color = ZenTextBright,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "支持 1 分钟至 72 小时任意时长",
                    style = MaterialTheme.typography.bodySmall,
                    color = ZenTextSecondary,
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
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ZenDanger,
                    )
                } else {
                    Text(
                        text = "共 ${DurationDialMapper.formatDuration(totalMinutes)} · ${DurationDialMapper.formatEstimatedEndTime(totalMinutes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ZenMintStrong,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (isValid) onConfirm(totalMinutes) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ZenJade,
                    contentColor = ZenOnAccent,
                ),
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = ZenTextPrimary)
            }
        },
    )
}
