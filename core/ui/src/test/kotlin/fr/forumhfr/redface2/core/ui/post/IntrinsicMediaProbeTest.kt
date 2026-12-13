package fr.forumhfr.redface2.core.ui.post

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Animatable
import androidx.compose.ui.unit.IntSize
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import coil3.BitmapImage
import coil3.ColorImage
import coil3.ImageLoader
import coil3.asDrawable
import coil3.gif.AnimatedImageDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.size.Precision
import coil3.size.Scale
import coil3.svg.SvgDecoder
import coil3.test.FakeImageLoaderEngine
import java.io.File
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.use
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #959 (Lot 3, contrat v1.5 §3 « autorité des dimensions ») — the intrinsic probe reports the
 * NATIVE ORIENTED source dimensions through a header-only decode ([ProbeMetadataDecoder], cadrage
 * Sol Q1 option b): no full-bitmap allocation, EXIF orientation applied to the reported pair, and
 * the probe's pseudo-image never pollutes the render memory cache. The pre-#959 probe CLIPPED the
 * reported dimensions to its 1024-bounded decode (measured: 4000×3000 → 1024×768) — the exact
 * §3 non-conformity this decoder removes. Exercised on REAL local files (the fake engine
 * intercepts before the fetch, so it can never exercise a decoder).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IntrinsicMediaProbeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun pngFile(width: Int, height: Int): File {
        val file = File.createTempFile("probe", ".png")
        file.deleteOnExit()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun jpegFile(width: Int, height: Int, exifOrientation: Int? = null): File {
        val file = File.createTempFile("probe", ".jpg")
        file.deleteOnExit()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        if (exifOrientation != null) {
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
            exif.saveAttributes()
        }
        return file
    }

    private fun loader(): ImageLoader = ImageLoader.Builder(context).build()

    @Test
    fun `enlarged content requests and obtains native bitmap pixels from the real decoder`() = runTest {
        val file = pngFile(80, 60)
        val imageLoader = loader()
        val native = measureIntrinsicMediaSize(file.absolutePath, context, imageLoader)!!.size
        listOf(1f, 2f, 2.625f, 3f, 3.5f).forEach { density ->
            val display = imageDisplaySizePx(native, 1200, 1200, contentUpscaleCeiling(density))
            val decode = decodeSizePx(display.width, native)
            assertEquals(IntSize(80, 60), decode)
            val request = coil3.request.ImageRequest.Builder(context)
                .data(file.absolutePath)
                .size(decode.width, decode.height)
                .scale(coil3.size.Scale.FIT)
                .precision(coil3.size.Precision.INEXACT)
                .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                .build()
            val result = imageLoader.execute(request) as coil3.request.SuccessResult
            assertTrue(result.image is BitmapImage)
            assertEquals(80, result.image.width)
            assertEquals(60, result.image.height)
        }
    }

    @Test
    fun `SVG with dimensions viewBox or neither uses real G2 decoding and a frozen rectangular target`() = runTest {
        listOf(
            "width=\"100\" height=\"60\"",
            "viewBox=\"0 0 100 60\"",
            "width=\"100\" height=\"60\" viewBox=\"0 0 100 60\"",
            "",
        ).forEach { attributes ->
            val file = File.createTempFile("probe-svg", ".svg").apply {
                writeText(
                    """<svg xmlns="http://www.w3.org/2000/svg" $attributes>""" +
                        """<rect width="100" height="60" fill="red"/></svg>""",
                )
                deleteOnExit()
            }
            val imageLoader = ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.build()
            try {
                assertNull(measureIntrinsicMediaSize(file.absolutePath, context, imageLoader))
                val plan = ContentMediaPlan(g2DecodeSizePx(ContentMediaConstraints(300, 700f)))
                assertEquals(IntSize(512, 768), plan.decodeSize)
                val image = render(file, imageLoader, checkNotNull(plan.decodeSize)).image
                assertTrue(image.width > 0 && image.height > 0)
                if (attributes.isNotEmpty()) {
                    assertEquals(100f / 60f, image.width.toFloat() / image.height, 0.02f)
                }
                val ledger = MediaAttemptLedger()
                ledger.acceptGeometry(
                    file.absolutePath, 0, IntrinsicMediaMetadata(IntSize(image.width, image.height), null),
                    MediaAttemptKind.PAINTER,
                )
                plan.resolve(decodeSizePx(image.width, checkNotNull(ledger.geometryOf(file.absolutePath)).size))
                assertEquals(IntSize(512, 768), plan.decodeSize)
            } finally {
                imageLoader.shutdown()
            }
        }
    }

    @Test
    fun `animated GIF without extension or with a lying extension gets header geometry before animation`() = runTest {
        val original = gifFile(".gif").readBytes()
        // Two valid GIF frames (GCE + image data), preserving the real container signature.
        val animated = original.dropLast(1).toByteArray() + original.copyOfRange(19, original.lastIndex) +
            byteArrayOf(0x3B)
        listOf("", ".jpg").forEach { extension ->
            val file = File.createTempFile("animated-probe", extension).apply {
                writeBytes(animated)
                deleteOnExit()
            }
            val imageLoader = ImageLoader.Builder(context).components { add(AnimatedImageDecoder.Factory()) }.build()
            try {
                val metadata = checkNotNull(measureIntrinsicMediaSize(file.absolutePath, context, imageLoader))
                assertEquals(IntrinsicMediaMetadata(IntSize(1, 1), "image/gif", ProbeAnimation.ANIMATED), metadata)
                val target = contentMediaDecodeTarget(
                    metadata.size, true, PostMediaDiskCachePolicy.ENABLED, ContentMediaConstraints(1024, 600f, 3f),
                )
                assertEquals(IntSize(1, 1), target)
                val image = render(file, imageLoader, checkNotNull(target)).image
                assertEquals(1, image.width)
                assertEquals(1, image.height)
                val drawable = image.asDrawable(context.resources)
                assertTrue("real animated decoder, independent of extension", drawable is Animatable)
                assertFalse((drawable as Animatable).isRunning)
            } finally {
                imageLoader.shutdown()
            }
        }
    }

    @Test
    fun `EXIF large source and F16 requests retain oriented dimensions and bounded targets`() = runTest {
        val imageLoader = loader()
        try {
            val oriented = jpegFile(1200, 900, ExifInterface.ORIENTATION_ROTATE_90)
            val native = checkNotNull(measureIntrinsicMediaSize(oriented.absolutePath, context, imageLoader)).size
            assertEquals(IntSize(900, 1200), native)
            val target = decodeSizePx(300, native)
            assertEquals(IntSize(512, 683), target)
            val image = render(oriented, imageLoader, target).image
            assertTrue(image.width < image.height)
            assertEquals(0.75f, image.width.toFloat() / image.height, 0.02f)

            val large = pngFile(4000, 3000)
            val largeNative = checkNotNull(measureIntrinsicMediaSize(large.absolutePath, context, imageLoader)).size
            assertEquals(IntSize(4000, 3000), largeNative)
            val largeTarget = decodeSizePx(3000, largeNative)
            assertEquals(IntSize(2048, 1536), largeTarget)
            val largeImage = render(large, imageLoader, largeTarget).image
            assertTrue(largeImage.width <= 2048 && largeImage.height <= 2048)
            assertEquals(4f / 3f, largeImage.width.toFloat() / largeImage.height, 0.02f)

            val f16 = imageLoader.execute(
                renderRequest(large, largeTarget).newBuilder()
                    .bitmapConfig(Bitmap.Config.RGBA_F16)
                    .allowHardware(false)
                    .build(),
            ) as SuccessResult
            assertTrue(f16.image is BitmapImage)
            assertEquals(Bitmap.Config.RGBA_F16, (f16.image as BitmapImage).bitmap.config)
            assertTrue(f16.image.width <= 2048 && f16.image.height <= 2048)
            assertEquals(largeNative, measureIntrinsicMediaSize(large.absolutePath, context, imageLoader)?.size)
        } finally {
            imageLoader.shutdown()
        }
    }

    private fun renderRequest(file: File, target: IntSize): ImageRequest = ImageRequest.Builder(context)
        .data(file.absolutePath)
        .size(target.width, target.height)
        .scale(Scale.FIT)
        .precision(Precision.INEXACT)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()

    private suspend fun render(file: File, loader: ImageLoader, target: IntSize): SuccessResult =
        loader.execute(renderRequest(file, target)) as SuccessResult

    @Test
    fun `the probe reports native dimensions PAST the former 1024 bound - no clipping`() = runTest {
        // 2000×1500 source: the pre-#959 bounded decode reported 1024×768 (measured, §3
        // non-conformity B8). The header-only probe must report the true 2000×1500.
        val file = pngFile(2000, 1500)
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertEquals(IntSize(2000, 1500), metadata?.size)
    }

    @Test
    fun `the probe applies the EXIF orientation to the reported pair`() = runTest {
        // A 64×32 JPEG carrying ORIENTATION_ROTATE_90 is a PORTRAIT 32×64 source once oriented —
        // §3: wNatif/hNatif are the ORIENTED native dimensions (confirmed by measure on the old
        // full-decode path; the header-only decode must keep that contract by hand).
        val file = jpegFile(64, 32, exifOrientation = ExifInterface.ORIENTATION_ROTATE_90)
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertEquals(IntSize(32, 64), metadata?.size)
    }

    @Test
    fun `the probe decode carries no bitmap - a metadata image of size zero`() = runTest {
        // Mini-gate Sol P2 (structural proof): the DecodeResult image is the metadata carrier —
        // zero reported byte size, not shareable, and NOT a BitmapImage. The decoder is exercised
        // directly on an okio ImageSource, exactly what the per-request factory hands it.
        val file = pngFile(800, 600)
        val source = coil3.decode.ImageSource(
            file = file.absolutePath.toPath(),
            fileSystem = FileSystem.SYSTEM,
        )
        val result = source.use { ProbeMetadataDecoder(it).decode() }
        assertEquals(0L, result.image.size)
        assertTrue("the probe image must not be a bitmap", result.image !is BitmapImage)
        assertTrue("the probe pseudo-image must never be shareable", !result.image.shareable)
    }

    @Test
    fun `a render request after a probe still decodes a REAL bitmap - no cache pollution`() = runTest {
        // The probe disables the memory cache on its own request; a subsequent normal render
        // request on the SAME data must produce a real bitmap, never the metadata pseudo-image.
        val file = pngFile(120, 90)
        val imageLoader = loader()
        val probed = measureIntrinsicMediaSize(file.absolutePath, context, imageLoader)
        assertEquals(IntSize(120, 90), probed?.size)

        val render = imageLoader.execute(
            coil3.request.ImageRequest.Builder(context).data(file.absolutePath).build(),
        )
        val image = (render as coil3.request.SuccessResult).image
        assertTrue("render must decode a real bitmap after a probe", image is BitmapImage)
    }

    // The classic minimal transparent 1×1 GIF89a — a REAL gif container decoded end to end.
    private fun gifFile(extension: String): File {
        val gifBytes = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, // "GIF89a"
            0x01, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00, // 1×1, 2-colour palette
            0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), // palette
            0x21, 0xF9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00, 0x00, // GCE
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, // image descriptor
            0x02, 0x02, 0x44, 0x01, 0x00, // image data
            0x3B, // trailer
        )
        return File.createTempFile("probe", extension).apply {
            writeBytes(gifBytes)
            deleteOnExit()
        }
    }

    @Test
    fun `a REAL gif probes successfully - the exif read must never fail the whole probe`() = runTest {
        // Gate Sol r1 (blocker #1): ExifInterface does not support GIF — an unguarded call made
        // the probe fail, so a real GIF never got a measured box (nor an animation). #973
        // ([AMENDEMENT-v1.5-2]): the same probe now carries the decoded MIME atomically with the
        // dimensions. MIME is metadata only; it never participates in content sizing.
        val file = gifFile(".gif")
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertEquals(IntrinsicMediaMetadata(IntSize(1, 1), "image/gif", ProbeAnimation.STATIC), metadata)
    }

    @Test
    fun `a gif behind a lying jpg extension reports the gif mime - the URL is never authoritative`() = runTest {
        // #973 ([AMENDEMENT-v1.5-2]): « l'extension d'URL n'est JAMAIS autoritaire ». The MIME
        // comes from the decoded HEADER (BitmapFactory bounds decode), so a GIF stream served
        // under a .jpg name still reports image/gif.
        val file = gifFile(".jpg")
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertEquals(IntrinsicMediaMetadata(IntSize(1, 1), "image/gif", ProbeAnimation.STATIC), metadata)
    }

    @Test
    fun `a non-gif reports its own decoded mime`() = runTest {
        val file = jpegFile(64, 48)
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertEquals(IntrinsicMediaMetadata(IntSize(64, 48), "image/jpeg"), metadata)
    }

    @Test
    fun `a probe success without an identifiable mime carries none`() = runTest {
        // #973: MIME absent/inconnu → pas de MIME. A result that never went through the
        // header-only decoder (here: a FakeImageLoaderEngine short-circuits the fetch, the
        // production analogue being any pipeline that cannot identify the container) yields a
        // valid size with a null MIME — never a guess from the URL's .gif extension.
        val url = "https://hfr/unidentified.gif"
        val engine = FakeImageLoaderEngine.Builder()
            .intercept(url, ColorImage(width = 70, height = 50))
            .build()
        val loader = ImageLoader.Builder(context).components { add(engine) }.build()
        val metadata = measureIntrinsicMediaSize(url, context, loader)
        assertEquals(IntrinsicMediaMetadata(IntSize(70, 50), mimeType = null), metadata)
    }

    @Test
    fun `an unreadable source reports null - same failure contract as before`() = runTest {
        // #973: probe échouée → no metadata at all, so no MIME either (never inferred from the
        // extension of a dead URL).
        val file = File.createTempFile("probe", ".png").apply {
            writeText("not an image")
            deleteOnExit()
        }
        val metadata = measureIntrinsicMediaSize(file.absolutePath, context, loader())
        assertNull(metadata)
    }
}
