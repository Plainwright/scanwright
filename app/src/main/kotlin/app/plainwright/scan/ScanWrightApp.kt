package app.plainwright.scan

import android.app.Application
import app.plainwright.scan.data.PageStore
import app.plainwright.scan.data.ScanDatabase
import app.plainwright.scan.data.Settings
import app.plainwright.scan.text.TextRecognition

/** Holds the one database, page store, settings and text reader the whole app shares. */
class ScanWrightApp : Application() {
    val database: ScanDatabase by lazy { ScanDatabase.create(this) }
    val store: PageStore by lazy { PageStore(this) }
    val settings: Settings by lazy { Settings(this) }
    val textRecognition: TextRecognition by lazy { TextRecognition(this, database.texts(), store) }

    override fun onCreate() {
        super.onCreate()
        // Pages not read yet: scans made before 0.2.0, or ones the app closed before reading.
        textRecognition.catchUp()
    }
}
