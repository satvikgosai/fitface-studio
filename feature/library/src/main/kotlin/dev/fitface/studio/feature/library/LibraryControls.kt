package dev.fitface.studio.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.CatalogSort
import dev.fitface.studio.core.model.ProjectSort
import dev.fitface.studio.core.ui.FitHeading
import dev.fitface.studio.core.ui.FitSearchField
import dev.fitface.studio.core.ui.FitSort
import dev.fitface.studio.core.ui.FitSortRow
import dev.fitface.studio.core.ui.InfoText
import dev.fitface.studio.core.ui.fitText

/**
 * What sits above both library lists: `:core:ui`'s search field and sort chips, and the
 * count line, laid out once.
 *
 * The field and chips are shared with the import page's face list, so all three pages read
 * as one app; see `FitListControls.kt`. The layout around them is the library's own.
 *
 * Both are emitted as the first item *inside* each page's list, so they scroll away with it.
 * That is deliberate: the header above them already takes 41% of a landscape phone before a
 * single row, and pinning these as well would leave a face grid barely taller than one card.
 *
 * They are laid out by one composable, [LibraryPageControls], rather than assembled twice.
 * Two copies had already drifted: the catalogue inset its grid by 16dp and the projects list
 * by 20dp, and the top padding differed by 2dp, so the search field and every sort chip
 * stepped sideways and up whenever you switched tabs. One layout and one [LibraryPageInsets]
 * is what makes that impossible rather than merely fixed.
 */

/**
 * The insets both library pages lay their list out with.
 *
 * Shared so the controls sit at the same place on each. The rows and the cards inside the
 * lists differ, but what is above them must not.
 */
internal val LibraryPageInsets = PaddingValues(
    start = 16.dp,
    top = 14.dp,
    end = 16.dp,
    bottom = 28.dp,
)
/** Which shared order a catalogue sort is. The import page maps the same way. */
internal fun CatalogSort.kind(): FitSort = when (this) {
    CatalogSort.RECENT -> FitSort.RECENT
    CatalogSort.NAME -> FitSort.NAME
    CatalogSort.NUMBER -> FitSort.NUMBER
}

/**
 * Which shared order a project sort is: the same three chips, worded the same, as the
 * catalogue's. The two pages order different things — a face is recent when someone last used
 * it, a project when its owner last edited it — but the chips sit in the same place and mean
 * the same kind of thing, and identical labels are what let someone switch tabs without the
 * row moving under their finger.
 */
internal fun ProjectSort.kind(): FitSort = when (this) {
    ProjectSort.RECENT -> FitSort.RECENT
    ProjectSort.NAME -> FitSort.NAME
    ProjectSort.NUMBER -> FitSort.NUMBER
}

/**
 * The search field, the sort chips and the count line, in that order — the whole of what
 * sits above either library list.
 *
 * One composable for both pages on purpose; see the note at the top of this file.
 */
@Composable
internal fun <T> LibraryPageControls(
    query: String,
    onQuery: (String) -> Unit,
    searchPlaceholder: String,
    searchEnabled: Boolean,
    sortOptions: List<T>,
    sort: T,
    sortReversed: Boolean,
    sortEnabled: Boolean,
    sortKind: (T) -> FitSort,
    onSort: (T) -> Unit,
    onReverseSort: () -> Unit,
    sourceLabel: String,
    countLabel: String,
    modifier: Modifier = Modifier,
    /** Something true of the list as a whole worth knowing, behind an ⓘ by its label. */
    sourceInfo: String? = null,
) {
    Column(modifier) {
        FitSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = searchPlaceholder,
            enabled = searchEnabled,
        )
        FitSortRow(
            options = sortOptions,
            selected = sort,
            reversed = sortReversed,
            enabled = sortEnabled,
            kind = sortKind,
            onSelect = onSort,
            onReverse = onReverseSort,
            modifier = Modifier.padding(top = 11.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FitHeading(
                sourceLabel,
                info = sourceInfo?.let { text -> { InfoText(text) } },
            )
            Text(
                countLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.fitText.secondary,
            )
        }
    }
}
