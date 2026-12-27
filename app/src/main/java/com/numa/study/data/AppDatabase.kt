package com.numa.study.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Removed::class,
        NoteEntity::class,
        Practice::class,
        CategoryEntity::class,
        UsageIntervalEntity::class,
        ActivityRecordEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun removedDao(): RemovedDao
    abstract fun noteDao(): NoteDao
    abstract fun practiceDao(): PracticeDao
    abstract fun categoryDao(): CategoryDao
    abstract fun usageIntervalDao(): UsageIntervalDao
    abstract fun activityRecordDao(): ActivityRecordDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "numa.db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        object : Migration(6,7) {
                            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                                db.execSQL("ALTER TABLE notes ADD COLUMN modified INTEGER NOT NULL DEFAULT 0")
                                db.execSQL("CREATE TABLE practice (id TEXT NOT NULL PRIMARY KEY, noteId TEXT NOT NULL, drawnAt INTEGER NOT NULL, reviewedAt INTEGER, FOREIGN KEY(noteId) REFERENCES notes(id) ON DELETE CASCADE)")
                                db.execSQL("CREATE INDEX index_practice_noteId ON practice(noteId)")
                            }
                        },
                        object : Migration(5, 6) {
                            override fun migrate(db: SupportSQLiteDatabase) {
                                db.execSQL("CREATE TABLE IF NOT EXISTS removed (kind TEXT NOT NULL, id TEXT NOT NULL, PRIMARY KEY(kind, id))")
                            }
                        },
                    )
                    .build()
                    .also { instance = it }
            }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS categories (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        colorArgb INTEGER NOT NULL,
                        createdAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_categories_name ON categories(name)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_app_usage (
                        dayEpoch INTEGER NOT NULL,
                        packageName TEXT NOT NULL,
                        appLabel TEXT NOT NULL,
                        foregroundMillis INTEGER NOT NULL,
                        collectedAtEpochMillis INTEGER NOT NULL,
                        deviceId TEXT NOT NULL,
                        PRIMARY KEY(dayEpoch, packageName, deviceId)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 2 cached totalTimeInForeground, which can include foreground services.
                // Those rows are not trustworthy screen-visible intervals, so discard them.
                db.execSQL("DROP TABLE IF EXISTS daily_app_usage")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS usage_intervals (
                        deviceId TEXT NOT NULL,
                        packageName TEXT NOT NULL,
                        appLabel TEXT NOT NULL,
                        startMillis INTEGER NOT NULL,
                        endMillis INTEGER NOT NULL,
                        collectedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(deviceId, packageName, startMillis, endMillis)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS activity_records (
                        id TEXT NOT NULL,
                        packageName TEXT,
                        appLabel TEXT NOT NULL,
                        description TEXT NOT NULL,
                        purpose TEXT NOT NULL,
                        startMillis INTEGER NOT NULL,
                        endMillis INTEGER,
                        createdAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 4 allowed arbitrary durations which could exceed real usage.
                // Purpose annotations must now be attached to an actual interval.
                db.execSQL("DELETE FROM activity_records")
            }
        }
    }
}

