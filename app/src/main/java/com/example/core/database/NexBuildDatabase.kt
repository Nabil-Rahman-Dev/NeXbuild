package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        SnapshotEntity::class,
        BuildRecordEntity::class,
        ArtifactEntity::class,
        AiMessageEntity::class,
        RuntimeComponentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NexBuildDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun buildRecordDao(): BuildRecordDao
    abstract fun artifactDao(): ArtifactDao
    abstract fun aiMessageDao(): AiMessageDao
    abstract fun runtimeComponentDao(): RuntimeComponentDao

    companion object {
        @Volatile
        private var INSTANCE: NexBuildDatabase? = null

        fun getInstance(context: Context): NexBuildDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexBuildDatabase::class.java,
                    "nexbuild_studio.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
