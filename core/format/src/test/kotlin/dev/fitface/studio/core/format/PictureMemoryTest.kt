package dev.fitface.studio.core.format

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The picture memory Install warns above is the most any catalogue style holds, so no Samsung
 * face is ever warned about, and the number is measured rather than chosen.
 */
class PictureMemoryTest {
    private val root = Path.of(requireNotNull(System.getProperty("fit3.corpusRoot")))

    @Test
    fun theProvenFigureIsTheHeaviestCatalogueStyle() {
        val faces = root.resolve("SM_R390")
        assumeTrue("corpus is not available at $root", Files.isDirectory(faces))
        val measured = faces.listDirectoryEntries("SM-R390_*_256x402").flatMap { directory ->
            val bin = directory.resolve("${directory.name}.bin")
            if (!Files.isRegularFile(bin)) return@flatMap emptyList()
            FaceResources.variantEntries(Fit3Container.parse(Files.readAllBytes(bin))).map { entry ->
                "${directory.name}/${entry.basename}" to PictureMemory.residentBytes(entry)
            }
        }
        assertTrue("expected the catalogue, measured ${measured.size}", measured.size >= 400)
        val heaviest = measured.maxBy { it.second }
        assertEquals("SM-R390_00015_256x402/style0.bin", heaviest.first)
        assertEquals(PictureMemory.PROVEN_BYTES.toLong(), heaviest.second)
    }

    /** The heaviest Samsung face is under the warning, with room to spare. */
    @Test
    fun theWarningIsPastTheHeaviestSamsungFace() {
        assertTrue(PictureMemory.WARN_BYTES > PictureMemory.PROVEN_BYTES)
        assertEquals(819_200, PictureMemory.WARN_BYTES)
    }

    /** One more full-panel picture with alpha on the heaviest face: warned about, still sendable. */
    @Test
    fun aStylePastTheProvenFigureIsReportedAndStillSends() {
        val name = "SM-R390_00015_256x402"
        val path = root.resolve("SM_R390/$name/$name.bin")
        assumeTrue("corpus is not available at $root", Files.isRegularFile(path))
        val source = Fit3Container.parse(Files.readAllBytes(path))
        val picture = WatchProbes.rgb565AlphaRaster(256, 402, IntArray(256 * 402) { 0x80FF8000.toInt() })
        val heavier = WatchProbes.append(source, WatchProbes.STYLE, WatchProbes.staticRecord(0, 0), listOf(picture), listOf(0x20))

        val report = DeliveryChecks.check(heavier, "00015")
        assertTrue(report.refusals.toString(), report.canSend)
        val heavy = report.heavyPictures.single()
        assertEquals("style0.bin", heavy.variant)
        assertEquals(PictureMemory.residentBytes(heavier.entryByBasename("style0.bin")), heavy.bytes)
        assertTrue(heavy.bytes > PictureMemory.WARN_BYTES)
    }
}
