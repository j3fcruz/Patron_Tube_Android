package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.playback.PlayerDisplayMode
import com.patronhubdevs.tube.core.playback.PlayerLayoutPolicy
import com.patronhubdevs.tube.core.playback.PlayerSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerDisplayModeTest {
    @Test fun `standard portrait is 16 by 9 with top bar and info`() {
        val s = PlayerLayoutPolicy.spec(PlayerDisplayMode.NORMAL, landscape = false)
        assertEquals(PlayerSizing.Ratio(16f / 9f), s.sizing)
        assertTrue(s.showTopBar && s.showInfo)
        assertFalse(s.showModeBar || s.hideSystemBars || s.lockLandscape)
    }

    @Test fun `compact portrait is shorter than standard`() {
        val compact = (PlayerLayoutPolicy.spec(PlayerDisplayMode.COMPACT, false).sizing as PlayerSizing.Ratio).aspect
        val standard = (PlayerLayoutPolicy.spec(PlayerDisplayMode.NORMAL, false).sizing as PlayerSizing.Ratio).aspect
        assertTrue(compact > standard) // wider aspect = shorter box
    }

    @Test fun `expanded fills the screen, hides surrounding content, keeps system bars and offers restore`() {
        val s = PlayerLayoutPolicy.spec(PlayerDisplayMode.EXPANDED, false)
        assertEquals(PlayerSizing.Fill, s.sizing)
        assertFalse(s.showTopBar || s.showInfo || s.hideSystemBars)
        assertTrue(s.showModeBar)
    }

    @Test fun `fullscreen hides system bars, locks landscape and still offers an exit control`() {
        for (landscape in listOf(false, true)) {
            val s = PlayerLayoutPolicy.spec(PlayerDisplayMode.FULLSCREEN, landscape)
            assertEquals(PlayerSizing.Fill, s.sizing)
            assertTrue(s.hideSystemBars && s.lockLandscape && s.showModeBar)
            assertFalse(s.showTopBar || s.showInfo)
        }
    }

    @Test fun `landscape non-fullscreen modes all use the whole window with a control strip`() {
        for (m in listOf(PlayerDisplayMode.COMPACT, PlayerDisplayMode.NORMAL, PlayerDisplayMode.EXPANDED)) {
            val s = PlayerLayoutPolicy.spec(m, landscape = true)
            assertEquals(PlayerSizing.Fill, s.sizing)
            assertTrue(s.showModeBar)
            assertFalse(s.hideSystemBars)
        }
    }

    @Test fun `only fullscreen hides system bars and only fullscreen locks orientation`() {
        for (m in PlayerDisplayMode.entries) for (l in listOf(false, true)) {
            val s = PlayerLayoutPolicy.spec(m, l)
            assertEquals(m == PlayerDisplayMode.FULLSCREEN, s.hideSystemBars)
            assertEquals(m == PlayerDisplayMode.FULLSCREEN, s.lockLandscape)
        }
    }

    @Test fun `every mode has a way to change size back`() {
        for (m in PlayerDisplayMode.entries) for (l in listOf(false, true)) {
            val s = PlayerLayoutPolicy.spec(m, l)
            assertTrue("mode $m landscape=$l has neither top bar nor mode bar", s.showTopBar || s.showModeBar)
        }
    }

    @Test fun `back first restores standard from expanded and fullscreen, otherwise leaves`() {
        assertEquals(PlayerDisplayMode.NORMAL, PlayerLayoutPolicy.backTarget(PlayerDisplayMode.EXPANDED))
        assertEquals(PlayerDisplayMode.NORMAL, PlayerLayoutPolicy.backTarget(PlayerDisplayMode.FULLSCREEN))
        assertNull(PlayerLayoutPolicy.backTarget(PlayerDisplayMode.NORMAL))
        assertNull(PlayerLayoutPolicy.backTarget(PlayerDisplayMode.COMPACT))
    }

    @Test fun `labels are the user-facing names`() {
        assertEquals(listOf("Compact", "Standard", "Expanded", "Fullscreen"), PlayerDisplayMode.entries.map { it.label })
    }
}
