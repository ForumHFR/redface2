package fr.forumhfr.redface2.core.ui.post

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class ProbeAnimationTest {
    private fun webP(chunk: String, flags: Int) = Buffer().writeUtf8("RIFF").writeIntLe(22)
        .writeUtf8("WEBP$chunk").writeIntLe(10).writeByte(flags).write(ByteArray(9))

    @Test
    fun `only the animation flag of an extended WebP counts`() {
        assertEquals(ProbeAnimation.STATIC, webP("VP8X", 0x10).probeAnimation("image/webp"))
        assertEquals(ProbeAnimation.UNKNOWN, webP("VP8L", 0x02).probeAnimation("image/webp"))
        assertEquals(ProbeAnimation.ANIMATED, webP("VP8X", 0x12).probeAnimation("image/webp"))
    }

    @Test
    fun `a WebP header ending before the flags byte is inconclusive`() {
        val bytes = webP("VP8X", 0x02).readByteArray()
        for (size in 0..20) {
            val prefix = Buffer().write(bytes, 0, size)
            assertEquals("prefix $size", ProbeAnimation.UNKNOWN, prefix.probeAnimation("image/webp"))
        }
    }

    @Test
    fun `HEIF and AVIF sequences have major or compatible sequence brands`() {
        fun ftyp(major: String, compatible: String) = Buffer().writeInt(20)
            .writeUtf8("ftyp").writeUtf8(major).writeInt(0).writeUtf8(compatible)

        val laterBox = ftyp("heic", "mif1").writeUtf8("msf1")
        assertEquals(ProbeAnimation.UNKNOWN, laterBox.probeAnimation("image/heic"))
        assertEquals(ProbeAnimation.UNKNOWN, ftyp("avif", "mif1").probeAnimation("image/avif"))
        assertEquals(ProbeAnimation.ANIMATED, ftyp("msf1", "mif1").probeAnimation("image/heif"))
        assertEquals(ProbeAnimation.ANIMATED, ftyp("heic", "msf1").probeAnimation("image/heic"))
        assertEquals(ProbeAnimation.ANIMATED, ftyp("avif", "avis").probeAnimation("image/avif"))
        assertEquals(ProbeAnimation.ANIMATED, Buffer().probeAnimation("image/heic-sequence"))
    }

    @Test
    fun `ftyp lengths never let brand checks escape the buffered box`() {
        fun box(length: Int) = Buffer().writeInt(length).writeUtf8("ftyp")
        fun Buffer.brands() = writeUtf8("heic").writeInt(0).writeUtf8("msf1").probeAnimation("image/heif")

        assertEquals(ProbeAnimation.ANIMATED, box(0).brands())
        assertEquals(ProbeAnimation.ANIMATED, box(1).writeLong(28).brands())
        assertEquals(ProbeAnimation.UNKNOWN, box(1).writeLong(24).brands())
        assertEquals(ProbeAnimation.UNKNOWN, box(1).writeLong(-1L).brands())
        assertEquals(ProbeAnimation.UNKNOWN, box(1).writeInt(0).probeAnimation("image/heif"))
        assertEquals(ProbeAnimation.ANIMATED, box(1000).brands())
        assertEquals(ProbeAnimation.UNKNOWN, box(1000).writeUtf8("heic").writeInt(0).probeAnimation("image/heif"))
    }

    @Test
    fun `GIF extensions and palettes cannot impersonate image descriptors`() {
        val header = staticSprite().copyOf(19)
        val comment = Buffer().write(header).writeByte(0x21).writeByte(0xfe).writeByte(13)
            .writeUtf8(",,NETSCAPE2.0").writeByte(0).write(staticSprite().drop(19).toByteArray())
        assertEquals(ProbeAnimation.STATIC, comment.probeAnimation("image/gif"))
        val loop = Buffer().write(header).writeByte(0x21).writeByte(0xff).writeByte(11)
            .writeUtf8("NETSCAPE2.0").write(byteArrayOf(3, 1, 0, 0, 0))
        assertEquals(ProbeAnimation.ANIMATED, loop.probeAnimation("image/gif"))
        assertEquals(ProbeAnimation.UNKNOWN, Buffer().write(header).writeByte(0x3b).probeAnimation("image/gif"))
    }

    @Test
    fun `a second GIF image separator proves animation before its descriptor arrives`() {
        val gif = animatedSprite()
        val second = gif.indexOfLast { it == 0x2c.toByte() }
        for (size in 0..gif.size) {
            val prefix = Buffer().write(gif, 0, size)
            val expected = if (size > second) ProbeAnimation.ANIMATED else ProbeAnimation.UNKNOWN
            assertEquals("prefix $size", expected, prefix.probeAnimation("image/gif"))
            assertEquals(size.toLong(), prefix.size)
        }
    }

    @Test
    fun `only a GIF trailer after one complete image proves a still`() {
        val gif = staticSprite()
        for (size in 0..gif.size) {
            val prefix = Buffer().write(gif, 0, size)
            val expected = if (size == gif.size) ProbeAnimation.STATIC else ProbeAnimation.UNKNOWN
            assertEquals("prefix $size", expected, prefix.probeAnimation("image/gif"))
            assertEquals(size.toLong(), prefix.size)
        }
    }
}
