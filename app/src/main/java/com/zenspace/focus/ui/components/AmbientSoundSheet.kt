package com.zenspace.focus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zenspace.focus.domain.model.AmbientTrack
import com.zenspace.focus.ui.theme.ZenBorder
import com.zenspace.focus.ui.theme.ZenJade
import com.zenspace.focus.ui.theme.ZenSurface
import com.zenspace.focus.ui.theme.ZenSurfaceElevated
import com.zenspace.focus.ui.theme.ZenTextPrimary
import com.zenspace.focus.ui.theme.ZenTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbientSoundSheet(
    enabled: Boolean,
    selectedTrack: AmbientTrack,
    volume: Float,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTrack: (AmbientTrack) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ZenSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "自然氛围声",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "离线内置 7 首音源 · 锁屏与后台持续播放",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmbientTrack.entries.forEach { track ->
                    val isSelected = track == selectedTrack
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) ZenJade.copy(alpha = 0.14f) else ZenSurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) ZenJade else ZenBorder,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                onSelectTrack(track)
                                if (!enabled) onToggleEnabled(true)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.displayName,
                                color = if (isSelected) ZenJade else ZenTextPrimary,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = track.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ZenTextSecondary,
                            )
                        }
                        if (isSelected) {
                            Text(
                                text = if (enabled) "播放中" else "已选",
                                style = MaterialTheme.typography.bodySmall,
                                color = ZenJade,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "音量", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${(volume * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = ZenJade,
                    activeTrackColor = ZenJade,
                ),
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
