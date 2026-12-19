package com.henryliu.photoalbum

import java.util.Locale

data class FolderTreeNode(
    val fullPath: String,
    val displayName: String,
    val depth: Int,
    val hasChildren: Boolean,
    val descendantCount: Int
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
    expandedPaths: Set<String>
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
                    descendantCount = if (hasChildren) countDescendants(path) else 0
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
