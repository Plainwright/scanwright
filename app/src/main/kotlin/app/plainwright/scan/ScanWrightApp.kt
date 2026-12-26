package app.plainwright.scan

import android.app.Application
import app.plainwright.scan.data.Backups
import app.plainwright.scan.data.PageStore
import app.plainwright.scan.data.ScanDatabase
import app.plainwright.scan.data.Settings
import app.plainwright.scan.text.TextLanguages
import app.plainwright.scan.text.TextRecognition

/** Holds the one database, page store, settings, text reader and backups the whole app shares. */
class ScanWrightApp : Application() {
    val database: ScanDatabase by lazy { ScanDatabase.create(this) }
    val store: PageStore by lazy { PageStore(this) }
    val settings: Settings by lazy { Settings(this) }
    val textLanguages: TextLanguages by lazy { TextLanguages(this, settings) }
    val textRecognition: TextRecognition by lazy { TextRecognition(this, database.documents(), database.texts(), store, textLanguages) }
    val backups: Backups by lazy { Backups(this, database, store, onRestored = { textRecognition.catchUp() }) }

    override fun onCreate() {
        super.onCreate()
        // Pages not read yet: scans made before 0.2.0, or ones the app closed before reading.
        textRecognition.catchUp()
    }
}
