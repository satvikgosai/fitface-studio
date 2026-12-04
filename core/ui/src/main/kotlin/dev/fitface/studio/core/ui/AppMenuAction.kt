package dev.fitface.studio.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/**
 * What the app menu shows of a published update.
 *
 * @param available a newer version is published and not installed: the update entry reads
 *   **Update available** instead of **Check for update**, until it is installed.
 * @param new the update dialog has not offered it yet: the menu button and the entry carry a
 *   red dot.
 */
data class UpdateMark(val available: Boolean = false, val new: Boolean = false)

/**
 * Provided once, above the navigation, by the app, which runs the check, so the three
 * screens that carry the menu need not pass it along.
 */
val LocalUpdateMark = compositionLocalOf { UpdateMark() }

/**
 * The one action a top bar carries, and the three things behind it.
 *
 * There used to be a bare "Report a problem" button here. The app is sideloaded, reports
 * to no console and updates through no store, so it needs two more things a person can
 * reach — what version they are running, and whether there is a newer one — and three
 * buttons do not fit in a bar that has already had one width bug.
 *
 * **The control stays exactly one [FitIconButton].** `FitTopBar` gives its title column
 * `weight(1f)`, so every dp an action takes comes out of the title; a text-labelled action
 * once measured 109dp of a 360dp bar and ellipsized the subtitle on every editor page. A
 * `DropdownMenu` costs nothing against that budget because it is a `Popup` — a separate
 * window, measured outside this composition — and the anchoring [Box] wraps its content,
 * so what the bar's `Row` measures is still one 38dp square.
 * `FitTopBarLayoutTest.theOpenMenuCostsTheBarNoWidth` pins that.
 *
 * The glyph is `≡` rather than the platform's `⋮`, because the editor's Canvas page
 * already carries a `⋯` that *navigates to a page*. Two ellipses side by side, one a menu
 * and one a destination, is the ambiguity worth avoiding. `⚙` and `ℹ` were the other
 * candidates and were rejected: U+2699 and U+2139 fall through to the emoji font on many
 * Android builds and would render in colour, the only such glyph in the inventory.
 *
 * @param tint overrides the glyph colour. The library header uses it to mark a crash from
 *   the previous run without changing the control's size or shape.
 * @param contentDescription overrides the label. The crash case passes its own, so the
 *   offer still reaches someone using a screen reader — a colour alone cannot say "this is
 *   about the crash you just had".
 * @param reportLabel the first entry's label, and [reportTint] its colour. Both move for a
 *   crash too: an amber `≡` says much less than an amber `!` did, so the reason has to
 *   survive the extra tap.
 *
 * A published update ([LocalUpdateMark]) renames the update entry **Update available** until
 * it is installed, and puts a red dot in the button's corner and after the entry's words until
 * the update dialog has offered it. The button's dot is drawn over it,
 * not laid out, so it changes none of its dimensions.
 */
@Composable
fun AppMenuAction(
    onReportProblem: () -> Unit,
    onAbout: () -> Unit,
    onCheckForUpdate: () -> Unit,
    tint: Color? = null,
    contentDescription: String = stringResource(R.string.ui_app_menu_a11y),
    reportLabel: String = stringResource(R.string.ui_diagnostics_action),
    reportTint: Color? = null,
) {
    // `remember` and not `rememberSaveable`: a menu should be closed after a rotation or a
    // process restart, not reopen itself over whatever is on screen.
    var expanded by remember { mutableStateOf(false) }
    val update = LocalUpdateMark.current
    val updateDot = update.new && update.available

    Box {
        FitIconButton(
            glyph = "≡",
            contentDescription = if (updateDot) {
                stringResource(R.string.ui_app_menu_update_a11y, contentDescription)
            } else {
                contentDescription
            },
            onClick = { expanded = true },
            // Drawn over the button rather than laid out beside it: no size, padding or
            // position of the button changes with it.
            modifier = if (updateDot) {
                Modifier.drawWithContent {
                    drawContent()
                    // The drawn square is ICON_BUTTON_SIZE, centred in the larger touch
                    // bounds Material gives every button; measure from the square.
                    val square = ICON_BUTTON_SIZE.toPx()
                    val inset = UpdateDotInset.toPx()
                    drawCircle(
                        color = UpdateDotRed,
                        radius = UpdateDotSize.toPx() / 2,
                        center = Offset(
                            x = (size.width + square) / 2 - inset,
                            y = (size.height - square) / 2 + inset,
                        ),
                    )
                }
            } else {
                Modifier
            },
            tint = tint,
        )
        FitDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FitMenuEntry(reportLabel, reportTint) { expanded = false; onReportProblem() }
            FitMenuEntry(stringResource(R.string.ui_app_menu_about)) {
                expanded = false
                onAbout()
            }
            FitMenuEntry(
                stringResource(if (update.available) R.string.ui_app_menu_update_available else R.string.ui_app_menu_update),
                dot = updateDot,
            ) {
                expanded = false
                onCheckForUpdate()
            }
        }
    }
}

/**
 * The update dot: a plain red, in both themes, because the theme's `error` is a soft coral
 * that reads as a tint rather than as a notification. Its centre is [UpdateDotInset] in from
 * the square's top-right corner: with the 8dp corner radius and 1dp border, that keeps the
 * whole dot about 2dp clear of the outline, inside the box.
 */
private val UpdateDotRed = Color(0xFFFF3B30)
private val UpdateDotSize = 6.dp
private val UpdateDotInset = 6.5.dp

/**
 * Closes the menu **before** invoking the callback, in every entry.
 *
 * Each of these opens a dialog, and a popup left standing behind one is the first thing
 * that goes wrong with a construction like this.
 */
/**
 * A menu surface in this design: a lighter container and a 1dp border, never a shadow.
 *
 * Shared rather than copied because there are two menus now — this bar's, and the one on a
 * project row — and a second hand-assembled `DropdownMenu` had already drifted: it took
 * Material's default entry type, `labelLarge`, against this one's `bodyMedium`, so the same
 * gesture produced two different-looking menus in one app.
 */
@Composable
fun FitDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.small,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        // Elevation in this design is a lighter surface and a 1dp border, never a shadow.
        // Material's own default would put one here.
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        content = content,
    )
}

/**
 * One line of a [FitDropdownMenu].
 *
 * @param tint overrides the label colour — the crash offer uses it, and so does a
 *   destructive entry, which takes `colorScheme.error` like every other danger in the app.
 * @param fontFamily draws the label in that family, for a menu that picks a font.
 * @param selected marks the current choice in a menu that picks one: a trailing `✓`, and
 *   selected state for a screen reader.
 *
 * Every caller closes the menu before it runs its callback: these all open a dialog or
 * navigate, and a popup left standing behind one is the first thing to go wrong here.
 */
@Composable
fun FitMenuEntry(
    label: String,
    tint: Color? = null,
    fontFamily: FontFamily? = null,
    selected: Boolean = false,
    dot: Boolean = false,
    onClick: () -> Unit,
) {
    val dotLabel = stringResource(R.string.ui_app_menu_update_dot_a11y)
    DropdownMenuItem(
        text = {
            // The dot follows the label rather than taking the trailing slot: that slot sits
            // at the menu's right edge, as far from a short label as the longest one is long.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.let { style -> fontFamily?.let { style.copy(fontFamily = it) } ?: style },
                    color = tint ?: MaterialTheme.colorScheme.onSurface,
                )
                if (dot) {
                    Box(
                        Modifier
                            .padding(start = 6.dp)
                            .size(UpdateDotSize)
                            .background(UpdateDotRed, CircleShape)
                            .semantics { contentDescription = dotLabel },
                    )
                }
            }
        },
        onClick = onClick,
        modifier = if (selected) Modifier.semantics { this.selected = true } else Modifier,
        trailingIcon = if (selected) {
            { Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
        } else {
            null
        },
    )
}
