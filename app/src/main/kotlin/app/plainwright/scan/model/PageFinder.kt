package app.plainwright.scan.model

/**
 * Where the page is in a photo, so its corners start on the page. Used for camera photos and imported ones alike.
 *
 * First by its straight edges ([EdgeFinder]), which works on most tables and in most light. If no straight
 * edges stand out (a curled page, soft edges), then as the patch clearly lighter than the table around it
 * ([LightPageFinder]). Null when neither is sure: the corners then start at the whole photo.
 *
 * Works on a small copy of the photo, as ARGB pixels row by row, so it can be tested without a phone. It takes a
 * fraction of a second: call it off the main thread.
 */
object PageFinder {
    /**
     * The small copy is this to twice this on its longest side (640 by 480 for a camera photo): enough to keep
     * lines of writing apart, so a block of text isn't taken for a page, and still quick.
     */
    const val WORK_SIDE = 480

    fun find(argb: IntArray, width: Int, height: Int): Quad? {
        if (width < 16 || height < 16) return null
        EdgeFinder.find(argb, width, height)?.let { return it }
        val luma = IntArray(width * height) { Filters.luma(argb[it]) }
        return LightPageFinder.find(luma, width, height)
    }
}
