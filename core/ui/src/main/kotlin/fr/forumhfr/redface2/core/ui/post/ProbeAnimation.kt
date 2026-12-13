package fr.forumhfr.redface2.core.ui.post

import okio.Buffer
import okio.ByteString.Companion.encodeUtf8

private val riff = "RIFF".encodeUtf8()
private val extendedWebP = "WEBPVP8X".encodeUtf8()
private val fileType = "ftyp".encodeUtf8()
private val sequenceBrands = listOf("msf1", "avis", "hevc", "hevx", "hevm", "hevs").map { it.encodeUtf8() }
private val gif87 = "GIF87a".encodeUtf8()
private val gif89 = "GIF89a".encodeUtf8()
private val looping = "NETSCAPE2.0".encodeUtf8()

/**
 * Inspect only bytes already buffered by bounds and EXIF. Never request another segment or
 * consume the source. False includes incomplete headers and GIFs whose first frame runs past
 * the probe. Those keep the ordinary speculative decode path.
 */
internal fun Buffer.confirmsAnimation(mimeType: String?): Boolean = when {
    mimeType == "image/heif-sequence" || mimeType == "image/heic-sequence" || mimeType == "image/avif-sequence" -> true
    rangeEquals(0, riff) && rangeEquals(8, extendedWebP) -> size > 20 && unsigned(20) and 0x02 != 0
    rangeEquals(4, fileType) -> hasSequenceBrand()
    rangeEquals(0, gif87) || rangeEquals(0, gif89) -> hasAnimatedGifBlocks()
    else -> false
}

private fun Buffer.unsigned(offset: Long): Int = this[offset].toInt() and 0xff

/** Only the major and compatible brands in ftyp count. Skip the minor version and later boxes. */
private fun Buffer.hasSequenceBrand(): Boolean {
    val length = (0L..3L).fold(0L) { value, index -> (value shl 8) or unsigned(index).toLong() }
    val start = if (length == 1L) 16L else 8L
    val end = when (length) {
        0L -> size
        1L -> {
            if (size < 16) return false
            (8L..15L).fold(0L) { value, index -> (value shl 8) or unsigned(index).toLong() }
        }
        else -> length
    }.coerceAtMost(size)
    return end >= start + 8 && (start..end - 4 step 4).any { offset ->
        offset != start + 4 && sequenceBrands.any { rangeEquals(offset, it) }
    }
}

/** Walk block boundaries. A comma in a colour table, comment or compressed pixels is not a frame. */
private fun Buffer.hasAnimatedGifBlocks(): Boolean {
    if (size < 13) return false
    var offset = 13L + colourTableSize(unsigned(10))
    var seenImage = false
    var animated = false
    while (!animated && offset < size) {
        when (unsigned(offset)) {
            0x21 -> {
                animated = isLoopExtension(offset)
                offset += 2
            }
            0x2c -> {
                // Image descriptor, optional local palette and LZW minimum code size.
                val complete = offset + 10 <= size
                animated = complete && seenImage
                seenImage = true
                offset = if (complete) offset + 11 + colourTableSize(unsigned(offset + 9)) else size
            }
            else -> break
        }
        if (!animated) offset = skipSubBlocks(offset)
    }
    return animated
}

private fun Buffer.isLoopExtension(offset: Long): Boolean =
    offset + 2 < size && unsigned(offset + 1) == 0xff && unsigned(offset + 2) == looping.size &&
        rangeEquals(offset + 3, looping)

private fun Buffer.skipSubBlocks(start: Long): Long {
    var offset = start
    while (offset < size) {
        val count = unsigned(offset++)
        if (count == 0) break
        offset += count
    }
    return offset
}

private fun colourTableSize(flags: Int): Int = if (flags and 0x80 == 0) 0 else 6 shl (flags and 7)
