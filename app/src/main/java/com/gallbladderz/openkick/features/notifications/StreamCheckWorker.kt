/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick.features.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.gallbladderz.openkick.MainActivity
import com.gallbladderz.openkick.R
import com.gallbladderz.openkick.core.auth.AppMode
import com.gallbladderz.openkick.core.auth.SessionManager
import com.gallbladderz.openkick.core.data.local.FollowType
import com.gallbladderz.openkick.core.data.local.FollowsDao
import com.gallbladderz.openkick.core.datastore.SettingsRepository
import com.gallbladderz.openkick.core.network.dto.RemoteFollowedChannel
import com.gallbladderz.openkick.features.following.FollowingRepository
import com.gallbladderz.openkick.navigation.OpenLiveNotificationAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

class StreamCheckWorker(
    private val context: Context,
    workerParams: WorkerParameters,
    private val followsDao: FollowsDao,
    private val followingRepository: FollowingRepository,
    private val session: SessionManager,
    private val settings: SettingsRepository
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val generation = session.sessionGeneration.value
        return try {
            val notify = settings.notificationsEnabledFlow.first()
            when (session.mode.value) {
                AppMode.AUTHENTICATED -> checkRemoteStreamers(generation, notify)
                AppMode.AUTONOMOUS -> checkLocalStreamers(generation, notify)
                AppMode.UNDECIDED -> Unit
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private suspend fun checkRemoteStreamers(generation: Long, notify: Boolean) {
        val live = mutableMapOf<String, RemoteFollowedChannel>()
        val unchecked = mutableSetOf<String>()
        for (channel in followingRepository.refreshFollowedStreamers(generation)) {
            if (!isCurrentSession(generation, AppMode.AUTHENTICATED)) return
            val slug = channel.slug.lowercase()
            when (channel.isLive) {
                true -> live[slug] = channel
                false -> Unit
                null -> {
                    val details = followingRepository.fetchChannelDetails(channel.slug).getOrNull()
                    delay(1_500)
                    when {
                        details == null -> unchecked += slug
                        details.isLive -> live[slug] = channel.copy(
                            username = details.username,
                            sessionTitle = details.streamTitle
                        )
                    }
                }
            }
        }
        val started = session.recordNotificationLiveChannels(generation, live.keys, unchecked)
        if (!notify) return
        for (slug in started) {
            if (!isCurrentSession(generation, AppMode.AUTHENTICATED)) return
            val channel = live.getValue(slug)
            sendNotification(channel.username.ifBlank { channel.slug }, channel.sessionTitle, channel.slug)
        }
    }

    private suspend fun checkLocalStreamers(generation: Long, notify: Boolean) {
        for (entity in followingRepository.localStreamers().first()) {
            if (!isCurrentSession(generation, AppMode.AUTONOMOUS)) return
            val result = followingRepository.fetchChannelDetails(entity.slug)
            delay(1_500)
            if (!isCurrentSession(generation, AppMode.AUTONOMOUS)) return
            val details = result.getOrNull() ?: continue

            if (notify && details.isLive && !entity.isLive) {
                sendNotification(details.username, details.streamTitle, details.slug)
            }

            if (details.isLive != entity.isLive) {
                followsDao.updateLiveStatus(entity.slug, FollowType.STREAMER, details.isLive)
            }
        }
    }

    private fun isCurrentSession(generation: Long, mode: AppMode): Boolean =
        session.sessionGeneration.value == generation && session.mode.value == mode

    private fun sendNotification(username: String, title: String, slug: String) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val channelId = "openkick_streams"
        val notificationManager = NotificationManagerCompat.from(context)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                context.getString(R.string.live_streams_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }

        val link = Uri.Builder().scheme("openkick").authority("live").appendPath(slug).build()
        val intent = Intent(OpenLiveNotificationAction, link, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent =
            PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stream_notification)
            .setContentTitle(context.getString(R.string.user_is_live, username))
            .setContentText(title.ifBlank { applicationContext.getString(R.string.untitled) })
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(slug.hashCode(), notification)
    }
}
