package dev.fitface.studio.core.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "What's new" shows the installed version's notes alone, under its version and date. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class WhatsNewDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsTheVersionItsDateAndItsNotes() {
        compose.setContent {
            FitFaceTheme {
                WhatsNewDialog(
                    NotesSection(
                        "0.3.2",
                        "2026-12-20",
                        listOf(NotesGroup("Fixed", listOf("First **fix**.")), NotesGroup("Added", listOf("A thing."))),
                    ),
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("0.3.2 · 2026-12-20").assertIsDisplayed()
        compose.onNodeWithText("Fixed").assertIsDisplayed()
        compose.onNodeWithText("First fix.").assertIsDisplayed()
        compose.onNodeWithText("A thing.").assertIsDisplayed()
        assertEquals("one heading", 1, compose.onAllNodesWithText("0.3.2", substring = true).fetchSemanticsNodes().size)
    }
}
