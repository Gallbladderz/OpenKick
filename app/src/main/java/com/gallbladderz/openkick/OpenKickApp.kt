/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */



package com.gallbladderz.openkick

import android.app.Application
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.gallbladderz.openkick.di.appModule
import com.gallbladderz.openkick.features.notifications.StreamCheckWorker
import okhttp3.OkHttpClient
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.startKoin
import java.util.concurrent.TimeUnit

class OpenKickApp : Application(), ImageLoaderFactory {
    internal val emoteImageLoader: ImageLoader by lazy {
        imageLoaderBuilder()
            .memoryCache { MemoryCache.Builder(this).maxSizeBytes(8 * 1024 * 1024).build() }
            .diskCache {
                DiskCache.Builder().directory(cacheDir.resolve("emote_images"))
                    .maxSizeBytes(64L * 1024 * 1024).build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@OpenKickApp)
            workManagerFactory()
            modules(appModule)
        }

        setupStreamNotifications()
    }

    private fun setupStreamNotifications() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = PeriodicWorkRequestBuilder<StreamCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "StreamCheckWork",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    override fun newImageLoader(): ImageLoader = imageLoaderBuilder()
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache {
            DiskCache.Builder().directory(cacheDir.resolve("image_cache"))
                .maxSizePercent(0.05).build()
        }
        .crossfade(true)
        .build()

    private fun imageLoaderBuilder(): ImageLoader.Builder =
        ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .okHttpClient { get<OkHttpClient>() }
}
