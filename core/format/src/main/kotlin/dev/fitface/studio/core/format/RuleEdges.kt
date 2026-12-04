package dev.fitface.studio.core.format

/**
 * Which Rules reach past the face in a way a watch is not known to survive (issue #20).
 * Install warns about each one and still sends; see `DeliveryChecks`.
 *
 * The watch draws a Rule with LVGL's `lv_line`, its points the stored endpoints as they are,
 * and only from the first endpoint to the share of the way the reading has got: the update
 * (`0x2C1056C0`) sets the second point to `start + (end - start) * percent / 100`, truncated
 * as the firmware's signed division truncates. A piece whose two points share a `y` is drawn
 * flat, its thickness centred on that `y`: rows `y - t/2` to `y + (t-1)/2`.
 *
 * - **Flat past the top or bottom: reported.** A flat 4 px line at `y = 0`, rows -2..1,
 *   boot-looped a watch; at `y = 3` it drew. Flat lines past the left or right edge drew.
 * - **Upright past any edge: reported.** No catalogue face has one and none has been sent,
 *   so nothing shows which edges are safe.
 * - **Slanted: allowed.** Catalogue lines cross every edge (`00066` from `y = 0` and to
 *   `y = 404`, `00089` from `y = 419` at 59 px). A slanted line is still reported when a
 *   low reading draws a flat piece of it past the top or bottom; no catalogue line does.
 *
 * Round caps are not counted: they are drawn the way slanted lines are.
 */
internal object RuleEdges {
    enum class Crossing { FLAT, UPRIGHT }

    /** How the line from ([x1],[y1]) to ([x2],[y2]) at [thickness] crosses the face, or null. */
    fun crossing(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        thickness: Int,
        panelWidth: Int,
        panelHeight: Int,
    ): Crossing? {
        if (thickness <= 0) return null
        val above = thickness / 2
        val below = (thickness - 1) / 2
        if (x1 == x2 && y1 != y2) {
            val outside = x1 - above < 0 || x1 + below >= panelWidth ||
                minOf(y1, y2) < 0 || maxOf(y1, y2) - 1 >= panelHeight
            return Crossing.UPRIGHT.takeIf { outside }
        }
        // Every flat piece lies on the first endpoint's row, so if that row's stroke fits,
        // nothing flat can poke out at any reading.
        if (y1 - above >= 0 && y1 + below < panelHeight) return null
        for (percent in 1..100) {
            val x = x1 + (x2 - x1) * percent / 100
            val y = y1 + (y2 - y1) * percent / 100
            if (y == y1 && x != x1) return Crossing.FLAT
        }
        return null
    }

    /** Every Rule of [entry] that [crossing] reports, with how. */
    fun crossings(entry: ContainerEntry): List<Pair<WidgetRecord, Crossing>> {
        val panel = FaceRecordParser.panelSize(entry)
        if (panel.width <= 0 || panel.height <= 0) return emptyList()
        return FaceRecordParser.scanWidgets(entry)
            .filter { it.widgetType == WIDGET_BADGE }
            .mapNotNull { record ->
                crossing(
                    record.x,
                    record.y,
                    record.raw1C.toShort().toInt(),
                    record.raw1E.toShort().toInt(),
                    record.ruleThickness ?: 0,
                    panel.width,
                    panel.height,
                )?.let { record to it }
            }
    }
}
