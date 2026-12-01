package it.marcocalbucci.pitlane.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

/**
 * Creates the Android SQLite driver for [PitlaneDatabase].
 * Foreign keys are enabled in onConfigure, before the schema is created or opened.
 */
class DatabaseDriverFactory(private val context: Context) {

    fun create(name: String = DATABASE_NAME): SqlDriver =
        AndroidSqliteDriver(
            schema = PitlaneDatabase.Schema,
            context = context,
            name = name,
            callback = ForeignKeysCallback(),
        )

    private class ForeignKeysCallback : AndroidSqliteDriver.Callback(PitlaneDatabase.Schema) {
        override fun onConfigure(db: SupportSQLiteDatabase) {
            super.onConfigure(db)
            db.setForeignKeyConstraintsEnabled(true)
        }
    }

    companion object {
        const val DATABASE_NAME = "pitlane.db"
    }
}
