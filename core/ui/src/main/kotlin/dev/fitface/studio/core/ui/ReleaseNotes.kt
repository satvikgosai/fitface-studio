package dev.fitface.studio.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * One version's notes, as plain values. `:core:ui` cannot see `:core:model`, so `:app` maps
 * them into these, as it does `UpdateDialogState`.
 *
 * @param title the version, `0.3.2`.
 * @param date the day it was published, or null.
 */
data class NotesSection(val title: String, val date: String?, val groups: List<NotesGroup>)

/** `Fixed`/`Added` (or no label) and its bullets, markup still in them. */
data class NotesGroup(val label: String?, val items: List<String>)

/**
 * "What's new": the installed version's notes, after an update (once) and from About.
 *
 * The notes are the version's own release-page text, which is its `CHANGELOG.md` section.
 */
@Composable
fun WhatsNewDialog(notes: NotesSection, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_whats_new_title)) },
        text = {
            // Scrolls: one version can be a dozen bullets.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                ReleaseNotes(
                    notes.groups,
                    heading = listOfNotNull(notes.title, notes.date).joinToString(" · "),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_diagnostics_close)) }
        },
    )
}

/**
 * One version's notes: an optional [heading] (the version and date), each label, then bullets
 * with a hanging indent. Each bullet is one node for a screen reader, without the bullet glyph.
 */
@Composable
fun ReleaseNotes(groups: List<NotesGroup>, modifier: Modifier = Modifier, heading: String? = null) {
    Column(modifier) {
        heading?.let {
            Text(it, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        }
        groups.forEachIndexed { index, group ->
            group.label?.let { label ->
                Text(
                    label,
                    modifier = Modifier.padding(top = if (index == 0 && heading == null) 0.dp else 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.fitText.secondary,
                )
            }
            group.items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .semantics(mergeDescendants = true) {},
                ) {
                    Text(
                        "•",
                        modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics {},
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(notesText(item), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * A bullet's text with its markup read: `**bold**` is bold; backticks and `[text](url)`
 * become their text. Links are not followed — release notes come from the network. Anything
 * unmatched is left as written.
 */
internal fun notesText(item: String): AnnotatedString = buildAnnotatedString {
    var index = 0
    while (index < item.length) {
        when {
            item.startsWith("**", index) -> {
                val end = item.indexOf("**", index + 2)
                if (end > index + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(item.substring(index + 2, end)) }
                    index = end + 2
                } else {
                    append("**")
                    index += 2
                }
            }
            item[index] == '`' -> {
                val end = item.indexOf('`', index + 1)
                if (end > index + 1) {
                    append(item.substring(index + 1, end))
                    index = end + 1
                } else {
                    append('`')
                    index++
                }
            }
            item[index] == '[' -> {
                val close = item.indexOf("](", index + 1)
                val end = if (close > index) item.indexOf(')', close + 2) else -1
                if (close > index && end > close) {
                    append(item.substring(index + 1, close))
                    index = end + 1
                } else {
                    append('[')
                    index++
                }
            }
            else -> {
                append(item[index])
                index++
            }
        }
    }
}
