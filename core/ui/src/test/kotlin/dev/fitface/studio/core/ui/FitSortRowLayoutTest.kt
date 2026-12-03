package dev.fitface.studio.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The sort chips must not move when the row is used.
 *
 * Two ways they did. Reversing the selected sort reworded its chip — "Edited last" became
 * "Edited first" — and the chip resized, shoving every chip after it sideways under the
 * finger that had just tapped it. And the two pages worded the same three chips differently,
 * so switching tabs moved the whole row as well.
 *
 * Both are fixed by the wording rather than by the layout: every page takes its labels from
 * [fitSortLabel], and both labels of a direction pair are the same number of characters. `labelMedium` is
 * `FontFamily.Monospace`, so equal length is equal width. These assertions are what stop a
 * later edit — or a translation — from quietly reintroducing the shove.
 *
 * Positions and sizes, not text, for the reason `FitTopBarLayoutTest` gives: Robolectric's
 * font metrics are not the device's. Comparing two strings measured the same way is sound
 * even when the absolute numbers are not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class FitSortRowLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var reversed by mutableStateOf(false)
    private var selected by mutableStateOf(FitSort.RECENT)

    @Test
    fun reversingASortDoesNotShoveTheChipsAfterIt() {
        // The complaint exactly: tapping the selected chip reworded it, the chip resized,
        // and every chip to its right jumped sideways under the finger that had just
        // tapped. Measuring the *neighbours* is what makes this test real — the selected
        // chip is first in the row, so its own left edge cannot move whatever it does.
        val labels = mutableMapOf<Pair<FitSort, Boolean>, String>()
        compose.setContent {
            for (option in FitSort.entries) {
                labels[option to false] = fitSortLabel(option, false)
                labels[option to true] = fitSortLabel(option, true)
            }
            FitFaceTheme(darkTheme = true) {
                Box(Modifier.width(360.dp)) {
                    FitSortRow(
                        options = FitSort.entries,
                        selected = selected,
                        reversed = reversed,
                        enabled = true,
                        kind = { it },
                        onSelect = {},
                        onReverse = {},
                    )
                }
            }
        }

        for (option in FitSort.entries) {
            // Every chip that is not the one being reversed keeps its wording, so each is
            // findable by the same string before and after.
            val neighbours = FitSort.entries.filter { it != option }
                .map { labels.getValue(it to false) }

            selected = option
            reversed = false
            compose.waitForIdle()
            val before = neighbours.map {
                compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.x
            }

            reversed = true
            compose.waitForIdle()
            val after = neighbours.map {
                compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.x
            }

            assertEquals("chips beside a reversed $option", before, after)
        }
    }

    @Test
    fun theSelectedChipSaysItsDirectionInWords() {
        // TalkBack reads "↓" as "down arrow", which does not say which end comes first.
        compose.setContent {
            FitFaceTheme(darkTheme = true) {
                FitSortRow(
                    options = FitSort.entries,
                    selected = selected,
                    reversed = reversed,
                    enabled = true,
                    kind = { it },
                    onSelect = {},
                    onReverse = {},
                )
            }
        }
        compose.onNodeWithContentDescription(
            "Sorted by Recent, most recent first. Tap to reverse.",
        ).assertExists()
        compose.onNodeWithContentDescription("Name, A to Z").assertExists()
        reversed = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription(
            "Sorted by Recent, least recent first. Tap to reverse.",
        ).assertExists()
    }

    /**
     * And the row has to fit the narrowest phone this app runs on.
     *
     * A 320dp screen leaves 288dp inside a page's insets. Three eight-character labels made
     * the row about 298dp wide, so the last chip was cut off by the screen edge — with the
     * arrow, the half of the label that says which way it sorts, in the part that had
     * scrolled out of sight. The row does scroll, which is why nothing threw. An earlier
     * per-label bound of eight characters promised that width would fit; on a device it did
     * not.
     *
     * Counted in characters rather than measured in pixels, for the reason
     * `FitTopBarLayoutTest` gives: Robolectric's font metrics are not the device's, and a
     * measurement that reads as fitting here can still clip in someone's hand. Characters
     * are exact — `labelMedium` is `FontFamily.Monospace`, which is the same property the
     * pair-length assertion below rests on. The 22 is worked out on [FitSortRow].
     */
    @Test
    fun theChipsFitTheNarrowestPhoneInEitherDirection() {
        var widest = 0
        compose.setContent {
            // The widest the row can be: each chip in whichever direction is longer.
            widest = FitSort.entries.sumOf { option ->
                maxOf(fitSortLabel(option, false).length, fitSortLabel(option, true).length)
            }
        }
        assertTrue("the chips' labels come to $widest characters; the row fits 22", widest <= 22)
    }

    @Test
    fun everyDirectionPairIsTheSameLengthInEveryLabel() {
        // The property the monospace font turns into equal width. Stated separately from the
        // measurement above so a translation that breaks it fails with the reason, not with
        // a pixel count.
        var pairs = emptyList<Pair<String, String>>()
        compose.setContent {
            pairs = FitSort.entries.map { option ->
                fitSortLabel(option, false) to fitSortLabel(option, true)
            }
        }
        for ((natural, flipped) in pairs) {
            assertEquals("\"$natural\" and \"$flipped\"", natural.length, flipped.length)
        }
    }
}
