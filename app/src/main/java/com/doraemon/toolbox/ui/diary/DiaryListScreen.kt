package com.doraemon.toolbox.ui.diary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.data.diary.DiaryRepository
import com.doraemon.toolbox.data.model.DiaryEntry
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryListScreen(
    repository: DiaryRepository,
    onExit: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onLock: () -> Unit,
) {
    val entries by repository.entries.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<DiaryEntry?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDelete by remember { mutableStateOf(false) }
    val selectionMode = selectedIds.isNotEmpty()
    val scope = rememberCoroutineScope()

    val filtered = remember(entries, query) {
        entries.filter { entry ->
            query.isBlank() || entry.content.contains(query, ignoreCase = true)
        }
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) {
            selectedIds - id
        } else {
            selectedIds + id
        }
    }

    BackHandler(enabled = selectionMode) {
        selectedIds = emptySet()
    }

    Scaffold(
        containerColor = AppBackground,
        floatingActionButton = {
            if (!selectionMode) {
                FloatingActionButton(
                    onClick = onCreate,
                    containerColor = BrandPrimary,
                    contentColor = Color.White,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "写日记")
                }
            }
        },
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = if (selectionMode) 8.dp else 20.dp,
                    end = 8.dp,
                    top = 8.dp,
                ),
            ) {
                if (selectionMode) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "退出多选",
                            tint = HeadingColor,
                        )
                    }
                    Text(
                        text = "已选 ${selectedIds.size} 篇",
                        style = MaterialTheme.typography.titleLarge,
                        color = HeadingColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showBatchDelete = true }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "删除所选",
                            tint = ErrorColor,
                        )
                    }
                } else {
                    Text(
                        text = "‹",
                        fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                        color = HeadingColor,
                        modifier = Modifier
                            .clickable(onClick = onExit)
                            .padding(end = 14.dp),
                    )
                    Text(
                        text = "日记",
                        style = MaterialTheme.typography.titleLarge,
                        color = HeadingColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onLock) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "锁定日记",
                            tint = HeadingColor,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "更多",
                                tint = HeadingColor,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("设置与密钥") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                placeholder = { Text("搜索日记") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (entries.isEmpty()) {
                            "还没有日记。点右下角开始写第一篇吧。"
                        } else {
                            "没有匹配的日记"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedColor,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 8.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        DiaryRow(
                            entry = entry,
                            selected = entry.id in selectedIds,
                            selectionMode = selectionMode,
                            onOpen = { onOpen(entry.id) },
                            onToggleSelection = { toggleSelection(entry.id) },
                            onLongPress = {
                                if (selectionMode) {
                                    toggleSelection(entry.id)
                                } else {
                                    selectedIds = setOf(entry.id)
                                }
                            },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这篇日记？") },
            text = { Text("删除后本地和云端备份都会移除，且无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch { repository.delete(entry.id) }
                    },
                ) {
                    Text("删除", color = ErrorColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (showBatchDelete) {
        val ids = selectedIds
        AlertDialog(
            onDismissRequest = { showBatchDelete = false },
            title = { Text("删除已选的 ${ids.size} 篇日记？") },
            text = { Text("删除后本地和云端备份都会移除，且无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatchDelete = false
                        selectedIds = emptySet()
                        scope.launch {
                            ids.forEach { repository.delete(it) }
                        }
                    },
                ) {
                    Text("删除", color = ErrorColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDelete = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiaryRow(
    entry: DiaryEntry,
    selected: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onToggleSelection: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (selectionMode) onToggleSelection() else onOpen()
                },
                onLongClick = onLongPress,
            ),
        shape = RoundedCornerShape(18.dp),
        // Selected rows keep the normal card color; the check circle is the only
        // selection indicator.
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(
                                width = 2.dp,
                                color = if (selected) BrandPrimary else MutedColor,
                                shape = CircleShape,
                            )
                            .background(
                                color = if (selected) BrandPrimary else Color.Transparent,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = formatDiaryDate(entry.diaryDate),
                    style = MaterialTheme.typography.titleSmall,
                    color = HeadingColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatTime(entry.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedColor,
                )
                if (!selectionMode) {
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "删除",
                            tint = MutedColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = entry.content,
                style = MaterialTheme.typography.bodyMedium,
                color = HeadingColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            HorizontalDivider(color = DividerColor.copy(alpha = 0.6f))
        }
    }
}