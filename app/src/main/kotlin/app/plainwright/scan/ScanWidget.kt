package app.plainwright.scan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/** The home-screen widget: Scan opens the camera, the picture button opens the photo picker. */
class ScanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_scan).apply {
            setOnClickPendingIntent(R.id.widget_scan, open(context, LaunchRequest.ACTION_SCAN, SCAN))
            setOnClickPendingIntent(R.id.widget_import, open(context, LaunchRequest.ACTION_IMPORT, IMPORT))
        }
        manager.updateAppWidget(ids, views)
    }

    // The two intents differ only in an extra, so each needs its own request code or Android would treat them as one.
    private fun open(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            code,
            LaunchRequest.intent(context, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private companion object {
        const val SCAN = 1
        const val IMPORT = 2
    }
}
