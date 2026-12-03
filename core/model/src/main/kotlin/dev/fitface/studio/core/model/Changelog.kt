package dev.fitface.studio.core.model

/**
 * One version's entry in `CHANGELOG.md`.
 *
 * @param title the version as written (`0.3.1`), or `Unreleased`.
 * @param version [title] parsed, or null for `Unreleased`.
 * @param code the version code the heading names, when it names one.
 * @param date the heading's `yyyy-mm-dd`, as written.
 */
data class ChangelogSection(
    val title: String,
    val version: AppVersion?,
    val code: Int?,
    val date: String?,
    val groups: List<ChangelogGroup>,
)

/**
 * `Fixed:` or `Added:` and the bullets under it. [label] is null for bullets that sit under
 * no label. Each item is one bullet with its wrapped lines joined, inline markup left in
 * place for the renderer.
 */
data class ChangelogGroup(val label: String?, val items: List<String>)

/**
 * Reads the changelog the release workflow publishes on each release page, for the app's
 * "What's new" and the update offer.
 *
 * The format is the one `CHANGELOG.md`'s own comment sets out, and that
 * `ChangelogFormatTest` holds the real file to: `## <version> (code `<n>`) — <date>`
 * headings, `Fixed:`/`Added:` labels, flat `- ` bullets hard-wrapped with a two-space
 * indent. Wrapped lines are joined the way `release.yml`'s "Read the changelog entry" step
 * joins them, so the app and the release page say the same thing.
 *
 * Lenient on purpose: release notes arrive over the network and may have been edited by
 * hand, so anything unexpected becomes text rather than an exception.
 */
object Changelog {

    private val Heading = Regex("""^## (\S+)(?: \(code `(\d+)`\))?(?: — (\d{4}-\d{2}-\d{2}))?\s*$""")
    /** `Fixed:` alone on a line, or a `###` heading. */
    private val LabelLine = Regex("""^(?:([A-Za-z][A-Za-z ]{0,30}):|#{3,6}\s+(.+?))\s*$""")
    private val ListItem = Regex("""^\s*(?:[-*+]|\d+[.)])\s+(.*)$""")

    /** Every `## ` section in [text], in file order. Text before the first is ignored. */
    fun parse(text: String): List<ChangelogSection> = sections(text.lineSequence()).toList()

    /**
     * The sections of [lines], one at a time: a section is parsed only when it is asked for,
     * and lines are read only up to the heading after it.
     */
    fun sections(lines: Sequence<String>): Sequence<ChangelogSection> = sequence {
        var heading: MatchResult? = null
        val body = mutableListOf<String>()
        fun close(): ChangelogSection? {
            val match = heading ?: return null
            val title = match.groupValues[1]
            return ChangelogSection(
                title = title,
                version = AppVersion.parse(title),
                code = match.groupValues[2].toIntOrNull(),
                date = match.groupValues[3].ifEmpty { null },
                groups = parseBody(body.joinToString("\n")),
            ).also { body.clear() }
        }
        var inComment = false
        for (raw in lines) {
            val line = raw.removeSuffix("\r")
            // The rules at the top of CHANGELOG.md are an HTML comment and quote a heading.
            if (inComment || line.trimStart().startsWith("<!--")) {
                inComment = !line.contains("-->")
                continue
            }
            if (line.startsWith("## ")) {
                close()?.let { yield(it) }
                // A heading that is not a version heading still ends the previous section,
                // and its own body is dropped rather than shown under the wrong title.
                heading = Heading.find(line)
                continue
            }
            if (heading != null) body += line
        }
        close()?.let { yield(it) }
    }

    /**
     * The groups in one section's body. A line that ends in `:` on its own, or a `###`
     * heading, starts a group; a list item starts a bullet; any other line continues the
     * bullet before it, or starts one if there is none.
     */
    fun parseBody(text: String): List<ChangelogGroup> {
        val groups = mutableListOf<ChangelogGroup>()
        var label: String? = null
        val items = mutableListOf<StringBuilder>()
        var joining = false
        fun closeGroup() {
            if (items.isNotEmpty()) groups += ChangelogGroup(label, items.map { it.toString() })
            items.clear()
        }
        for (raw in lines(text)) {
            val line = raw.trimEnd()
            if (line.isBlank()) {
                joining = false
                continue
            }
            val item = ListItem.find(line)
            if (item != null) {
                items += StringBuilder(item.groupValues[1].trim())
                joining = true
                continue
            }
            // Only a line at the margin can be a label: an indented one is a wrapped bullet.
            val labelMatch = if (line.first().isWhitespace()) null else LabelLine.find(line)
            if (labelMatch != null) {
                closeGroup()
                label = labelMatch.groupValues[1].ifEmpty { labelMatch.groupValues[2] }.trim()
                joining = false
                continue
            }
            if (joining && items.isNotEmpty()) {
                items.last().append(' ').append(line.trim())
            } else {
                items += StringBuilder(line.trim())
                joining = true
            }
        }
        closeGroup()
        return groups
    }

    /**
     * The changelog part of a published release's notes, as text: what comes before the first
     * line that is exactly `---`, which `release.yml` writes between the changelog and its own
     * signing and checksum lines. [parseBody] reads it.
     *
     * Null when there is no such line — notes edited by hand, or a page as written before
     * 2026-12-03 — so the boilerplate is never shown as though it were what changed; and null
     * when the text above it holds nothing to show.
     */
    fun releaseNotes(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val capped = body.take(MaxReleaseNotesChars)
        val all = lines(capped)
        val separator = all.indexOfFirst { it.trim() == "---" }
        if (separator < 0) return null
        val text = all.subList(0, separator).joinToString("\n").trim()
        return text.takeIf { parseBody(it).isNotEmpty() }
    }

    /** Release notes are read only this far; a changelog section is a few hundred. */
    const val MaxReleaseNotesChars = 8 * 1024

    private fun lines(text: String): List<String> = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
}

/**
 * Whether to show "What's new" when the app starts.
 *
 * The notes are this version's own, from its release page, cached once a check has fetched
 * them; the app records the version it last showed. A fresh install has nothing to tell. An
 * update shows the installed version's notes once, as soon as they are cached: the first
 * launch can be offline, so they may arrive a launch or two later, but they are not lost.
 */
object WhatsNew {

    enum class Action {
        /** Show nothing now, record nothing: the notes may still arrive. */
        Nothing,
        /** Show this version's notes, and record it when they are dismissed. */
        Show,
        /** Show nothing, and record this version straight away. */
        Record,
    }

    /**
     * @param installed this build's `versionName`, parsed.
     * @param lastShown the version recorded last time, or null if none ever was.
     * @param isUpdate this install replaced an earlier one (`lastUpdateTime > firstInstallTime`).
     * @param hasNotes this version's published notes are cached.
     */
    fun decide(installed: AppVersion?, lastShown: AppVersion?, isUpdate: Boolean, hasNotes: Boolean): Action {
        if (installed == null) return Action.Nothing
        if (lastShown != null && lastShown >= installed) {
            // Recorded already, or a downgrade, which has nothing new to tell.
            return if (lastShown > installed) Action.Record else Action.Nothing
        }
        if (!isUpdate) return Action.Record
        // A local build between releases has no notes and never will. Recording it would
        // hide the real release's notes when it arrives with the same version name.
        return if (hasNotes) Action.Show else Action.Nothing
    }
}
