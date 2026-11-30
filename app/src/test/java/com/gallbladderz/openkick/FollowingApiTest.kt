/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick

import com.gallbladderz.openkick.core.network.api.FollowingApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit

class FollowingApiTest {
    @Test
    fun followAcceptsSuccessfulResponsesWithoutRequiringJson() = runBlocking {
        for ((status, body) in listOf(200 to "", 200 to """{"success":true}""", 204 to "")) {
            val response = followingApi(status, body).follow("example")

            assertTrue(response.isSuccessful)
            val request = response.raw().request
            assertEquals("POST", request.method)
            assertEquals("/api/v2/channels/example/follow", request.url.encodedPath)
            assertEquals("web", request.header("X-App-Platform"))
            assertEquals(0L, request.body?.contentLength() ?: 0L)
        }
    }

    @Test
    fun unfollowAcceptsNoContent() = runBlocking {
        val response = followingApi(204).unfollow("example")
        assertTrue(response.isSuccessful)
        assertEquals("DELETE", response.raw().request.method)
    }

    @Test
    fun followPreservesHttpErrorStatus() = runBlocking {
        followingApi(403).follow("example").let { response ->
            response.errorBody()?.close()
            assertEquals(403, response.code())
        }
    }

    private fun followingApi(status: Int, body: String = ""): FollowingApi {
        val jsonMediaType = "application/json".toMediaType()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(status)
                    .message("Test response")
                    .body(body.toResponseBody(jsonMediaType))
                    .build()
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://kick.com/")
            .client(client)
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory(jsonMediaType))
            .build()
            .create(FollowingApi::class.java)
    }
}
