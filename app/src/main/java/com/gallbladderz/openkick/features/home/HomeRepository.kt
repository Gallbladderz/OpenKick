/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.home


import com.gallbladderz.openkick.core.data.mapper.toUiModel
import com.gallbladderz.openkick.core.data.repository.ClipRepository
import com.gallbladderz.openkick.core.domain.model.ClipUiModel
import com.gallbladderz.openkick.core.domain.model.StreamUiModel
import com.gallbladderz.openkick.core.domain.toDomainError
import com.gallbladderz.openkick.core.network.api.KickApiService
import com.gallbladderz.openkick.core.network.dto.HomeLivestreamItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HomeRepository(
    private val apiService: KickApiService,
    private val clipRepository: ClipRepository
) {

    suspend fun fetchLivestreams(
        cursor: String? = null,
        sort: String = "viewer_count_desc",
        languages: Set<String> = emptySet()
    ): Result<Pair<List<StreamUiModel>, String?>> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getHomeLivestreams(
                cursor = cursor,
                sort = sort,
                languages = if (languages.isEmpty()) null else languages.toList()
            )

            val uiModels = response.data?.livestreams?.mapNotNull { it.toDomain() } ?: emptyList()

            val nextCursor = response.data?.pagination?.nextCursor

            Result.success(Pair(uiModels, if (nextCursor.isNullOrBlank()) null else nextCursor))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e.toDomainError())
        }
    }

    suspend fun fetchTopClips(cursor: String? = null): Result<Pair<List<ClipUiModel>, String?>> =
        withContext(Dispatchers.IO) {
            try {
                val response = apiService.getTopClips(cursor = cursor)
                val uiModels = response.actualClips.distinctBy { it.id }.map { it.toUiModel() }
                val nextCursor = response.actualCursor

                Result.success(Pair(uiModels, if (nextCursor.isNullOrBlank()) null else nextCursor))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e.toDomainError())
            }
        }
}

fun HomeLivestreamItem.toDomain(): StreamUiModel {
    val stream = this.actualStream
    val slug = stream.channel?.slug ?: stream.channel?.username.orEmpty()
    return StreamUiModel(
        id = stream.id ?: "0",
        streamerName = slug,
        title = stream.sessionTitle,
        viewers = stream.viewerCount,
        category = stream.category?.name.orEmpty(),
        categorySlug = stream.category?.slug ?: "",
        thumbnailUrl = stream.thumbnail?.finalUrl ?: "",
        avatarUrl = stream.channel?.profilePic.orEmpty(),
        displayName = stream.channel?.username?.takeIf { it.isNotBlank() } ?: slug
    )
}
