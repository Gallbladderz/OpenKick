/*
 * SPDX-FileCopyrightText: 2026 Gallbladderz
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.gallbladderz.openkick.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [FollowedEntity::class, DownloadEntity::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun followsDao(): FollowsDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS downloads (
                        id TEXT NOT NULL PRIMARY KEY, mediaType TEXT NOT NULL, sourceId TEXT NOT NULL,
                        title TEXT NOT NULL, channelName TEXT NOT NULL, thumbnailUrl TEXT NOT NULL,
                        qualityLabel TEXT NOT NULL, qualityKey TEXT, startSec INTEGER, endSec INTEGER,
                        filePath TEXT, fileSizeBytes INTEGER NOT NULL, status TEXT NOT NULL,
                        progress INTEGER NOT NULL, errorMessage TEXT, createdAt INTEGER NOT NULL,
                        workId TEXT NOT NULL
                    )
                """.trimIndent())
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN channelId INTEGER")
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatStartedAt TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatStatus TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatProgress INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatWorkId TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN trimOffsetMs INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatStartMs INTEGER")
                db.execSQL("ALTER TABLE downloads ADD COLUMN chatEndMs INTEGER")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN durationSec INTEGER")
                db.execSQL("ALTER TABLE downloads ADD COLUMN channelAvatarUrl TEXT")
            }
        }
    }
}
