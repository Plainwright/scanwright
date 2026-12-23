package app.plainwright.scan.model

/** A rectangle in pixels. */
data class Spot(val left: Float, val top: Float, val width: Float, val height: Float)

/** Both sides of a card on one A4 page: the front above the back, half as big again as the card, so small print is easy to read. */
object CardSheet {
    /** An identity or bank card, in millimetres. */
    const val CARD_WIDTH = 85.6f
    const val CARD_HEIGHT = 54f
    private const val PAGE_WIDTH_MM = 210f
    private const val ENLARGED = 1.5f

    /** The page in pixels: A4 at the size of any other page. */
    const val HEIGHT = 2560
    const val WIDTH = 1810

    /** How much of the camera picture's width the frame for the card takes. */
    private const val GUIDE = 0.84f

    /** The frame to hold the card in, in the middle of a picture [width] by [height]. */
    fun guide(width: Int, height: Int): Quad {
        val w = GUIDE
        val h = (GUIDE * width * CARD_HEIGHT / CARD_WIDTH / height).coerceAtMost(0.9f)
        val left = (1 - w) / 2
        val top = (1 - h) / 2
        return Quad(Pt(left, top), Pt(left + w, top), Pt(left + w, top + h), Pt(left, top + h))
    }

    /** The card's own edges when they were [found] about where the frame is, else the frame itself: never some other thing on the table. */
    fun edges(found: Quad?, guide: Quad): Quad = if (found != null && SteadyPage.distance(found, guide) < 0.14f) found else guide

    /** Where side [side] (0 the front, 1 the back) goes, for a picture of it [width] by [height]: as large as its place allows, its shape kept. */
    fun place(side: Int, width: Int, height: Int): Spot {
        val perMm = WIDTH / PAGE_WIDTH_MM
        val w = CARD_WIDTH * ENLARGED * perMm
        val h = CARD_HEIGHT * ENLARGED * perMm
        val scale = minOf(w / width, h / height)
        val centreY = HEIGHT * (if (side == 0) 0.3f else 0.7f)
        return Spot((WIDTH - width * scale) / 2, centreY - height * scale / 2, width * scale, height * scale)
    }
}
