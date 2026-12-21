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

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_set_logs_completedAt ON set_logs (completedAt)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sessions_status_localDate ON workout_sessions (status, localDate)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_cardio_logs_performedAt ON cardio_logs (performedAt)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE exercises ADD COLUMN isStretch INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE exercises ADD COLUMN isIsometric INTEGER NOT NULL DEFAULT 0")
    }
}
