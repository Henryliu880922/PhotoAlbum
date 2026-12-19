package com.henryliu.photoalbum

import java.util.Locale

data class FolderTreeNode(
    val fullPath: String,
    val displayName: String,
    val depth: Int,
    val hasChildren: Boolean,
    val descendantCount: Int,
    val photoCount: Int = 0
)

internal fun isSameOrSubfolder(path: String, target: String): Boolean {
    val cleanPath = path.trim('/')
    val cleanTarget = target.trim('/')
    if (cleanPath.isEmpty() || cleanTarget.isEmpty()) return false
    return cleanPath == cleanTarget || cleanPath.startsWith("$cleanTarget/")
}

internal fun isPathHidden(path: String, hiddenFolders: Set<String>): Boolean {
    return hiddenFolders.any { hidden -> isSameOrSubfolder(path, hidden) }
}

internal fun isPathSelected(path: String, selectedFolders: Set<String>): Boolean {
    if (selectedFolders.isEmpty()) return true
    return selectedFolders.any { selected -> isSameOrSubfolder(path, selected) }
}

internal fun isPathInheritedSelected(path: String, selectedFolders: Set<String>): Boolean {
    val cleanPath = path.trim('/')
    if (cleanPath.isEmpty() || cleanPath in selectedFolders) return false
    return selectedFolders.any { selected ->
        val cleanSelected = selected.trim('/')
        cleanSelected.isNotEmpty() && cleanPath.startsWith("$cleanSelected/")
    }
}

internal fun normalizeSelectedFolders(rawFolders: Iterable<String>): Set<String> {
    val cleaned = rawFolders
        .map { it.trim('/') }
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedBy { it.length }
    val result = linkedSetOf<String>()
    for (path in cleaned) {
        if (result.none { ancestor -> isSameOrSubfolder(path, ancestor) }) {
            result.add(path)
        }
    }
    return result
}

internal fun toggleFolderSelection(
    currentSelected: Set<String>,
    targetFolder: String
): Set<String> {
    val cleanTarget = targetFolder.trim('/')
    if (cleanTarget.isEmpty()) return normalizeSelectedFolders(currentSelected)
    val normalized = normalizeSelectedFolders(currentSelected)
    if (cleanTarget in normalized) {
        return normalized - cleanTarget
    }
    if (isPathInheritedSelected(cleanTarget, normalized)) {
        return normalized
    }
    val withoutDescendants = normalized.filterNot { isSameOrSubfolder(it, cleanTarget) }.toSet()
    return normalizeSelectedFolders(withoutDescendants + cleanTarget)
}

internal fun resolveSavedSelectedFolders(
    hasSavedSetKey: Boolean,
    savedSet: Set<String>?,
    legacySingle: String?
): Set<String> {
    return if (hasSavedSetKey) {
        normalizeSelectedFolders(savedSet.orEmpty())
    } else if (!legacySingle.isNullOrBlank()) {
        normalizeSelectedFolders(listOf(legacySingle))
    } else {
        emptySet()
    }
}

internal fun aggregateFolderPhotoCounts(
    directCounts: Map<String, Int>,
    hiddenFolders: Set<String> = emptySet()
): Map<String, Int> {
    val aggregated = mutableMapOf<String, Int>()
    for ((rawPath, count) in directCounts) {
        if (count <= 0) continue
        val cleanPath = rawPath.trim('/')
        if (cleanPath.isEmpty()) continue
        if (isPathHidden(cleanPath, hiddenFolders)) continue
        for (ancestor in expandAncestorPaths(listOf(cleanPath))) {
            aggregated[ancestor] = (aggregated[ancestor] ?: 0) + count
        }
    }
    return aggregated
}

internal fun calculateTotalVisiblePhotoCount(
    directCounts: Map<String, Int>,
    hiddenFolders: Set<String> = emptySet()
): Int {
    var total = 0
    for ((rawPath, count) in directCounts) {
        if (count <= 0) continue
        val cleanPath = rawPath.trim('/')
        if (cleanPath.isNotEmpty() && isPathHidden(cleanPath, hiddenFolders)) continue
        total += count
    }
    return total
}

internal fun expandAncestorPaths(paths: Iterable<String>): List<String> {
    val expanded = sortedSetOf<String>()
    for (raw in paths) {
        val parts = raw.trim('/').split('/').filter { it.isNotBlank() }
        var current = ""
        for (part in parts) {
            current = if (current.isEmpty()) part else "$current/$part"
            expanded.add(current)
        }
    }
    return expanded.toList()
}

internal fun ancestorPathsOf(path: String): Set<String> {
    val parts = path.trim('/').split('/').filter { it.isNotBlank() }
    if (parts.size <= 1) return emptySet()
    val result = linkedSetOf<String>()
    var current = ""
    for (i in 0 until parts.lastIndex) {
        current = if (current.isEmpty()) parts[i] else "$current/${parts[i]}"
        result.add(current)
    }
    return result
}

internal fun collectExpandablePaths(allPaths: List<String>): Set<String> {
    val normalized = expandAncestorPaths(allPaths)
    val parents = linkedSetOf<String>()
    for (path in normalized) {
        val parent = path.substringBeforeLast('/', "")
        if (parent.isNotEmpty()) parents.add(parent)
    }
    return parents
}

internal fun buildVisibleFolderTree(
    allPaths: List<String>,
    expandedPaths: Set<String>,
    folderPhotoCounts: Map<String, Int> = emptyMap()
): List<FolderTreeNode> {
    val normalized = expandAncestorPaths(allPaths)
    val childrenByParent = mutableMapOf<String, MutableList<String>>()
    for (path in normalized) {
        val parent = path.substringBeforeLast('/', "")
        childrenByParent.getOrPut(parent) { mutableListOf() }.add(path)
    }
    childrenByParent.values.forEach { list ->
        list.sortBy { it.substringAfterLast('/').lowercase(Locale.ROOT) }
    }

    fun countDescendants(path: String): Int {
        val children = childrenByParent[path].orEmpty()
        return children.size + children.sumOf { countDescendants(it) }
    }

    val result = mutableListOf<FolderTreeNode>()
    fun visit(parent: String, depth: Int) {
        for (path in childrenByParent[parent].orEmpty()) {
            val children = childrenByParent[path].orEmpty()
            val hasChildren = children.isNotEmpty()
            result.add(
                FolderTreeNode(
                    fullPath = path,
                    displayName = path.substringAfterLast('/'),
                    depth = depth,
                    hasChildren = hasChildren,
                    descendantCount = if (hasChildren) countDescendants(path) else 0,
                    photoCount = folderPhotoCounts[path] ?: 0
                )
            )
            if (hasChildren && path in expandedPaths) {
                visit(path, depth + 1)
            }
        }
    }
    visit("", 0)
    return result
}
