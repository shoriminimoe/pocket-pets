package com.pocketpets.app.data.db

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Coat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDatabaseMigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun openV1InMemory() =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(ctx)
                .name(null) // in-memory
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            // Mirror Room's v1 schema for the two existing tables. Room generates
                            // these DDLs from the entity definitions; we restate them here so the
                            // migration runs against a representative v1 database.
                            db.execSQL(
                                "CREATE TABLE pets (" +
                                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                    "name TEXT NOT NULL, " +
                                    "species TEXT NOT NULL, " +
                                    "bornAt INTEGER NOT NULL, " +
                                    "hunger REAL NOT NULL, " +
                                    "cleanliness REAL NOT NULL, " +
                                    "happiness REAL NOT NULL, " +
                                    "energy REAL NOT NULL, " +
                                    "lastTickAt INTEGER NOT NULL, " +
                                    "isActive INTEGER NOT NULL, " +
                                    "poopCount INTEGER NOT NULL, " +
                                    "lastFedAt INTEGER)",
                            )
                            db.execSQL(
                                "CREATE TABLE care_events (" +
                                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                    "petId INTEGER NOT NULL, " +
                                    "kind TEXT NOT NULL, " +
                                    "at INTEGER NOT NULL)",
                            )
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = Unit
                    },
                ).build(),
        )

    @Test fun `MIGRATION_1_2 creates pet_environment with expected columns`() {
        val helper = openV1InMemory()
        val db = helper.writableDatabase
        AppDatabase.MIGRATION_1_2.migrate(db)

        // Table exists.
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='pet_environment'").use {
            assertThat(it.moveToFirst()).isTrue()
        }

        // Expected columns are present, with the correct nullability and primary key.
        data class Column(
            val name: String,
            val notNull: Boolean,
            val pk: Boolean,
        )
        val columns = mutableListOf<Column>()
        db.query("PRAGMA table_info('pet_environment')").use {
            while (it.moveToNext()) {
                columns +=
                    Column(
                        name = it.getString(it.getColumnIndexOrThrow("name")),
                        notNull = it.getInt(it.getColumnIndexOrThrow("notnull")) == 1,
                        pk = it.getInt(it.getColumnIndexOrThrow("pk")) > 0,
                    )
            }
        }
        assertThat(columns.map { it.name }).containsExactly(
            "petId",
            "catX",
            "catY",
            "catFacing",
            "catStateName",
            "bowlX",
            "bowlY",
            "bowlFilled",
            "toyX",
            "toyY",
        )
        val byName = columns.associateBy { it.name }
        assertThat(byName["petId"]!!.pk).isTrue()
        assertThat(byName["catX"]!!.notNull).isTrue()
        assertThat(byName["catFacing"]!!.notNull).isTrue()
        assertThat(byName["bowlFilled"]!!.notNull).isTrue()
        assertThat(byName["bowlX"]!!.notNull).isFalse()
        assertThat(byName["toyY"]!!.notNull).isFalse()

        helper.close()
    }

    @Test fun `MIGRATION_1_2 preserves existing pets row`() {
        val helper = openV1InMemory()
        val db = helper.writableDatabase
        db.execSQL(
            "INSERT INTO pets (name, species, bornAt, hunger, cleanliness, happiness, energy, " +
                "lastTickAt, isActive, poopCount, lastFedAt) " +
                "VALUES ('Whiskers', 'CAT', 0, 100.0, 100.0, 100.0, 100.0, 0, 1, 0, NULL)",
        )

        AppDatabase.MIGRATION_1_2.migrate(db)

        db.query("SELECT name FROM pets WHERE name='Whiskers'").use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getString(0)).isEqualTo("Whiskers")
        }
        helper.close()
    }

    @Test fun `pet_environment row insert and select round-trips after migration`() {
        val helper = openV1InMemory()
        val db = helper.writableDatabase
        db.execSQL(
            "INSERT INTO pets (name, species, bornAt, hunger, cleanliness, happiness, energy, " +
                "lastTickAt, isActive, poopCount, lastFedAt) " +
                "VALUES ('Whiskers', 'CAT', 0, 100.0, 100.0, 100.0, 100.0, 0, 1, 0, NULL)",
        )
        AppDatabase.MIGRATION_1_2.migrate(db)

        val petId =
            db.query("SELECT id FROM pets WHERE name='Whiskers'").use {
                it.moveToFirst()
                it.getLong(0)
            }
        db.execSQL(
            "INSERT INTO pet_environment (petId, catX, catY, catFacing, catStateName, " +
                "bowlX, bowlY, bowlFilled, toyX, toyY) " +
                "VALUES ($petId, 10.0, 20.0, 'SOUTH', 'Idle', NULL, NULL, 0, NULL, NULL)",
        )
        db.query("SELECT catX, catY, catFacing FROM pet_environment WHERE petId=$petId").use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getFloat(0)).isEqualTo(10f)
            assertThat(it.getFloat(1)).isEqualTo(20f)
            assertThat(it.getString(2)).isEqualTo("SOUTH")
        }

        helper.close()
    }

    /** Writes a database file as an older version of the app left it, with one pet in it. */
    private fun oldFile(
        version: Int,
        name: String,
        fill: (SupportSQLiteDatabase) -> Unit = {},
    ) {
        ctx.deleteDatabase(name)
        val callback =
            object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE pets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, species TEXT NOT NULL, " +
                            "bornAt INTEGER NOT NULL, hunger REAL NOT NULL, cleanliness REAL NOT NULL, happiness REAL NOT NULL, " +
                            "energy REAL NOT NULL, lastTickAt INTEGER NOT NULL, isActive INTEGER NOT NULL, poopCount INTEGER NOT NULL, " +
                            "lastFedAt INTEGER)",
                    )
                    db.execSQL(
                        "CREATE TABLE care_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, petId INTEGER NOT NULL, " +
                            "kind TEXT NOT NULL, at INTEGER NOT NULL)",
                    )
                    db.execSQL("INSERT INTO pets VALUES (5, 'Whiskers', 'CAT', 0, 90.0, 80.0, 70.0, 60.0, 0, 1, 2, NULL)")
                    if (version >= 2) {
                        AppDatabase.MIGRATION_1_2.migrate(db)
                        db.execSQL("INSERT INTO pet_environment VALUES (5, 10.0, 20.0, 'WEST', 'Idle', 1.0, 2.0, 1, NULL, NULL)")
                    }
                    if (version >= 3) {
                        AppDatabase.MIGRATIONS[1].migrate(db)
                        db.execSQL("INSERT INTO finds VALUES ('Acorn', 5, 0, 2)")
                    }
                    if (version >= 4) {
                        AppDatabase.MIGRATIONS[2].migrate(db)
                        db.execSQL("INSERT INTO surprises VALUES (5, 0, 'Plant', NULL, 'Plant')")
                    }
                    if (version >= 5) AppDatabase.MIGRATIONS[3].migrate(db)
                    fill(db)
                }

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            }
        FrameworkSQLiteOpenHelperFactory()
            .create(
                SupportSQLiteOpenHelper.Configuration
                    .builder(ctx)
                    .name(name)
                    .callback(callback)
                    .build(),
            ).use { it.writableDatabase }
    }

    /** Opens it like the app does. Room compares every table with its entity. */
    private fun openNow(name: String) =
        Room
            .databaseBuilder(ctx, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()

    /** The version that `AppDatabase` declares, as Room writes it into a new file. */
    private fun currentVersion() =
        Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build().run {
            openHelper.readableDatabase.version.also { close() }
        }

    @Test fun `every pet keeps the treasures it found, where they were`() {
        val name = "shared_treasures.db"
        oldFile(5, name) { db ->
            db.execSQL(
                "INSERT INTO pets (id, name, species, bornAt, hunger, cleanliness, happiness, energy, lastTickAt, isActive, poopCount) " +
                    "VALUES (7, 'Miso', 'CAT', 0, 90.0, 80.0, 70.0, 60.0, 0, 0, 0)",
            )
            db.execSQL("INSERT INTO finds VALUES ('Marble', 7, 1000, 0), ('Twig', 7, 2000, NULL), ('Daisy', 5, 3000, NULL)")
            db.execSQL("INSERT INTO carried_find VALUES ('Koi', 7, 1)")
        }
        val db = openNow(name)
        val finds = mutableListOf<String>()
        db.query("SELECT petId, find, foundAt, shelf FROM finds ORDER BY petId, find", null).use {
            while (it.moveToNext()) finds += (0..3).joinToString { i -> it.getString(i) ?: "cabinet" }
        }
        assertThat(finds)
            .containsExactly("5, Acorn, 0, 2", "5, Daisy, 3000, cabinet", "7, Marble, 1000, 0", "7, Twig, 2000, cabinet")
            .inOrder()
        db.query("SELECT petId, find FROM carried_find", null).use {
            assertThat(it.moveToNext()).isTrue()
            assertThat(it.getLong(0) to it.getString(1)).isEqualTo(7L to "Koi")
        }
        // Now both can have the same.
        db.openHelper.writableDatabase.execSQL("INSERT INTO finds (petId, find, foundAt, shelf) VALUES (5, 'Marble', 0, 0)")
        db.close()
    }

    @Test fun `there is a migration for every step up to the current version`() {
        val steps = AppDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }
        assertThat(steps).containsExactlyElementsIn((1 until currentVersion()).map { it to it + 1 }).inOrder()
    }

    @Test fun `an update from any older version keeps every pet`() =
        runTest {
            for (version in 1 until currentVersion()) {
                val name = "from_$version.db"
                oldFile(version, name)
                val db = openNow(name)
                val pet = db.petDao().getById(5)!!
                assertThat(pet.name).isEqualTo("Whiskers")
                assertThat(pet.energy).isEqualTo(60f)
                assertThat(pet.isActive).isTrue()
                assertThat(pet.coat).isEqualTo(Coat.Ginger)
                assertThat(db.petEnvironmentDao().getByPetId(5)?.catX).isEqualTo(if (version >= 2) 10f else null)
                val finds = db.findDao().observe(5).first()
                assertThat(finds.map { it.find }).isEqualTo(if (version >= 3) listOf("Acorn") else emptyList<String>())
                assertThat(db.surpriseDao().of(5)?.waiting).isEqualTo(if (version >= 4) "Plant" else null)
                db.close()
            }
        }
}
