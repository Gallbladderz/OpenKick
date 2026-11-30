/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.chat

import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.api.ChatEmotesApi
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KickEmoteCatalogTest {
    @Test
    fun reusesCatalogPerChannelUntilItExpiresOrTheAccountChanges() = runBlocking {
        val api = FakeApi()
        var now = 0L
        val catalog = KickEmoteCatalog(api) { now }

        assertEquals("Wave", catalog.load("one", 1).single().emotes.single().name)
        catalog.load("one", 1)
        catalog.load("two", 1)
        now += 10 * 60 * 1000L
        catalog.load("one", 1)
        catalog.load("one", 2)

        assertEquals(listOf("one" to 1L, "two" to 1L, "one" to 1L, "one" to 2L), api.requests)
    }

    @Test
    fun cachesFallbackCatalog() = runBlocking {
        val api = FakeApi().apply { primary = JsonArray(emptyList()) }
        val catalog = KickEmoteCatalog(api) { 0L }

        repeat(2) {
            assertEquals("Wave", catalog.load("one", 1).single().emotes.single().name)
        }

        assertEquals(1, api.requests.size)
        assertEquals(1, api.fallbackRequests)
    }

    @Test
    fun retriesAfterFailedFetch() = runBlocking {
        val api = FakeApi().apply { offline = true }
        val catalog = KickEmoteCatalog(api) { 0L }
        val failed = runCatching { catalog.load("one", 1) }
        assertTrue(failed.exceptionOrNull() is IOException)

        api.offline = false
        assertTrue(catalog.load("one", 1).isNotEmpty())
        assertEquals(2, api.requests.size)
    }

    private class FakeApi : ChatEmotesApi {
        private val payload = Json.parseToJsonElement("""[{"id":"7","name":"Wave"}]""")
        val requests = mutableListOf<Pair<String, Long>>()
        var primary = payload
        var fallbackRequests = 0
        var offline = false

        override suspend fun getChannelEmotes(channel: String, session: KickSessionGeneration): JsonElement {
            requests += channel to session.value
            if (offline) throw IOException("offline")
            return primary
        }

        override suspend fun getChannelEmotesV2(channel: String, session: KickSessionGeneration): JsonElement {
            fallbackRequests++
            if (offline) throw IOException("offline")
            return payload
        }
    }
}
