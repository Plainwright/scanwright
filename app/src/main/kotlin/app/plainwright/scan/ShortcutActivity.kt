package app.plainwright.scan

import android.app.Activity
import android.os.Bundle

/**
 * Where the app shortcuts (long-press the ScanWright icon) land. Android opens a shortcut by clearing its window
 * first, which would throw away a scan being reviewed, so the shortcut opens this empty step in a window of its own,
 * and it passes the request on to ScanWright's window.
 */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.action
        if (action == LaunchRequest.ACTION_SCAN || action == LaunchRequest.ACTION_IMPORT) {
            startActivity(LaunchRequest.intent(this, action))
        }
        finish()
    }
}
