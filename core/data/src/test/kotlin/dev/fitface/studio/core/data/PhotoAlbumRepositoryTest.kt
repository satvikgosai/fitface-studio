package dev.fitface.studio.core.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import dev.fitface.studio.core.model.CatalogFace
import dev.fitface.studio.core.model.DownloadProgress
import dev.fitface.studio.core.model.FaceCatalog
import dev.fitface.studio.core.model.FaceCatalogRepository
import dev.fitface.studio.core.model.FacePackage
import dev.fitface.studio.core.model.FaceStyleOption
import dev.fitface.studio.core.model.ImageFit
import dev.fitface.studio.core.model.DraftPhoto
import dev.fitface.studio.core.model.PhotoDraft
import dev.fitface.studio.core.model.ImagePlacement
import dev.fitface.studio.core.model.KeptPhoto
import dev.fitface.studio.core.model.MAX_ALBUM_PHOTO_BYTES
import dev.fitface.studio.core.model.PhotoAlbumFace
import dev.fitface.studio.core.model.PhotoClock
import dev.fitface.studio.core.model.PhotoClockColour
import dev.fitface.studio.core.model.PhotoClockOptions
import dev.fitface.studio.core.model.PhotoClockSetting
import dev.fitface.studio.core.model.PhotoClockSource
import dev.fitface.studio.core.model.PhotoClockType
import dev.fitface.studio.core.model.WatchFaceException
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Native graphics: the photo is really decoded, placed and encoded as a PNG. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoAlbumRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aPlacedPhotoBecomesThe256By402RgbPngTheWatchTakes() = runBlocking {
        // Twice as wide as tall, left red and right blue: covering the tall face crops it to
        // the middle, so the face's left edge is red and its right edge is blue.
        val photo = repository(jpeg(800, 400)).encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.COVER))
        val bytes = photo.copyBytes()
        assertEquals(2, bytes[25].toInt())
        val md5 = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        assertEquals("$md5.png", photo.fileName)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(256, decoded.width)
        assertEquals(402, decoded.height)
        assertTrue(Color.red(decoded.getPixel(5, 200)) > 180)
        assertTrue(Color.blue(decoded.getPixel(250, 200)) > 180)
    }

    /** One colour rule with the Background page: a white photo coloured blue is sent blue. */
    @Test
    fun aColouredPhotoIsSentInItsColour() = runBlocking {
        val photo = repository(jpeg(256, 402, Color.WHITE)).encode("content://fitface/white.jpg",
            ImagePlacement(fit = ImageFit.STRETCH, tint = 0xFF0000FF.toInt()))
        val bytes = photo.copyBytes()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val centre = decoded.getPixel(128, 201)
        assertTrue(Color.blue(centre) > 230 && Color.red(centre) < 30 && Color.green(centre) < 30)
    }

    /** Sent at the watch's own colour precision: it looks the same there and the file is smaller. */
    @Test
    fun aPhotoIsSentAtTheWatchsOwnColourPrecision() = runBlocking {
        val bytes = repository(jpeg(800, 400)).encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.COVER)).copyBytes()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        for (x in 0 until 256 step 7) for (y in 0 until 402 step 7) {
            val pixel = decoded.getPixel(x, y)
            assertEquals(0, Color.red(pixel) and 0x07)
            assertEquals(0, Color.green(pixel) and 0x03)
            assertEquals(0, Color.blue(pixel) and 0x07)
        }
    }

    /**
     * A photo too detailed to fit at the watch's precision is sent coarser, inside the size the
     * watch has the memory to decode (issue #20), rather than left to restart it.
     */
    @Test
    fun aDetailedPhotoIsMadeCoarserUntilTheWatchCanDecodeIt() = runBlocking {
        // Four levels per channel, with detail in the bits the watch keeps but a coarser step drops.
        val random = java.util.Random(20)
        val argb = IntArray(256 * 402) {
            val level = { bits: Int -> (random.nextInt(4) * 85 + random.nextInt(2) * (1 shl bits)).coerceAtMost(255) }
            (0xFF shl 24) or (level(3) shl 16) or (level(2) shl 8) or level(3)
        }
        val full = png(argb)
        assertTrue("premise: ${full.size} bytes at full colour", full.size > MAX_ALBUM_PHOTO_BYTES)
        val sent = repository(full).encode("content://fitface/detail.png", ImagePlacement(fit = ImageFit.STRETCH)).copyBytes()
        assertTrue("${sent.size} bytes", sent.size <= MAX_ALBUM_PHOTO_BYTES)
        // Not at the watch's precision but a coarser one: 16 reds, spread over 0..255.
        val decoded = BitmapFactory.decodeByteArray(sent, 0, sent.size)
        for (x in 0 until 256 step 5) for (y in 0 until 402 step 5) assertEquals(0, Color.red(decoded.getPixel(x, y)) % 17)
    }

    @Test
    fun aPhotoTooDetailedAtEveryPrecisionSaysSo() {
        val random = java.util.Random(20)
        val noise = png(IntArray(256 * 402) { random.nextInt() or (0xFF shl 24) })
        val error = assertThrows(WatchFaceException::class.java) {
            runBlocking { repository(noise).encode("content://fitface/noise.png", ImagePlacement(fit = ImageFit.STRETCH)) }
        }
        assertEquals(
            "This photo has too much fine detail for the watch's memory. Choose another, or zoom in on part of it.",
            error.userMessage,
        )
    }

    @Test
    fun anUnreadablePhotoSaysSo() {
        val error = assertThrows(WatchFaceException::class.java) {
            runBlocking { repository("not an image".toByteArray()).encode("content://fitface/x", ImagePlacement()) }
        }
        assertEquals("This photo could not be read. Choose a PNG or JPEG.", error.userMessage)
    }

    /**
     * A sent photo is kept as it was sent, beside its reduced original and where it was placed,
     * and comes back with the album: its copy for the thumbnail and for sending again, its
     * original for placing it again.
     */
    @Test
    fun aSentPhotoIsKeptAndComesBackWithTheAlbum() = runBlocking {
        val repository = repository(jpeg(800, 400))
        assertEquals(PhotoAlbumFace(254, listOf("photo_clock_default_bg.png")), repository.album(face).face)
        val placement = ImagePlacement(fit = ImageFit.CONTAIN, zoom = 1.5f, offsetX = 0.1f, tint = 0xFF00FF00.toInt())
        val photo = repository.encode("content://fitface/photo.jpg", placement)
        val source = repository.preview("content://fitface/photo.jpg")
        val recorded = repository.recordAlbum(254, listOf(photo.fileName), photo.fileName,
            listOf(KeptPhoto(photo, source, placement)))
        assertEquals(listOf(photo.fileName), recorded.map { it.name })

        val album = repository.album(face)
        val sent = album.sent.single()
        assertEquals(photo.fileName, album.shown)
        assertEquals(placement, sent.placement)
        assertEquals(256 to 402, sent.preview?.width to sent.preview?.height)
        assertTrue(sent.kept && sent.changeable)
        assertEquals(6, album.room)
        assertArrayEquals(photo.copyBytes(), repository.keptPhoto(254, photo.fileName)?.copyBytes())
        val kept = requireNotNull(repository.keptSource(254, photo.fileName))
        assertEquals(source.width to source.height, kept.width to kept.height)
    }

    /** Placed again from the kept original: drawn the same way a picked file is. */
    @Test
    fun aPhotoPlacedAgainIsDrawnFromItsKeptOriginal() = runBlocking {
        val repository = repository(jpeg(800, 400))
        val source = repository.preview("content://fitface/photo.jpg")
        val again = repository.encode(source, ImagePlacement(fit = ImageFit.COVER))
        val decoded = BitmapFactory.decodeByteArray(again.copyBytes(), 0, again.size)
        assertTrue(Color.red(decoded.getPixel(5, 200)) > 180)
        assertTrue(Color.blue(decoded.getPixel(250, 200)) > 180)
    }

    /** A photo no longer listed loses its copies; scratch files a killed write left go too. */
    @Test
    fun copiesOfPhotosNoLongerListedAreDeleted() = runBlocking {
        val repository = repository(jpeg(800, 400))
        val source = repository.preview("content://fitface/photo.jpg")
        val first = repository.encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.COVER))
        val second = repository.encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.CONTAIN))
        repository.recordAlbum(254, listOf(first.fileName, second.fileName), first.fileName, listOf(
            KeptPhoto(first, source, ImagePlacement(fit = ImageFit.COVER)),
            KeptPhoto(second, source, ImagePlacement(fit = ImageFit.CONTAIN)),
        ))
        val folder = File(context.filesDir, "photo-album/254")
        File(folder, ".left-behind.tmp").writeText("x")
        repository.recordAlbum(254, listOf(second.fileName), second.fileName)
        assertEquals(
            setOf("album.json", second.fileName, second.fileName.removeSuffix(".png") + ".source.jpg"),
            folder.list()!!.toSet(),
        )
        assertEquals(listOf(second.fileName), repository.album(face).names)
        assertNull(repository.keptPhoto(254, first.fileName))
        repository.recordAlbum(254, emptyList(), null)
        assertEquals(emptyList<String>(), repository.album(face).names)
    }

    /**
     * Photos recorded before copies were kept, by name alone in the preferences, are still
     * listed: shown and removable, but neither changeable nor sent again.
     */
    @Test
    fun photosSentBeforeCopiesWereKeptAreListedByName() = runBlocking {
        val repository = repository(ByteArray(0))
        val names = listOf("0123456789abcdef0123456789abcdef.png", "fedcba9876543210fedcba9876543210.png")
        repository.recordAlbum(254, names, null)
        // As an older build leaves it: the preferences hold the names, and there is no album file.
        File(context.filesDir, "photo-album/254/album.json").delete()
        val album = repository.album(face)
        assertEquals(names, album.names)
        assertTrue(album.sent.none { it.kept || it.changeable })
        assertNull(repository.keptPhoto(254, names[0]))
        assertEquals(5, album.room)
    }

    /**
     * Picks not yet sent survive leaving the page: the draft comes back with each original,
     * placement and replaced photo. A change of place rewrites only the list, an empty draft
     * clears the folder, and recording a sent album leaves the draft alone.
     */
    @Test
    fun aDraftIsSavedAndComesBack() = runBlocking {
        val repository = repository(jpeg(800, 400))
        val source = repository.preview("content://fitface/photo.jpg")
        val key = "0f0e0d0c-0b0a-4908-8706-050403020100"
        val replaced = "fedcba9876543210fedcba9876543210.png"
        val placement = ImagePlacement(fit = ImageFit.STRETCH, zoom = 1.25f, offsetY = -0.2f, tint = 0xFFFF0000.toInt())
        val takenOut = "0123456789abcdef0123456789abcdef.png"
        repository.saveDraft(254, PhotoDraft(listOf(DraftPhoto(key, source, placement, replaced)), listOf(takenOut), key))
        repository.draftWrite?.join()
        val original = File(context.filesDir, "photo-album/254/draft/$key.jpg")
        val written = original.readBytes()

        val draft = repository.draft(254)
        assertEquals(listOf(takenOut), draft.takenOut)
        assertEquals(key, draft.shown)
        val back = draft.photos.single()
        assertEquals(key, back.key)
        assertEquals(placement, back.placement)
        assertEquals(replaced, back.replaces)
        assertEquals(source.width to source.height, back.source.width to back.source.height)

        repository.saveDraft(254, PhotoDraft(listOf(DraftPhoto(key, back.source, placement.copy(zoom = 2f), null))))
        repository.draftWrite?.join()
        assertArrayEquals("the original is written once", written, original.readBytes())
        assertEquals(2f, repository.draft(254).photos.single().placement.zoom)

        repository.recordAlbum(254, emptyList(), null)
        assertEquals(1, repository.draft(254).photos.size)
        // Only photos taken out is still a draft.
        repository.saveDraft(254, PhotoDraft(takenOut = listOf(takenOut)))
        repository.draftWrite?.join()
        assertEquals(listOf(takenOut), repository.draft(254).takenOut)
        repository.saveDraft(254, PhotoDraft())
        repository.draftWrite?.join()
        assertTrue(repository.draft(254).isEmpty)
        assertTrue(!File(context.filesDir, "photo-album/254/draft").exists())
    }

    /** A kept copy that is not the photo of that name is not sent as it. */
    @Test
    fun aKeptCopyThatNoLongerMatchesItsNameIsNotSent() = runBlocking {
        val repository = repository(jpeg(800, 400))
        val source = repository.preview("content://fitface/photo.jpg")
        val photo = repository.encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.COVER))
        val other = repository.encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.CONTAIN))
        repository.recordAlbum(254, listOf(photo.fileName), photo.fileName,
            listOf(KeptPhoto(photo, source, ImagePlacement(fit = ImageFit.COVER))))
        File(context.filesDir, "photo-album/254/${photo.fileName}").writeBytes(other.copyBytes())
        assertNull(repository.keptPhoto(254, photo.fileName))
    }

    @Test
    fun aPackageThatDeclaresNoAlbumIsRefused() {
        val error = assertThrows(WatchFaceException::class.java) {
            runBlocking { repository(ByteArray(0), metadata = false).album(face) }
        }
        assertEquals("This face's package does not say it takes photos, so none can be sent to it.", error.userMessage)
    }

    private val face = CatalogFace("p254", "00254", "My Photo", "", "com.samsung.fit3watchface.sm_r390_0254",
        "1.0.0", 10000, 1, listOf(FaceStyleOption(0, "https://example.invalid/s.png")))

    /** The plugin's options are read with the album; the clock last sent is kept until another is. */
    @Test
    fun theClockOptionsComeWithTheAlbumAndTheClockSentIsKept() = runBlocking {
        val options = PhotoClockOptions(
            listOf(PhotoClockType(1, null), PhotoClockType(2, null)),
            listOf(PhotoClockColour(1, 0xFFFFFFFF.toInt()), PhotoClockColour(22, 0xFFF03426.toInt())),
            PhotoClock(1, 1),
        )
        val repository = repository(jpeg(800, 400), clocks = options)
        val first = repository.album(face)
        assertSame(options, first.clockOptions)
        assertNull("never sent one: the watch's own is unknown", first.clock)

        val photo = repository.encode("content://fitface/photo.jpg", ImagePlacement(fit = ImageFit.COVER))
        val drawn = PhotoClockSetting.Drawn(PhotoClock(2, 22))
        repository.recordAlbum(254, listOf(photo.fileName), photo.fileName, clock = drawn)
        assertEquals(drawn, repository.album(face).clock)
        // A later record that names no clock leaves the recorded one.
        repository.recordAlbum(254, emptyList(), null)
        assertEquals(drawn, repository(jpeg(800, 400)).album(face).clock)
        // A send with no clock is recorded as that, and survives a later record that names none.
        repository.recordAlbum(254, emptyList(), null, clock = PhotoClockSetting.None)
        repository.recordAlbum(254, emptyList(), null)
        assertEquals(PhotoClockSetting.None, repository(jpeg(800, 400)).album(face).clock)
        repository.recordAlbum(254, emptyList(), null, clock = drawn)
        assertEquals(drawn, repository.album(face).clock)
        // No plugin to read: no options, the record unchanged.
        assertNull(repository(jpeg(800, 400)).album(face).clockOptions)
    }

    private fun repository(image: ByteArray, metadata: Boolean = true, clocks: PhotoClockOptions? = null) = PhotoAlbumRepositoryImpl(
        context,
        object : FaceCatalogRepository {
            override suspend fun cachedCatalog(): FaceCatalog? = null
            override suspend fun loadCatalog(forceRefresh: Boolean): FaceCatalog = error("unused")
            override suspend fun uneditableAppIds(): Set<String> = emptySet()
            override suspend fun markUneditable(appId: String) = Unit
            override suspend fun isPackageCached(face: CatalogFace) = true
            override suspend fun downloadPackage(face: CatalogFace, styleId: Int, onProgress: (DownloadProgress) -> Unit) =
                FacePackage(FacePackage.sourceKey(face.productId, face.versionCode, styleId), face.name,
                    face.faceId, styleId, face.versionCode, apk(metadata))
        },
        AndroidImageSource(mockk<ContentResolver>().also { resolver ->
            every { resolver.openInputStream(any()) } answers { ByteArrayInputStream(image) }
        }),
        object : PhotoClockSource {
            override suspend fun options(faceId: Int) = clocks
        },
    )

    private fun apk(album: Boolean): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("assets/bandface_info_myPhoto.json"))
            val gallery = if (album) "yes" else "no"
            zip.write(
                """{"info": {"wf_unique": "SM-R390_00254", "Settings": {"setting_type": "layer_background",
                    "BackgroundImageSelections": {"gallery_menu": "$gallery", "BackgroundImageSelection":
                    [{"ImageName": "photo_clock_default_bg.png", "type": "preloaded"}]}}}}""".toByteArray(),
            )
            zip.closeEntry()
        }
    }.toByteArray()

    private fun png(argb: IntArray): ByteArray {
        val bitmap = Bitmap.createBitmap(argb, 256, 402, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun jpeg(width: Int, height: Int, solid: Int? = null): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (x in 0 until width) for (y in 0 until height) {
            bitmap.setPixel(x, y, solid ?: if (x < width / 2) Color.RED else Color.BLUE)
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }
}
