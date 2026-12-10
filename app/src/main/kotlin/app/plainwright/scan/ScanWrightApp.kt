package app.plainwright.scan

import android.app.Application
import app.plainwright.scan.data.PageStore
import app.plainwright.scan.data.ScanDatabase

/** Holds the one database and page store the whole app shares. */
class ScanWrightApp : Application() {
    val database: ScanDatabase by lazy { ScanDatabase.create(this) }
    val store: PageStore by lazy { PageStore(this) }
}
