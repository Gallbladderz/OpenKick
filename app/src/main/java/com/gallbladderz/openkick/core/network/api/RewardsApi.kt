/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.api

import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.dto.RewardAccountLevel
import com.gallbladderz.openkick.core.network.dto.RewardAccountResponse
import com.gallbladderz.openkick.core.network.dto.RewardStreak
import com.gallbladderz.openkick.core.network.dto.RewardStreakWindowSize
import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal interface RewardsApi {
    @Headers("X-App-Platform: web")
    @GET("api/v1/gamification/challenges")
    suspend fun challenges(@Tag session: KickSessionGeneration): JsonElement

    @Headers("X-App-Platform: web")
    @GET("api/v1/gamification/user/level")
    suspend fun level(@Tag session: KickSessionGeneration): RewardAccountResponse<RewardAccountLevel>

    @Headers("X-App-Platform: web")
    @GET("api/v1/gamification/streak")
    suspend fun streak(
        @Tag session: KickSessionGeneration,
        @Query("window_size") windowSize: Int = RewardStreakWindowSize
    ): RewardAccountResponse<RewardStreak>

    @Headers("X-App-Platform: web", "Content-Type: application/json")
    @POST("api/v1/gamification/challenges/{id}/claim")
    suspend fun claim(
        @Path("id") id: String,
        @Tag session: KickSessionGeneration
    ): Response<ResponseBody>
}
