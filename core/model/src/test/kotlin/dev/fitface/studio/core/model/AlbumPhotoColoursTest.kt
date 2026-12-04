package dev.fitface.studio.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumPhotoColoursTest {
    private val everyChannelValue = IntArray(256) { v -> (0xFF shl 24) or (v shl 16) or (v shl 8) or v }

    /** The first step is what the watch keeps anyway: its RGB565 is unchanged by it. */
    @Test
    fun theWatchsOwnPrecisionLooksTheSameOnTheWatch() {
        val reduced = AlbumPhotoColours.reduced(everyChannelValue, AlbumPhotoColours.WATCH)
        everyChannelValue.indices.forEach { i -> assertEquals(rgb565(everyChannelValue[i]), rgb565(reduced[i])) }
        assertEquals(AlbumPhotoColours.WATCH, AlbumPhotoColours.steps.first())
    }

    /** Coarser steps keep black and white, keep their levels apart on the watch, and are opaque. */
    @Test
    fun aCoarserStepKeepsBlackWhiteAndEveryLevel() {
        AlbumPhotoColours.steps.drop(1).forEach { precision ->
            val reduced = AlbumPhotoColours.reduced(everyChannelValue, precision)
            assertEquals(0xFF000000.toInt(), reduced.first())
            assertEquals(0xFFFFFFFF.toInt(), reduced.last())
            assertTrue(reduced.all { it ushr 24 == 0xFF })
            val reds = reduced.map { rgb565(it) shr 11 }.distinct()
            assertEquals(1 shl precision.red, reds.size)
            val greens = reduced.map { rgb565(it) shr 5 and 0x3F }.distinct()
            assertEquals(1 shl precision.green, greens.size)
        }
    }

    /** What the watch makes of a pixel: the top 5, 6 and 5 bits. */
    private fun rgb565(argb: Int) =
        (argb shr 19 and 0x1F shl 11) or (argb shr 10 and 0x3F shl 5) or (argb shr 3 and 0x1F)
}
