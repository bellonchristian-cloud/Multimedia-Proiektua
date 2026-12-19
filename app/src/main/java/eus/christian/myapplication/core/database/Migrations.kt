package eus.christian.myapplication.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE plan_sets ADD COLUMN isPerSide INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE session_sets ADD COLUMN isPerSide INTEGER NOT NULL DEFAULT 0")
    }
}
