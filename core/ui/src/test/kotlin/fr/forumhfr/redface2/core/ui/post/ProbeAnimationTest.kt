package fr.forumhfr.redface2.core.ui.post

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbeAnimationTest {
    @Test
    fun `only the animation flag of an extended WebP counts`() {
        fun webP(chunk: String, flags: Int) = Buffer().writeUtf8("RIFF").writeIntLe(22)
            .writeUtf8("WEBP$chunk").writeIntLe(10).writeByte(flags).write(ByteArray(9))

        assertFalse(webP("VP8X", 0x10).confirmsAnimation("image/webp"))
        assertFalse(webP("VP8L", 0x02).confirmsAnimation("image/webp"))
        assertTrue(webP("VP8X", 0x12).confirmsAnimation("image/webp"))
    }

    @Test
    fun `HEIF and AVIF sequences have major or compatible sequence brands`() {
        fun ftyp(major: String, compatible: String) = Buffer().writeInt(20)
            .writeUtf8("ftyp").writeUtf8(major).writeInt(0).writeUtf8(compatible)

        assertFalse(ftyp("heic", "mif1").writeUtf8("msf1").confirmsAnimation("image/heic"))
        assertFalse(ftyp("avif", "mif1").confirmsAnimation("image/avif"))
        assertTrue(ftyp("msf1", "mif1").confirmsAnimation("image/heif"))
        assertTrue(ftyp("heic", "msf1").confirmsAnimation("image/heic"))
        assertTrue(ftyp("avif", "avis").confirmsAnimation("image/avif"))
        assertTrue(Buffer().confirmsAnimation("image/heic-sequence"))
    }

    @Test
    fun `GIF extensions and palettes cannot impersonate image descriptors`() {
        val header = staticSprite().copyOf(19)
        val comment = Buffer().write(header).writeByte(0x21).writeByte(0xfe).writeByte(13)
            .writeUtf8(",,NETSCAPE2.0").writeByte(0).write(staticSprite().drop(19).toByteArray())
        assertFalse(comment.confirmsAnimation("image/gif"))
        val loop = Buffer().write(header).writeByte(0x21).writeByte(0xff).writeByte(11)
            .writeUtf8("NETSCAPE2.0").write(byteArrayOf(3, 1, 0, 0, 0))
        assertTrue(loop.confirmsAnimation("image/gif"))
        assertFalse(Buffer().write(staticSprite()).confirmsAnimation("image/gif"))
        assertTrue(Buffer().write(animatedSprite()).confirmsAnimation("image/gif"))
    }

    @Test
    fun `a truncated probe neither consumes bytes nor assumes animation`() {
        val gif = staticSprite()
        for (size in 0..gif.size) {
            val prefix = Buffer().write(gif, 0, size)
            assertFalse(prefix.confirmsAnimation("image/gif"))
            assertEquals(size.toLong(), prefix.size)
        }
    }
}
