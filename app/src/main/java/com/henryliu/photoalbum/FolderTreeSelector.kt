package com.henryliu.photoalbum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun HierarchicalFolderSelector(
    visibleFolders: List<String>,
    selectedFolders: Set<String>,
    folderPhotoCounts: Map<String, Int>,
    totalVisiblePhotoCount: Int,
    onSelectAll: () -> Unit,
    onToggleFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandablePaths = remember(visibleFolders) { collectExpandablePaths(visibleFolders) }
    var expandedPaths by remember {
        mutableStateOf(selectedFolders.flatMap { ancestorPathsOf(it) }.toSet())
    }
    LaunchedEffect(selectedFolders) {
        val ancestors = selectedFolders.flatMap { ancestorPathsOf(it) }.toSet()
        if (ancestors.isNotEmpty()) expandedPaths = expandedPaths + ancestors
    }
    val nodes = remember(visibleFolders, expandedPaths, folderPhotoCounts) {
        buildVisibleFolderTree(visibleFolders, expandedPaths, folderPhotoCounts)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selectedFolders.isNotEmpty() || expandablePaths.isNotEmpty()) {
            val allExpanded = expandablePaths.isNotEmpty() && expandablePaths.all { it in expandedPaths }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedFolders.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.selected_folders_summary, selectedFolders.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (expandablePaths.isNotEmpty()) {
                    TextButton(
                        onClick = { expandedPaths = if (allExpanded) emptySet() else expandablePaths },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (allExpanded) R.string.folder_collapse_all else R.string.folder_expand_all
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                val allSelected = selectedFolders.isEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (allSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            else Color.Transparent
                        )
                        .clickable { onSelectAll() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.all_folders),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (allSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.folder_photo_count_format, totalVisiblePhotoCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    if (allSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (nodes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
                nodes.forEach { node ->
                    val isDirectlySelected = node.fullPath in selectedFolders
                    val isInheritedSelected = isPathInheritedSelected(node.fullPath, selectedFolders)
                    val effectiveSelected = isDirectlySelected || isInheritedSelected
                    val isExpanded = node.fullPath in expandedPaths
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                when {
                                    isDirectlySelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    isInheritedSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable(enabled = !isInheritedSelected) {
                                onToggleFolder(node.fullPath)
                            }
                            .padding(start = (6 + node.depth * 20).dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .then(
                                    if (node.hasChildren) {
                                        Modifier.clickable {
                                            expandedPaths = if (isExpanded) expandedPaths - node.fullPath
                                            else expandedPaths + node.fullPath
                                        }
                                    } else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (node.hasChildren) {
                                Icon(
                                    imageVector = if (isExpanded) Icons.Filled.KeyboardArrowDown
                                    else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (effectiveSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = node.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isDirectlySelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                isDirectlySelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                isInheritedSelected -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.folder_photo_count_format, node.photoCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (effectiveSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Checkbox(
                            checked = effectiveSelected,
                            onCheckedChange = null,
                            enabled = !isInheritedSelected
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HierarchicalHiddenFolderList(
    allFolders: List<String>,
    hiddenFolders: Set<String>,
    onToggleHidden: (folderPath: String, hide: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    folderPhotoCounts: Map<String, Int> = emptyMap()
) {
    val expandablePaths = remember(allFolders) { collectExpandablePaths(allFolders) }
    var expandedPaths by remember(allFolders) { mutableStateOf(expandablePaths) }
    val nodes = remember(allFolders, expandedPaths, folderPhotoCounts) {
        buildVisibleFolderTree(allFolders, expandedPaths, folderPhotoCounts)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            nodes.forEach { node ->
                val isDirectlyHidden = node.fullPath in hiddenFolders
                val isInheritedHidden = !isDirectlyHidden && isPathHidden(node.fullPath, hiddenFolders)
                val effectiveHidden = isDirectlyHidden || isInheritedHidden
                val isExpanded = node.fullPath in expandedPaths

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isInheritedHidden) {
                            onToggleHidden(node.fullPath, !isDirectlyHidden)
                        }
                        .padding(start = (6 + node.depth * 20).dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .then(
                                if (node.hasChildren) {
                                    Modifier.clickable {
                                        expandedPaths = if (isExpanded) expandedPaths - node.fullPath
                                        else expandedPaths + node.fullPath
                                    }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (node.hasChildren) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.KeyboardArrowDown
                                else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = node.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (effectiveHidden) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.folder_photo_count_format, node.photoCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Switch(
                        checked = effectiveHidden,
                        enabled = !isInheritedHidden,
                        onCheckedChange = { checked -> onToggleHidden(node.fullPath, checked) }
                    )
                }
            }
        }
    }
}
