package com.zenspace.focus.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import com.zenspace.focus.ui.theme.ZenTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhitelistSpacesScreen(
    spaces: List<WhitelistSpaceEntity>,
    selectedSpaceId: Long?,
    spaceAppCounts: Map<Long, Int>,
    onSelectSpace: (Long) -> Unit,
    onEditApps: (Long, String) -> Unit,
    onCreateSpace: (String) -> Unit,
    onRenameSpace: (Long, String) -> Unit,
    onDeleteSpace: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val colors = ZenTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingSpace by remember { mutableStateOf<WhitelistSpaceEntity?>(null) }
    var deletingSpace by remember { mutableStateOf<WhitelistSpaceEntity?>(null) }

    Scaffold(
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("轻禅白名单空间") },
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "新建空间")
            }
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
                Text(
                    text = "可创建多套白名单（如学习空间、工作空间）。轻禅期间仅允许打开当前空间内的应用；电话与紧急拨号始终允许。",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }

            items(spaces, key = { it.id }) { space ->
                val isSelected = space.id == selectedSpaceId
                val count = spaceAppCounts[space.id] ?: 0
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colorScheme.primary else colorScheme.outline,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelectSpace(space.id) }
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "当前选中",
                                    tint = colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = space.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) colorScheme.secondary else colorScheme.onSurface,
                                )
                                Text(
                                    text = "已选 $count 个允许应用",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        Row {
                            IconButton(onClick = { renamingSpace = space }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "重命名", tint = colorScheme.onSurfaceVariant)
                            }
                            if (spaces.size > 1) {
                                IconButton(onClick = { deletingSpace = space }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = colorScheme.error)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { onEditApps(space.id, space.name) }) {
                            Text("配置允许的应用", color = colorScheme.primary)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("新建白名单空间") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("空间名称（如：阅读空间）") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateSpace(name)
                            showCreateDialog = false
                        }
                    },
                ) {
                    Text("创建", color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("取消", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    renamingSpace?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingSpace = null },
            containerColor = colors.surfaceSolid,
            title = { Text("重命名空间") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onRenameSpace(target.id, name)
                            renamingSpace = null
                        }
                    },
                ) {
                    Text("保存", color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingSpace = null }) {
                    Text("取消", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    deletingSpace?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSpace = null },
            containerColor = colors.surfaceSolid,
            title = { Text("删除「${target.name}」？") },
            text = { Text("删除后该空间的白名单配置将被清空。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSpace(target.id)
                        deletingSpace = null
                    },
                ) {
                    Text("删除", color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSpace = null }) {
                    Text("取消", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}
