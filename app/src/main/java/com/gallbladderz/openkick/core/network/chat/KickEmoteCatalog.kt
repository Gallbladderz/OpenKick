/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.chat

import android.os.SystemClock
import com.gallbladderz.openkick.core.domain.chat.ChatEmoteSet
import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.api.ChatEmotesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement

internal class KickEmoteCatalog(
    private val api: ChatEmotesApi,
    private val nowMillis: () -> Long = SystemClock::elapsedRealtime
) {
    private data class Entry(val sets: List<ChatEmoteSet>, val loadedAt: Long)

    private val lock = Mutex()
    private val channels = LinkedHashMap<String, Entry>(MAX_CHANNELS, 0.75f, true)
    private var generation: Long? = null

    suspend fun load(channel: String, sessionGeneration: Long): List<ChatEmoteSet> = lock.withLock {
        if (generation != sessionGeneration) {
            channels.clear()
            generation = sessionGeneration
        }
        channels[channel]?.let { entry ->
            if (nowMillis() - entry.loadedAt < CACHE_TTL_MILLIS) return@withLock entry.sets
            channels.remove(channel)
        }

        val session = KickSessionGeneration(sessionGeneration)
        val requests = listOf<suspend () -> JsonElement>(
            { api.getChannelEmotes(channel, session) },
            { api.getChannelEmotesV2(channel, session) }
        )
        var firstError: Exception? = null
        for (request in requests) {
            val sets = try {
                ChatEmotePayload.parse(request())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (firstError == null) firstError = error
                continue
            }
            currentCoroutineContext().ensureActive()
            if (sets.isNotEmpty()) return@withLock cache(channel, sets)
        }
        firstError?.let { throw it }
        cache(channel, emptyList())
    }

    private fun cache(channel: String, sets: List<ChatEmoteSet>): List<ChatEmoteSet> {
        channels[channel] = Entry(sets, nowMillis())
        if (channels.size > MAX_CHANNELS) channels.remove(channels.keys.first())
        return sets
    }

    private companion object {
        const val MAX_CHANNELS = 32
        const val CACHE_TTL_MILLIS = 10 * 60 * 1000L
    }
}
