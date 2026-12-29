package com.pocketpets.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PetEntity::class,
        CareEventEntity::class,
        PetEnvironmentEntity::class,
        FindEntity::class,
        CarriedFindEntity::class,
        SurpriseEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun petDao(): PetDao

    abstract fun careEventDao(): CareEventDao

    abstract fun petEnvironmentDao(): PetEnvironmentDao

    abstract fun findDao(): FindDao

    abstract fun surpriseDao(): SurpriseDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS pet_environment (
                            petId INTEGER PRIMARY KEY NOT NULL,
                            catX REAL NOT NULL,
                            catY REAL NOT NULL,
                            catFacing TEXT NOT NULL,
                            catStateName TEXT NOT NULL,
                            bowlX REAL,
                            bowlY REAL,
                            bowlFilled INTEGER NOT NULL,
                            toyX REAL,
                            toyY REAL,
                            FOREIGN KEY(petId) REFERENCES pets(id) ON DELETE CASCADE
                        )
                        """.trimIndent(),
                    )
                }
            }

        private val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS finds (find TEXT PRIMARY KEY NOT NULL, petId INTEGER NOT NULL, " +
                            "foundAt INTEGER NOT NULL, shelf INTEGER)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS carried_find (find TEXT NOT NULL, petId INTEGER NOT NULL, id INTEGER PRIMARY KEY NOT NULL)",
                    )
                }
            }

        private val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS surprises (petId INTEGER PRIMARY KEY NOT NULL, lastSeenAt INTEGER NOT NULL, " +
                            "waiting TEXT, gift TEXT, last TEXT, FOREIGN KEY(petId) REFERENCES pets(id) ON DELETE CASCADE)",
                    )
                }
            }

        /** Every cat was ginger. */
        private val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE pets ADD COLUMN coat TEXT NOT NULL DEFAULT 'Ginger'")
                }
            }

        /** All pets shared their treasures. Now each goes to the pet that found it, and keeps its place on the shelf. */
        private val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE finds RENAME TO shared_finds")
                    db.execSQL(
                        "CREATE TABLE finds (petId INTEGER NOT NULL, find TEXT NOT NULL, foundAt INTEGER NOT NULL, shelf INTEGER, " +
                            "PRIMARY KEY(petId, find), FOREIGN KEY(petId) REFERENCES pets(id) ON DELETE CASCADE)",
                    )
                    db.execSQL("INSERT INTO finds SELECT petId, find, foundAt, shelf FROM shared_finds")
                    db.execSQL("DROP TABLE shared_finds")

                    db.execSQL("ALTER TABLE carried_find RENAME TO one_carried_find")
                    db.execSQL(
                        "CREATE TABLE carried_find (petId INTEGER PRIMARY KEY NOT NULL, find TEXT NOT NULL, " +
                            "FOREIGN KEY(petId) REFERENCES pets(id) ON DELETE CASCADE)",
                    )
                    db.execSQL("INSERT INTO carried_find SELECT petId, find FROM one_carried_find")
                    db.execSQL("DROP TABLE one_carried_find")
                }
            }

        /** One for every version. If one is missing, nobody who updates from that version can reach their pets. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
    }
}
