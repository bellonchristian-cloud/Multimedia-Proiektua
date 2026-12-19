package eus.christian.myapplication.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE plan_sets ADD COLUMN isPerSide INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE session_sets ADD COLUMN isPerSide INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workout_sessions ADD COLUMN isLight INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE session_sets ADD COLUMN setType TEXT NOT NULL DEFAULT 'EFFECTIVE'")
        db.execSQL("ALTER TABLE session_sets ADD COLUMN restSec INTEGER")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE set_logs ADD COLUMN repsRight INTEGER")
    }
}
