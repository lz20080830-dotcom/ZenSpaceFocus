package com.zenspace.focus.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import com.zenspace.focus.domain.model.DurationDialMapper
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.ui.theme.ZenTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusHistoryScreen(
    sessions: List<FocusSessionEntity>,
    onClearSessionNote: (Long) -> Unit = {},
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val colors = ZenTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val zone = remember { ZoneId.systemDefault() }
    val dateTimeFormatter = remember { DateTimeFormatter.ofPattern("MM月dd日 HH:mm", Locale.CHINA) }
    val timeOnlyFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
    var filterMode by remember { mutableStateOf<FocusMode?>(null) }
    var pendingClearNoteSessionId by remember { mutableStateOf<Long?>(null) }

    val (todayMinutes, weekMinutes, completedCount) = remember(sessions) {
        val today = LocalDate.now(zone)
        val startOfTodayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val startOfWeekMs = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

        var todaySum = 0L
        var weekSum = 0L
        var done = 0
        for (s in sessions) {
            val actualMin = ((s.actualEndTimeMs - s.startTimeMs).coerceAtLeast(0L) / 60_000L)
            val effectiveMin = if (s.isCompleted) s.plannedDurationMin.toLong() else actualMin
            if (s.startTimeMs >= startOfTodayMs) todaySum += effectiveMin
            if (s.startTimeMs >= startOfWeekMs) weekSum += effectiveMin
            if (s.isCompleted) done++
        }
        Triple(todaySum.toInt(), weekSum.toInt(), done)
    }

    val filtered = remember(sessions, filterMode) {
        if (filterMode == null) sessions else sessions.filter { it.mode == filterMode!!.name }
    }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("专注记录") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    titleContentColor = colorScheme.onBackground,
                    navigationIconContentColor = colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SummaryStatCard(
                        title = "今日专注",
                        value = if (todayMinutes == 0) "0 分钟" else DurationDialMapper.formatDuration(todayMinutes),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStatCard(
                        title = "本周专注",
                        value = if (weekMinutes == 0) "0 分钟" else DurationDialMapper.formatDuration(weekMinutes),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryStatCard(
                        title = "累计完成",
                        value = "$completedCount 次",
                        modifier = Modifier.weight(0.85f),
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("专注明细", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.dp, colorScheme.outline, CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(null to "全部", FocusMode.LIGHT_ZEN to "轻禅", FocusMode.SUPER_ZEN to "超禅").forEach { (mode, label) ->
                            val selected = filterMode == mode
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                color = if (selected) colorScheme.secondary else colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                                    .clickable { filterMode = mode }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("还没有专注记录", color = colorScheme.onBackground)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("一段专注结束后，会自动记录在这里。", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                items(filtered, key = { it.id }) { session ->
                    val mode = FocusMode.fromNameOrDefault(session.mode)
                    val modeColor = if (mode == FocusMode.SUPER_ZEN) colorScheme.tertiary else colorScheme.primary
                    val startStr = Instant.ofEpochMilli(session.startTimeMs).atZone(zone).format(dateTimeFormatter)
                    val endStr = Instant.ofEpochMilli(session.actualEndTimeMs).atZone(zone).format(timeOnlyFormatter)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(1.dp, colorScheme.outline, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        color = modeColor,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "计划 ${DurationDialMapper.formatDuration(session.plannedDurationMin)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$startStr — $endStr",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }

                            Text(
                                text = if (session.isCompleted) "已完成" else "未完成",
                                color = if (session.isCompleted) colorScheme.secondary else colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        if (session.noteSummary.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.borderSoft, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.EditNote,
                                            contentDescription = null,
                                            tint = colors.accentStrong,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "清心便签汇总",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.accentStrong,
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.accent.copy(alpha = 0.14f))
                                                .clickable {
                                                    clipboardManager.setText(AnnotatedString(session.noteSummary))
                                                    Toast.makeText(context, "已复制便签内容", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "复制便签",
                                                tint = colors.accentStrong,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("复制", fontSize = 11.5.sp, color = colors.accentStrong)
                                        }

                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.danger.copy(alpha = 0.12f))
                                                .clickable { pendingClearNoteSessionId = session.id }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "清理便签",
                                                tint = colors.danger,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("清理", fontSize = 11.5.sp, color = colors.danger)
                                        }
                                    }
                                }

                                Text(
                                    text = session.noteSummary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    pendingClearNoteSessionId?.let { targetSessionId ->
        AlertDialog(
            onDismissRequest = { pendingClearNoteSessionId = null },
            containerColor = colors.surfaceSolid,
            title = { Text("清理清心便签？", color = colors.textBright) },
            text = {
                Text(
                    text = "清理后该条专注记录附带的便签文字将被永久删除，且无法恢复（专注时长记录本身仍会保留）。",
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearSessionNote(targetSessionId)
                        pendingClearNoteSessionId = null
                        Toast.makeText(context, "已清理该条便签", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text("确认清理", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearNoteSessionId = null }) {
                    Text("取消", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = ZenTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.secondary,
        )
    }
}
