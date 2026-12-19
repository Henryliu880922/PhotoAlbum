package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTreeTest {
    @Test
    fun buildTreeRespectsExpansionAndHierarchy() {
        val raw = listOf("DCIM/Camera", "DCIM/Screenshots", "Pictures/2026/Tokyo")
        val counts = mapOf(
            "DCIM" to 15,
            "DCIM/Camera" to 10,
            "DCIM/Screenshots" to 5,
            "Pictures" to 8,
            "Pictures/2026" to 8,
            "Pictures/2026/Tokyo" to 8
        )
        val collapsed = buildVisibleFolderTree(raw, emptySet(), counts)
        assertEquals(listOf("DCIM", "Pictures"), collapsed.map { it.fullPath })
        assertEquals(listOf(2, 2), collapsed.map { it.descendantCount })
        assertEquals(listOf(15, 8), collapsed.map { it.photoCount })

        val expanded = buildVisibleFolderTree(raw, setOf("Pictures", "Pictures/2026"), counts)
        assertEquals(
            listOf("DCIM", "Pictures", "Pictures/2026", "Pictures/2026/Tokyo"),
            expanded.map { it.fullPath }
        )
        assertEquals(listOf(0, 0, 1, 2), expanded.map { it.depth })
        assertEquals(listOf(15, 8, 8, 8), expanded.map { it.photoCount })
    }

    @Test
    fun hiddenFolderMatchesSubfoldersOnly() {
        val hidden = setOf("DCIM/Secret")
        assertTrue(isPathHidden("DCIM/Secret", hidden))
        assertTrue(isPathHidden("DCIM/Secret/Sub", hidden))
        assertFalse(isPathHidden("DCIM/Secret2", hidden))
    }

    @Test
    fun aggregateFolderPhotoCountsRollsUpAncestorsAndSkipsHidden() {
        val direct = mapOf(
            "DCIM" to 3,
            "DCIM/Camera" to 10,
            "DCIM/Screenshots" to 5,
            "DCIM/Secret" to 7,
            "Pictures/2026/Tokyo" to 12,
            "" to 2
        )
        val allCounts = aggregateFolderPhotoCounts(direct)
        assertEquals(25, allCounts["DCIM"])
        assertEquals(10, allCounts["DCIM/Camera"])
        assertEquals(7, allCounts["DCIM/Secret"])
        assertEquals(12, allCounts["Pictures"])
        assertEquals(12, allCounts["Pictures/2026"])
        assertEquals(12, allCounts["Pictures/2026/Tokyo"])

        val visibleCounts = aggregateFolderPhotoCounts(direct, setOf("DCIM/Secret"))
        assertEquals(18, visibleCounts["DCIM"])
        assertEquals(null, visibleCounts["DCIM/Secret"])
        assertEquals(32, calculateTotalVisiblePhotoCount(direct, setOf("DCIM/Secret")))
    }

    @Test
    fun multiSelectToggleAndParentAbsorptionWorkCleanly() {
        val s1 = toggleFolderSelection(emptySet(), "DCIM/Camera")
        assertEquals(setOf("DCIM/Camera"), s1)

        val s2 = toggleFolderSelection(s1, "Pictures/Tokyo")
        assertEquals(setOf("DCIM/Camera", "Pictures/Tokyo"), s2)

        // 勾選父資料夾會自動收攏底下已選的子資料夾
        val s3 = toggleFolderSelection(s2, "DCIM")
        assertEquals(setOf("DCIM", "Pictures/Tokyo"), s3)
        assertTrue(isPathInheritedSelected("DCIM/Camera", s3))
        assertFalse(isPathInheritedSelected("DCIM", s3))

        // 點擊繼承勾選的子資料夾不破壞父層選取
        assertEquals(s3, toggleFolderSelection(s3, "DCIM/Camera"))

        // 依序取消後回到空集合（全部資料夾）
        val s4 = toggleFolderSelection(s3, "DCIM")
        assertEquals(setOf("Pictures/Tokyo"), s4)
        assertEquals(emptySet<String>(), toggleFolderSelection(s4, "Pictures/Tokyo"))
    }

    @Test
    fun isPathSelectedMatchesEmptyAndMultipleFolders() {
        assertTrue(isPathSelected("DCIM/Camera", emptySet()))
        assertTrue(isPathSelected("", emptySet()))

        val selected = setOf("DCIM/Camera", "Pictures/2026")
        assertTrue(isPathSelected("DCIM/Camera", selected))
        assertTrue(isPathSelected("DCIM/Camera/Burst", selected))
        assertTrue(isPathSelected("Pictures/2026/Tokyo", selected))
        assertFalse(isPathSelected("DCIM/Camera2", selected))
        assertFalse(isPathSelected("", selected))
    }

    @Test
    fun resolveSavedSelectedFoldersMigratesLegacySingleAndRespectsEmptySet() {
        assertEquals(
            setOf("DCIM/Camera"),
            resolveSavedSelectedFolders(
                hasSavedSetKey = false,
                savedSet = null,
                legacySingle = "DCIM/Camera"
            )
        )
        assertEquals(
            emptySet<String>(),
            resolveSavedSelectedFolders(
                hasSavedSetKey = true,
                savedSet = emptySet(),
                legacySingle = "DCIM/Camera"
            )
        )
        assertEquals(
            setOf("DCIM", "Pictures/Tokyo"),
            resolveSavedSelectedFolders(
                hasSavedSetKey = true,
                savedSet = setOf("DCIM", "DCIM/Camera", "Pictures/Tokyo"),
                legacySingle = null
            )
        )
    }
}
