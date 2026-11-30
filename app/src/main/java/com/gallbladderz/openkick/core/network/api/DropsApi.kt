/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.network.api

import com.gallbladderz.openkick.core.network.KickSessionGeneration
import com.gallbladderz.openkick.core.network.dto.DropCampaign
import com.gallbladderz.openkick.core.network.dto.DropClaim
import com.gallbladderz.openkick.core.network.dto.DropResponse
import com.gallbladderz.openkick.core.network.dto.RewardInventory
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Tag

internal interface DropsApi {
    @Headers("X-App-Platform: web")
    @GET("api/v1/drops/campaigns")
    suspend fun campaigns(): DropResponse<List<DropCampaign>>

    @Headers("X-App-Platform: web")
    @GET("api/v1/drops/progress")
    suspend fun progress(@Tag session: KickSessionGeneration): DropResponse<List<DropCampaign>>

    @Headers("X-App-Platform: web")
    @GET("api/v2/rewards")
    suspend fun inventory(@Tag session: KickSessionGeneration): DropResponse<RewardInventory>

    @Headers("X-App-Platform: web")
    @POST("api/v1/drops/claim")
    suspend fun claim(@Tag session: KickSessionGeneration, @Body claim: DropClaim): Response<ResponseBody>
}
