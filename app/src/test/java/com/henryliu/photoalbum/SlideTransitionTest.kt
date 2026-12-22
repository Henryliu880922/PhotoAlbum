package com.henryliu.photoalbum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideTransitionTest {

    @Test
    fun unknownOrMissingKeyFallsBackToFade() {
        assertEquals(SlideTransition.FADE, SlideTransition.fromKey(null))
        assertEquals(SlideTransition.FADE, SlideTransition.fromKey("face"))
        assertEquals(SlideTransition.PUSH, SlideTransition.fromKey("push"))
    }

    @Test
    fun keysAreUnique() {
        val keys = SlideTransition.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun randomNeverResolvesToRandomAndUsesSeveralEffects() {
        val picked = (0 until 50).map { SlideTransition.resolve(SlideTransition.RANDOM, it) }
        picked.forEach { assertNotEquals(SlideTransition.RANDOM, it) }
        assertTrue(picked.toSet().size >= 3)
        assertEquals(SlideTransition.ZOOM, SlideTransition.resolve(SlideTransition.ZOOM, 7))
    }

    @Test
    fun directionWrapsAroundCircularList() {
        assertTrue(SlideTransition.isForward(2, 3, 10))
        assertFalse(SlideTransition.isForward(3, 2, 10))
        assertTrue(SlideTransition.isForward(9, 0, 10))
        assertFalse(SlideTransition.isForward(0, 9, 10))
    }
}
