/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.rewards

import com.gallbladderz.openkick.core.network.dto.RewardLevelBadge
import java.time.Instant
import java.time.format.DateTimeParseException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.math.ceil

internal enum class RewardStatus { IN_PROGRESS, CLAIMABLE, CLAIMED, UNKNOWN }

internal data class RewardWindow(val id: String, val endsAt: Instant?)

internal data class RewardChallenge(
    val window: RewardWindow,
    val name: String?,
    val dailyReward: Boolean,
    val repeatsDaily: Boolean,
    val eventEndsAt: Instant?,
    val status: RewardStatus,
    val watchedMinutes: Double?,
    val requiredMinutes: Double?,
    val winner: RewardWinner?,
    val idleArtworkUrl: String?
) {
    val remainingMinutes: Int?
        get() = requiredMinutes?.let { required ->
            watchedMinutes?.let { ceil((required - it).coerceAtLeast(0.0)).toInt() }
        }

    val progress: Float?
        get() = when (status) {
            RewardStatus.CLAIMABLE, RewardStatus.CLAIMED -> 1f
            else -> requiredMinutes?.takeIf { it > 0 }?.let { required ->
                watchedMinutes?.let { (it / required).coerceIn(0.0, 1.0).toFloat() }
            }
        }

    fun isExpired(now: Instant): Boolean =
        window.endsAt?.let { it <= now } == true || eventEndsAt?.let { it <= now } == true

    fun canClaim(now: Instant): Boolean = status == RewardStatus.CLAIMABLE && !isExpired(now)

    val resetsAt: Instant?
        get() = window.endsAt?.takeIf { repeatsDaily && (eventEndsAt == null || it < eventEndsAt) }
}

@Serializable
internal data class RewardWinner(
    private val name: String? = null,
    private val title: String? = null,
    @SerialName("emote_name") private val emoteName: String? = null,
    private val label: String? = null,
    val rarity: String? = null,
    @SerialName("thumbnail_url") private val thumbnailUrl: String? = null,
    @SerialName("card_url") private val cardUrl: String? = null,
    @SerialName("watch_time") val watchTime: RewardWatchTime? = null
) {
    val displayName: String?
        get() = listOf(name, title, emoteName, label).firstOrNull { !it.isNullOrBlank() }
            ?: cardUrl.kickArtworkUrl()?.toHttpUrlOrNull()?.pathSegments?.lastOrNull()?.let { filename ->
                rewardCardName.matchEntire(filename)?.groupValues?.get(1)?.replace('_', ' ')
            }

    val imageUrl: String?
        get() = watchTime?.badgeImageUrl ?: thumbnailUrl.kickArtworkUrl() ?: cardUrl.kickArtworkUrl()
}

private val rewardCardName = Regex("(.+?)_[A-Za-z]+_card_.+")

@Serializable
internal data class RewardWatchTime(
    @SerialName("watch_time_minutes") val minutes: Int? = null,
    @SerialName("next_level_badge") private val nextLevelBadge: RewardLevelBadge? = null
) {
    val badgeImageUrl: String? get() = nextLevelBadge?.imageUrl.kickArtworkUrl()
    val level: Int? get() = nextLevelBadge?.metadata?.level
}

internal fun String?.kickArtworkUrl(): String? = this?.toHttpUrlOrNull()
    ?.takeIf { it.isHttps && it.host in setOf("ext.cdn.kick.com", "static.kick.com", "files.kick.com") }
    ?.toString()

@Serializable
private data class ChallengeResponse(
    val id: JsonPrimitive,
    val name: String? = null,
    val recurrence: String? = null,
    val status: String? = null,
    val condition: ChallengeCondition? = null,
    val window: ChallengePeriod? = null,
    val featured: Boolean = false,
    @SerialName("active_period") val activePeriod: ChallengePeriod? = null,
    val winner: RewardWinner? = null,
    val animations: ChallengeAnimations? = null
)

@Serializable
private data class ChallengeAnimations(@SerialName("idle_url") val idleUrl: String? = null)

@Serializable
private data class ChallengeCondition(val progress: Double? = null, val threshold: Double? = null)

@Serializable
private data class ChallengePeriod(@SerialName("ends_at") val endsAt: String? = null)

private val challengeJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

internal fun parseRewardChallenges(payload: JsonElement): List<RewardChallenge> {
    val entries = when (payload) {
        is JsonArray -> payload
        is JsonObject -> (payload["data"] as? JsonArray) ?: (payload["challenges"] as? JsonArray)
        else -> null
    } ?: throw SerializationException("Missing Kick reward challenges")

    return entries.mapNotNull { entry ->
        if (entry == JsonNull) return@mapNotNull null
        val challenge = challengeJson.decodeFromJsonElement<ChallengeResponse>(entry)
        val id = challenge.id.takeUnless { it == JsonNull }?.content?.takeIf { it.isNotBlank() }
            ?: throw SerializationException("Missing Kick reward challenge ID")
        val repeatsDaily = challenge.recurrence == "daily"
        RewardChallenge(
            window = RewardWindow(id, challenge.window?.endsAt.toInstantOrNull()),
            name = challenge.name?.takeIf { it.isNotBlank() },
            dailyReward = repeatsDaily && !challenge.featured && challenge.activePeriod == null,
            repeatsDaily = repeatsDaily,
            eventEndsAt = challenge.activePeriod?.endsAt.toInstantOrNull(),
            status = when (challenge.status) {
                "in_progress" -> RewardStatus.IN_PROGRESS
                "claimable" -> RewardStatus.CLAIMABLE
                "claimed" -> RewardStatus.CLAIMED
                else -> RewardStatus.UNKNOWN
            },
            watchedMinutes = challenge.condition?.progress?.takeIf { it.isFinite() && it >= 0 },
            requiredMinutes = challenge.condition?.threshold?.takeIf { it.isFinite() && it >= 0 },
            winner = challenge.winner,
            idleArtworkUrl = challenge.animations?.idleUrl.kickArtworkUrl()
        )
    }.distinctBy { it.window }.sortedByDescending { it.dailyReward }
}

private fun String?.toInstantOrNull(): Instant? = try {
    this?.let(Instant::parse)
} catch (_: DateTimeParseException) {
    null
}
