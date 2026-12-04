package dev.fitface.studio.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {

    private val sample = """
        # Changelog

        <!--
        ## 9.9.9 (code `999`) — 2099-01-01
        - a rule inside the comment, not a section
        -->

        ## Unreleased

        Fixed:

        - Not out yet.

        ## 0.3.1 (code `31`) — 2026-11-24

        Fixed:

        - A wrapped bullet that goes
          onto a second line, with **bold**.
        - Second fix.

        Added:

        - **Add text** on **Widgets**.

        ## 0.3.0 (code `30`) — 2026-11-10

        Added:

        - Undo.

        ## 0.1.0 (code `16`) — 2026-08-14

        Initial release.
    """.trimIndent()

    private fun version(text: String) = requireNotNull(AppVersion.parse(text))

    @Test
    fun readsHeadingsAndSkipsWhatComesBeforeTheFirst() {
        val sections = Changelog.parse(sample)
        assertEquals(listOf("Unreleased", "0.3.1", "0.3.0", "0.1.0"), sections.map { it.title })
        assertNull(sections[0].version)
        assertEquals(31, sections[1].code)
        assertEquals("2026-11-24", sections[1].date)
        assertEquals(0, sections[1].version!!.compareTo(version("0.3.1")))
    }

    @Test
    fun joinsWrappedLinesAndKeepsMarkupForTheRenderer() {
        val section = Changelog.parse(sample)[1]
        assertEquals(listOf("Fixed", "Added"), section.groups.map { it.label })
        assertEquals(
            listOf("A wrapped bullet that goes onto a second line, with **bold**.", "Second fix."),
            section.groups[0].items,
        )
        assertEquals(listOf("**Add text** on **Widgets**."), section.groups[1].items)
    }

    @Test
    fun aParagraphIsAnItemUnderNoLabel() {
        val initial = Changelog.parse(sample).last()
        assertEquals(listOf(ChangelogGroup(null, listOf("Initial release."))), initial.groups)
    }

    @Test
    fun nestedAndNumberedItemsStayItemsAndCrlfIsRead() {
        val groups = Changelog.parseBody("Fixed:\r\n\r\n- Parent\r\n  - child\r\n1. numbered\r\n   wraps\r\n")
        assertEquals(listOf(ChangelogGroup("Fixed", listOf("Parent", "child", "numbered wraps"))), groups)
    }

    @Test
    fun anIndentedLineEndingInAColonIsAWrapNotALabel() {
        val groups = Changelog.parseBody("Added:\n\n- Three things\n  Fixed:\n")
        assertEquals(listOf(ChangelogGroup("Added", listOf("Three things Fixed:"))), groups)
    }

    @Test
    fun garbageGivesNoSectionsRatherThanAThrow() {
        assertTrue(Changelog.parse("").isEmpty())
        assertTrue(Changelog.parse("no headings\nat all").isEmpty())
        assertTrue(Changelog.parseBody("\n\n   \n").isEmpty())
    }

    @Test
    fun releaseNotesAreTheTextBeforeTheSeparator() {
        val body = "\nFixed:\n\n- One. Two.\n\n---\n\nA **debug** build.\n\nSHA-256 of `x`: `y`\n"
        val text = Changelog.releaseNotes(body)
        assertEquals("Fixed:\n\n- One. Two.", text)
        assertEquals(listOf(ChangelogGroup("Fixed", listOf("One. Two."))), Changelog.parseBody(text!!))
    }

    @Test
    fun releaseNotesWithoutTheSeparatorAreNotShown() {
        // Release pages as written before 2026-12-03: only the signing and notice boilerplate.
        assertNull(Changelog.releaseNotes("A **debug** build. Signed with this project's debug key."))
        assertNull(Changelog.releaseNotes(null))
        assertNull(Changelog.releaseNotes("   "))
        assertNull(Changelog.releaseNotes("---\nonly a footer"))
        assertNull("nothing to show above it", Changelog.releaseNotes("\n  \n---\nfooter"))
    }

    @Test
    fun releaseNotesAreReadOnlyUpToTheCap() {
        val long = "- " + "x".repeat(Changelog.MaxReleaseNotesChars) + "\n---\n"
        assertNull("the separator past the cap is not seen", Changelog.releaseNotes(long))
        assertEquals("- short", Changelog.releaseNotes("\r\n- short\r\n---\r\nfooter"))
    }

    // What's new at start-up.

    private fun decide(installed: String?, lastShown: String?, isUpdate: Boolean, hasNotes: Boolean = true) =
        WhatsNew.decide(installed?.let(::version), lastShown?.let(::version), isUpdate, hasNotes)

    @Test
    fun aFreshInstallShowsNothingAndRecords() {
        assertEquals(WhatsNew.Action.Record, decide("0.3.2", null, isUpdate = false))
        assertEquals(WhatsNew.Action.Record, decide("0.3.2", null, isUpdate = false, hasNotes = false))
    }

    @Test
    fun anUpdateShowsThisVersionOnceItsNotesAreCached() {
        assertEquals("from a build that never recorded", WhatsNew.Action.Show, decide("0.3.2", null, isUpdate = true))
        assertEquals(WhatsNew.Action.Show, decide("0.3.3", "0.3.2", isUpdate = true))
        assertEquals("skipping versions", WhatsNew.Action.Show, decide("0.3.5", "0.3.2", isUpdate = true))
    }

    /** Offline at the first launch, or a local build: wait, and record nothing. */
    @Test
    fun anUpdateWithoutNotesYetWaits() {
        assertEquals(WhatsNew.Action.Nothing, decide("0.3.3", "0.3.2", isUpdate = true, hasNotes = false))
        assertEquals(WhatsNew.Action.Nothing, decide("0.3.3", null, isUpdate = true, hasNotes = false))
    }

    @Test
    fun theSameVersionShowsNothingAndADowngradeRecords() {
        assertEquals(WhatsNew.Action.Nothing, decide("0.3.2", "0.3.2", isUpdate = true))
        assertEquals(WhatsNew.Action.Record, decide("0.3.1", "0.3.2", isUpdate = true))
        assertEquals(WhatsNew.Action.Nothing, decide(null, null, isUpdate = true))
    }

    /** A section is parsed without reading the rest of the file. */
    @Test
    fun sectionsReadsOnlyAsFarAsTheSectionAskedFor() {
        var read = 0
        val lines = sample.trimIndent().lineSequence().onEach { read++ }
        val first = Changelog.sections(lines).first { it.version != null }

        assertEquals("0.3.1", first.title)
        assertEquals(listOf("Fixed", "Added"), first.groups.map { it.label })
        val throughNextHeading = sample.trimIndent().lines().indexOfFirst { it.startsWith("## 0.3.0") } + 1
        assertEquals("read past the heading that ends 0.3.1", throughNextHeading, read)
    }
}
