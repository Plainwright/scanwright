package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraFrameTest {
    /** 3 by 2, with a stride of 4: 1 2 3 / 4 5 6. */
    private val luma = byteArrayOf(1, 2, 3, 99, 4, 5, 6, 99)

    private fun turned(rotation: Int) = CameraFrame.of(luma, 3, 2, 4, rotation, side = 100).let { f ->
        (0 until f.height).map { y -> (0 until f.width).map { x -> f.argb[y * f.width + x] and 0xFF } }
    }

    @Test
    fun picturesAreTurnedUpright() {
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5, 6)), turned(0))
        assertEquals(listOf(listOf(4, 1), listOf(5, 2), listOf(6, 3)), turned(90))
        assertEquals(listOf(listOf(6, 5, 4), listOf(3, 2, 1)), turned(180))
        assertEquals(listOf(listOf(3, 6), listOf(2, 5), listOf(1, 4)), turned(270))
    }

    @Test
    fun aBigPictureIsAveragedDown() {
        val big = ByteArray(8 * 8) { if (it % 2 == 0) 0 else 200.toByte() }
        val f = CameraFrame.of(big, 8, 8, 8, 0, side = 4)
        assertEquals(4, f.width)
        assertEquals(listOf(100), f.argb.map { it and 0xFF }.distinct())
        assertEquals(0xFF, f.argb[0] ushr 24)
    }

    @Test
    fun thePageIsFoundInALivePicture() {
        // A light page on a dark table, as the camera gives it: lying on its side.
        val w = 640
        val h = 480
        val bytes = ByteArray(w * h) { i -> if (i % w in 80..560 && i / w in 70..410) 220.toByte() else 40 }
        val f = CameraFrame.of(bytes, w, h, w, 90, PageFinder.WORK_SIDE)
        assertEquals(480 to 640, f.width to f.height)
        val quad = PageFinder.find(f.argb, f.width, f.height)!!
        assertEquals(70f / 480, 1 - quad.topRight.x - 0f, 0.03f)
        assertEquals(80f / 640, quad.topLeft.y, 0.03f)
    }
}
