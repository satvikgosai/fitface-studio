package dev.fitface.studio.core.ui

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

/** How a changelog bullet's markup becomes text. Links are shown as their words, never followed. */
class ReleaseNotesTextTest {

    @Test
    fun boldIsBoldAndTheMarkersGo() {
        val text = notesText("**Add text** on **Widgets**.")
        assertEquals("Add text on Widgets.", text.text)
        assertEquals(
            listOf("Add text", "Widgets"),
            text.spanStyles.filter { it.item.fontWeight == FontWeight.SemiBold }.map { text.text.substring(it.start, it.end) },
        )
    }

    @Test
    fun codeAndLinksBecomeTheirText() {
        val text = notesText("See [`NOTICE.md`](../main/NOTICE.md) and `0.3.1`.")
        assertEquals("See `NOTICE.md` and 0.3.1.", text.text)
        assertEquals(0, text.getLinkAnnotations(0, text.length).size)
    }

    @Test
    fun unmatchedMarkupIsLeftAsWritten() {
        assertEquals("a ** b ` c [d", notesText("a ** b ` c [d").text)
        assertEquals("[x](", notesText("[x](").text)
        assertEquals("", notesText("").text)
    }
}
