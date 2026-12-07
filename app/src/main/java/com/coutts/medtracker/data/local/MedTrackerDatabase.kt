package com.coutts.medtracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.coutts.medtracker.data.model.DoseLogEntity
import com.coutts.medtracker.data.model.MedicationEntity

@Database(
  entities = [MedicationEntity::class, DoseLogEntity::class],
  version = 7,
  exportSchema = false,
)
@TypeConverters(RoomConverters::class)
abstract class MedTrackerDatabase : RoomDatabase() {
  abstract fun medicationDao(): MedicationDao

  abstract fun doseLogDao(): DoseLogDao

  companion object {
    private const val DATABASE_NAME = "medtracker_on_device.db"

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN minIntervalHours REAL NOT NULL DEFAULT 0.0",
          )
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN maxDailyDoses INTEGER NOT NULL DEFAULT 0",
          )
        }
      }

    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN createdAtMillis INTEGER NOT NULL DEFAULT 0",
          )
          db.execSQL(
            """
            UPDATE medications
            SET createdAtMillis = CASE
              WHEN createdAtEpochMillis > 0 THEN createdAtEpochMillis
              ELSE CAST(strftime('%s','now') AS INTEGER) * 1000
            END
            """.trimIndent(),
          )
        }
      }

    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN iconType TEXT NOT NULL DEFAULT 'TABLET'",
          )
        }
      }

    val MIGRATION_4_5: Migration =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN pillColorName TEXT NOT NULL DEFAULT 'DEFAULT'",
          )
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN instructionNote TEXT NOT NULL DEFAULT ''",
          )
          db.execSQL(
            "UPDATE medications SET instructionNote = instructions WHERE instructionNote = '' AND instructions != ''",
          )
        }
      }

    val MIGRATION_5_6: Migration =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN unitsPerDose INTEGER NOT NULL DEFAULT 1",
          )
          db.execSQL(
            "UPDATE medications SET unitsPerDose = CASE WHEN pillsPerDose > 1 THEN pillsPerDose ELSE 1 END",
          )
        }
      }

    val MIGRATION_6_7: Migration =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE medications ADD COLUMN trackStock INTEGER NOT NULL DEFAULT 1",
          )
        }
      }

    @Volatile
    private var instance: MedTrackerDatabase? = null

    fun getInstance(context: Context): MedTrackerDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                MedTrackerDatabase::class.java,
                DATABASE_NAME,
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { instance = it }
        }
    }
  }
}
