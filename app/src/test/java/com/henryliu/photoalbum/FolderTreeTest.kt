package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTreeTest {
    @Test
    fun buildTreeRespectsExpansionAndHierarchy() {
        val raw = listOf("DCIM/Camera", "DCIM/Screenshots", "Pictures/2026/Tokyo")
        val collapsed = buildVisibleFolderTree(raw, emptySet())
        assertEquals(listOf("DCIM", "Pictures"), collapsed.map { it.fullPath })
        assertEquals(listOf(2, 2), collapsed.map { it.descendantCount })

        val expanded = buildVisibleFolderTree(raw, setOf("Pictures", "Pictures/2026"))
        assertEquals(
            listOf("DCIM", "Pictures", "Pictures/2026", "Pictures/2026/Tokyo"),
            expanded.map { it.fullPath }
        )
        assertEquals(listOf(0, 0, 1, 2), expanded.map { it.depth })
    }

    @Test
    fun hiddenFolderMatchesSubfoldersOnly() {
        val hidden = setOf("DCIM/Secret")
        assertTrue(isPathHidden("DCIM/Secret", hidden))
        assertTrue(isPathHidden("DCIM/Secret/Sub", hidden))
        assertFalse(isPathHidden("DCIM/Secret2", hidden))
    }
}
