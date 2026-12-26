package app.plainwright.scan.data

import android.content.Context
import androidx.core.content.edit
import app.plainwright.scan.model.SortOrder
import app.plainwright.scan.model.ViewMode

/** Choices remembered between visits: how the list is sorted and shown, and how the camera works. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var sort: SortOrder
        get() = enumOr(prefs.getString(SORT, null), SortOrder.EDITED_NEWEST)
        set(value) = prefs.edit { putString(SORT, value.name) }

    var view: ViewMode
        get() = enumOr(prefs.getString(VIEW, null), ViewMode.LIST)
        set(value) = prefs.edit { putString(VIEW, value.name) }

    /** Batch: keep taking pages. Single (the default): go straight to the corners after one photo. */
    var batch: Boolean
        get() = prefs.getBoolean(BATCH, false)
        set(value) = prefs.edit { putBoolean(BATCH, value) }

    /** The camera takes the picture by itself once the page is still. Off unless chosen. */
    var auto: Boolean
        get() = prefs.getBoolean(AUTO, false)
        set(value) = prefs.edit { putBoolean(AUTO, value) }

    /** The languages text is read in, as Tesseract calls them, or null until some are chosen. */
    var languages: List<String>?
        get() = prefs.getString(LANGUAGES, null)?.split('+')?.filter { it.isNotEmpty() }
        set(value) = prefs.edit { putString(LANGUAGES, value?.joinToString("+")) }

    /** Grid lines over the camera picture, to help keep the page straight. */
    var grid: Boolean
        get() = prefs.getBoolean(GRID, false)
        set(value) = prefs.edit { putBoolean(GRID, value) }

    /** A click when a photo is taken. Off unless chosen, as in the scanners people know. */
    var sound: Boolean
        get() = prefs.getBoolean(SOUND, false)
        set(value) = prefs.edit { putBoolean(SOUND, value) }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val SORT = "sort"
        const val VIEW = "view"
        const val BATCH = "batch"
        const val AUTO = "auto"
        const val LANGUAGES = "languages"
        const val GRID = "grid"
        const val SOUND = "sound"
    }
}
