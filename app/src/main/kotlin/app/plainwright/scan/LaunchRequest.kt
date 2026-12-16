package app.plainwright.scan

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/**
 * Something ScanWright is asked to start as it opens: a new scan or an import from the home-screen widget or an app
 * shortcut, or photos another app shared with it.
 */
sealed interface LaunchRequest {
    data object Scan : LaunchRequest
    data object Import : LaunchRequest
    data class Photos(val uris: List<Uri>) : LaunchRequest

    companion object {
        const val ACTION_SCAN = "app.plainwright.scan.action.SCAN"
        const val ACTION_IMPORT = "app.plainwright.scan.action.IMPORT"
        private const val EXTRA_START = "app.plainwright.scan.extra.START"

        /**
         * Opens ScanWright the way its icon does, then starts [action]. The intent looks like the icon's, so the app
         * keeps one window; CLEAR_TOP with SINGLE_TOP hands it to the window already open, and a scan being reviewed
         * there is kept.
         */
        fun intent(context: Context, action: String): Intent =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClass(context, MainActivity::class.java)
                .putExtra(EXTRA_START, action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** True for a plain tap on the app icon, with nothing to start. */
        fun isPlainLaunch(intent: Intent?): Boolean =
            intent != null && intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
                intent.getStringExtra(EXTRA_START) == null

        fun from(intent: Intent?): LaunchRequest? {
            if (intent == null) return null
            when (intent.getStringExtra(EXTRA_START)) {
                ACTION_SCAN -> return Scan
                ACTION_IMPORT -> return Import
            }
            if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return null
            val uris = LinkedHashSet<Uri>()
            if (intent.action == Intent.ACTION_SEND) {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(uris::add)
            } else {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(uris::addAll)
            }
            intent.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(uris::add) }
            // Only links another app handed over. A file:// path could point into ScanWright's own private files.
            val shared = uris.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
            return if (shared.isEmpty()) null else Photos(shared)
        }
    }
}
