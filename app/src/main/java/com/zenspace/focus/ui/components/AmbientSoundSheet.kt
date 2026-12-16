package com.zenspace.focus.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nature
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.data.prefs.UserPrefs
import com.zenspace.focus.domain.model.SoundCategory
import com.zenspace.focus.domain.model.SoundItem
import com.zenspace.focus.domain.model.SoundLibrary
import com.zenspace.focus.ui.theme.ZenTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientSoundSheet(
    enabled: Boolean,
    selectedTrackId: String,
    volume: Float,
    currentSpeed: Float,
    speedSliderStyle: SpeedSliderStyle = SpeedSliderStyle.WAVY,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTrack: (SoundItem) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val natureItems = remember { SoundLibrary.natureItems() }
    val meditationItems = remember(context) { SoundLibrary.meditationItems(context) }
    val selectedItem = remember(context, selectedTrackId) {
        SoundLibrary.findByIdOrDefault(context, selectedTrackId)
    }

    var activeCategory by remember(selectedItem.category) {
        mutableStateOf(selectedItem.category)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceSolid,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            // 顶部标题与总开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "专注声景",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                    )
                    val countSummary = if (meditationItems.isNotEmpty()) {
                        "自然声 ${natureItems.size} 首 · 冥想音乐 ${meditationItems.size} 首 · 无缝循环"
                    } else {
                        "离线内置 ${natureItems.size} 首自然声 · 无缝循环"
                    }
                    Text(
                        text = countSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 分类分段切换：自然声 | 冥想音乐
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    Triple(SoundCategory.NATURE, "自然声 (${natureItems.size})", Icons.Rounded.Nature),
                    Triple(SoundCategory.MEDITATION, "冥想音乐 (${meditationItems.size})", Icons.Rounded.MusicNote),
                ).forEach { (category, label, icon) ->
                    val selected = activeCategory == category
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) colors.accent else Color.Transparent)
                            .clickable { activeCategory = category }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.onAccent else colors.textSecondary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 可滚动音源列表（限制最大高度，保证下方音量+倍速控件始终固定可见）
            AnimatedContent(
                targetState = activeCategory,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "sound_category_switch",
            ) { category ->
                val list = if (category == SoundCategory.NATURE) natureItems else meditationItems
                if (list.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSoft, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "尚未放入冥想音乐包。\n解压音乐包到 app/src/main/res/raw/（music_*.ogg）后重新编译即可自动识别。",
                            fontSize = 12.5.sp,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 268.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        list.forEach { item ->
                            val isSelected = item.id == selectedItem.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSelected) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.accent else colors.borderSoft,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable {
                                        onSelectTrack(item)
                                        if (!enabled) onToggleEnabled(true)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        color = if (isSelected) colors.accentStrong else colors.textPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.accent.copy(alpha = 0.16f))
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = colors.accentStrong,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (enabled) "播放中" else "已选",
                                            fontSize = 11.sp,
                                            color = colors.accentStrong,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 固定底部控制台：倍速联动动效 + 连续倍速滑块（0.50x–1.50x）+ 音量滑块
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "播放倍速（定调）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2fx", currentSpeed),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                            if (kotlin.math.abs(currentSpeed - UserPrefs.DEFAULT_SPEED) >= 0.01f) {
                                Text(
                                    text = "复位",
                                    fontSize = 11.sp,
                                    color = colors.accent,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.accent.copy(alpha = 0.14f))
                                        .clickable { onSpeedChange(UserPrefs.DEFAULT_SPEED) }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    AdaptiveSpeedSlider(
                        speed = currentSpeed,
                        style = speedSliderStyle,
                        onSpeedChange = onSpeedChange,
                    )
                }

                // 音量滑块
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "音量",
                        fontSize = 13.sp,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "${(volume * 100).toInt()}%",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.border,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
