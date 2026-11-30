/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.core.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.domain.DomainError
import retrofit2.HttpException
import java.io.IOException

sealed class UiText {
    data class DynamicString(val value: String) : UiText()
    class StringResource(
        @StringRes val resId: Int,
        vararg val args: Any
    ) : UiText()

    @Composable
    fun asString(): String {
        return when (this) {
            is DynamicString -> value
            is StringResource -> stringResource(resId, *args)
        }
    }

    fun asString(context: Context): String {
        return when (this) {
            is DynamicString -> value
            is StringResource -> context.getString(resId, *args)
        }
    }
}

internal fun Throwable.toUiError(@StringRes fallback: Int = R.string.unknown_error): UiText = when (this) {
    is DomainError.NetworkError, is IOException -> UiText.StringResource(R.string.network_error)
    is DomainError.OfflineError -> UiText.StringResource(R.string.following_offline)
    is DomainError.EmptyResult -> UiText.StringResource(R.string.no_search_results)
    is DomainError.MissingChannelId -> UiText.StringResource(R.string.missing_channel_id)
    is DomainError.MissingPlaybackUrl -> UiText.StringResource(R.string.missing_playback_url)
    is DomainError.ApiError -> status?.let { UiText.StringResource(R.string.http_error, it) }
        ?: UiText.StringResource(R.string.load_error)
    is HttpException -> UiText.StringResource(R.string.http_error, code())
    else -> UiText.StringResource(fallback)
}
