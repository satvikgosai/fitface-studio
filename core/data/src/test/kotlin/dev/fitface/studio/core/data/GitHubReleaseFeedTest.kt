package dev.fitface.studio.core.data

import dev.fitface.studio.core.model.AppVersion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which release the update check offers, given a feed.
 *
 * The bodies here are cut down from the real response for
 * `satvikgosai/fitface-studio`, keeping the fields the parser reads and one or two it
 * ignores so `ignoreUnknownKeys` stays exercised.
 *
 * The first tests are the ones that matter: **releases up to 0.3.1 were published as
 * prereleases**, and v0.1.0 still is one, while later tags publish as full releases. A
 * parser that filtered prereleases out — which is what `/releases/latest` does — would
 * have reported that the app had no releases at all, and would still lose old notes.
 */
class GitHubReleaseFeedTest {

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = true,
        assets: String = asset("fitface-studio-${tag.removePrefix("v")}-debug.apk"),
        body: String? = null,
        publishedAt: String? = null,
    ) = """
        {
          "tag_name": "$tag",
          "draft": $draft,
          "prerelease": $prerelease,
          "created_at": "2026-08-18T14:28:01Z",
          ${body?.let { "\"body\": ${Json.encodeToString(JsonPrimitive(it))}," } ?: ""}
          ${publishedAt?.let { "\"published_at\": \"$it\"," } ?: ""}
          "assets": [$assets]
        }
    """.trimIndent()

    /** A body as `release.yml` writes it: the changelog section, `---`, then its own lines. */
    private fun notesBody(vararg fixes: String) =
        "\nFixed:\n\n" + fixes.joinToString("\n") { "- $it" } +
            "\n\n---\n\nA **debug** build. Signed with this project's debug key.\n\nSHA-256 of `x`: `y`\n"

    private fun version(text: String) = requireNotNull(AppVersion.parse(text))

    private fun asset(
        name: String,
        size: Long = 37_922_450,
        state: String = "uploaded",
    ) = """
        {
          "name": "$name",
          "size": $size,
          "state": "$state",
          "content_type": "application/vnd.android.package-archive",
          "browser_download_url": "https://github.com/satvikgosai/fitface-studio/releases/download/v0.1.1/$name"
        }
    """.trimIndent()

    private fun feed(vararg releases: String) = releases.joinToString(prefix = "[", postfix = "]")

    @Test
    fun aFeedOfNothingButPrereleasesStillYieldsARelease() {
        val newest = GitHubReleaseFeed.newest(feed(release("v0.1.1"), release("v0.1.0")))

        assertEquals("0.1.1", newest?.version?.raw)
        assertEquals("v0.1.1", newest?.tag)
        assertEquals("fitface-studio-0.1.1-debug.apk", newest?.assetName)
        assertEquals(37_922_450L, newest?.assetBytes)
    }

    @Test
    fun fullReleasesAndPrereleasesAreReadAlike() {
        val releases = GitHubReleaseFeed.parse(
            feed(
                release("v0.3.2", prerelease = false, body = notesBody("Two.")),
                release("v0.3.1", prerelease = false, body = notesBody("One.")),
                release("v0.1.0", prerelease = true, body = notesBody("Zero.")),
            ),
        )

        assertEquals(listOf("0.3.2", "0.3.1", "0.1.0"), releases.map { it.version.raw })
        assertEquals("0.3.2", GitHubReleaseFeed.newest(releases)?.version?.raw)
        assertEquals(listOf("Fixed:\n\n- Zero."), releases.filter { it.version.raw == "0.1.0" }.map { it.notes?.text })
    }

    /** The API returns newest-first today, but that is not a contract. */
    @Test
    fun theNewestIsChosenByVersionNotByFeedOrder() {
        val newest = GitHubReleaseFeed.newest(
            feed(release("v0.1.0"), release("v0.1.9"), release("v0.1.10"), release("v0.1.1")),
        )

        assertEquals("0.1.10", newest?.version?.raw)
    }

    @Test
    fun aDraftIsNotOffered() {
        val newest = GitHubReleaseFeed.newest(
            feed(release("v0.2.0", draft = true), release("v0.1.1")),
        )

        assertEquals("0.1.1", newest?.version?.raw)
    }

    /** Fail closed: no place in the ordering, so it is skipped rather than guessed at. */
    @Test
    fun aPreReleaseSuffixIsSkippedRatherThanMisordered() {
        val newest = GitHubReleaseFeed.newest(
            feed(release("v0.2.0-rc1"), release("v0.1.1")),
        )

        assertEquals("0.1.1", newest?.version?.raw)
    }

    @Test
    fun aReleaseWithNoUsableAssetIsSkipped() {
        assertNull(GitHubReleaseFeed.newest(feed(release("v0.1.1", assets = ""))))
        // Source archives are on every release and are not the app.
        assertNull(
            GitHubReleaseFeed.newest(
                feed(release("v0.1.1", assets = asset("fitface-studio-0.1.1-sources.zip"))),
            ),
        )
    }

    /** GitHub lists an asset while it is still uploading, and downloading that one 404s. */
    @Test
    fun anAssetStillUploadingIsSkipped() {
        val body = feed(
            release(
                "v0.1.1",
                assets = asset("fitface-studio-0.1.1-debug.apk", state = "starter"),
            ),
        )

        assertNull(GitHubReleaseFeed.newest(body))
    }

    @Test
    fun aZeroSizedAssetIsSkippedBecauseTheSizeIsCheckedAgainstIt() {
        val body = feed(
            release("v0.1.1", assets = asset("fitface-studio-0.1.1-debug.apk", size = 0)),
        )

        assertNull(GitHubReleaseFeed.newest(body))
    }

    /** Two debug APKs on one release is a situation nobody designed; do not guess. */
    @Test
    fun anAmbiguousReleaseIsSkippedUnlessOneAssetIsNamedForIt() {
        val ambiguous = feed(
            release(
                "v0.3.0",
                assets = asset("fitface-studio-0.3.0-alpha-debug.apk") + "," +
                    asset("fitface-studio-0.3.0-beta-debug.apk"),
            ),
        )
        assertNull(GitHubReleaseFeed.newest(ambiguous))

        // ...but an exact name for the version wins over its neighbour.
        val named = feed(
            release(
                "v0.3.0",
                assets = asset("fitface-studio-0.3.0-debug.apk") + "," +
                    asset("fitface-studio-0.3.0-beta-debug.apk"),
            ),
        )
        assertEquals("fitface-studio-0.3.0-debug.apk", GitHubReleaseFeed.newest(named)?.assetName)
    }

    @Test
    fun anEmptyFeedIsNotAFailure() {
        assertNull(GitHubReleaseFeed.newest("[]"))
    }

    @Test
    fun theEndpointIsTheReleaseListNotTheLatestRelease() {
        // Pinned because `/releases/latest` returns one release and skips prereleases, and
        // "What's new" needs the installed version's own release from the list.
        assertTrue(GitHubReleaseFeed.Endpoint.endsWith("/releases?per_page=10"))
        assertFalse(GitHubReleaseFeed.Endpoint.contains("/releases/latest"))
    }

    @Test
    fun eachReleaseCarriesItsOwnNotesAndDay() {
        val releases = GitHubReleaseFeed.parse(
            feed(
                release("v0.3.3", body = notesBody("Three."), publishedAt = "2026-12-20T09:14:02Z"),
                release("v0.3.2", body = notesBody("Two, wrapped\r\n  onto two lines.")),
            ),
        ).associateBy { it.version.raw }

        val three = releases.getValue("0.3.3").notes!!
        assertEquals("2026-12-20", three.date)
        assertEquals(version("0.3.3"), three.version)
        assertEquals("Fixed", three.groups.single().label)
        assertEquals(listOf("Three."), three.groups.single().items)

        val two = releases.getValue("0.3.2").notes!!
        assertNull("no publish time in the feed", two.date)
        assertEquals(listOf("Two, wrapped onto two lines."), two.groups.single().items)
    }

    /** A page without `---`, as every one was before 2026-12-03: no notes rather than the boilerplate. */
    @Test
    fun aReleaseWithoutTheSeparatorHasNoNotes() {
        val oldStyle = "A **debug** build. Signed with this project's debug key."
        val releases = GitHubReleaseFeed.parse(feed(release("v0.3.1", body = oldStyle), release("v0.3.0")))
        assertTrue(releases.all { it.notes == null })
        assertEquals(2, releases.size)
    }

    @Test
    fun theNewestKeepsItsOwnNotesOnly() {
        val newest = GitHubReleaseFeed.newest(
            feed(release("v0.3.2", body = notesBody("Two.")), release("v0.3.3", body = notesBody("Three."))),
        )
        assertEquals(listOf("Three."), newest?.notes?.groups?.single()?.items)
    }

    @Test
    fun aPublishTimeThatIsNotADateIsDropped() {
        val release = GitHubReleaseFeed.parse(feed(release("v0.3.2", body = notesBody("Two."), publishedAt = "soon"))).single()
        assertNull(release.notes?.date)
    }
}
