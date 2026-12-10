package app.plainwright.scan

import android.app.Application
import app.plainwright.scan.data.PageStore
import app.plainwright.scan.data.ScanDatabase
import app.plainwright.scan.data.Settings

/** Holds the one database, page store and settings the whole app shares. */
class ScanWrightApp : Application() {
    val database: ScanDatabase by lazy { ScanDatabase.create(this) }
    val store: PageStore by lazy { PageStore(this) }
    val settings: Settings by lazy { Settings(this) }
}
