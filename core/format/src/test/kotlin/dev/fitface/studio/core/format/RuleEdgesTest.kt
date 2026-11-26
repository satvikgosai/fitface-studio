package dev.fitface.studio.core.format

import dev.fitface.studio.core.format.RuleEdges.Crossing
import dev.fitface.studio.core.model.drawLeft
import dev.fitface.studio.core.model.drawTop
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Where a straight Rule may reach past the face (issue #20); Install warns about the rest.
 *
 * A flat 4 px line at y = 0, its rows -2..1, boot-looped a watch; at y = 3 it drew, and flat
 * lines past the left or right edge drew. Slanted catalogue lines cross every edge.
 */
class RuleEdgesTest {
    private fun crossing(x1: Int, y1: Int, x2: Int, y2: Int, thickness: Int = 4) =
        RuleEdges.crossing(x1, y1, x2, y2, thickness, 256, 402)

    @Test
    fun aFlatLineIsRefusedOnlyWhereItsThicknessLeavesTheTopOrBottom() {
        assertEquals("the reported line", Crossing.FLAT, crossing(14, 0, 242, 0))
        assertEquals(Crossing.FLAT, crossing(14, 1, 242, 1))
        assertNull("rows 0..3 are all on the face", crossing(14, 2, 242, 2))
        assertNull("the reporter's fix", crossing(14, 3, 242, 3))
        assertNull("rows 398..401", crossing(14, 400, 242, 400))
        assertEquals("rows 399..402", Crossing.FLAT, crossing(14, 401, 242, 401))
        // Odd thickness: rows y-2..y+2.
        assertEquals(Crossing.FLAT, crossing(14, 1, 242, 1, thickness = 5))
        assertNull(crossing(14, 2, 242, 2, thickness = 5))
    }

    @Test
    fun aFlatLinePastTheLeftOrRightIsAllowed() {
        assertNull(crossing(-60, 256, 100, 256))
        assertNull(crossing(150, 256, 320, 256))
    }

    @Test
    fun anUprightLineIsRefusedPastAnyEdge() {
        assertNull(crossing(40, 300, 40, 250, thickness = 8))
        assertEquals("columns -6..1", Crossing.UPRIGHT, crossing(-2, 300, -2, 250, thickness = 8))
        assertEquals("columns 254..261", Crossing.UPRIGHT, crossing(258, 300, 258, 250, thickness = 8))
        assertEquals(Crossing.UPRIGHT, crossing(40, -5, 40, 50, thickness = 8))
        assertEquals(Crossing.UPRIGHT, crossing(40, 300, 40, 410, thickness = 8))
        assertNull("rows 300..401", crossing(40, 300, 40, 402, thickness = 8))
    }

    @Test
    fun aSlantedLineCrossesAnyEdgeUnlessALowReadingDrawsItFlat() {
        assertNull("00089", crossing(55, 419, 222, 252, thickness = 59))
        assertNull("00066", crossing(85, 0, 37, 98, thickness = 22))
        assertNull("00066, briefly upright at 1%", crossing(158, 404, 218, 281, thickness = 22))
        // At 1% this draws (10,1)-(11,1): flat, rows -1..2.
        assertEquals(Crossing.FLAT, crossing(10, 1, 200, 3))
    }

    @Test
    fun aLineWithNothingToDrawIsAllowed() {
        assertNull(crossing(10, 0, 10, 0))
        assertNull(crossing(14, 0, 242, 0, thickness = 0))
    }

    // ---- on a real face ----------------------------------------------------------------

    private val root = Path.of(requireNotNull(System.getProperty("fit3.corpusRoot")))

    private fun face(id: String): Fit3Container {
        val name = "SM-R390_${id}_256x402"
        val path = root.resolve("SM_R390/$name/$name.bin")
        assumeTrue("corpus is not available at $root", Files.isRegularFile(path))
        return Fit3Container.parse(Files.readAllBytes(path))
    }

    /** `00106`'s battery line (widget 13, 4 px, (14,256)-(242,256)) with new endpoints. */
    private fun battery(x1: Int, y1: Int, x2: Int, y2: Int): Fit3Container {
        val source = face("00106")
        val style = source.entryByBasename("style0.bin")
        val rule = FaceRecordParser.scanWidgets(style).single { it.globalIndex == 13 }
        val data = style.data.copyOf()
        listOf(x1, y1, x2, y2).forEachIndexed { i, v ->
            data[rule.recordOffset + 0x18 + 2 * i] = v.toByte()
            data[rule.recordOffset + 0x19 + 2 * i] = (v shr 8).toByte()
        }
        return StructuralEditor.rebuild(source, mapOf(style.index to data)).container
    }

    @Test
    fun theReportedLineIsNamedAndStillSends() {
        val reported = DeliveryChecks.check(battery(14, 0, 242, 0), "00106")
        assertTrue(reported.refusals.toString(), reported.canSend)
        val line = reported.linesPastEdge.single()
        assertEquals("style0.bin", line.variant)
        assertEquals(13, line.globalIndex)
        assertFalse(line.upright)
        assertEquals("battery", line.reading)

        assertTrue(DeliveryChecks.check(battery(14, 2, 242, 2), "00106").linesPastEdge.isEmpty())
        assertTrue(DeliveryChecks.check(battery(-60, 256, 100, 256), "00106").linesPastEdge.isEmpty())
        assertTrue(DeliveryChecks.check(battery(258, 300, 258, 250), "00106").linesPastEdge.single().upright)
    }

    /** The box is where the watch draws: half the thickness above the stored row. */
    @Test
    fun aStraightRulesBoxIsCentredOnItsLineAndHeldOnTheFace() {
        val flat = FaceRecordParser.widgetGuides(face("00106").entryByBasename("style0.bin")).single { it.globalIndex == 13 }
        assertEquals(254, flat.drawTop)
        assertEquals(4, flat.height)
        assertEquals(14, flat.drawLeft)
        assertTrue(flat.mustStayOnFaceY)
        assertFalse(flat.mustStayOnFaceX)

        val upright = FaceRecordParser.widgetGuides(battery(40, 300, 40, 250).entryByBasename("style0.bin"))
            .single { it.globalIndex == 13 }
        assertEquals(38, upright.drawLeft)
        assertEquals(250, upright.drawTop)
        assertTrue(upright.mustStayOnFaceX)
        assertTrue(upright.mustStayOnFaceY)

        FaceRecordParser.widgetGuides(face("00066").entryByBasename("style0.bin"))
            .filter { it.type == WIDGET_BADGE }
            .forEach {
                assertFalse("slanted lines may hang off", it.mustStayOnFaceX || it.mustStayOnFaceY)
            }
    }
}
