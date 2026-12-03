package dev.fitface.studio.core.model

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Holds the real `CHANGELOG.md` to the shape that both its readers rely on.
 *
 * The release workflow publishes a tag's section as the release notes, joining wrapped lines
 * with a few lines of awk, and the app reads those notes back for "What's new" and its update
 * offer. Both read
 * labels, flat bullets and two-space wraps. A section that strays from that would look
 * wrong on the release page and in the app with nothing failing, so this test fails the
 * pull request instead (it runs in `check.yml`).
 *
 * The order of `Fixed:` and `Added:` is not checked: 0.1.2 and 0.1.3 list `Added:` first.
 */
class ChangelogFormatTest {

    private val file = File(requireNotNull(System.getProperty("fit3.changelog")) { "fit3.changelog is not set" })
    private val text = file.readText()

    private val released = Regex("""^## (\d+(?:\.\d+)*) \(code `(\d+)`\) — (\d{4}-\d{2}-\d{2})$""")
    private val labels = setOf("Fixed:", "Added:")

    /** Every line from the first `## ` on, with the HTML comment above it skipped. */
    private val body: List<String> by lazy {
        val lines = text.lines()
        val first = lines.indexOfFirst { it.startsWith("## ") }
        assertTrue("CHANGELOG.md has no ## section", first >= 0)
        lines.drop(first)
    }

    @Test
    fun everyHeadingIsUnreleasedAtTheTopOrAReleasedVersion() {
        val headings = body.withIndex().filter { it.value.startsWith("## ") }
        headings.forEachIndexed { index, (line, heading) ->
            if (heading == "## Unreleased") {
                assertEquals("## Unreleased must be the first section (line ${lineNumber(line)})", 0, index)
            } else if (!released.matches(heading)) {
                fail("line ${lineNumber(line)}: \"$heading\" is not ## <version> (code `<n>`) — <yyyy-mm-dd>")
            }
        }
    }

    @Test
    fun versionsCodesAndDatesGoDownTheFile() {
        val versions = body.mapNotNull { released.find(it) }.map {
            Triple(requireNotNull(AppVersion.parse(it.groupValues[1])), it.groupValues[2].toInt(), it.groupValues[3])
        }
        assertTrue("no released versions found", versions.size >= 2)
        versions.zipWithNext().forEach { (newer, older) ->
            assertTrue("${newer.first} must be above an older version, not ${older.first}", newer.first > older.first)
            assertTrue("code ${newer.second} (${newer.first}) must be above ${older.second}", newer.second > older.second)
            assertTrue("${newer.first}'s date must not be before ${older.first}'s", newer.third >= older.third)
        }
    }

    @Test
    fun sectionsHoldOnlyLabelsAndFlatBulletsWrappedByTwoSpaces() {
        // The changelog's rules make the initial release one plain line.
        val initial = body.last { it.startsWith("## ") }.removePrefix("## ")
        var section = ""
        var inItem = false
        val problems = mutableListOf<String>()
        body.forEachIndexed { index, line ->
            val where = "line ${index + bodyStart() + 1} ($section)"
            when {
                line.startsWith("## ") -> { section = line.removePrefix("## "); inItem = false }
                line.isBlank() -> inItem = false
                line in labels -> inItem = false
                line.startsWith("- ") -> inItem = true
                line.startsWith("  ") && !line.startsWith("   ") && !line.trimStart().startsWith("- ") ->
                    if (!inItem) problems += "$where: a wrapped line with no bullet above it"
                section == initial && line.first().isLetter() -> Unit
                else -> problems += "$where: \"$line\" is not Fixed:/Added:, a \"- \" bullet or a two-space wrap"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun everySectionSaysSomethingAndRepeatsNoLabel() {
        val sections = Changelog.parse(text)
        assertTrue(sections.isNotEmpty())
        sections.forEach { section ->
            assertTrue("${section.title} is empty", section.groups.any { it.items.isNotEmpty() })
            val named = section.groups.mapNotNull { it.label }
            assertEquals("${section.title} repeats a label: $named", named.distinct(), named)
        }
    }

    private fun bodyStart() = text.lines().indexOfFirst { it.startsWith("## ") }

    private fun lineNumber(indexInBody: Int) = indexInBody + bodyStart() + 1
}
