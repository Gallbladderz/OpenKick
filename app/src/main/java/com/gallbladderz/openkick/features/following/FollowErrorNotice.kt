/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.features.following

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.gallbladderz.openkick.R
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException

@Composable
internal fun FollowErrorNotice(errors: Flow<Exception>) {
    val context = LocalContext.current
    LaunchedEffect(context, errors) {
        errors.collect { error ->
            val message = if ((error as? HttpException)?.code() == 429) {
                R.string.rewards_rate_limit
            } else {
                R.string.change_follow_error
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
