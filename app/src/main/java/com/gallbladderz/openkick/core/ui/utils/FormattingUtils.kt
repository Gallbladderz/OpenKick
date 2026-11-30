/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.core.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.gallbladderz.openkick.R
import kotlin.math.roundToInt

@Composable
fun formatViews(views: Int, trimWholeThousands: Boolean = false): String {
    val tenthsOfThousands = (views / 100.0).roundToInt()
    return when {
        views >= 1_000_000 -> stringResource(R.string.viewers_millions, views / 1_000_000.0)
        views >= 1_000 && trimWholeThousands && tenthsOfThousands % 10 == 0 ->
            stringResource(R.string.viewers_whole_thousands, tenthsOfThousands / 10)
        views >= 1_000 -> stringResource(R.string.viewers_thousands, views / 1_000.0)
        else -> views.toString()
    }
}

fun formatVideoDuration(rawDuration: Long): String {
    val totalSeconds = if (rawDuration > 86_400) rawDuration / 1000 else rawDuration
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

fun formatTime(timeMs: Long): String {
    val totalSeconds = timeMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
