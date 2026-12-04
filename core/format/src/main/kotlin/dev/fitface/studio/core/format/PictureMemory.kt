package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.WATCH_PICTURE_MEMORY_PROVEN_BYTES
import dev.fitface.studio.core.model.WATCH_PICTURE_MEMORY_WARN_BYTES

/**
 * How much of the watch's memory a style's pictures hold while it is on screen.
 *
 * The watch loads each widget's picture whole into one heap and keeps it while the face is
 * shown: the image loader (`0x2C1043F8`) caches one payload per widget, a Sprite or an
 * Animation one frame at a time, allocated at its declared size plus 64 bytes of alignment
 * from heap 3 (`0x2C1020E4`). That heap is 3 MiB on AZA3 and is shared with everything
 * else the watch draws; when an allocation in it fails the firmware asserts and restarts,
 * and it draws the current face again as it starts — a boot loop (issue #20).
 *
 * How much of the 3 MiB a face may take is not known. [PROVEN_BYTES] is the most any
 * catalogue style holds (`00015`'s first style); every face at or below it is one Samsung
 * ships. Install warns above [WARN_BYTES], a chosen margin past it. Fonts are not counted.
 */
object PictureMemory {
    /** What one picture costs beyond its payload: the cache aligns it to 64 bytes. */
    const val PER_PICTURE_OVERHEAD = 64

    /** The most any catalogue style holds, `00015` style 0; see `PictureMemoryTest`. */
    const val PROVEN_BYTES = WATCH_PICTURE_MEMORY_PROVEN_BYTES

    /** Where Install starts warning: 800 KB, past [PROVEN_BYTES] by choice, not by evidence. */
    const val WARN_BYTES = WATCH_PICTURE_MEMORY_WARN_BYTES

    /** The bytes [entry]'s widgets hold at once: each widget's largest picture, plus overhead. */
    fun residentBytes(entry: ContainerEntry): Long = FaceRecordParser.scanWidgets(entry).sumOf { record ->
        val largest = runCatching { FaceRecordParser.resourceImages(entry, record) }.getOrDefault(emptyList())
            .maxOfOrNull { it.dataSize.toLong() } ?: return@sumOf 0L
        largest + PER_PICTURE_OVERHEAD
    }
}
