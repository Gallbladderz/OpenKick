/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gallbladderz.openkick.core.auth.OAuthTokens
import com.gallbladderz.openkick.core.auth.SessionManager
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StreamNotificationStateTest {
    @Test
    fun liveTransitionsSurviveReloadAndResetWithTheAccount() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "stream-notification-test-${UUID.randomUUID()}-"
        val context = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this

            override fun getSharedPreferences(name: String, mode: Int) =
                target.getSharedPreferences(prefix + name, mode)
        }
        val account = OAuthTokens("fixture-access", "fixture-refresh", Long.MAX_VALUE)
        try {
            val original = SessionManager(context)
            original.saveTokens(account, newSession = true)
            assertTrue(original.recordNotificationLiveChannels(original.sessionGeneration.value, emptySet(), emptySet()).isEmpty())

            val reloaded = SessionManager(context)
            val generation = reloaded.sessionGeneration.value
            val channel = setOf("streamer")
            assertEquals(channel, reloaded.recordNotificationLiveChannels(generation, channel, emptySet()))
            assertTrue(reloaded.recordNotificationLiveChannels(generation, emptySet(), channel).isEmpty())
            assertTrue(reloaded.recordNotificationLiveChannels(generation, channel, emptySet()).isEmpty())
            assertTrue(reloaded.recordNotificationLiveChannels(generation, emptySet(), emptySet()).isEmpty())
            assertEquals(channel, reloaded.recordNotificationLiveChannels(generation, channel, emptySet()))

            reloaded.saveTokens(account.copy(accessToken = "other-fixture"), newSession = true)
            assertTrue(reloaded.recordNotificationLiveChannels(generation, setOf("stale"), emptySet()).isEmpty())
            val nextGeneration = reloaded.sessionGeneration.value
            assertTrue(reloaded.recordNotificationLiveChannels(nextGeneration, channel, emptySet()).isEmpty())
            reloaded.signOut()
            assertTrue(reloaded.recordNotificationLiveChannels(nextGeneration, setOf("stale"), emptySet()).isEmpty())
        } finally {
            target.deleteSharedPreferences(prefix + "openkick_session")
        }
    }
}
