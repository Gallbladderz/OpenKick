/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.player.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullscreenChatTest {

    @Test
    fun fullscreenChatShownOnlyInFullscreenWithChat() {
        assertTrue(shouldShowFullscreenChat(isFullscreen = true, hasChat = true))
        assertFalse(shouldShowFullscreenChat(isFullscreen = true, hasChat = false))
        assertFalse(shouldShowFullscreenChat(isFullscreen = false, hasChat = true))
        assertFalse(shouldShowFullscreenChat(isFullscreen = false, hasChat = false))
    }

    @Test
    fun fullscreenChatWidthMatchesLivePlayer() {
        // Same 35% side panel as the live player's fullscreen chat.
        assertEquals(0.35f, FULLSCREEN_CHAT_WIDTH_FRACTION)
        assertTrue(FULLSCREEN_CHAT_WIDTH_FRACTION > 0f)
        assertTrue(FULLSCREEN_CHAT_WIDTH_FRACTION < 0.5f)
    }
}
