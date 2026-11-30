/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardChallengeTest {
    @Test
    fun dailyRewardAndDailyEventKeepSeparateWatchTargetsAndResetWindows() {
        val challenges = parseRewardChallenges(Json.parseToJsonElement(
            """
            {"data":[
              {"id":"event","recurrence":"daily","featured":true,"status":"in_progress",
               "name":"Sunset Reward Case","active_period":{"ends_at":"2026-12-05T00:00:00Z"},
               "window":{"ends_at":"2026-11-29T00:01:00Z"},"condition":{"progress":122.5,"threshold":180}},
              {"id":42,"recurrence":"daily","status":"claimable",
               "window":{"ends_at":"2026-11-29T00:00:00Z"},"condition":{"progress":60,"threshold":60}}
            ]}
            """.trimIndent()
        ))
        val (daily, event) = challenges
        assertTrue(daily.dailyReward)
        assertFalse(event.dailyReward)
        assertEquals("42", daily.window.id)
        assertEquals(0, daily.remainingMinutes)
        assertEquals(58, event.remainingMinutes)
        assertEquals(1f, daily.progress)
        assertEquals(122.5f / 180f, event.progress)
        assertEquals(Instant.parse("2026-11-29T00:00:00Z"), daily.resetsAt)
        assertEquals(Instant.parse("2026-11-29T00:01:00Z"), event.resetsAt)
        assertTrue(daily.canClaim(Instant.parse("2026-11-28T23:59:59Z")))
        assertFalse(daily.canClaim(Instant.parse("2026-11-29T00:00:00Z")))
    }

    @Test
    fun claimedRewardsShowACollectibleOrWatchTimeWithTheLevelBadge() {
        val (daily, event) = parseRewardChallenges(Json.parseToJsonElement(
            """
            {"data":[
              {"id":"daily","recurrence":"daily","status":"claimed",
               "animations":{"idle_url":"https://static.kick.com/rewards/daily-rewards/idle"},
               "winner":{"rarity":"common",
                 "card_url":"https://ext.cdn.kick.com/chat/emotes/cards/Example_Emote_Common_card_abc.png",
                 "thumbnail_url":"https://ext.cdn.kick.com/chat/emotes/shields/Example_Emote_Common_shield_abc.png"}},
              {"id":"event","recurrence":"daily","featured":true,"status":"claimed",
               "animations":{"idle_url":"https://static.kick.com/rewards/gta-vi-2611/idle"},
               "winner":{"thumbnail_url":"https://ext.cdn.kick.com/placeholder/placeholderxp.png",
                 "watch_time":{"watch_time_minutes":360,"next_level_badge":{
                   "image_url":"https://ext.cdn.kick.com/chat/badges/30_example.png","metadata":{"level":30}}}}}
            ]}
            """.trimIndent()
        ))

        assertEquals("Example Emote", daily.winner?.displayName)
        assertEquals("common", daily.winner?.rarity)
        assertEquals("https://ext.cdn.kick.com/chat/emotes/shields/Example_Emote_Common_shield_abc.png", daily.winner?.imageUrl)
        assertEquals("https://static.kick.com/rewards/gta-vi-2611/idle", event.idleArtworkUrl)
        assertEquals("https://ext.cdn.kick.com/chat/badges/30_example.png", event.winner?.imageUrl)
        assertEquals(360, event.winner?.watchTime?.minutes)
        assertEquals(30, event.winner?.watchTime?.level)
        assertEquals(1f, event.progress)
    }

    @Test
    fun eventEndingAtResetShowsNoNextWindowAndKeepsWinner() {
        val event = parseRewardChallenges(Json.parseToJsonElement(
            """
            [{"id":"event","recurrence":"daily","status":"claimed",
              "window":{"ends_at":"2026-11-29T00:00:00Z"},
              "active_period":{"ends_at":"2026-11-29T00:00:00Z"},
              "winner":{"emote_name":"Hello","rarity":"rare"}}]
            """.trimIndent()
        )).single()

        assertFalse(event.dailyReward)
        assertNull(event.resetsAt)
        assertNull(event.remainingMinutes)
        assertEquals("Hello", event.winner?.displayName)
        assertEquals("rare", event.winner?.rarity)
        assertFalse(event.canClaim(Instant.parse("2026-11-28T12:00:00Z")))
    }
}
