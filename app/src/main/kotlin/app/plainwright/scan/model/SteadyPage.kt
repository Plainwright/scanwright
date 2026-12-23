package app.plainwright.scan.model

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Tells when to take the picture by itself: once the page has been in view and held still for a moment. After a picture it
 * waits for the page to be moved or turned over, so the same page is never taken twice.
 *
 * Fed with the page's corners as the camera sees them, a few times a second, on one thread.
 */
class SteadyPage {
    /** Where the page was when it last moved, and since when it has stayed there. */
    private var still: Quad? = null
    private var since = 0L
    private var looks = 0
    private var taken: Quad? = null
    private var lostSince: Long? = null

    /** How far along the wait is, 0 to 1, for the outline to show. */
    var progress = 0f
        private set

    /** The page is at [quad] now, or out of view (null). True when this is the moment to take the picture. */
    fun see(quad: Quad?, now: Long): Boolean {
        if (quad == null || area(quad) < MIN_AREA) {
            still = null
            progress = 0f
            val lost = lostSince ?: now.also { lostSince = it }
            // A page gone for one glance is only the camera focusing; gone for longer, it was taken away or covered.
            if (now - lost >= GONE) taken = null
            return false
        }
        lostSince = null
        taken?.let { if (distance(it, quad) < MOVED_ON) return false else taken = null }
        val at = still
        if (at == null || distance(at, quad) > SHAKE) {
            still = quad
            since = now
            looks = 1
            progress = 0f
            return false
        }
        looks++
        progress = ((now - since).toFloat() / HOLD).coerceIn(0f, 1f)
        if (now - since < HOLD || looks < MIN_LOOKS) return false
        taken = quad
        still = null
        progress = 0f
        return true
    }

    /** A picture was taken by hand of the page at [quad]: don't take it again. */
    fun tookByHand(quad: Quad?) {
        taken = quad
        still = null
        progress = 0f
    }

    companion object {
        /** How long the page must be still, in milliseconds. */
        const val HOLD = 900L
        private const val GONE = 400L
        private const val MIN_LOOKS = 3

        /** Fractions of the picture: how much a hand may shake, and how far a page must go to count as another. */
        private const val SHAKE = 0.025f
        private const val MOVED_ON = 0.08f
        private const val MIN_AREA = 0.15f

        /** How far the corner that moved most has moved. */
        fun distance(a: Quad, b: Quad): Float = a.corners.zip(b.corners).maxOf { (p, q) -> hypot(p.x - q.x, p.y - q.y) }

        fun area(quad: Quad): Float {
            val c = quad.corners
            return abs((0 until 4).sumOf { i -> (c[i].x * c[(i + 1) % 4].y - c[(i + 1) % 4].x * c[i].y).toDouble() }.toFloat()) / 2
        }
    }
}
