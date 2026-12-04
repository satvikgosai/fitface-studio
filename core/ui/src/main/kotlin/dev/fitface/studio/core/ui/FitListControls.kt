package dev.fitface.studio.core.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/*
 * The search field and sort chips every list of faces or projects uses: Watch faces, Your
 * projects, and the import page's choice of a face to take from.
 *
 * Shared here rather than copied, because the pages have to read as one app: two hand-built
 * copies had already drifted in wording and spacing, and the import page had a bare text field
 * and no sort at all. The wording of every chip lives here too, so no page can word the same
 * order differently.
 */

/**
 * The three orders a list can be put in. Each page maps its own sort onto these, which is
 * what lets this module, which depends on nothing but Compose, own their wording.
 */
enum class FitSort { RECENT, NAME, NUMBER }

@Composable
fun FitSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Text("⌕", style = MaterialTheme.typography.titleLarge) },
        trailingIcon = {
            // Only while there is something to clear. A permanently visible × on an empty
            // field is a control that does nothing, and it would sit in the same place the
            // reader looks to confirm the field is empty.
            if (value.isNotEmpty()) {
                FitIconButton(
                    glyph = "×",
                    contentDescription = stringResource(R.string.ui_search_clear),
                    onClick = { onValueChange("") },
                    modifier = Modifier.padding(end = 8.dp),
                    enabled = enabled,
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {}),
    )
}

/**
 * The sort chips, where the selected one reverses on a second tap.
 *
 * Generic over each page's own sort enum; [kind] says which of the shared orders an option
 * is, and the wording follows from that.
 *
 * The row scrolls sideways, which is a fallback and not a licence to overflow it: a chip past
 * the right edge is a chip nothing on screen says is there. It has to fit unscrolled on the
 * narrowest phone this app runs on, and the budget is tight. At 320dp a page's 16dp insets
 * leave 288dp. The SORT label and its 3dp pad take 30dp and the three 7dp gaps 21dp, which
 * leaves 237dp for the chips. A chip is its label plus 28dp of padding at about 6.8dp a
 * character (`labelMedium` is monospace, so a character really is a unit of width; measured
 * on a device), so the three chips fit while their labels total 22 characters: 7 + 8 + 7 is
 * 234dp. Three eight-character labels came to 247dp and cut the last chip off at the screen
 * edge, arrow and all. `FitSortRowLayoutTest` holds the 22.
 */
@Composable
fun <T> FitSortRow(
    options: List<T>,
    selected: T,
    reversed: Boolean,
    enabled: Boolean,
    kind: (T) -> FitSort,
    onSelect: (T) -> Unit,
    onReverse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MicroLabel(stringResource(R.string.ui_sort_label), Modifier.padding(end = 3.dp))
        options.forEach { option ->
            val isSelected = option == selected
            // An unselected chip always names its natural order, so the row reads as a set of
            // orders to choose from. Only the selected one shows the direction it is in,
            // because only it can be reversed.
            val flipped = isSelected && reversed
            val spoken = fitSortSpokenLabel(kind(option), flipped)
            FitChip(
                text = fitSortLabel(kind(option), flipped),
                selected = isSelected,
                onClick = { if (isSelected) onReverse() else onSelect(option) },
                enabled = enabled,
                // Not RadioButton on the selected chip: it is already selected, and
                // announcing "radio button" says the only thing it does is become so.
                role = if (isSelected) Role.Button else Role.RadioButton,
                // In words, not the label: TalkBack reads "↓" as "down arrow", which says
                // nothing about which end of the list comes first.
                contentDescription = if (isSelected) {
                    stringResource(R.string.ui_sort_reverse_a11y, spoken)
                } else {
                    spoken
                },
            )
        }
    }
}

/**
 * What a sort chip says.
 *
 * Recent and Number carry an arrow, which reads the same way for both: ↓ is high to low (most
 * recent first, highest number first), ↑ low to high. Name says its direction in words. The
 * arrow sits against its word, with no space, to keep the row inside its width budget.
 * `↑` and `↓` are plain text glyphs — not `▲▼`, and not `⚙` or `ℹ`, which fall through to the
 * emoji font on many builds and would be the app's only colour characters.
 *
 * **Both labels of a pair are the same number of characters, and that is load-bearing.**
 * `labelMedium` is `FontFamily.Monospace`, so equal length is equal width — which is what
 * stops the selected chip from resizing when it is reversed and shoving every chip after it
 * sideways under the finger that just tapped it. A translation has to keep the pairs equal
 * too, or it reintroduces the shove.
 *
 * @param reversed whether the label is for the order backwards from its natural direction.
 *   Recent's natural direction is most recent first; Name's is A–Z; Number's is lowest first.
 */
@Composable
fun fitSortLabel(sort: FitSort, reversed: Boolean): String = stringResource(
    when (sort) {
        FitSort.RECENT -> if (reversed) R.string.ui_sort_recent_asc else R.string.ui_sort_recent_desc
        FitSort.NAME -> if (reversed) R.string.ui_sort_name_za else R.string.ui_sort_name_az
        FitSort.NUMBER -> if (reversed) R.string.ui_sort_number_desc else R.string.ui_sort_number_asc
    },
)

/** [fitSortLabel] in words, for assistive technology. */
@Composable
fun fitSortSpokenLabel(sort: FitSort, reversed: Boolean): String = stringResource(
    when (sort) {
        FitSort.RECENT ->
            if (reversed) R.string.ui_sort_recent_asc_a11y else R.string.ui_sort_recent_desc_a11y
        FitSort.NAME -> if (reversed) R.string.ui_sort_name_za_a11y else R.string.ui_sort_name_az_a11y
        FitSort.NUMBER ->
            if (reversed) R.string.ui_sort_number_desc_a11y else R.string.ui_sort_number_asc_a11y
    },
)
