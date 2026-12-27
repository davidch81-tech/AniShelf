package dev.davidhua.anishelf.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        EntryEntity::class,
        EpisodeNoteEntity::class,
        CategoryEntity::class,
        EntryCategoryCrossRef::class,
        EpisodeFavoriteEntity::class,
        EpisodeWatch::class,
    ],
    version = 19,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun episodeNoteDao(): EpisodeNoteDao
    abstract fun categoryDao(): CategoryDao
    abstract fun episodeFavoriteDao(): EpisodeFavoriteDao

    abstract fun episodeWatchDao(): EpisodeWatchDao

    companion object {
        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN notesEditedAt INTEGER")
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE episode_watch (
                    entryId INTEGER NOT NULL, season INTEGER NOT NULL, number INTEGER NOT NULL,
                    watched INTEGER NOT NULL, updatedAt INTEGER NOT NULL,
                    PRIMARY KEY(entryId, season, number),
                    FOREIGN KEY(entryId) REFERENCES entries(id) ON DELETE CASCADE
                )""")
            }
        }

        internal const val FILE_NAME = "anishelf.db"
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN airReminderMuted INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN airReminderLeadMinutes INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN isRewatching INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN rewatchCount INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN tmdbSeasonId INTEGER")
            }
        }

        /** v1 → v2：补 TMDb 详情字段，不动已有数据。 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN voteAverage REAL")
                db.execSQL("ALTER TABLE entries ADD COLUMN runtimeMinutes INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN creditsJson TEXT")
                db.execSQL("ALTER TABLE entries ADD COLUMN episodesJson TEXT")
                db.execSQL("ALTER TABLE entries ADD COLUMN seriesStatus TEXT")
                db.execSQL("ALTER TABLE entries ADD COLUMN metadataFetchedAt INTEGER")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN productionCompaniesJson TEXT")
            }
        }

        /** v14 → v15：详情拉取时使用的语言，用来在切语言后自动刷新。 */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN metadataLang TEXT")
            }
        }

        /** v13 → v14：未来若干周的播出排期（TVmaze episodes）。 */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN upcomingAirJson TEXT")
            }
        }

        /** v12 → v13：分集收藏。 */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS episode_favorites (" +
                        "entryId INTEGER NOT NULL, " +
                        "seasonNumber INTEGER NOT NULL, " +
                        "episodeNumber INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(entryId, seasonNumber, episodeNumber))",
                )
            }
        }

        /** v11 → v12：下一集开播的绝对时间（TVmaze 提供）。 */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN nextAirAtMillis INTEGER")
            }
        }

        /** v10 → v11：按季保存观看进度。 */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN seasonProgressJson TEXT")
            }
        }

        /** v9 → v10：TMDb 标语（tagline）。 */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN tagline TEXT")
            }
        }

        /** v8 → v9：条目级的开播提醒订阅。 */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN airReminder INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v7 → v8：存 TMDb 类型（genres）。 */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN genresJson TEXT")
            }
        }

        /** v6 → v7：多季支持，存每一季的概要。 */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN seasonsJson TEXT")
            }
        }

        /** v5 → v6：分类加自然语言规则。 */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN rule TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v4 → v5：电影没有“集数”，清掉历史脏数据（早期把电影写成 1 集）。 */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE entries SET totalEpisodes = NULL WHERE animeType = 'movie'")
                db.execSQL("UPDATE entries SET episodesJson = NULL, nextAirDate = NULL, nextAirSeason = NULL, nextAirEpisode = NULL, nextAirTitle = NULL WHERE animeType = 'movie'")
            }
        }

        /** v3 → v4：分类表、条目-分类关联、下一集播出信息。 */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS categories (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, colorIndex INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_categories_name ON categories(name)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS entry_categories (" +
                        "entryId INTEGER NOT NULL, categoryId INTEGER NOT NULL, " +
                        "PRIMARY KEY(entryId, categoryId))",
                )
                db.execSQL("ALTER TABLE entries ADD COLUMN nextAirDate TEXT")
                db.execSQL("ALTER TABLE entries ADD COLUMN nextAirSeason INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN nextAirEpisode INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN nextAirTitle TEXT")
                db.execSQL("ALTER TABLE entries ADD COLUMN notifiedAirDate TEXT")
            }
        }

        /** v2 → v3：加 TMDb logo 字段。 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN logoPath TEXT")
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    FILE_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19)
                    .build()
                    .also { instance = it }
            }
    }
}
