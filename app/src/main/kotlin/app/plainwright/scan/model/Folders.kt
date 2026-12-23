package app.plainwright.scan.model

import app.plainwright.scan.data.Folder

/** Rules for folders, apart from the screens so they can be tested. */
object Folders {
    const val MAX_NAME = 60

    /** Folders by name, upper and lower case alike. */
    fun ordered(folders: List<Folder>): List<Folder> = folders.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    /** True when another folder than [except] already has this [name], whatever its case. */
    fun isTaken(name: String, folders: List<Folder>, except: String? = null): Boolean =
        folders.any { it.id != except && it.name.trim().equals(name.trim(), ignoreCase = true) }
}
